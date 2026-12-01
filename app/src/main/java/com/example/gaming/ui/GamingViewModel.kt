package com.example.gaming.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.background.BackgroundEngineController
import com.example.data.model.StreamState
import com.example.gaming.data.GamingFirestoreRepository
import com.example.gaming.data.GamingSettingsStore
import com.example.gaming.domain.AutonomousGameplayAgent
import com.example.gaming.domain.GameDiscoveryService
import com.example.gaming.domain.GameMarketplaceAndQaEngine
import com.example.gaming.domain.GameSelfLearningEngine
import com.example.gaming.domain.GameVisionEngine
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameMemoryProfile
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.GamingPage
import com.example.gaming.model.GamingSettingsConfig
import com.example.gaming.model.GamingUiState
import com.example.gaming.model.QaSupportStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GamingViewModel(
    private val appContext: Context,
    private val repository: GamingFirestoreRepository,
    private val settingsStore: GamingSettingsStore,
    private val discoveryService: GameDiscoveryService = GameDiscoveryService(),
    private val visionEngine: GameVisionEngine = GameVisionEngine(appContext),
    private val gameplayAgent: AutonomousGameplayAgent = AutonomousGameplayAgent(),
    private val selfLearningEngine: GameSelfLearningEngine = GameSelfLearningEngine(),
    private val marketplaceAndQa: GameMarketplaceAndQaEngine = GameMarketplaceAndQaEngine(),
    private val currentUserId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        GamingUiState(marketplaceListings = marketplaceAndQa.trustedMarketplaceListings())
    )
    val uiState: StateFlow<GamingUiState> = _uiState.asStateFlow()

    private var activeAgentJob: Job? = null
    @Volatile
    private var cancelRequested = false
    @Volatile
    private var pauseRequested = false
    private var previousVisionBitmap: Bitmap? = null
    private var seededInitialCatalog = false

    init {
        observeStreams()
    }

    private fun observeStreams() {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { cfg ->
                _uiState.update { it.copy(settings = cfg) }
            }
        }

        viewModelScope.launch {
            repository.observeGames(currentUserId)
                .catch { err ->
                    _uiState.update {
                        it.copy(gamesState = StreamState.Error(err.message ?: "Failed loading games"))
                    }
                }
                .collect { games ->
                    _uiState.update { state ->
                        val nextSelected = state.selectedGameId?.takeIf { id -> games.any { it.id == id } }
                            ?: games.firstOrNull()?.id
                        state.copy(
                            gamesState = StreamState.Success(games),
                            selectedGameId = nextSelected,
                        )
                    }
                    if (games.isEmpty() && !seededInitialCatalog) {
                        seededInitialCatalog = true
                        seedBuiltInAdaptersAndRunInitialQa()
                    }
                }
        }

        viewModelScope.launch {
            repository.observeGameMemories(currentUserId)
                .catch { err ->
                    _uiState.update {
                        it.copy(memoriesState = StreamState.Error(err.message ?: "Failed loading memory"))
                    }
                }
                .collect { memories ->
                    _uiState.update { it.copy(memoriesState = StreamState.Success(memories)) }
                }
        }

        viewModelScope.launch {
            repository.observeGameSessions(currentUserId)
                .catch { err ->
                    _uiState.update {
                        it.copy(sessionsState = StreamState.Error(err.message ?: "Failed loading sessions"))
                    }
                }
                .collect { sessions ->
                    _uiState.update { it.copy(sessionsState = StreamState.Success(sessions)) }
                }
        }
    }

    private fun seedBuiltInAdaptersAndRunInitialQa() {
        viewModelScope.launch {
            val builtIns = discoveryService.builtInAdapterCatalog()
            val qaMap = _uiState.value.latestQaReports.toMutableMap()
            builtIns.forEach { item ->
                val qa = marketplaceAndQa.runAutomaticQa(item)
                qaMap[item.id] = qa
                val updated = item.copy(
                    qaStatus = qa.assignedStatus.name,
                    qaPassedChecks = qa.passedCount.toLong(),
                    qaTotalChecks = qa.totalCount.toLong(),
                    compatibilityScore = qa.compatibilityScore.toLong(),
                )
                repository.saveOrUpdateGame(updated)
            }
            _uiState.update { it.copy(latestQaReports = qaMap) }
        }
    }

    fun selectPage(page: GamingPage) {
        _uiState.update { it.copy(selectedPage = page) }
    }

    fun selectGame(gameId: String) {
        _uiState.update { it.copy(selectedGameId = gameId) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun discoverGames() {
        if (_uiState.value.isDiscovering) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDiscovering = true, errorMessage = null) }
            runCatching {
                val installed = discoveryService.discoverInstalledAndroidGames(appContext)
                val builtIn = discoveryService.builtInAdapterCatalog()
                val (external, notes) = discoveryService.discoverExternalOpenSourceAndApiGames()
                val combined = (builtIn + installed + external).distinctBy { it.id }

                val qaMap = _uiState.value.latestQaReports.toMutableMap()
                combined.forEach { game ->
                    val qa = marketplaceAndQa.runAutomaticQa(game)
                    qaMap[game.id] = qa
                    repository.saveOrUpdateGame(
                        game.copy(
                            qaStatus = qa.assignedStatus.name,
                            qaPassedChecks = qa.passedCount.toLong(),
                            qaTotalChecks = qa.totalCount.toLong(),
                            compatibilityScore = qa.compatibilityScore.toLong(),
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        latestQaReports = qaMap,
                        statusMessage = "Discovered ${combined.size} games (${installed.size} installed, ${external.size} GitHub/API). ${notes.firstOrNull().orEmpty()}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isDiscovering = false, errorMessage = "Game discovery error: ${err.message}")
                }
            }
        }
    }

    fun startAutonomousPlay(gameId: String? = _uiState.value.selectedGameId, mode: GameSessionMode = GameSessionMode.AUTONOMOUS) {
        val targetGame = findGameById(gameId)
        if (targetGame == null) {
            _uiState.update { it.copy(errorMessage = "Select a game first.") }
            return
        }
        if (_uiState.value.isAgentRunning) {
            enqueueGame(targetGame.id)
            return
        }
        launchSingleEpisode(targetGame, mode)
    }

    fun enqueueGame(gameId: String) {
        val game = findGameById(gameId) ?: return
        _uiState.update { state ->
            if (state.activePlayingGameId == gameId || state.queuedGameIds.contains(gameId)) {
                state.copy(statusMessage = "${game.gameName} is already active or queued.")
            } else {
                state.copy(
                    queuedGameIds = state.queuedGameIds + gameId,
                    statusMessage = "Queued ${game.gameName} (1 active screen-controlled game at a time).",
                )
            }
        }
        if (!_uiState.value.isAgentRunning) {
            popAndRunNextFromQueue()
        }
    }

    private fun popAndRunNextFromQueue() {
        val nextId = _uiState.value.queuedGameIds.firstOrNull() ?: return
        val nextGame = findGameById(nextId)
        _uiState.update { it.copy(queuedGameIds = it.queuedGameIds.drop(1)) }
        if (nextGame != null) {
            val mode = if (nextGame.category == GameCategory.CRASH_DEMO.name || nextGame.category == GameCategory.CARD.name) {
                GameSessionMode.DEMO
            } else {
                GameSessionMode.AUTONOMOUS
            }
            launchSingleEpisode(nextGame, mode)
        }
    }

    private fun launchSingleEpisode(game: GameCatalogItem, requestedMode: GameSessionMode) {
        cancelRequested = false
        pauseRequested = false
        val effectiveMode = if (game.category == GameCategory.CRASH_DEMO.name || game.category == GameCategory.CARD.name) {
            GameSessionMode.DEMO
        } else {
            requestedMode
        }

        activeAgentJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedGameId = game.id,
                    activePlayingGameId = game.id,
                    isAgentRunning = true,
                    isAgentPaused = false,
                    liveStepLogs = emptyList(),
                    errorMessage = null,
                    statusMessage = "Running ${game.gameName} (${effectiveMode.label})...",
                )
            }
            try {
                val existingMem = findMemoryByGameId(game.id)
                    ?: repository.getGameMemoryOnce(game.id).getOrNull()
                val result = gameplayAgent.runEpisode(
                    game = game,
                    existingMemory = existingMem,
                    settings = _uiState.value.settings,
                    requestedMode = effectiveMode,
                    shouldContinue = { !cancelRequested },
                    isPaused = { pauseRequested },
                    onStepUpdate = { step, snapshot ->
                        _uiState.update { st ->
                            st.copy(
                                liveStepLogs = (st.liveStepLogs + step).takeLast(40),
                                liveSnapshot = snapshot ?: st.liveSnapshot,
                            )
                        }
                    },
                )
                repository.upsertGameMemory(result.updatedMemory)
                repository.recordGameSession(result.session)
                _uiState.update {
                    it.copy(
                        isAgentRunning = false,
                        isAgentPaused = false,
                        activePlayingGameId = null,
                        liveSnapshot = result.finalSnapshot,
                        statusMessage = "${game.gameName}: ${result.session.outcome} (Score ${"%.1f".format(result.session.score)})",
                    )
                }
                if (!cancelRequested) {
                    popAndRunNextFromQueue()
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(isAgentRunning = false, isAgentPaused = false, activePlayingGameId = null)
                }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAgentRunning = false,
                        isAgentPaused = false,
                        activePlayingGameId = null,
                        errorMessage = "Episode failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun pauseAgent() {
        if (!_uiState.value.isAgentRunning) return
        pauseRequested = true
        _uiState.update { it.copy(isAgentPaused = true, statusMessage = "Gameplay agent paused.") }
    }

    fun resumeAgent() {
        if (!_uiState.value.isAgentRunning) return
        pauseRequested = false
        _uiState.update { it.copy(isAgentPaused = false, statusMessage = "Gameplay agent resumed.") }
    }

    fun stopCurrentAgent() {
        cancelRequested = true
        pauseRequested = false
        activeAgentJob?.cancel()
        activeAgentJob = null
        _uiState.update {
            it.copy(
                isAgentRunning = false,
                isAgentPaused = false,
                activePlayingGameId = null,
                statusMessage = "Stopped active game session.",
            )
        }
    }

    fun emergencyStopAll() {
        cancelRequested = true
        pauseRequested = false
        activeAgentJob?.cancel()
        activeAgentJob = null
        BackgroundEngineController.stopAll(appContext)
        _uiState.update {
            it.copy(
                isAgentRunning = false,
                isAgentPaused = false,
                activePlayingGameId = null,
                queuedGameIds = emptyList(),
                statusMessage = "EMERGENCY STOP: Halted active game, cleared queue, and stopped 24/7 background automation.",
            )
        }
    }

    fun runOfflineLearning(gameId: String? = _uiState.value.selectedGameId) {
        val game = findGameById(gameId) ?: return
        if (_uiState.value.isLearning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLearning = true, errorMessage = null) }
            runCatching {
                val existing = findMemoryByGameId(game.id) ?: repository.getGameMemoryOnce(game.id).getOrNull()
                val outcome = selfLearningEngine.runControlledOfflineTraining(game, existing)
                repository.upsertGameMemory(outcome.updatedMemory)
                repository.recordGameSession(outcome.trainingSession)
                _uiState.update {
                    it.copy(isLearning = false, statusMessage = outcome.summaryReport)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLearning = false, errorMessage = "Learning failed: ${err.message}")
                }
            }
        }
    }

    fun researchExternalStrategy(gameId: String? = _uiState.value.selectedGameId) {
        val game = findGameById(gameId) ?: return
        if (_uiState.value.isLearning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLearning = true, errorMessage = null) }
            selfLearningEngine.researchLawfulStrategy(game).fold(
                onSuccess = { text ->
                    _uiState.update {
                        it.copy(
                            isLearning = false,
                            strategyResearchOutput = text,
                            statusMessage = "Strategy research completed for ${game.gameName}.",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isLearning = false, errorMessage = "Strategy research failed: ${err.message}")
                    }
                },
            )
        }
    }

    fun runAutomaticQa(gameId: String? = _uiState.value.selectedGameId) {
        val game = findGameById(gameId) ?: return
        if (_uiState.value.isRunningQa) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningQa = true, errorMessage = null) }
            val report = marketplaceAndQa.runAutomaticQa(game)
            val updatedItem = game.copy(
                qaStatus = report.assignedStatus.name,
                qaPassedChecks = report.passedCount.toLong(),
                qaTotalChecks = report.totalCount.toLong(),
                compatibilityScore = report.compatibilityScore.toLong(),
            )
            repository.saveOrUpdateGame(updatedItem)
            _uiState.update {
                it.copy(
                    isRunningQa = false,
                    latestQaReports = it.latestQaReports + (game.id to report),
                    statusMessage = "QA finished for ${game.gameName}: ${report.passedCount}/${report.totalCount} (${report.assignedStatus.label})",
                )
            }
        }
    }

    fun installMarketplaceModule(moduleId: String) {
        val listing = _uiState.value.marketplaceListings.firstOrNull { it.moduleId == moduleId } ?: return
        viewModelScope.launch {
            val target = findGameById(moduleId)
                ?: discoveryService.builtInAdapterCatalog().firstOrNull { it.id == moduleId }
            if (target != null) {
                val installed = target.copy(
                    marketplaceInstalled = true,
                    moduleVersion = listing.adapterVersion,
                )
                val qa = marketplaceAndQa.runAutomaticQa(installed)
                repository.saveOrUpdateGame(
                    installed.copy(
                        qaStatus = qa.assignedStatus.name,
                        qaPassedChecks = qa.passedCount.toLong(),
                        qaTotalChecks = qa.totalCount.toLong(),
                        compatibilityScore = qa.compatibilityScore.toLong(),
                    )
                )
                _uiState.update {
                    it.copy(
                        latestQaReports = it.latestQaReports + (installed.id to qa),
                        statusMessage = "Activated verified module ${listing.gameName} v${listing.adapterVersion} (SHA verified).",
                    )
                }
            }
        }
    }

    fun uninstallMarketplaceModule(moduleId: String) {
        val listing = _uiState.value.marketplaceListings.firstOrNull { it.moduleId == moduleId } ?: return
        viewModelScope.launch {
            val target = findGameById(moduleId) ?: return@launch
            val deactivated = target.copy(marketplaceInstalled = false)
            repository.saveOrUpdateGame(deactivated)
            _uiState.update {
                it.copy(statusMessage = "Uninstalled/deactivated adapter ${listing.gameName}.")
            }
        }
    }

    fun inspectAccessibilityVision() {
        val res = visionEngine.inspectAccessibilityHierarchy(
            minConfidencePercent = _uiState.value.settings.minVisionConfidencePercent,
        )
        _uiState.update {
            it.copy(
                latestVisionResult = res,
                statusMessage = "Vision state: ${res.screenState.label} (${res.confidencePercent}% conf, safeToAct=${res.safeToAct})",
            )
        }
    }

    fun analyzePickedScreenshot(bitmap: Bitmap) {
        if (_uiState.value.isAnalyzingVision) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingVision = true, errorMessage = null) }
            val result = visionEngine.analyzeScreenshotWithGeminiVision(
                bitmap = bitmap,
                previousBitmap = previousVisionBitmap,
                minConfidencePercent = _uiState.value.settings.minVisionConfidencePercent,
            )
            previousVisionBitmap = bitmap
            result.fold(
                onSuccess = { res ->
                    _uiState.update {
                        it.copy(
                            isAnalyzingVision = false,
                            latestVisionResult = res,
                            statusMessage = "Gemini Vision: ${res.screenState.label} • Diff ${"%.1f".format(res.pixelDiffPercent)}% • Conf ${res.confidencePercent}%",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isAnalyzingVision = false, errorMessage = "Vision analysis failed: ${err.message}")
                    }
                },
            )
        }
    }

    fun updateSettings(updated: GamingSettingsConfig) {
        viewModelScope.launch {
            settingsStore.saveSettings(updated)
            _uiState.update { it.copy(statusMessage = "Gaming & Fair-Play settings saved.") }
        }
    }

    fun findGameById(id: String?): GameCatalogItem? {
        if (id.isNullOrBlank()) return null
        val list = (_uiState.value.gamesState as? StreamState.Success)?.data ?: return null
        return list.firstOrNull { it.id == id }
    }

    fun findMemoryByGameId(id: String?): GameMemoryProfile? {
        if (id.isNullOrBlank()) return null
        val list = (_uiState.value.memoriesState as? StreamState.Success)?.data ?: return null
        return list.firstOrNull { it.gameId == id || it.id == id }
    }

    fun sessionsList(): List<GameSessionRecord> =
        (_uiState.value.sessionsState as? StreamState.Success)?.data.orEmpty()
}

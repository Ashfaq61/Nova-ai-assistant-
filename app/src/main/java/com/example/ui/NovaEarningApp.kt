package com.example.ui

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.background.BackgroundEngineStateStore
import com.example.background.GlobalEngineMode
import com.example.crash.CrashReporter
import com.example.data.local.AppSessionIdentity
import com.example.data.local.AuthSessionStore
import com.example.data.local.FirebaseBootstrap
import com.example.data.local.FirebaseBootstrapStatus
import com.example.data.remote.InternetResearchService
import com.example.data.repository.ResearchFirestoreRepository
import com.example.domain.AutonomousCycleOrchestrator
import com.example.domain.NovaAiResearchEngine
import com.example.gaming.data.GamingFirestoreRepository
import com.example.gaming.data.GamingSettingsStore
import com.example.gaming.ui.GamingViewModel
import com.example.ui.components.CrashReportDialog
import com.example.ui.components.StatusPill
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BackgroundControlScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiscoveryHomeScreen
import com.example.ui.screens.LogsRecoveryScreen
import com.example.ui.screens.PlatformsScreen
import com.example.ui.screens.RepoPushScreen
import com.example.ui.screens.SearchHistoryAndLogsScreen
import com.example.ui.screens.SigningReleasesScreen
import com.example.ui.screens.TelegramSourcesScreen
import com.example.ui.screens.WorkTasksScreen
import com.example.ui.screens.YouTubeResearchScreen
import androidx.activity.compose.BackHandler
import com.example.ui.screens.assistant.AgentsHubScreen
import com.example.ui.screens.assistant.AiChatAndVoiceScreen
import com.example.ui.screens.assistant.ToolsCredentialsSettingsScreen
import com.example.ui.screens.empire.BusinessCommandCenterScreen
import com.example.ui.screens.gaming.GamingCommandCenterScreen
import com.example.ui.screens.performSignOut
import com.example.worker.DailyResearchNotifier
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

object NovaRoutes {
    const val ROUTE_GAMING = "gaming"
    const val ROUTE_DISCOVERY = "discovery"
    const val ROUTE_PLATFORMS = "platforms"
    const val ROUTE_TASKS = "tasks"
    const val ROUTE_CICD = "cicd"
    const val ROUTE_ASSISTANT = "assistant"
    const val ROUTE_EMPIRE = "empire"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navItems = listOf(
    NavDestinationItem(
        route = NovaRoutes.ROUTE_GAMING,
        labelRes = R.string.nav_gaming,
        selectedIcon = Icons.Filled.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        testTag = "nav_gaming",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_DISCOVERY,
        labelRes = R.string.nav_discovery,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_discovery",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_PLATFORMS,
        labelRes = R.string.nav_platforms,
        selectedIcon = Icons.Filled.Public,
        unselectedIcon = Icons.Outlined.Public,
        testTag = "nav_platforms",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_TASKS,
        labelRes = R.string.nav_tasks,
        selectedIcon = Icons.AutoMirrored.Filled.FactCheck,
        unselectedIcon = Icons.AutoMirrored.Outlined.FactCheck,
        testTag = "nav_tasks",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_CICD,
        labelRes = R.string.nav_cicd,
        selectedIcon = Icons.Filled.Build,
        unselectedIcon = Icons.Outlined.Build,
        testTag = "nav_cicd",
    ),
)

private const val APP_LOG_TAG = "NovaEarningApp"

@Composable
fun NovaEarningApp(
    requestedNavTarget: String? = null,
    onNavTargetHandled: () -> Unit = {},
    initialCrashLog: String? = null,
    onCrashLogCleared: () -> Unit = {},
    firebaseBootstrapStatus: FirebaseBootstrapStatus = FirebaseBootstrap.latestStatus,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authSessionStore = remember(context) { AuthSessionStore(context) }
    val isGuestSelected by authSessionStore.isGuestModeFlow.collectAsStateWithLifecycle(initialValue = false)

    var crashLogToShow by remember(initialCrashLog) {
        mutableStateOf(
            initialCrashLog ?: try {
                CrashReporter.readCrashLog(context)
            } catch (t: Throwable) {
                Log.e(APP_LOG_TAG, "Failed loading crash_log.txt in NovaEarningApp", t)
                null
            },
        )
    }

    val firebaseAuth = remember(firebaseBootstrapStatus) {
        FirebaseBootstrap.safeAuthOrNull(context)
    }

    var currentUser by remember(firebaseAuth) {
        mutableStateOf<FirebaseUser?>(
            try {
                firebaseAuth?.currentUser
            } catch (t: Throwable) {
                Log.e(APP_LOG_TAG, "Failed reading FirebaseAuth.currentUser", t)
                null
            },
        )
    }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = runCatching { auth.currentUser }.getOrNull()
            }
            try {
                firebaseAuth.addAuthStateListener(listener)
            } catch (t: Throwable) {
                Log.e(APP_LOG_TAG, "Failed adding AuthStateListener", t)
            }
            onDispose {
                try {
                    firebaseAuth.removeAuthStateListener(listener)
                } catch (_: Throwable) {
                }
            }
        }
    }

    // If Firebase init (FirebaseApp / Auth / Firestore) failed, fall back automatically to Guest mode.
    val firebaseFailedAutoGuest = !firebaseBootstrapStatus.allReady || firebaseAuth == null
    var allowAuthScreenDespiteFailure by remember { mutableStateOf(false) }

    val user = currentUser
    val activeSession: AppSessionIdentity? = when {
        user != null && firebaseBootstrapStatus.allReady -> AppSessionIdentity(
            uid = user.uid,
            displayName = user.displayName ?: user.email ?: "Nova Researcher",
            subtitle = user.email ?: user.displayName ?: "Authenticated",
            isGuest = false,
        )
        isGuestSelected -> AppSessionIdentity.guest()
        firebaseFailedAutoGuest && !allowAuthScreenDespiteFailure -> AppSessionIdentity.guest(
            fallbackReason = "Offline Auto-Fallback",
        )
        else -> null
    }

    if (activeSession == null) {
        AuthScreen(
            onAuthSuccess = {
                scope.launch { authSessionStore.setGuestMode(false) }
                currentUser = try {
                    firebaseAuth?.currentUser
                } catch (_: Throwable) {
                    null
                }
            },
            onContinueAsGuest = {
                allowAuthScreenDespiteFailure = false
                scope.launch { authSessionStore.setGuestMode(true) }
            },
            firebaseBootstrapStatus = firebaseBootstrapStatus,
        )
    } else {
        key(activeSession.uid, activeSession.isGuest) {
            AuthenticatedNovaShell(
                session = activeSession,
                firebaseReady = firebaseBootstrapStatus.allReady,
                requestedNavTarget = requestedNavTarget,
                onNavTargetHandled = onNavTargetHandled,
                onExitGuestToSignIn = {
                    scope.launch {
                        authSessionStore.setGuestMode(false)
                        allowAuthScreenDespiteFailure = true
                    }
                },
            )
        }
    }

    val activeCrashLog = crashLogToShow
    if (!activeCrashLog.isNullOrBlank()) {
        CrashReportDialog(
            crashLog = activeCrashLog,
            onClear = {
                try {
                    CrashReporter.clearCrashLog(context)
                    crashLogToShow = null
                    onCrashLogCleared()
                } catch (t: Throwable) {
                    Log.e(APP_LOG_TAG, "Failed clearing crash log state", t)
                    crashLogToShow = null
                }
            },
            onDismiss = {
                try {
                    crashLogToShow = null
                } catch (t: Throwable) {
                    Log.e(APP_LOG_TAG, "Failed dismissing crash dialog", t)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedNovaShell(
    session: AppSessionIdentity,
    firebaseReady: Boolean,
    requestedNavTarget: String?,
    onNavTargetHandled: () -> Unit,
    onExitGuestToSignIn: () -> Unit,
    cicdViewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val useGuestLocalOnly = session.isGuest || !firebaseReady

    val discoveryViewModel: DiscoveryViewModel = viewModel(
        key = "disc_${session.uid}_${useGuestLocalOnly}",
        factory = viewModelFactory {
            initializer {
                val repo = ResearchFirestoreRepository(appContext, forceGuestMode = useGuestLocalOnly)
                val internetService = InternetResearchService()
                val aiEngine = NovaAiResearchEngine(appContext)
                val orchestrator = AutonomousCycleOrchestrator(
                    context = appContext,
                    repository = repo,
                    internetService = internetService,
                    aiEngine = aiEngine,
                )
                DiscoveryViewModel(
                    repository = repo,
                    orchestrator = orchestrator,
                    aiEngine = aiEngine,
                    appContext = appContext,
                    currentUserId = session.uid,
                    userDisplayName = session.displayName,
                )
            }
        },
    )

    val assistantViewModel: AssistantHubViewModel = viewModel(
        key = "assistant_${session.uid}_${useGuestLocalOnly}",
        factory = viewModelFactory {
            initializer {
                AssistantHubViewModel(
                    appContext = appContext,
                    forceGuestMode = useGuestLocalOnly,
                )
            }
        },
    )

    val backgroundEngineViewModel: BackgroundEngineViewModel = viewModel(
        key = "bg_${session.uid}_${useGuestLocalOnly}",
        factory = viewModelFactory {
            initializer {
                BackgroundEngineViewModel(
                    appContext = appContext,
                    repository = ResearchFirestoreRepository(appContext, forceGuestMode = useGuestLocalOnly),
                    stateStore = BackgroundEngineStateStore(appContext),
                    currentUserId = session.uid,
                )
            }
        },
    )

    val gamingViewModel: GamingViewModel = viewModel(
        key = "gaming_${session.uid}_${useGuestLocalOnly}",
        factory = viewModelFactory {
            initializer {
                GamingViewModel(
                    appContext = appContext,
                    repository = GamingFirestoreRepository(appContext, forceGuestMode = useGuestLocalOnly),
                    settingsStore = GamingSettingsStore(appContext),
                    currentUserId = session.uid,
                )
            }
        },
    )

    val empireViewModel: BusinessEmpireViewModel = viewModel(
        key = "empire_${session.uid}_${useGuestLocalOnly}",
        factory = viewModelFactory {
            initializer {
                BusinessEmpireViewModel(appContext = appContext)
            }
        },
    )

    val discoveryState by discoveryViewModel.uiState.collectAsStateWithLifecycle()
    val assistantState by assistantViewModel.uiState.collectAsStateWithLifecycle()
    val credsConfig by discoveryViewModel.credentialsConfigStream.collectAsStateWithLifecycle()
    val bgState by backgroundEngineViewModel.uiState.collectAsStateWithLifecycle()
    val cicdState by cicdViewModel.uiState.collectAsStateWithLifecycle()
    val gamingState by gamingViewModel.uiState.collectAsStateWithLifecycle()
    val empireState by empireViewModel.uiState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var discoverySubTab by rememberSaveable { mutableIntStateOf(0) }
    var assistantSubTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(gamingState.statusMessage, gamingState.errorMessage) {
        val msg = gamingState.errorMessage ?: gamingState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            gamingViewModel.clearMessages()
        }
    }

    LaunchedEffect(discoveryState.statusMessage, discoveryState.errorMessage) {
        val msg = discoveryState.errorMessage ?: discoveryState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            discoveryViewModel.clearMessages()
        }
    }

    LaunchedEffect(assistantState.statusMessage, assistantState.errorMessage) {
        val msg = assistantState.errorMessage ?: assistantState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            assistantViewModel.clearMessages()
        }
    }

    LaunchedEffect(empireState.statusMessage, empireState.errorMessage) {
        val msg = empireState.errorMessage ?: empireState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            empireViewModel.clearMessages()
        }
    }

    LaunchedEffect(cicdState.statusBannerMessage) {
        val msg = cicdState.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            cicdViewModel.clearBannerMessage()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(requestedNavTarget) {
        when (requestedNavTarget) {
            DailyResearchNotifier.NAV_TARGET_TASKS -> {
                navigateTo(NovaRoutes.ROUTE_TASKS)
                onNavTargetHandled()
            }
            DailyResearchNotifier.NAV_TARGET_ENGINE -> {
                discoverySubTab = 2
                navigateTo(NovaRoutes.ROUTE_DISCOVERY)
                onNavTargetHandled()
            }
            DailyResearchNotifier.NAV_TARGET_REPORT -> {
                discoverySubTab = 0
                navigateTo(NovaRoutes.ROUTE_DISCOVERY)
                onNavTargetHandled()
            }
        }
    }

    val showToastMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val (bgChipBg, bgChipFg) = when (bgState.config.globalMode) {
        GlobalEngineMode.RUNNING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        GlobalEngineMode.PAUSED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        GlobalEngineMode.STOPPED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "NOVA EARNING AI",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = session.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (session.isGuest) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            StatusPill(
                                label = if (empireState.preferences.emergencyStopActive) "STOPPED" else stringResource(R.string.nav_empire),
                                containerColor = if (empireState.preferences.emergencyStopActive) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = if (empireState.preferences.emergencyStopActive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                modifier = Modifier
                                    .clickable {
                                        navigateTo(NovaRoutes.ROUTE_EMPIRE)
                                    }
                                    .testTag("topbar_empire_v3_button"),
                            )
                            StatusPill(
                                label = stringResource(R.string.nav_ai_hub),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable {
                                        navigateTo(NovaRoutes.ROUTE_ASSISTANT)
                                    }
                                    .testTag("topbar_ai_hub_button"),
                            )
                            StatusPill(
                                label = "24/7: ${bgState.config.globalMode.label}",
                                containerColor = bgChipBg,
                                contentColor = bgChipFg,
                                modifier = Modifier
                                    .clickable {
                                        discoverySubTab = 2
                                        navigateTo(NovaRoutes.ROUTE_DISCOVERY)
                                    }
                                    .testTag("topbar_bg_status_pill"),
                            )
                            IconButton(
                                onClick = {
                                    if (session.isGuest) {
                                        onExitGuestToSignIn()
                                    } else {
                                        performSignOut(
                                            context = context,
                                            credentialManager = credentialManager,
                                            scope = scope,
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("sign_out_button"),
                            ) {
                                Icon(
                                    imageVector = if (session.isGuest) {
                                        Icons.AutoMirrored.Filled.Login
                                    } else {
                                        Icons.AutoMirrored.Filled.Logout
                                    },
                                    contentDescription = if (session.isGuest) {
                                        stringResource(R.string.cd_exit_guest)
                                    } else {
                                        stringResource(R.string.cd_sign_out)
                                    },
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            val label = stringResource(item.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = NovaRoutes.ROUTE_GAMING,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(NovaRoutes.ROUTE_GAMING) {
                        GamingCommandCenterScreen(
                            state = gamingState,
                            viewModel = gamingViewModel,
                            onShowMessage = showToastMessage,
                        )
                    }
                    composable(NovaRoutes.ROUTE_DISCOVERY) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PrimaryScrollableTabRow(
                                selectedTabIndex = discoverySubTab,
                                containerColor = MaterialTheme.colorScheme.surface,
                                edgePadding = 8.dp,
                            ) {
                                Tab(
                                    selected = discoverySubTab == 0,
                                    onClick = { discoverySubTab = 0 },
                                    text = { Text("Research & Urdu", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("discovery_tab_research"),
                                )
                                Tab(
                                    selected = discoverySubTab == 1,
                                    onClick = { discoverySubTab = 1 },
                                    text = { Text("YouTube Research", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("discovery_tab_youtube"),
                                )
                                Tab(
                                    selected = discoverySubTab == 2,
                                    onClick = { discoverySubTab = 2 },
                                    text = { Text("24/7 Engine & Tests", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("discovery_tab_engine"),
                                )
                                Tab(
                                    selected = discoverySubTab == 3,
                                    onClick = { discoverySubTab = 3 },
                                    text = { Text("Telegram", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("discovery_tab_telegram"),
                                )
                                Tab(
                                    selected = discoverySubTab == 4,
                                    onClick = { discoverySubTab = 4 },
                                    text = { Text("Logs & Health", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("discovery_tab_logs_health"),
                                )
                            }

                            when (discoverySubTab) {
                                0 -> DiscoveryHomeScreen(
                                    state = discoveryState,
                                    onRunCycleNow = { phase, focus ->
                                        discoveryViewModel.runCycleNow(phase, focus)
                                    },
                                    onSaveSchedulePrefs = { enabled, focus, methods ->
                                        discoveryViewModel.updateSchedulePreferences(enabled, focus, methods)
                                    },
                                    onNavigateToPlatforms = { navigateTo(NovaRoutes.ROUTE_PLATFORMS) },
                                    onNavigateToTasks = { navigateTo(NovaRoutes.ROUTE_TASKS) },
                                    modifier = Modifier.weight(1f),
                                )
                                1 -> YouTubeResearchScreen(
                                    state = discoveryState,
                                    onRunYouTubeResearch = {
                                        discoveryViewModel.runCycleNow(
                                            phase = "07:00_YOUTUBE_RESEARCH",
                                            customFocus = discoveryState.profile.customSearchFocus,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                2 -> BackgroundControlScreen(
                                    state = bgState,
                                    credsConfig = credsConfig,
                                    onStartAll = {
                                        backgroundEngineViewModel.startAll()
                                        showToastMessage("24/7 Background Engine started.")
                                    },
                                    onPauseAll = {
                                        backgroundEngineViewModel.pauseAll()
                                        showToastMessage("All background automation paused.")
                                    },
                                    onResumeAll = {
                                        backgroundEngineViewModel.resumeAll()
                                        showToastMessage("Background automation resumed.")
                                    },
                                    onStopAll = {
                                        backgroundEngineViewModel.stopAll()
                                        showToastMessage("All background automation stopped.")
                                    },
                                    onSaveSettings = { wifiOnly, tg, backend, intervalHours, failureNotifs ->
                                        backgroundEngineViewModel.saveBackgroundSettings(
                                            wifiOnly = wifiOnly,
                                            telegramChannels = tg,
                                            backendSchedulerUrl = backend,
                                            researchIntervalHours = intervalHours,
                                            failureNotificationsEnabled = failureNotifs,
                                        )
                                        showToastMessage("Background schedule, channels & sync settings saved.")
                                    },
                                    onSaveSearchCredentials = { gKey, cx, ytKey ->
                                        discoveryViewModel.saveSearchCredentials(gKey, cx, ytKey)
                                    },
                                    onRunReliabilityCheck = {
                                        backgroundEngineViewModel.runReliabilityDiagnostics()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                3 -> TelegramSourcesScreen(
                                    state = discoveryState,
                                    credsConfig = credsConfig,
                                    onAddSource = { handleOrId, displayName, sourceType ->
                                        discoveryViewModel.addTelegramSource(handleOrId, displayName, sourceType)
                                    },
                                    onDeleteSource = { sourceId ->
                                        discoveryViewModel.deleteTelegramSource(sourceId)
                                    },
                                    onTestSource = { source ->
                                        discoveryViewModel.testTelegramSource(source)
                                    },
                                    onSaveBotToken = { token ->
                                        discoveryViewModel.saveTelegramBotToken(token)
                                    },
                                    onSyncTelegramNow = {
                                        discoveryViewModel.runCycleNow(
                                            phase = "MANUAL_TELEGRAM_INGEST",
                                            customFocus = discoveryState.profile.customSearchFocus,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                else -> SearchHistoryAndLogsScreen(
                                    state = discoveryState,
                                    onRunFullDiagnostic = {
                                        discoveryViewModel.runFullHealthDiagnostics()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    composable(NovaRoutes.ROUTE_PLATFORMS) {
                        PlatformsScreen(
                            state = discoveryState,
                            onUpdateStatus = { platformId, newStatus ->
                                discoveryViewModel.updatePlatformStatus(platformId, newStatus)
                            },
                            onReverifyPlatform = { platform ->
                                discoveryViewModel.reverifyPlatform(platform)
                            },
                        )
                    }
                    composable(NovaRoutes.ROUTE_TASKS) {
                        WorkTasksScreen(
                            state = discoveryState,
                            onExecuteAiPrep = { task ->
                                discoveryViewModel.executeAiTaskPrep(task)
                            },
                            onCompleteWithReward = { task, usd ->
                                discoveryViewModel.completeTaskWithVerifiedReward(task, usd)
                            },
                            onMarkFailed = { task, reason ->
                                discoveryViewModel.markTaskFailed(task, reason)
                            },
                            onRetryTask = { task ->
                                discoveryViewModel.retryFailedTask(task)
                            },
                        )
                    }
                    composable(NovaRoutes.ROUTE_CICD) {
                        CicdHubContainer(
                            state = cicdState,
                            viewModel = cicdViewModel,
                            onShowMessage = showToastMessage,
                        )
                    }
                    composable(NovaRoutes.ROUTE_ASSISTANT) {
                        BackHandler {
                            navigateTo(NovaRoutes.ROUTE_DISCOVERY)
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            PrimaryScrollableTabRow(
                                selectedTabIndex = assistantSubTab,
                                containerColor = MaterialTheme.colorScheme.surface,
                                edgePadding = 8.dp,
                            ) {
                                Tab(
                                    selected = assistantSubTab == 0,
                                    onClick = { assistantSubTab = 0 },
                                    text = { Text("AI Chat & Voice", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("assistant_tab_chat"),
                                )
                                Tab(
                                    selected = assistantSubTab == 1,
                                    onClick = { assistantSubTab = 1 },
                                    text = { Text("Multi-Agent Team", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("assistant_tab_agents"),
                                )
                                Tab(
                                    selected = assistantSubTab == 2,
                                    onClick = { assistantSubTab = 2 },
                                    text = { Text("Tools, Keys & Backup", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("assistant_tab_tools"),
                                )
                            }

                            when (assistantSubTab) {
                                0 -> AiChatAndVoiceScreen(
                                    state = assistantState,
                                    onSendMessage = { txt, bmp -> assistantViewModel.sendChatMessage(txt, bmp) },
                                    onResolveApproval = { id, approve -> assistantViewModel.resolveChatApproval(id, approve) },
                                    onClearThread = { assistantViewModel.clearChatThread() },
                                    onSelectLanguage = { lang -> assistantViewModel.setAiLanguage(lang) },
                                    onSpeakText = { txt -> assistantViewModel.speakText(txt) },
                                    onStopSpeaking = { assistantViewModel.stopSpeaking() },
                                    onStartVoiceInput = { cb -> assistantViewModel.startVoiceInput(cb) },
                                    onStopVoiceInput = { assistantViewModel.stopVoiceInput() },
                                    onSaveMemory = { id, cat, k, v, pin -> assistantViewModel.saveMemory(id, cat, k, v, pin) },
                                    onToggleMemoryActive = { mem -> assistantViewModel.toggleMemoryActive(mem) },
                                    onToggleMemoryPinned = { mem -> assistantViewModel.toggleMemoryPinned(mem) },
                                    onDeleteMemory = { id -> assistantViewModel.deleteMemory(id) },
                                    onSetAutoSaveMemories = { enabled -> assistantViewModel.setAutoSaveMemories(enabled) },
                                    onSetTtsAutoSpeak = { enabled -> assistantViewModel.setTtsAutoSpeak(enabled) },
                                    onOpenCredentialsTab = { assistantSubTab = 2 },
                                    modifier = Modifier.weight(1f),
                                )
                                1 -> AgentsHubScreen(
                                    state = assistantState,
                                    onRunGoal = { goal, requireGate -> assistantViewModel.runMultiAgentGoal(goal, requireGate) },
                                    onResolveTaskApproval = { id, approve -> assistantViewModel.resolveAgentTaskApproval(id, approve) },
                                    onRetryTask = { id -> assistantViewModel.retryAgentTask(id) },
                                    modifier = Modifier.weight(1f),
                                )
                                else -> ToolsCredentialsSettingsScreen(
                                    state = assistantState,
                                    onInstallTool = { id -> assistantViewModel.installTool(id) },
                                    onUninstallTool = { id -> assistantViewModel.uninstallTool(id) },
                                    onRefreshTools = { assistantViewModel.refreshToolsAndStatuses() },
                                    onLoadDeviceApps = { assistantViewModel.loadLaunchableApps() },
                                    onLaunchDeviceApp = { pkg -> assistantViewModel.launchDeviceApp(pkg) },
                                    onSaveCredentials = { gem, gK, gCx, ytK, ytO, tg, beU, beT ->
                                        assistantViewModel.saveCredentialField(gem, gK, gCx, ytK, ytO, tg, beU, beT)
                                    },
                                    onTestConnection = { sid, gem, gK, gCx, ytK, ytO, tg, gh, beU, beT ->
                                        assistantViewModel.testLiveConnection(sid, gem, gK, gCx, ytK, ytO, tg, gh, beU, beT)
                                    },
                                    onSelectTheme = { mode -> assistantViewModel.setThemeMode(mode) },
                                    onExportBackupUri = { uri -> assistantViewModel.exportBackupToUri(uri) },
                                    onSaveInternalSnapshot = { assistantViewModel.saveInternalBackupSnapshot() },
                                    onImportBackupUri = { uri -> assistantViewModel.importBackupFromUri(uri) },
                                    onRestoreInternalSnapshot = { assistantViewModel.restoreInternalSnapshot() },
                                    onSaveUpdateRepoSlug = { slug -> assistantViewModel.setUpdateRepoSlug(slug) },
                                    onCheckUpdates = { slug -> assistantViewModel.checkForAppUpdates(slug) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    composable(NovaRoutes.ROUTE_EMPIRE) {
                        BackHandler {
                            navigateTo(NovaRoutes.ROUTE_DISCOVERY)
                        }
                        BusinessCommandCenterScreen(
                            state = empireState,
                            viewModel = empireViewModel,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CicdHubContainer(
    state: com.example.data.model.DashboardUiState,
    viewModel: MainViewModel,
    onShowMessage: (String) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.nav_dashboard),
        stringResource(R.string.nav_repo),
        stringResource(R.string.nav_logs),
        stringResource(R.string.nav_signing),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("cicd_tab_$idx"),
                )
            }
        }

        when (selectedTab) {
            0 -> DashboardScreen(
                state = state,
                onSyncNow = { viewModel.syncNow() },
                onTriggerDebugBuild = { viewModel.triggerApkBuild("debug") },
                onNavigateToRepoSetup = { selectedTab = 1 },
                onNavigateToLogs = { selectedTab = 2 },
                onNavigateToReleases = { selectedTab = 3 },
                onRerunFailedJobs = { viewModel.rerunFailedWorkflow() },
                modifier = Modifier.weight(1f),
            )
            1 -> RepoPushScreen(
                state = state,
                onConnectGitHub = { token, repo, isPriv ->
                    viewModel.connectGitHub(token, repo, isPriv)
                },
                onCreatePrivateRepo = { repo, isPriv ->
                    viewModel.createPrivateRepo(repo, isPriv)
                },
                onPushTemplates = { msg -> viewModel.pushWorkflowAndConfigFiles(msg) },
                onDisconnect = { viewModel.disconnectGitHub() },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f),
            )
            2 -> LogsRecoveryScreen(
                state = state,
                onSelectRun = { run -> viewModel.selectWorkflowRun(run) },
                onFetchLogs = { viewModel.refreshSelectedRunLogs() },
                onRerunFailedJobs = { viewModel.rerunFailedWorkflow() },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f),
            )
            else -> SigningReleasesScreen(
                state = state,
                onTriggerReleaseBuild = { viewModel.triggerApkBuild("release") },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

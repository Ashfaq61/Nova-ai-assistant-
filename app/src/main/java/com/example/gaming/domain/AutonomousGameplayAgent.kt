package com.example.gaming.domain

import com.example.gaming.engine.ArcadeAiEngine
import com.example.gaming.engine.CardAiEngine
import com.example.gaming.engine.ChessAiEngine
import com.example.gaming.engine.CrashAnalyzerEngine
import com.example.gaming.engine.PuzzleAiEngine
import com.example.gaming.engine.QuizAiEngine
import com.example.gaming.engine.RacingAiEngine
import com.example.gaming.model.AgentStepLog
import com.example.gaming.model.GameCatalogItem
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameMemoryProfile
import com.example.gaming.model.GameOutcome
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GameSessionRecord
import com.example.gaming.model.GamingSettingsConfig
import com.example.gaming.model.LiveSandboxBoardSnapshot
import com.example.gaming.model.QaSupportStatus
import kotlinx.coroutines.delay

data class EpisodeExecutionResult(
    val session: GameSessionRecord,
    val updatedMemory: GameMemoryProfile,
    val steps: List<AgentStepLog>,
    val finalSnapshot: LiveSandboxBoardSnapshot,
)

/**
 * Module 4 & 14: Executes Observe -> Think -> Act -> Verify -> Memory Update loop
 * with strict bounded episode length, uncertainty halting, and Fair-Play enforcement.
 */
class AutonomousGameplayAgent(
    private val chessEngine: ChessAiEngine = ChessAiEngine(),
    private val puzzleEngine: PuzzleAiEngine = PuzzleAiEngine(),
    private val racingEngine: RacingAiEngine = RacingAiEngine(),
    private val arcadeEngine: ArcadeAiEngine = ArcadeAiEngine(),
    private val quizEngine: QuizAiEngine = QuizAiEngine(),
    private val cardEngine: CardAiEngine = CardAiEngine(),
    private val crashEngine: CrashAnalyzerEngine = CrashAnalyzerEngine(),
) {

    suspend fun runEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        settings: GamingSettingsConfig,
        requestedMode: GameSessionMode,
        shouldContinue: suspend () -> Boolean,
        isPaused: suspend () -> Boolean,
        onStepUpdate: (AgentStepLog, LiveSandboxBoardSnapshot?) -> Unit,
    ): EpisodeExecutionResult {
        val startMs = System.currentTimeMillis()
        val steps = mutableListOf<AgentStepLog>()
        var stepCounter = 0

        suspend fun logStep(phase: String, detail: String, verified: Boolean, snapshot: LiveSandboxBoardSnapshot? = null) {
            stepCounter++
            val entry = AgentStepLog(
                stepNumber = stepCounter,
                phase = phase,
                detail = detail,
                verified = verified,
                timestampMs = System.currentTimeMillis(),
            )
            steps.add(entry)
            onStepUpdate(entry, snapshot)
        }

        // Pause wait helper
        suspend fun awaitUnpaused(): Boolean {
            while (isPaused()) {
                if (!shouldContinue()) return false
                delay(150L)
            }
            return shouldContinue()
        }

        val category = GameCategory.fromRaw(game.category)
        val qaStatus = QaSupportStatus.fromRaw(game.qaStatus)

        // Fair-Play & Mode Gate (Modules 2, 13, 14)
        if (qaStatus == QaSupportStatus.ANALYSIS_ONLY && requestedMode == GameSessionMode.AUTONOMOUS) {
            val blockedMsg = "Held action: ${game.gameName} is marked ANALYSIS_ONLY (competitive/external automation prohibited)."
            logStep("VERIFY_POLICY", blockedMsg, verified = false)
            val snapshot = LiveSandboxBoardSnapshot(
                gameName = game.gameName,
                category = category,
                stepIndex = stepCounter,
                score = 0.0,
                summaryText = blockedMsg,
                asciiBoardOrTelemetry = "Fair-Play Guard: Only read-only analysis is enabled for external/ranked games.",
                statusText = "ANALYSIS_ONLY_LOCKED",
            )
            return EpisodeExecutionResult(
                session = GameSessionRecord(
                    gameId = game.id,
                    gameName = game.gameName,
                    category = category.name,
                    mode = GameSessionMode.ANALYSIS.name,
                    strategyUsed = "Fair-Play Guard",
                    outcome = GameOutcome.STOPPED.name,
                    score = 0.0,
                    actionsTaken = 0L,
                    mistakesCount = 0L,
                    durationMs = System.currentTimeMillis() - startMs,
                    verificationNote = blockedMsg,
                ),
                updatedMemory = mergeMemory(existingMemory, game, "Fair-Play Guard", 0.0, 0L, false, "Policy Protected"),
                steps = steps,
                finalSnapshot = snapshot,
            )
        }

        if (category == GameCategory.CRASH_DEMO && settings.demoOnlyForCrashGames && !settings.realMoneyBettingUnlocked) {
            logStep("VERIFY_DEMO_GATE", "Enforcing DEMO_ONLY statistical analysis (real-money wagering locked).", true)
        }

        logStep("OBSERVE", "Reading rules, state constraints & memory for ${game.gameName}...", true)
        if (!awaitUnpaused()) {
            return buildInterruptedResult(game, existingMemory, requestedMode, GameOutcome.STOPPED, startMs, steps)
        }

        return when (category) {
            GameCategory.CHESS, GameCategory.REWARD_SKILL -> runChessEpisode(game, existingMemory, requestedMode, settings, startMs, steps, ::logStep, ::awaitUnpaused)
            GameCategory.PUZZLE -> runPuzzleEpisode(game, existingMemory, requestedMode, startMs, steps, ::logStep, ::awaitUnpaused)
            GameCategory.RACING -> runRacingEpisode(game, existingMemory, requestedMode, startMs, steps, ::logStep, ::awaitUnpaused)
            GameCategory.ARCADE -> runArcadeEpisode(game, existingMemory, requestedMode, startMs, steps, ::logStep, ::awaitUnpaused)
            GameCategory.QUIZ -> runQuizEpisode(game, existingMemory, requestedMode, startMs, steps, ::logStep, ::awaitUnpaused)
            GameCategory.CARD -> runCardEpisode(game, existingMemory, startMs, steps, ::logStep, ::awaitUnpaused)
            GameCategory.CRASH_DEMO -> runCrashDemoEpisode(game, existingMemory, startMs, steps, ::logStep)
        }
    }

    private suspend fun runChessEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        mode: GameSessionMode,
        settings: GamingSettingsConfig,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
        awaitUnpaused: suspend () -> Boolean,
    ): EpisodeExecutionResult {
        val depth = if (existingMemory?.activeStrategyName?.contains("Depth-3") == true) 3 else 2
        val maxPlies = settings.maxActionsPerEpisode.coerceIn(10, 24)
        logStep("THINK", "Running Alpha-Beta Minimax search (depth=$depth, endgame aware)...", true, null)
        if (!awaitUnpaused()) return buildInterruptedResult(game, existingMemory, mode, GameOutcome.STOPPED, startMs, steps)

        val report = chessEngine.playAutonomousSandboxMatch(maxPlies = maxPlies, whiteDepth = depth, blackDepth = 1)
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.fromRaw(game.category),
            stepIndex = report.totalPlies,
            score = (50.0 + report.finalEvalCentipawns / 20.0).coerceIn(0.0, 100.0),
            summaryText = "Outcome=${report.winner} | Eval=${report.finalEvalCentipawns}cp | Endgame=${report.endgameDetected}",
            asciiBoardOrTelemetry = report.finalBoardAscii,
            statusText = report.winner,
        )
        logStep("ACT", "Executed ${report.totalPlies} verified legal plies: ${report.moveHistory.takeLast(6).joinToString(" ")}", true, snap)
        logStep("VERIFY", "Board legality confirmed; Material W=${report.whiteMaterial} vs B=${report.blackMaterial}", true, snap)

        val outcome = when {
            report.winner.contains("WHITE") -> GameOutcome.WIN
            report.winner.contains("BLACK") -> GameOutcome.LOSS
            report.winner.contains("DRAW") -> GameOutcome.DRAW
            else -> GameOutcome.COMPLETED
        }
        val strategyName = "Alpha-Beta Depth-$depth"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, snap.score, 0L, true, "Updated via Chess episode")
        logStep("UPDATE_MEMORY", "Saved bestScore=${updatedMem.bestScore} & active strategy=$strategyName", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = mode.name,
                strategyUsed = strategyName,
                outcome = outcome.name,
                score = snap.score,
                actionsTaken = report.totalPlies.toLong(),
                mistakesCount = 0L,
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = snap.summaryText,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private suspend fun runPuzzleEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        mode: GameSessionMode,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
        awaitUnpaused: suspend () -> Boolean,
    ): EpisodeExecutionResult {
        val puzzle = puzzleEngine.defaultBenchmarkSudoku()
        logStep("THINK", "Applying MRV constraint-propagation search on 9x9 Sudoku...", true, null)
        if (!awaitUnpaused()) return buildInterruptedResult(game, existingMemory, mode, GameOutcome.STOPPED, startMs, steps)

        val solve = puzzleEngine.solveSudoku(puzzle)
        val seqTest = puzzleEngine.solvePatternSequence(listOf(2L, 6L, 12L, 20L, 30L))
        val score = if (solve.verifiedValid) 100.0 else 0.0
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.PUZZLE,
            stepIndex = solve.searchNodesExplored,
            score = score,
            summaryText = "Sudoku verified=${solve.verifiedValid} (${solve.searchNodesExplored} nodes, ${solve.constraintBacktracks} backtracks) | Sequence next=${seqTest.nextTerm}",
            asciiBoardOrTelemetry = solve.formattedBoard,
            statusText = if (solve.verifiedValid) "SOLVED_VERIFIED" else "UNSOLVED",
        )
        logStep("ACT", "Populated all 81 cells in ${solve.searchNodesExplored} search nodes.", solve.solved, snap)
        logStep("VERIFY", "Row/Col/3x3 uniqueness check=${solve.verifiedValid}; pattern=${seqTest.detectedRule}", solve.verifiedValid, snap)

        val strategyName = "MRV Constraint Propagation"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, score, solve.constraintBacktracks.toLong(), solve.verifiedValid, "Verified 9x9 Solver")
        logStep("UPDATE_MEMORY", "Recorded nodes=${solve.searchNodesExplored} & score=$score", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = mode.name,
                strategyUsed = strategyName,
                outcome = if (solve.verifiedValid) GameOutcome.WIN.name else GameOutcome.FAILED.name,
                score = score,
                actionsTaken = solve.searchNodesExplored.toLong(),
                mistakesCount = solve.constraintBacktracks.toLong(),
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = snap.summaryText,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private suspend fun runRacingEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        mode: GameSessionMode,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
        awaitUnpaused: suspend () -> Boolean,
    ): EpisodeExecutionResult {
        val lookahead = if (existingMemory?.activeStrategyName?.contains("Lookahead-3") == true) 3 else 2
        val engine = RacingAiEngine(cautionLookahead = lookahead)
        logStep("THINK", "Evaluating track lanes with caution lookahead=$lookahead...", true, null)
        if (!awaitUnpaused()) return buildInterruptedResult(game, existingMemory, mode, GameOutcome.STOPPED, startMs, steps)

        val sim = engine.runAutonomousTrackSimulation(targetDistanceMeters = 900, maxTicks = 32)
        val lastFrame = sim.frames.lastOrNull()
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.RACING,
            stepIndex = sim.frames.size,
            score = sim.score,
            summaryText = "Distance=${sim.totalDistanceMeters}m | Collisions=${sim.collisions} | Avg Speed=${"%.1f".format(sim.averageSpeedKmh)} km/h",
            asciiBoardOrTelemetry = lastFrame?.trackSnapshot ?: "",
            statusText = if (sim.completedLap) "LAP_CLEAN" else "COMPLETED_WITH_TRAFFIC",
        )
        logStep("ACT", "Executed ${sim.frames.size} steering/throttle frames to ${sim.totalDistanceMeters}m.", true, snap)
        logStep("VERIFY", "Collisions=${sim.collisions}, lapCompleted=${sim.completedLap}", sim.collisions == 0, snap)

        val strategyName = "Kinematic Lookahead-$lookahead"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, sim.score, sim.collisions.toLong(), sim.collisions == 0, "Racing Telemetry Updated")
        logStep("UPDATE_MEMORY", "Best racing score=${updatedMem.bestScore}", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = mode.name,
                strategyUsed = strategyName,
                outcome = if (sim.collisions == 0) GameOutcome.WIN.name else GameOutcome.COMPLETED.name,
                score = sim.score,
                actionsTaken = sim.frames.size.toLong(),
                mistakesCount = sim.collisions.toLong(),
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = snap.summaryText,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private suspend fun runArcadeEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        mode: GameSessionMode,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
        awaitUnpaused: suspend () -> Boolean,
    ): EpisodeExecutionResult {
        logStep("THINK", "Evaluating 2-frame hazard trajectory & collectible utility...", true, null)
        if (!awaitUnpaused()) return buildInterruptedResult(game, existingMemory, mode, GameOutcome.STOPPED, startMs, steps)

        val sim = arcadeEngine.runAutonomousArenaEpisode(totalFrames = 30)
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.ARCADE,
            stepIndex = sim.framesPlayed,
            score = sim.score,
            summaryText = "Collected=${sim.targetsCollected} | HazardsHit=${sim.hazardsHit} | Frames=${sim.framesPlayed}",
            asciiBoardOrTelemetry = sim.finalArenaAscii,
            statusText = if (sim.survivedAllFrames) "ZERO_HIT_CLEAR" else "SURVIVED",
        )
        logStep("ACT", "Ran ${sim.framesPlayed} reaction frames collecting ${sim.targetsCollected} stars.", true, snap)
        logStep("VERIFY", "Hazard impacts=${sim.hazardsHit}, score=${sim.score}", sim.hazardsHit == 0, snap)

        val strategyName = "2-Frame Intercept Utility"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, sim.score, sim.hazardsHit.toLong(), sim.survivedAllFrames, "Arcade Memory Synced")
        logStep("UPDATE_MEMORY", "Recorded arcade score=${sim.score}", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = mode.name,
                strategyUsed = strategyName,
                outcome = if (sim.survivedAllFrames) GameOutcome.WIN.name else GameOutcome.COMPLETED.name,
                score = sim.score,
                actionsTaken = sim.framesPlayed.toLong(),
                mistakesCount = sim.hazardsHit.toLong(),
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = snap.summaryText,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private suspend fun runQuizEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        mode: GameSessionMode,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
        awaitUnpaused: suspend () -> Boolean,
    ): EpisodeExecutionResult {
        logStep("THINK", "Querying Open Trivia DB / knowledge verifier & checking confidence...", true, null)
        if (!awaitUnpaused()) return buildInterruptedResult(game, existingMemory, mode, GameOutcome.STOPPED, startMs, steps)

        val report = quizEngine.evaluateQuizWithAi(useGemini = true)
        val telemetry = report.evaluations.joinToString("\n\n") { ev ->
            "Q: ${ev.question}\nAI Choice: ${ev.chosenAnswer} (${ev.confidencePercent}% conf) -> ${if (ev.correct) "CORRECT" else "MISS (Expected: ${ev.expectedAnswer})"}"
        }
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.QUIZ,
            stepIndex = report.totalQuestions,
            score = report.scorePercent,
            summaryText = "Source=${report.sourceUsed} | ${report.correctCount}/${report.totalQuestions} verified (${"%.0f".format(report.scorePercent)}%)",
            asciiBoardOrTelemetry = telemetry,
            statusText = "QUIZ_EVALUATED",
        )
        logStep("ACT", "Answered ${report.totalQuestions} questions from ${report.sourceUsed}.", true, snap)
        logStep("VERIFY", "Score=${report.correctCount}/${report.totalQuestions} (${"%.1f".format(report.scorePercent)}%)", report.correctCount > 0, snap)

        val mistakes = (report.totalQuestions - report.correctCount).toLong()
        val strategyName = "Knowledge + Confidence Threshold"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, report.scorePercent, mistakes, report.correctCount >= 2, "Quiz Verified")
        logStep("UPDATE_MEMORY", "Quiz accuracy=${"%.1f".format(report.scorePercent)}%", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = mode.name,
                strategyUsed = strategyName,
                outcome = if (report.correctCount >= 2) GameOutcome.WIN.name else GameOutcome.COMPLETED.name,
                score = report.scorePercent,
                actionsTaken = report.totalQuestions.toLong(),
                mistakesCount = mistakes,
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = snap.summaryText,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private suspend fun runCardEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
        awaitUnpaused: suspend () -> Boolean,
    ): EpisodeExecutionResult {
        logStep("THINK", "Computing remaining-deck bust probability & dealer upcard EV (DEMO_ONLY)...", true, null)
        if (!awaitUnpaused()) return buildInterruptedResult(game, existingMemory, GameSessionMode.DEMO, GameOutcome.STOPPED, startMs, steps)

        val hand = cardEngine.playVerifiedBlackjackHand(seed = System.currentTimeMillis() % 10000L)
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.CARD,
            stepIndex = hand.actionsTaken.size,
            score = hand.score,
            summaryText = "Player=${hand.playerTotal} (${hand.playerCards.joinToString(",")}) vs Dealer=${hand.dealerTotal} (${hand.dealerCards.joinToString(",")}) -> ${hand.outcome}",
            asciiBoardOrTelemetry = "DEMO MODE ONLY\nDecisions:\n${hand.actionsTaken.joinToString("\n")}",
            statusText = "${hand.outcome} (DEMO)",
        )
        logStep("ACT", "Executed legal card actions: ${hand.actionsTaken.joinToString(" -> ")}", true, snap)
        logStep("VERIFY", "Result=${hand.outcome}, Player=${hand.playerTotal}, Dealer=${hand.dealerTotal}", true, snap)

        val strategyName = "Remaining-Shoe Basic EV"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, hand.score, if (hand.outcome == "LOSS") 1L else 0L, hand.outcome == "WIN", "Demo Hand Logged")
        logStep("UPDATE_MEMORY", "Logged DEMO blackjack hand (${hand.outcome})", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = GameSessionMode.DEMO.name,
                strategyUsed = strategyName,
                outcome = GameOutcome.fromRaw(hand.outcome).name,
                score = hand.score,
                actionsTaken = hand.actionsTaken.size.toLong(),
                mistakesCount = if (hand.outcome == "LOSS") 1L else 0L,
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = snap.summaryText,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private suspend fun runCrashDemoEpisode(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        startMs: Long,
        steps: MutableList<AgentStepLog>,
        logStep: suspend (String, String, Boolean, LiveSandboxBoardSnapshot?) -> Unit,
    ): EpisodeExecutionResult {
        logStep("THINK", "Analyzing 120 heavy-tailed DEMO rounds (No guaranteed prediction; real money disabled)...", true, null)
        val report = crashEngine.analyzeDemoDistribution(rounds = 120, seed = System.currentTimeMillis() % 50000L, realMoneyRequested = false)
        val backtestLines = report.backtests.joinToString("\n") { row ->
            "Target ${row.targetCashout}x -> Hits ${row.hitsCount}/${row.totalRounds} (${"%.1f".format(row.hitRatePercent)}%), Demo Net=${row.simulatedDemoNetUnits}u"
        }
        val telemetry = buildString {
            appendLine(report.riskDisclaimer)
            appendLine()
            appendLine("Recent Sample Multipliers: ${report.sampleMultipliers.joinToString("x, ")}x")
            appendLine("Mean=${report.meanMultiplier}x | Median=${report.medianMultiplier}x | P90=${report.percentile90Multiplier}x | Max <2x Streak=${report.maxBelow2xStreak}")
            appendLine()
            append(backtestLines)
        }
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.CRASH_DEMO,
            stepIndex = report.roundsAnalyzed,
            score = report.meanMultiplier.coerceAtMost(100.0),
            summaryText = "DEMO ONLY • ${report.roundsAnalyzed} rounds • Mean=${report.meanMultiplier}x • Max <2x Streak=${report.maxBelow2xStreak}",
            asciiBoardOrTelemetry = telemetry,
            statusText = "DEMO_ANALYSIS_COMPLETE",
        )
        logStep("ACT", "Completed statistical backtest across ${report.roundsAnalyzed} demo rounds.", true, snap)
        logStep("VERIFY", "Confirmed realMoneyAllowed=${report.realMoneyAllowed} & variance disclaimer attached.", true, snap)

        val strategyName = "Variance Backtest (DEMO_ONLY)"
        val updatedMem = mergeMemory(existingMemory, game, strategyName, snap.score, 0L, true, "Demo Statistical Run")
        logStep("UPDATE_MEMORY", "Stored demo statistical distribution summary", true, snap)

        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = GameSessionMode.DEMO.name,
                strategyUsed = strategyName,
                outcome = GameOutcome.COMPLETED.name,
                score = snap.score,
                actionsTaken = report.roundsAnalyzed.toLong(),
                mistakesCount = 0L,
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = report.riskDisclaimer,
            ),
            updatedMemory = updatedMem,
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private fun buildInterruptedResult(
        game: GameCatalogItem,
        existingMemory: GameMemoryProfile?,
        mode: GameSessionMode,
        outcome: GameOutcome,
        startMs: Long,
        steps: List<AgentStepLog>,
    ): EpisodeExecutionResult {
        val snap = LiveSandboxBoardSnapshot(
            gameName = game.gameName,
            category = GameCategory.fromRaw(game.category),
            stepIndex = steps.size,
            score = 0.0,
            summaryText = "Session stopped cleanly by user control.",
            statusText = outcome.name,
        )
        return EpisodeExecutionResult(
            session = GameSessionRecord(
                gameId = game.id,
                gameName = game.gameName,
                category = game.category,
                mode = mode.name,
                strategyUsed = existingMemory?.activeStrategyName ?: "Default",
                outcome = outcome.name,
                score = 0.0,
                actionsTaken = steps.size.toLong(),
                mistakesCount = 0L,
                durationMs = System.currentTimeMillis() - startMs,
                verificationNote = "Stopped cleanly at step checkpoint.",
            ),
            updatedMemory = mergeMemory(existingMemory, game, existingMemory?.activeStrategyName ?: "Default", 0.0, 0L, false, "Stopped"),
            steps = steps,
            finalSnapshot = snap,
        )
    }

    private fun mergeMemory(
        existing: GameMemoryProfile?,
        game: GameCatalogItem,
        strategyName: String,
        score: Double,
        mistakes: Long,
        succeeded: Boolean,
        statusLabel: String,
    ): GameMemoryProfile {
        val prevCount = existing?.gamesPlayed ?: 0L
        val newCount = prevCount + 1L
        val prevAvg = existing?.averageScore ?: 0.0
        val newAvg = ((prevAvg * prevCount) + score) / newCount.toDouble()
        val best = maxOf(existing?.bestScore ?: 0.0, score)
        val completed = (existing?.gamesCompleted ?: 0L) + if (succeeded) 1L else 0L
        val successList = existing?.successfulStrategies.orEmpty()
        val failList = existing?.failedStrategies.orEmpty()

        val updatedSuccess = if (succeeded && !successList.contains(strategyName)) {
            listOf(successList, "$strategyName (${score.toInt()})").filter { it.isNotBlank() }.joinToString("; ").take(1800)
        } else {
            successList
        }
        val updatedFail = if (!succeeded && !failList.contains(strategyName)) {
            listOf(failList, "$strategyName (halt/loss)").filter { it.isNotBlank() }.joinToString("; ").take(1800)
        } else {
            failList
        }

        return GameMemoryProfile(
            id = game.id,
            gameId = game.id,
            gameName = game.gameName,
            rulesNotes = existing?.rulesNotes?.ifBlank { game.rulesSummary } ?: game.rulesSummary,
            controlMapping = existing?.controlMapping?.ifBlank { game.supportedControls } ?: game.supportedControls,
            activeStrategyName = strategyName,
            successfulStrategies = updatedSuccess,
            failedStrategies = updatedFail,
            modelVersion = existing?.modelVersion ?: "v1.0",
            gamesPlayed = newCount,
            gamesCompleted = completed,
            bestScore = best,
            averageScore = newAvg,
            totalDurationMs = (existing?.totalDurationMs ?: 0L) + 120L,
            mistakeCount = (existing?.mistakeCount ?: 0L) + mistakes,
            learningStatus = statusLabel,
        )
    }
}

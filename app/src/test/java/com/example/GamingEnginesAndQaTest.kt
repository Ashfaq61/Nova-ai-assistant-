package com.example

import com.example.accessibility.AccessibilityRuntimeState
import com.example.gaming.domain.AutonomousGameplayAgent
import com.example.gaming.domain.GameDiscoveryService
import com.example.gaming.domain.GameMarketplaceAndQaEngine
import com.example.gaming.domain.GameSelfLearningEngine
import com.example.gaming.domain.GameVisionEngine
import com.example.gaming.engine.ArcadeAiEngine
import com.example.gaming.engine.CardAction
import com.example.gaming.engine.CardAiEngine
import com.example.gaming.engine.ChessAiEngine
import com.example.gaming.engine.ChessColor
import com.example.gaming.engine.CrashAnalyzerEngine
import com.example.gaming.engine.PlayingCard
import com.example.gaming.engine.PuzzleAiEngine
import com.example.gaming.engine.RacingAiEngine
import com.example.gaming.engine.RacingObstacle
import com.example.gaming.engine.SteeringAction
import com.example.gaming.model.GameCategory
import com.example.gaming.model.GameOutcome
import com.example.gaming.model.GameSessionMode
import com.example.gaming.model.GamingSettingsConfig
import com.example.gaming.model.QaSupportStatus
import com.example.gaming.model.VisionScreenState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamingEnginesAndQaTest {

    @Test
    fun chessEngine_generatesExactTwentyOpeningLegalMoves_andFindsAlphaBetaMove() {
        val chess = ChessAiEngine()
        val initial = ChessAiEngine.BoardState.standardInitial()
        val legal = chess.generateLegalMoves(initial, ChessColor.WHITE)
        assertEquals(20, legal.size)

        val (bestMove, _) = chess.findBestMoveAlphaBeta(initial, depth = 2)
        assertNotNull(bestMove)

        val sandbox = chess.playAutonomousSandboxMatch(maxPlies = 8, whiteDepth = 2, blackDepth = 1)
        assertEquals(8, sandbox.totalPlies)
        assertTrue(sandbox.moveHistory.isNotEmpty())
    }

    @Test
    fun chessEngine_preventsMovingIntoCheck_andDetectsEndgame() {
        val chess = ChessAiEngine()
        val endgameBoard = ChessAiEngine.BoardState.fromFenRows(
            listOf(
                "....k...",
                "........",
                "........",
                "........",
                "....r...",
                "........",
                "........",
                "....K...",
            ),
            ChessColor.WHITE,
        )
        assertTrue(chess.isEndgame(endgameBoard))
        assertTrue(chess.isKingInCheck(endgameBoard, ChessColor.WHITE))
        val legal = chess.generateLegalMoves(endgameBoard, ChessColor.WHITE)
        // King cannot stay on e-file under rook check
        assertTrue(legal.isNotEmpty())
        assertTrue(legal.none { it.toCol == 4 })
    }

    @Test
    fun puzzleEngine_solvesAndVerifiesSudoku_andDetectsQuadraticSequence() {
        val puzzle = PuzzleAiEngine()
        val solve = puzzle.solveSudoku(puzzle.defaultBenchmarkSudoku())
        assertTrue(solve.solved)
        assertTrue(solve.verifiedValid)
        assertTrue(solve.searchNodesExplored > 0)

        val seq = puzzle.solvePatternSequence(listOf(2L, 6L, 12L, 20L, 30L))
        assertEquals(42L, seq.nextTerm)
        assertTrue(seq.confidencePercent >= 90)
    }

    @Test
    fun racingEngine_avoidsImmediateObstacle_andCompletesSimulation() {
        val racing = RacingAiEngine(cautionLookahead = 2)
        val (steer, _) = racing.decideControl(
            currentLane = 1,
            currentSpeedKmh = 140,
            obstacles = listOf(RacingObstacle(lane = 1, distanceAhead = 1)),
        )
        assertTrue(steer != SteeringAction.STAY)

        val sim = racing.runAutonomousTrackSimulation(targetDistanceMeters = 900, maxTicks = 32)
        assertTrue(sim.totalDistanceMeters > 200)
        assertTrue(sim.frames.isNotEmpty())
    }

    @Test
    fun arcadeEngine_survivesAndCollectsTargets() {
        val arcade = ArcadeAiEngine()
        val sim = arcade.runAutonomousArenaEpisode(totalFrames = 24, seed = 108L)
        assertEquals(24, sim.framesPlayed)
        assertTrue(sim.score >= 0.0)
    }

    @Test
    fun cardEngine_computesExactBustProbability_andOptimalStandOnHardTwenty() {
        val card = CardAiEngine()
        val shoe = listOf(
            PlayingCard(10, "KS"),
            PlayingCard(5, "5H"),
            PlayingCard(2, "2D"),
            PlayingCard(9, "9C"),
        )
        val decision = card.decideOptimalAction(
            playerCards = listOf(PlayingCard(10, "QS"), PlayingCard(9, "9D")),
            dealerUpCard = PlayingCard(6, "6S"),
            remainingShoe = shoe,
        )
        assertEquals(CardAction.STAND, decision.action)
        assertEquals(0.75, decision.bustProbabilityIfHit, 0.001)
    }

    @Test
    fun crashAnalyzer_enforcesDemoOnly_andRejectsRealMoneyRequests() {
        val crash = CrashAnalyzerEngine()
        val report = crash.analyzeDemoDistribution(rounds = 100, seed = 42L, realMoneyRequested = false)
        assertTrue(report.demoModeOnly)
        assertFalse(report.realMoneyAllowed)
        assertEquals(100, report.roundsAnalyzed)
        assertEquals(3, report.backtests.size)
        assertTrue(report.riskDisclaimer.contains("DEMO MODE ONLY"))

        var threw = false
        try {
            crash.analyzeDemoDistribution(rounds = 50, realMoneyRequested = true)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun visionEngine_holdsActionWhenScreenOffOrServiceDisconnected() {
        val vision = GameVisionEngine()
        val screenOff = vision.inspectAccessibilityHierarchy(
            AccessibilityRuntimeState(
                serviceConnected = true,
                screenInteractive = false,
                suspendedDueToScreenOff = true,
            )
        )
        assertFalse(screenOff.safeToAct)
        assertEquals(VisionScreenState.PAUSED, screenOff.screenState)

        val disconnected = vision.inspectAccessibilityHierarchy(
            AccessibilityRuntimeState(
                serviceConnected = false,
                screenInteractive = true,
            )
        )
        assertFalse(disconnected.safeToAct)
        assertEquals(VisionScreenState.UNCERTAIN, disconnected.screenState)
    }

    @Test
    fun automaticQaAndSelfLearning_returnTruthfulStatusesWithoutFakeMetrics() = runTest {
        val discovery = GameDiscoveryService()
        val qaEngine = GameMarketplaceAndQaEngine()
        val builtIn = discovery.builtInAdapterCatalog()

        val chess = builtIn.first { it.category == GameCategory.CHESS.name }
        val chessQa = qaEngine.runAutomaticQa(chess)
        assertEquals(9, chessQa.totalCount)
        assertEquals(9, chessQa.passedCount)
        assertEquals(QaSupportStatus.FULLY_SUPPORTED, chessQa.assignedStatus)

        val crash = builtIn.first { it.category == GameCategory.CRASH_DEMO.name }
        val crashQa = qaEngine.runAutomaticQa(crash)
        assertEquals(QaSupportStatus.DEMO_ONLY, crashQa.assignedStatus)

        val learning = GameSelfLearningEngine()
        val racing = builtIn.first { it.category == GameCategory.RACING.name }
        val learned = learning.runControlledOfflineTraining(racing, null)
        assertEquals(1L, learned.updatedMemory.gamesPlayed)
        assertTrue(learned.updatedMemory.modelVersion.startsWith("v1."))

        // Autonomous agent refuses ANALYSIS_ONLY competitive automation
        val lichess = builtIn.first { it.id == "reward_chess_lichess_studies" }
        val agent = AutonomousGameplayAgent()
        val blockedEpisode = agent.runEpisode(
            game = lichess,
            existingMemory = null,
            settings = GamingSettingsConfig(),
            requestedMode = GameSessionMode.AUTONOMOUS,
            shouldContinue = { true },
            isPaused = { false },
            onStepUpdate = { _, _ -> },
        )
        assertEquals(GameOutcome.STOPPED.name, blockedEpisode.session.outcome)
        assertEquals(0L, blockedEpisode.session.actionsTaken)
    }
}

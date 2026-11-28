package com.example.gaming.engine

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class CrashBacktestRow(
    val targetCashout: Double,
    val hitsCount: Int,
    val totalRounds: Int,
    val hitRatePercent: Double,
    val simulatedDemoNetUnits: Double,
)

data class CrashDemoAnalysisReport(
    val demoModeOnly: Boolean = true,
    val realMoneyAllowed: Boolean = false,
    val roundsAnalyzed: Int,
    val sampleMultipliers: List<Double>,
    val meanMultiplier: Double,
    val medianMultiplier: Double,
    val percentile90Multiplier: Double,
    val maxBelow2xStreak: Int,
    val backtests: List<CrashBacktestRow>,
    val riskDisclaimer: String,
)

/**
 * Statistical analyzer & DEMO-ONLY simulator for Aviator / Crash probability curves.
 * Strictly prohibits real-money automation and never claims guaranteed predictions.
 */
class CrashAnalyzerEngine {

    fun generateDemoCrashSample(rounds: Int = 120, seed: Long = 2026L): List<Double> {
        val rng = java.util.Random(seed)
        val houseEdge = 0.03 // 97% theoretical RTP
        return List(rounds.coerceIn(20, 500)) {
            val u = rng.nextDouble().coerceIn(0.0001, 0.9999)
            val raw = (1.0 - houseEdge) / (1.0 - u)
            val clamped = max(1.00, raw).coerceAtMost(50.0)
            (clamped * 100.0).roundToInt() / 100.0
        }
    }

    fun analyzeDemoDistribution(
        rounds: Int = 120,
        seed: Long = 2026L,
        realMoneyRequested: Boolean = false,
    ): CrashDemoAnalysisReport {
        require(!realMoneyRequested) {
            "Real-money Crash/Aviator wagering is locked by Nova Fair-Play Policy. Use DEMO_ONLY mode."
        }
        val sample = generateDemoCrashSample(rounds, seed)
        val sorted = sample.sorted()
        val mean = sample.average()
        val median = sorted[sorted.size / 2]
        val p90Index = floor(sorted.size * 0.90).toInt().coerceIn(0, sorted.lastIndex)
        val p90 = sorted[p90Index]

        var currentStreak = 0
        var maxBelow2xStreak = 0
        for (m in sample) {
            if (m < 2.0) {
                currentStreak++
                if (currentStreak > maxBelow2xStreak) maxBelow2xStreak = currentStreak
            } else {
                currentStreak = 0
            }
        }

        val targets = listOf(1.5, 2.0, 3.0)
        val backtests = targets.map { target ->
            var hits = 0
            var bankroll = 0.0
            for (m in sample) {
                if (m >= target) {
                    hits++
                    bankroll += (target - 1.0)
                } else {
                    bankroll -= 1.0
                }
            }
            CrashBacktestRow(
                targetCashout = target,
                hitsCount = hits,
                totalRounds = sample.size,
                hitRatePercent = (hits * 100.0) / sample.size,
                simulatedDemoNetUnits = (bankroll * 100.0).roundToInt() / 100.0,
            )
        }

        return CrashDemoAnalysisReport(
            demoModeOnly = true,
            realMoneyAllowed = false,
            roundsAnalyzed = sample.size,
            sampleMultipliers = sample.takeLast(15),
            meanMultiplier = (mean * 100.0).roundToInt() / 100.0,
            medianMultiplier = median,
            percentile90Multiplier = p90,
            maxBelow2xStreak = maxBelow2xStreak,
            backtests = backtests,
            riskDisclaimer = "DEMO MODE ONLY: Independent heavy-tailed rounds have built-in house edge (negative long-run EV). Past crash streaks do not predict the next round.",
        )
    }
}

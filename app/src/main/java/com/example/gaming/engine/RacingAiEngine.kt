package com.example.gaming.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SteeringAction { LEFT, STAY, RIGHT }
enum class SpeedAction { ACCELERATE, COAST, BRAKE }

data class RacingObstacle(
    val lane: Int,
    val distanceAhead: Int,
)

data class RacingTelemetryFrame(
    val tick: Int,
    val lane: Int,
    val speedKmh: Int,
    val distanceMeters: Int,
    val steering: SteeringAction,
    val throttle: SpeedAction,
    val collided: Boolean,
    val trackSnapshot: String,
)

data class RacingSimulationResult(
    val completedLap: Boolean,
    val totalDistanceMeters: Int,
    val collisions: Int,
    val averageSpeedKmh: Double,
    val frames: List<RacingTelemetryFrame>,
    val score: Double,
)

class RacingAiEngine(
    private val cautionLookahead: Int = 2,
    private val maxSafeSpeedKmh: Int = 180,
) {
    fun decideControl(
        currentLane: Int,
        currentSpeedKmh: Int,
        obstacles: List<RacingObstacle>,
        laneCount: Int = 3,
    ): Pair<SteeringAction, SpeedAction> {
        val candidateLanes = listOf(
            SteeringAction.STAY to currentLane,
            SteeringAction.LEFT to max(0, currentLane - 1),
            SteeringAction.RIGHT to min(laneCount - 1, currentLane + 1),
        ).distinctBy { it.second }

        val best = candidateLanes.maxByOrNull { (steering, targetLane) ->
            val nearestInTarget = obstacles
                .filter { it.lane == targetLane && it.distanceAhead >= 0 }
                .minOfOrNull { it.distanceAhead } ?: 99
            val immediateHazardPenalty = if (nearestInTarget <= 1) -10_000 else 0
            val lookaheadBonus = nearestInTarget * 100
            val stayTieBreaker = if (steering == SteeringAction.STAY) 12 else 0
            val centerBias = -abs(targetLane - 1) * 4
            immediateHazardPenalty + lookaheadBonus + stayTieBreaker + centerBias
        } ?: (SteeringAction.STAY to currentLane)

        val chosenLane = best.second
        val clearance = obstacles
            .filter { it.lane == chosenLane && it.distanceAhead >= 0 }
            .minOfOrNull { it.distanceAhead } ?: 99

        val speedAction = when {
            clearance <= cautionLookahead -> SpeedAction.BRAKE
            clearance <= cautionLookahead + 2 && currentSpeedKmh >= maxSafeSpeedKmh - 30 -> SpeedAction.COAST
            currentSpeedKmh < maxSafeSpeedKmh -> SpeedAction.ACCELERATE
            else -> SpeedAction.COAST
        }
        return best.first to speedAction
    }

    fun runAutonomousTrackSimulation(
        targetDistanceMeters: Int = 900,
        maxTicks: Int = 32,
        seed: Long = 42L,
    ): RacingSimulationResult {
        var lane = 1
        var speedKmh = 90
        var distance = 0
        var collisions = 0
        var rngState = seed
        val obstacles = mutableListOf<RacingObstacle>()
        val frames = mutableListOf<RacingTelemetryFrame>()

        fun nextRand(bound: Int): Int {
            rngState = (rngState * 6364136223846793005L + 1442695040888963407L)
            return ((rngState ushr 17) % bound).toInt().let { if (it < 0) -it else it }
        }

        // Seed initial upcoming traffic cleanly
        obstacles.add(RacingObstacle(lane = 1, distanceAhead = 5))
        obstacles.add(RacingObstacle(lane = 0, distanceAhead = 8))

        for (tick in 1..maxTicks) {
            val (steering, throttle) = decideControl(lane, speedKmh, obstacles)
            lane = when (steering) {
                SteeringAction.LEFT -> max(0, lane - 1)
                SteeringAction.RIGHT -> min(2, lane + 1)
                SteeringAction.STAY -> lane
            }
            speedKmh = when (throttle) {
                SpeedAction.ACCELERATE -> min(maxSafeSpeedKmh, speedKmh + 20)
                SpeedAction.COAST -> speedKmh
                SpeedAction.BRAKE -> max(50, speedKmh - 25)
            }

            val stepUnits = if (speedKmh >= 140) 2 else 1
            distance += (speedKmh * 10) / 36

            val updated = obstacles.mapNotNull { ob ->
                val newDist = ob.distanceAhead - stepUnits
                if (newDist < 0) null else ob.copy(distanceAhead = newDist)
            }.toMutableList()

            val hitNow = updated.any { it.lane == lane && it.distanceAhead == 0 }
            if (hitNow) {
                collisions++
                speedKmh = 50
            }

            if (updated.none { it.distanceAhead >= 7 }) {
                val blockedLane = nextRand(3)
                updated.add(RacingObstacle(blockedLane, 9))
                if (nextRand(4) == 0) {
                    updated.add(RacingObstacle((blockedLane + 1) % 3, 9))
                }
            }

            obstacles.clear()
            obstacles.addAll(updated)

            frames.add(
                RacingTelemetryFrame(
                    tick = tick,
                    lane = lane,
                    speedKmh = speedKmh,
                    distanceMeters = distance,
                    steering = steering,
                    throttle = throttle,
                    collided = hitNow,
                    trackSnapshot = renderTrackAscii(lane, obstacles),
                )
            )

            if (distance >= targetDistanceMeters) break
        }

        val completed = distance >= targetDistanceMeters && collisions == 0
        val avgSpeed = if (frames.isNotEmpty()) frames.map { it.speedKmh }.average() else 0.0
        val finalScore = (distance.toDouble() / 10.0 - collisions * 35.0).coerceAtLeast(0.0)

        return RacingSimulationResult(
            completedLap = completed,
            totalDistanceMeters = distance,
            collisions = collisions,
            averageSpeedKmh = avgSpeed,
            frames = frames,
            score = finalScore,
        )
    }

    private fun renderTrackAscii(carLane: Int, obstacles: List<RacingObstacle>): String = buildString {
        for (d in 6 downTo 0) {
            append("|")
            for (l in 0..2) {
                val ch = when {
                    d == 0 && l == carLane -> 'A'
                    obstacles.any { it.lane == l && it.distanceAhead == d } -> '#'
                    else -> '.'
                }
                append(" $ch ")
            }
            append("|")
            if (d > 0) append('\n')
        }
    }
}

package com.example.gaming.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ArcadeAction { LEFT, STAY, RIGHT }

data class FallingEntity(
    val x: Int,
    val y: Int,
    val isHazard: Boolean,
)

data class ArcadeSimulationResult(
    val survivedAllFrames: Boolean,
    val framesPlayed: Int,
    val targetsCollected: Int,
    val hazardsHit: Int,
    val score: Double,
    val finalArenaAscii: String,
)

class ArcadeAiEngine(
    private val width: Int = 7,
    private val height: Int = 8,
    private val interceptWeight: Int = 18,
) {
    fun chooseReactionMove(
        playerX: Int,
        entities: List<FallingEntity>,
    ): ArcadeAction {
        val candidates = listOf(
            ArcadeAction.STAY to playerX,
            ArcadeAction.LEFT to max(0, playerX - 1),
            ArcadeAction.RIGHT to min(width - 1, playerX + 1),
        ).distinctBy { it.second }

        val playerY = height - 1
        return candidates.maxByOrNull { (action, nextX) ->
            var utility = 0
            // Check hazards hitting next frame or frame+1
            for (e in entities) {
                val nextY = e.y + 1
                if (e.isHazard) {
                    if (e.x == nextX && nextY == playerY) {
                        utility -= 10_000
                    } else if (e.x == nextX && nextY == playerY - 1) {
                        utility -= 450
                    }
                } else {
                    if (e.x == nextX && nextY == playerY) {
                        utility += 500
                    } else {
                        val dist = abs(e.x - nextX) + max(0, playerY - nextY)
                        utility += max(0, interceptWeight - dist * 3)
                    }
                }
            }
            // Prefer keeping flexibility away from corners unless chasing/dodging
            val centerDistance = abs(nextX - width / 2)
            utility -= centerDistance * 2
            if (action == ArcadeAction.STAY) utility += 1
            utility
        }?.first ?: ArcadeAction.STAY
    }

    fun runAutonomousArenaEpisode(
        totalFrames: Int = 30,
        seed: Long = 108L,
    ): ArcadeSimulationResult {
        var playerX = width / 2
        val entities = mutableListOf<FallingEntity>()
        var collected = 0
        var hit = 0
        var rng = seed

        fun rand(bound: Int): Int {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            return ((rng ushr 16) % bound).toInt().let { if (it < 0) -it else it }
        }

        var played = 0
        for (frame in 1..totalFrames) {
            played = frame
            if (frame % 2 == 1) {
                entities.add(FallingEntity(x = rand(width), y = 0, isHazard = rand(3) != 0))
            }
            val move = chooseReactionMove(playerX, entities)
            playerX = when (move) {
                ArcadeAction.LEFT -> max(0, playerX - 1)
                ArcadeAction.RIGHT -> min(width - 1, playerX + 1)
                ArcadeAction.STAY -> playerX
            }

            val nextEntities = mutableListOf<FallingEntity>()
            for (e in entities) {
                val ny = e.y + 1
                if (ny == height - 1 && e.x == playerX) {
                    if (e.isHazard) {
                        hit++
                    } else {
                        collected++
                    }
                } else if (ny < height) {
                    nextEntities.add(e.copy(y = ny))
                }
            }
            entities.clear()
            entities.addAll(nextEntities)
        }

        val score = (collected * 25.0 + played * 2.0 - hit * 40.0).coerceAtLeast(0.0)
        return ArcadeSimulationResult(
            survivedAllFrames = hit == 0,
            framesPlayed = played,
            targetsCollected = collected,
            hazardsHit = hit,
            score = score,
            finalArenaAscii = renderArena(playerX, entities),
        )
    }

    private fun renderArena(playerX: Int, entities: List<FallingEntity>): String = buildString {
        for (y in 0 until height) {
            append("|")
            for (x in 0 until width) {
                val ch = when {
                    y == height - 1 && x == playerX -> 'P'
                    else -> {
                        val ent = entities.firstOrNull { it.x == x && it.y == y }
                        when {
                            ent == null -> '.'
                            ent.isHazard -> 'X'
                            else -> '*'
                        }
                    }
                }
                append(ch)
            }
            append("|")
            if (y < height - 1) append('\n')
        }
    }
}

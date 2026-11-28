package com.example.gaming.domain

import android.graphics.Bitmap
import android.graphics.Color
import com.example.accessibility.AccessibilityRuntimeState
import com.example.accessibility.NovaAssistAccessibilityService
import com.example.gaming.model.VisionAnalysisResult
import com.example.gaming.model.VisionScreenState
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.abs

class GameVisionEngine {

    private val visionSchema = Schema.obj(
        properties = mapOf(
            "screenState" to Schema.enumeration(VisionScreenState.entries.map { it.name }),
            "detectedButtons" to Schema.array(items = Schema.string()),
            "detectedObjects" to Schema.array(items = Schema.string()),
            "obstacles" to Schema.array(items = Schema.string()),
            "scoreText" to Schema.string(),
            "timerText" to Schema.string(),
            "ocrSummary" to Schema.string(),
            "winOrLoseCondition" to Schema.string(),
            "confidencePercent" to Schema.integer(description = "0 to 100 confidence"),
            "uncertaintyReason" to Schema.string(),
        ),
    )

    private val visionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionSchema
            },
        )
    }

    /**
     * Computes percentage visual difference [0.0..100.0] between two screenshots using
     * normalized 16x16 grid luminance sampling.
     */
    fun compareScreenshots(previous: Bitmap?, current: Bitmap): Pair<Double, Boolean> {
        if (previous == null) return 100.0 to true
        val prevGrid = sampleLuminanceGrid(previous)
        val currGrid = sampleLuminanceGrid(current)
        var totalDiff = 0.0
        for (i in prevGrid.indices) {
            totalDiff += abs(prevGrid[i] - currGrid[i])
        }
        val meanDiffPercent = ((totalDiff / prevGrid.size) / 255.0) * 100.0
        val changed = meanDiffPercent >= 2.5
        return meanDiffPercent to changed
    }

    fun inspectAccessibilityHierarchy(
        state: AccessibilityRuntimeState = NovaAssistAccessibilityService.runtimeState.value,
        minConfidencePercent: Int = 75,
    ): VisionAnalysisResult {
        if (!state.screenInteractive || state.suspendedDueToScreenOff) {
            return VisionAnalysisResult(
                screenState = VisionScreenState.PAUSED,
                confidencePercent = 95,
                safeToAct = false,
                uncertaintyReason = "Screen is off or non-interactive. Actions suspended safely.",
                accessibilityNodeCount = state.visibleNodes.size,
                analyzedAtMs = System.currentTimeMillis(),
            )
        }
        val clickableButtons = state.visibleNodes
            .filter { it.clickable && it.text.isNotBlank() }
            .map { "${it.text} ${it.boundsLabel}" }
        val textLabels = state.visibleNodes
            .mapNotNull { it.text.takeIf { t -> t.isNotBlank() } }

        val inferredState = when {
            !state.serviceConnected -> VisionScreenState.UNCERTAIN
            textLabels.any { it.contains("game over", ignoreCase = true) || it.contains("you lose", ignoreCase = true) } ->
                VisionScreenState.LOSE_SCREEN
            textLabels.any { it.contains("victory", ignoreCase = true) || it.contains("you win", ignoreCase = true) } ->
                VisionScreenState.WIN_SCREEN
            textLabels.any { it.contains("resume", ignoreCase = true) || it.contains("paused", ignoreCase = true) } ->
                VisionScreenState.PAUSED
            clickableButtons.isNotEmpty() -> VisionScreenState.ACTIVE_PLAY
            else -> VisionScreenState.UNCERTAIN
        }

        val confidence = if (!state.serviceConnected) 0 else if (clickableButtons.isNotEmpty()) 82 else 45
        val safe = state.serviceConnected &&
            inferredState == VisionScreenState.ACTIVE_PLAY &&
            confidence >= minConfidencePercent

        return VisionAnalysisResult(
            screenState = inferredState,
            detectedButtons = clickableButtons.take(12),
            detectedObjects = listOfNotNull(state.currentForegroundPackage.takeIf { it.isNotBlank() }),
            ocrSummary = textLabels.take(8).joinToString(" | ").ifBlank { "No active Accessibility window text captured." },
            confidencePercent = confidence,
            safeToAct = safe,
            uncertaintyReason = if (safe) "" else "Accessibility service disconnected or UI state ambiguous (${state.visibleNodes.size} nodes).",
            accessibilityNodeCount = state.visibleNodes.size,
            analyzedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun analyzeScreenshotWithGeminiVision(
        bitmap: Bitmap,
        previousBitmap: Bitmap?,
        minConfidencePercent: Int = 75,
    ): Result<VisionAnalysisResult> {
        val (diffPct, changed) = compareScreenshots(previousBitmap, bitmap)
        val a11yState = NovaAssistAccessibilityService.runtimeState.value
        val a11yContext = a11yState.visibleNodes.take(10)
            .joinToString(", ") { "${it.className}:${it.text}" }

        return try {
            val prompt = """
                Analyze this Android game screen carefully using multimodal object detection & OCR.
                Accessibility foreground package: ${a11yState.currentForegroundPackage.ifBlank { "Standalone image" }}.
                Accessibility nodes hint: ${a11yContext.ifBlank { "None" }}.
                Frame diff vs previous image: ${"%.2f".format(diffPct)}%.
                Identify buttons, game characters/objects, obstacles, score indicators, timers, OCR text,
                win/lose state, and assign a truthful `confidencePercent` (0-100).
                If the screen is blurry, loading, ambiguous, or non-game, classify `screenState` as `UNCERTAIN` and explain why.
            """.trimIndent()

            val response = withTimeout(45_000L) {
                visionModel.generateContent(
                    content {
                        image(bitmap)
                        text(prompt)
                    }
                )
            }
            val obj = JSONObject(response.text ?: error("Empty Vision JSON response"))
            val stateEnum = VisionScreenState.fromRaw(obj.optString("screenState"))
            val confidence = obj.optInt("confidencePercent", 0).coerceIn(0, 100)
            val safe = stateEnum != VisionScreenState.UNCERTAIN && confidence >= minConfidencePercent

            fun parseArray(key: String): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                return List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
            }

            Result.success(
                VisionAnalysisResult(
                    screenState = stateEnum,
                    detectedButtons = parseArray("detectedButtons"),
                    detectedObjects = parseArray("detectedObjects"),
                    obstacles = parseArray("obstacles"),
                    scoreText = obj.optString("scoreText"),
                    timerText = obj.optString("timerText"),
                    ocrSummary = obj.optString("ocrSummary"),
                    winOrLoseCondition = obj.optString("winOrLoseCondition"),
                    confidencePercent = confidence,
                    safeToAct = safe,
                    uncertaintyReason = obj.optString("uncertaintyReason"),
                    pixelDiffPercent = diffPct,
                    frameChanged = changed,
                    accessibilityNodeCount = a11yState.visibleNodes.size,
                    analyzedAtMs = System.currentTimeMillis(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sampleLuminanceGrid(bitmap: Bitmap): IntArray {
        val grid = 16
        val result = IntArray(grid * grid)
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        var idx = 0
        for (gy in 0 until grid) {
            val y = ((gy + 0.5) * h / grid).toInt().coerceIn(0, h - 1)
            for (gx in 0 until grid) {
                val x = ((gx + 0.5) * w / grid).toInt().coerceIn(0, w - 1)
                val px = bitmap.getPixel(x, y)
                val luma = (299 * Color.red(px) + 587 * Color.green(px) + 114 * Color.blue(px)) / 1000
                result[idx++] = luma
            }
        }
        return result
    }
}

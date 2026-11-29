package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class UiNodeSummary(
    val className: String,
    val text: String,
    val clickable: Boolean,
    val boundsLabel: String,
)

data class AccessibilityRuntimeState(
    val serviceConnected: Boolean = false,
    val currentForegroundPackage: String = "",
    val screenInteractive: Boolean = true,
    val suspendedDueToScreenOff: Boolean = false,
    val visibleNodes: List<UiNodeSummary> = emptyList(),
    val lastCapturedAtMs: Long = 0L,
)

/**
 * User-authorized AccessibilityService for optional foreground app & game inspection.
 * Strictly obeys Android visibility & security boundaries: never executes hidden clicks,
 * never reads password fields, never bypasses OS locks/protections, and suspends automation
 * when the screen turns off.
 */
class NovaAssistAccessibilityService : AccessibilityService() {

    private var screenReceiver: BroadcastReceiver? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val interactive = pm?.isInteractive ?: true
            _runtimeState.update {
                it.copy(
                    serviceConnected = true,
                    screenInteractive = interactive,
                    suspendedDueToScreenOff = !interactive,
                )
            }
            registerScreenReceiver()
        } catch (t: Throwable) {
            Log.e(TAG, "onServiceConnected failed", t)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            val pkg = event?.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val interactive = pm?.isInteractive ?: true
            val nodes = if (interactive) collectSafeVisibleNodes(rootInActiveWindow) else emptyList()
            _runtimeState.update {
                it.copy(
                    serviceConnected = true,
                    currentForegroundPackage = pkg,
                    screenInteractive = interactive,
                    suspendedDueToScreenOff = !interactive,
                    visibleNodes = nodes,
                    lastCapturedAtMs = System.currentTimeMillis(),
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onAccessibilityEvent failed", t)
        }
    }

    override fun onInterrupt() {
        try {
            _runtimeState.update {
                it.copy(suspendedDueToScreenOff = true)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onInterrupt failed", t)
        }
    }

    override fun onDestroy() {
        try {
            screenReceiver?.let { receiver ->
                runCatching { unregisterReceiver(receiver) }
            }
            screenReceiver = null
            _runtimeState.update {
                it.copy(serviceConnected = false, visibleNodes = emptyList())
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onDestroy failed", t)
        }
        super.onDestroy()
    }

    private fun collectSafeVisibleNodes(root: AccessibilityNodeInfo?): List<UiNodeSummary> {
        if (root == null) return emptyList()
        val collected = mutableListOf<UiNodeSummary>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 80 && collected.size < 25) {
            val node = queue.removeFirst()
            visited++
            if (!node.isPassword && node.isVisibleToUser) {
                val label = node.text?.toString()?.trim()
                    ?: node.contentDescription?.toString()?.trim()
                    ?: ""
                if (label.isNotBlank() || node.isClickable) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    collected.add(
                        UiNodeSummary(
                            className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                            text = label.take(80),
                            clickable = node.isClickable,
                            boundsLabel = "[${rect.left},${rect.top},${rect.right},${rect.bottom}]",
                        )
                    )
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return collected
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                try {
                    when (intent?.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            _runtimeState.update {
                                it.copy(
                                    screenInteractive = false,
                                    suspendedDueToScreenOff = true,
                                    visibleNodes = emptyList(),
                                )
                            }
                        }
                        Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                            val interactive = pm?.isInteractive ?: true
                            _runtimeState.update {
                                it.copy(
                                    screenInteractive = interactive,
                                    suspendedDueToScreenOff = !interactive,
                                )
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "ScreenReceiver onReceive failed", t)
                }
            }
        }
        screenReceiver = receiver
        try {
            ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed registering screen receiver", t)
        }
    }

    companion object {
        private const val TAG = "NovaA11yService"
        private val _runtimeState = MutableStateFlow(AccessibilityRuntimeState())
        val runtimeState: StateFlow<AccessibilityRuntimeState> = _runtimeState.asStateFlow()
    }
}

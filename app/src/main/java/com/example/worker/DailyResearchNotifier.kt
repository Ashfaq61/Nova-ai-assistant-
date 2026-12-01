package com.example.worker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.background.GlobalEngineMode
import com.example.background.NotificationActionReceiver
import com.example.data.model.ResearchCycleLog
import java.util.Locale

object DailyResearchNotifier {
    const val CHANNEL_RESEARCH_ID = "nova_daily_research"
    const val CHANNEL_FOREGROUND_ID = "nova_foreground_engine"
    const val FOREGROUND_NOTIFICATION_ID = 2200
    private const val REPORT_NOTIFICATION_ID = 2201
    private const val EVENT_BASE_NOTIFICATION_ID = 2210

    const val EXTRA_NAV_TARGET = "nova_nav_target"
    const val NAV_TARGET_REPORT = "report"
    const val NAV_TARGET_TASKS = "tasks"
    const val NAV_TARGET_ENGINE = "engine"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val researchChannel = NotificationChannel(
                CHANNEL_RESEARCH_ID,
                "Autonomous Research & Task Alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "New platforms, APK security checks, approvals, task status, and daily Urdu reports"
            }
            val fgChannel = NotificationChannel(
                CHANNEL_FOREGROUND_ID,
                "24/7 Background Engine Service",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent status and Pause/Resume/Stop controls for background autonomous work"
            }
            manager.createNotificationChannel(researchChannel)
            manager.createNotificationChannel(fgChannel)
        }
    }

    fun buildForegroundEngineNotification(
        context: Context,
        mode: GlobalEngineMode,
        title: String,
        body: String,
    ): Notification {
        ensureChannels(context)
        val openPending = buildOpenNovaIntent(context, NAV_TARGET_ENGINE, 100)
        val reportPending = buildOpenNovaIntent(context, NAV_TARGET_REPORT, 101)
        val pauseOrResumePending = if (mode == GlobalEngineMode.PAUSED) {
            buildReceiverIntent(context, NotificationActionReceiver.ACTION_RESUME_ALL, 102)
        } else {
            buildReceiverIntent(context, NotificationActionReceiver.ACTION_PAUSE_ALL, 103)
        }
        val pauseOrResumeLabel = if (mode == GlobalEngineMode.PAUSED) "Resume" else "Pause"
        val stopPending = buildReceiverIntent(context, NotificationActionReceiver.ACTION_STOP_ALL, 104)

        return NotificationCompat.Builder(context, CHANNEL_FOREGROUND_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, "Open NOVA", openPending)
            .addAction(0, pauseOrResumeLabel, pauseOrResumePending)
            .addAction(0, "Stop All", stopPending)
            .addAction(0, "Report", reportPending)
            .build()
    }

    fun notifyResearching(context: Context, statusText: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 1,
            title = "NOVA is researching earning platforms",
            body = statusText,
            navTarget = NAV_TARGET_ENGINE,
            includeControls = true,
        )
    }

    fun notifyNewOpportunityDiscovered(context: Context, platformName: String, summary: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 2,
            title = "New earning opportunity discovered",
            body = "$platformName — $summary",
            navTarget = NAV_TARGET_REPORT,
            includeControls = false,
        )
    }

    fun notifyApkAnalysisCompleted(context: Context, platformName: String, riskNote: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 3,
            title = "APK analysis completed",
            body = "$platformName: $riskNote",
            navTarget = NAV_TARGET_REPORT,
            includeControls = false,
        )
    }

    fun notifyNewTasksAvailable(context: Context, taskCount: Int) {
        if (taskCount <= 0) return
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 4,
            title = "New tasks available",
            body = "$taskCount new legitimate task(s) queued in your autonomous work queue.",
            navTarget = NAV_TARGET_TASKS,
            includeControls = true,
        )
    }

    fun notifyTaskCompleted(context: Context, taskTitle: String, verificationNote: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 5,
            title = "Task execution completed",
            body = "$taskTitle ($verificationNote)",
            navTarget = NAV_TARGET_TASKS,
            includeControls = false,
        )
    }

    fun notifyTaskFailed(context: Context, taskTitle: String, errorDetails: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 6,
            title = "Task failed",
            body = "$taskTitle: $errorDetails",
            navTarget = NAV_TARGET_TASKS,
            includeControls = true,
        )
    }

    fun notifyApprovalRequired(context: Context, subject: String, reason: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 7,
            title = "Approval required",
            body = "$subject — $reason",
            navTarget = NAV_TARGET_TASKS,
            includeControls = true,
        )
    }

    fun notifyResearchFailed(context: Context, phase: String, errorDetails: String) {
        postEventNotification(
            context = context,
            id = EVENT_BASE_NOTIFICATION_ID + 8,
            title = "Scheduled research failed",
            body = "$phase: $errorDetails",
            navTarget = NAV_TARGET_ENGINE,
            includeControls = true,
        )
    }

    fun showDailySummary(context: Context, log: ResearchCycleLog) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openPending = buildOpenNovaIntent(context, NAV_TARGET_ENGINE, 200)
        val reportPending = buildOpenNovaIntent(context, NAV_TARGET_REPORT, 201)
        val pausePending = buildReceiverIntent(context, NotificationActionReceiver.ACTION_PAUSE_ALL, 202)
        val stopPending = buildReceiverIntent(context, NotificationActionReceiver.ACTION_STOP_ALL, 203)

        val summaryLines = buildString {
            append("New: ${log.newPlatformsCount} | Free: ${log.freePlatformsCount} | Rejected: ${log.rejectedScamsCount}\n")
            append("Tasks Ready: ${log.availableTasksCount} | Completed: ${log.completedTasksCount} | Approvals: ${log.pendingApprovalsCount}\n")
            append("Verified Earnings: $${String.format(Locale.US, "%.2f", log.verifiedEarningsUsd)}")
            if (log.errorNotes.isNotBlank()) {
                append("\nErrors: ${log.errorNotes.take(120)}")
            }
            if (log.urduDailySummary.isNotBlank()) {
                append("\n\nاردو خلاصہ: ${log.urduDailySummary}")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_RESEARCH_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Daily report generated • ${log.freePlatformsCount} Free Found")
            .setContentText("New: ${log.newPlatformsCount}, Rejected: ${log.rejectedScamsCount}, Approvals: ${log.pendingApprovalsCount}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryLines))
            .setContentIntent(reportPending)
            .addAction(0, "Open NOVA", openPending)
            .addAction(0, "View Report", reportPending)
            .addAction(0, "Pause", pausePending)
            .addAction(0, "Stop All", stopPending)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(REPORT_NOTIFICATION_ID, notification)
        }
    }

    private fun postEventNotification(
        context: Context,
        id: Int,
        title: String,
        body: String,
        navTarget: String,
        includeControls: Boolean,
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openPending = buildOpenNovaIntent(context, navTarget, id)
        val builder = NotificationCompat.Builder(context, CHANNEL_RESEARCH_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .addAction(0, "Open NOVA", openPending)

        if (includeControls) {
            builder.addAction(
                0,
                "Pause",
                buildReceiverIntent(context, NotificationActionReceiver.ACTION_PAUSE_ALL, id + 500),
            )
            builder.addAction(
                0,
                "Stop All",
                buildReceiverIntent(context, NotificationActionReceiver.ACTION_STOP_ALL, id + 600),
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun buildOpenNovaIntent(context: Context, target: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NAV_TARGET, target)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildReceiverIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

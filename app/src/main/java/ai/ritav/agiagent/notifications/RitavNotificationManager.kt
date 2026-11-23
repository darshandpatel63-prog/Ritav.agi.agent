package ai.ritav.agiagent.notifications

import android.Manifest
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
import ai.ritav.agiagent.MainActivity
import ai.ritav.agiagent.R
import java.util.concurrent.atomic.AtomicInteger

enum class RitavNotificationCategory(
    val channelId: String,
    val channelName: String,
    val channelDescription: String,
    val importance: Int
) {
    AGENT_REPLIES(
        channelId = "ritav_agent_replies",
        channelName = "Agent Replies & Insights",
        channelDescription = "Notifies when an AI agent completes a response, report, or task deliverable.",
        importance = NotificationManager.IMPORTANCE_DEFAULT
    ),
    APPROVALS_SECURITY(
        channelId = "ritav_approvals_security",
        channelName = "Approvals & Zero-Trust Alerts",
        channelDescription = "High-priority alerts for pending permission requests, firewall blocks, and safety guards.",
        importance = NotificationManager.IMPORTANCE_HIGH
    ),
    PROJECT_BUILDS(
        channelId = "ritav_project_builds",
        channelName = "Project Code, Previews & ZIP Exports",
        channelDescription = "Notifies when web/app previews, generated code files, or ZIP downloads are ready.",
        importance = NotificationManager.IMPORTANCE_DEFAULT
    ),
    API_GATEWAY(
        channelId = "ritav_api_gateway",
        channelName = "API Keys & Failover Gateway",
        channelDescription = "Connection verification results, model checks, and automatic API key failover updates.",
        importance = NotificationManager.IMPORTANCE_DEFAULT
    )
}

/**
 * Unified Android OS Notification dispatcher covering all Ritav Agi-Agent event categories.
 * Respects Android 13+ POST_NOTIFICATIONS runtime permission cleanly without ever crashing if denied.
 */
object RitavNotificationManager {
    private val notificationIdSeq = AtomicInteger(2100)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        RitavNotificationCategory.entries.forEach { cat ->
            val channel = NotificationChannel(cat.channelId, cat.channelName, cat.importance).apply {
                description = cat.channelDescription
                enableVibration(cat == RitavNotificationCategory.APPROVALS_SECURITY)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasSystemNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun postNotification(
        context: Context,
        category: RitavNotificationCategory,
        title: String,
        body: String
    ): Boolean {
        ensureChannels(context)
        if (!hasSystemNotificationPermission(context)) {
            return false
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(context, category.ordinal, launchIntent, pendingFlags)

        val priority = when (category) {
            RitavNotificationCategory.APPROVALS_SECURITY -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, category.channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdSeq.incrementAndGet(), notification)
            true
        }.getOrDefault(false)
    }
}

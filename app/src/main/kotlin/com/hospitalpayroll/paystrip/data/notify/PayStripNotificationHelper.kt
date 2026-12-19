package com.hospitalpayroll.paystrip.data.notify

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
import com.hospitalpayroll.paystrip.MainActivity
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.domain.model.AppNoticeRecord

/**
 * Posts real Android heads-up system notifications for incoming role requests,
 * payroll approvals, attendance corrections, and payslip releases, and tracks
 * per-user dismissed/popped notice IDs across app restarts.
 */
object PayStripNotificationHelper {

    private const val CHANNEL_ID = "paystrip_requests_alerts"
    private const val CHANNEL_NAME = "Payroll & Staff Requests"
    private const val PREFS_NAME = "paystrip_notice_prefs"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for pay queries, attendance corrections, approvals, and released payslips."
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postNoticePopupIfUnseen(
        context: Context,
        staffId: String,
        notices: List<AppNoticeRecord>
    ) {
        if (notices.isEmpty()) return
        ensureChannel(context)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val poppedKey = "popped_$staffId"
        val poppedIds = prefs.getStringSet(poppedKey, emptySet()).orEmpty().toMutableSet()
        val dismissedIds = getDismissedNoticeIds(context, staffId)

        val fresh = notices.filter { n ->
            !n.isRead && n.id !in poppedIds && n.id !in dismissedIds
        }
        if (fresh.isEmpty()) return

        if (hasNotificationPermission(context)) {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_notices", true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                901,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            fresh.take(3).forEachIndexed { idx, notice ->
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(notice.title)
                    .setContentText(notice.subtitle)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(notice.body.ifBlank { notice.subtitle }))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                ) {
                    try {
                        NotificationManagerCompat.from(context).notify(
                            (notice.id.hashCode() and 0x7FFF) + idx,
                            notification
                        )
                    } catch (_: SecurityException) {
                        // Notification permission was revoked by user at runtime.
                    }
                }
            }
        }

        fresh.forEach { poppedIds += it.id }
        prefs.edit().putStringSet(poppedKey, poppedIds).apply()
    }

    fun getDismissedNoticeIds(context: Context, staffId: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet("dismissed_$staffId", emptySet()).orEmpty()
    }

    fun dismissNoticeIds(context: Context, staffId: String, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "dismissed_$staffId"
        val current = prefs.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        current.addAll(ids)
        prefs.edit().putStringSet(key, current).apply()
    }
}

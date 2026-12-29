package com.valora.music.feature.update

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.valora.music.MainActivity
import com.valora.music.R
import java.util.Locale

/** The notifications of the updater: high-importance heads-up + launcher badge for new updates, silent channel for progress. */
object UpdateNotifications {
    const val CHANNEL = "valora_updates"
    const val CHANNEL_ALERT = "valora_updates_alert"

    /** "Pembaruan tersedia" (heads-up banner + app icon badge). */
    const val ID_AVAILABLE = 4210

    /** The download and install progress (the foreground service's notification). */
    const val ID_PROGRESS = 4211

    /** "Ketuk untuk memasang": the system's confirm screen could not be opened over another app. */
    const val ID_CONFIRM = 4212

    /** "Valora sudah diperbarui". */
    const val ID_UPDATED = 4213

    /** Action of the intent a notification sends to the main screen: show the update alert. */
    const val ACTION_SHOW = "com.valora.music.action.UPDATE"

    /** Action of the "Batal" button of the progress notification. */
    const val ACTION_CANCEL = "com.valora.music.action.UPDATE_CANCEL"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    setSound(null, null)
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_ALERT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERT, "${context.getString(R.string.update_channel)} (Notifikasi)", NotificationManager.IMPORTANCE_HIGH).apply {
                    setShowBadge(true)
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }

    /** True when the app may post notifications (the permission on Android 13+, and the user's own switch). */
    fun allowed(context: Context): Boolean = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(false)

    private fun openApp(context: Context, request: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            request,
            Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openModwanzOrApp(context: Context, request: Int): PendingIntent {
        val launch = runCatching { context.packageManager.getLaunchIntentForPackage(UpdateController.MODWANZ_MANAGER_PKG) }.getOrNull()
        val intent = if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launch.putExtra("target_package", context.packageName)
            launch.putExtra("app_name", "Valora")
            launch
        } else {
            Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            request,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun base(context: Context): NotificationCompat.Builder {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setSilent(true)
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, n: Notification) {
        if (!allowed(context)) return
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }

    fun cancel(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    /** "Pembaruan tersedia": heads-up status bar notification + app icon badge (dot / count 1) + "Perbarui" action. */
    fun available(context: Context, manifest: UpdateManifest) {
        ensureChannel(context)
        val title = UpdateController.activeTitle.ifBlank { context.getString(R.string.update_title) }
        val text = "Versi ${manifest.name} tersedia. Ketuk untuk memperbarui."
        val n =
            NotificationCompat.Builder(context, CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openApp(context, 1))
                .addAction(0, context.getString(R.string.update_now), openModwanzOrApp(context, 11))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                .setNumber(1)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .build()
        post(context, ID_AVAILABLE, n)
    }

    /** The progress of the download ([done] of [total] bytes) or, with [total] 0, a step without a length. */
    fun progress(context: Context, title: String, done: Long, total: Long, cancel: PendingIntent?): Notification {
        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val b =
            base(context)
                .setContentTitle(title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openApp(context, 2))
        if (total > 0) {
            b.setContentText(context.getString(R.string.update_progress, UpdateRules.megabytes(done, locale), UpdateRules.megabytes(total, locale)))
            b.setProgress(100, UpdateRules.percent(done, total), false)
        } else {
            b.setProgress(0, 0, true)
        }
        if (cancel != null) b.addAction(0, context.getString(R.string.look_cancel), cancel)
        return b.build()
    }

    /** "Pembaruan siap": the install screen is waiting; tapping opens the app, which then shows it. */
    fun confirm(context: Context) {
        val n =
            base(context)
                .setContentTitle(context.getString(R.string.update_ready))
                .setContentText(context.getString(R.string.update_ready_text))
                .setContentIntent(openApp(context, 3))
                .setAutoCancel(true)
                .build()
        post(context, ID_CONFIRM, n)
    }

    /** "Valora sudah diperbarui", posted by the new version after an update this app started. */
    fun updated(context: Context, versionName: String) {
        val n =
            base(context)
                .setContentTitle(context.getString(R.string.update_done))
                .setContentText(context.getString(R.string.update_installed, versionName))
                .setContentIntent(
                    PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                )
                .setAutoCancel(true)
                .build()
        post(context, ID_UPDATED, n)
    }
}

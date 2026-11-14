package com.dailymasterpiece.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.dailymasterpiece.app.MainActivity
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

object DailyNotifier {
    private const val TAG = "DailyNotifier"
    private const val CHANNEL_ID = "daily_masterpiece"
    private const val WORK_ID = "daily_masterpiece_push"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_CODE_TODAY = 1
    private const val PREFS = "daily_notifier"
    private const val KEY_SCHEDULE = "schedule"
    const val TODAY_DEEPLINK = "dailymasterpiece://today"

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "每日名画", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "每天推送一幅名画与一句诗词"
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun show(context: Context, paintingTitle: String, poemLine: String) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.w(TAG, "POST_NOTIFICATIONS is disabled; skipping today's notification")
            return
        }
        ensureChannel(context)
        // Carry an explicit target: without a deeplink the launcher Intent only
        // landed on 今日 by accident (Activity recreation side effect), and
        // CLEAR_TOP destroyed the user's back stack.
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(TODAY_DEEPLINK)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getActivity(context, REQUEST_CODE_TODAY, intent, flags)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle("今日名画《$paintingTitle》")
            .setContentText(poemLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(poemLine))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    fun reschedule(context: Context, enabled: Boolean, time: String) {
        val wm = WorkManager.getInstance(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_ID)
            prefs.edit().remove(KEY_SCHEDULE).apply()
            return
        }
        // UPDATE keeps the old period start time, so changing 08:00 -> 20:00
        // never took effect. REPLACE fixes that, but it also cancels a running
        // worker — doing it on every cold start could drop today's push. Only
        // rebuild when the requested time actually changed.
        val unchanged = prefs.getString(KEY_SCHEDULE, null) == time
        val delay = millisUntilNext(time)
        val request = PeriodicWorkRequestBuilder<NotificationWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        val policy = if (unchanged) ExistingPeriodicWorkPolicy.KEEP else ExistingPeriodicWorkPolicy.REPLACE
        wm.enqueueUniquePeriodicWork(WORK_ID, policy, request)
        prefs.edit().putString(KEY_SCHEDULE, time).apply()
    }

    private fun millisUntilNext(time: String): Long = try {
        val target = LocalTime.parse(time)
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(target)
        if (!next.isAfter(now)) next = next.plusDays(1)
        Duration.between(now, next).toMillis()
    } catch (e: DateTimeParseException) {
        Duration.ofHours(12).toMillis()
    }
}

package com.dailymasterpiece.app.notify

import android.app.AlarmManager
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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.dailymasterpiece.app.MainActivity
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException

object DailyNotifier {
    private const val TAG = "DailyNotifier"
    private const val CHANNEL_ID = "daily_masterpiece"
    private const val WORK_ID = "daily_masterpiece_push"
    private const val PUSH_ONCE_ID = "daily_push_once"
    private const val ALARM_REQUEST = 21
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_CODE_TODAY = 1
    private const val PREFS = "daily_notifier"
    private const val KEY_SCHEDULE = "schedule"
    private const val KEY_LAST_DAY = "last_day"
    private const val KEY_CATCH_UP_DAY = "catch_up_day"

    /** How late a process start may still catch up on today's push. */
    private const val CATCH_UP_MINUTES = 60L

    const val ACTION_DAILY_PUSH = "com.dailymasterpiece.app.action.DAILY_PUSH"
    const val TODAY_DEEPLINK = "dailymasterpiece://today"

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "每日一画", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "每天推送一幅画与一句诗词"
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun show(context: Context, paintingTitle: String, poemLine: String) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.w(TAG, "POST_NOTIFICATIONS is disabled; skipping today's notification")
            return
        }
        // A deferred alarm plus a catch-up start can both reach the worker on
        // the same day. Keep one notification, not two.
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toEpochDay()
        if (prefs.getLong(KEY_LAST_DAY, Long.MIN_VALUE) == today) {
            Log.i(TAG, "today's notification is already posted")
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
            .setContentTitle("今日一画《$paintingTitle》")
            .setContentText(poemLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(poemLine))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
        prefs.edit().putLong(KEY_LAST_DAY, today).apply()
    }

    fun reschedule(context: Context, enabled: Boolean, time: String) {
        // Retire the periodic job used before 2.8: under Doze it was deferred
        // by up to ~90 minutes, which is why 08:00 arrived at 9:30.
        WorkManager.getInstance(context).cancelUniqueWork(WORK_ID)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!enabled) {
            cancelAlarm(context)
            prefs.edit().remove(KEY_SCHEDULE).apply()
            return
        }
        prefs.edit().putString(KEY_SCHEDULE, time).apply()
        // Re-arming on every process start is now safe: millisUntilNext
        // catches up when the time has just passed, and show() dedupes by day.
        // It also repairs an alarm lost to a force-stop.
        scheduleAlarm(context, time)
    }

    /** Re-arms from the stored time; used by boot, upgrade and time changes. */
    fun rearm(context: Context) {
        val time = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SCHEDULE, null) ?: return
        scheduleAlarm(context, time)
    }

    /** Runs today's notification from the alarm's broadcast. */
    fun enqueueToday(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(PUSH_ONCE_ID, ExistingWorkPolicy.REPLACE, request)
    }

    private fun scheduleAlarm(context: Context, time: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val trigger = System.currentTimeMillis() + millisUntilNext(context, time)
        // Inexact but allowed through Doze. A daily painting does not need
        // second precision, and exact alarms would demand a special-access
        // permission the app has no reason to request.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, alarmIntent(context))
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        ALARM_REQUEST,
        Intent(context, DailyPushReceiver::class.java).setAction(ACTION_DAILY_PUSH),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun millisUntilNext(context: Context, time: String): Long = try {
        val target = LocalTime.parse(time)
        val now = LocalDateTime.now()
        val next = now.toLocalDate().atTime(target)
        if (next.isAfter(now)) {
            Duration.between(now, next).toMillis()
        } else {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val today = now.toLocalDate().toEpochDay()
            val postedToday = prefs.getLong(KEY_LAST_DAY, Long.MIN_VALUE) == today
            val caughtUpToday = prefs.getLong(KEY_CATCH_UP_DAY, Long.MIN_VALUE) == today
            // A process start just after the time can replace the alarm the
            // system had deferred. Catch up once, and only for an app that has
            // delivered before — otherwise a first launch at 08:20 would post
            // a notification seconds after the user opened it.
            val hasHistory = prefs.contains(KEY_LAST_DAY)
            if (!postedToday && hasHistory && !caughtUpToday &&
                Duration.between(next, now).toMinutes() <= CATCH_UP_MINUTES
            ) {
                prefs.edit().putLong(KEY_CATCH_UP_DAY, today).apply()
                Duration.ofSeconds(30).toMillis()
            } else {
                Duration.between(now, next.plusDays(1)).toMillis()
            }
        }
    } catch (e: DateTimeParseException) {
        Duration.ofHours(12).toMillis()
    }
}

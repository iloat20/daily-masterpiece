package com.dailymasterpiece.app.notify
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.dailymasterpiece.app.MainActivity
import com.dailymasterpiece.app.R
import com.dailymasterpiece.app.appClock
import java.time.Duration
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException
/** 从未播报过。用 -1 而不是 0：painting.id 从 0 开始。 */
internal const val NO_ANNOUNCEMENT = -1

/**
 * 同一件作品只播报一次。
 *
 * 签名里没有日期，所以"时钟往回拨一天"这件事根本传不进来——
 * 这正是它取代 `KEY_LAST_DAY == today` 的原因。
 */
internal fun shouldAnnounce(lastAnnouncedId: Int, paintingId: Int): Boolean =
    lastAnnouncedId != paintingId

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
    private const val KEY_LAST_ID = "last_id"
    private const val KEY_CATCH_UP_DAY = "catch_up_day"
    private const val CATCH_UP_MINUTES = 60L
    const val ACTION_DAILY_PUSH = "com.dailymasterpiece.app.action.DAILY_PUSH"
    const val TODAY_DEEPLINK = "dailymasterpiece://today"
    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "每日一画", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "每天推送一幅画与一句诗词"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel) }
    fun show(context: Context, paintingId: Int, paintingTitle: String, poemLine: String) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.w(TAG, "POST_NOTIFICATIONS is disabled; skipping today's notification")
            return }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now(context.appClock()).toEpochDay()
        // 幂等键是「哪一件作品」，不是「哪一天」：日历日会被时区变更、NTP 回拨、
        // 用户手动改时间改写，而作品的 id 不会。见 shouldAnnounce。
        val lastAnnounced = prefs.getInt(KEY_LAST_ID, NO_ANNOUNCEMENT)
        if (!shouldAnnounce(lastAnnounced, paintingId)) {
            Log.i(TAG, "painting #$paintingId was already announced")
            return }
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = TODAY_DEEPLINK.toUri()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(context, REQUEST_CODE_TODAY, intent, flags)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID).setSmallIcon(R.drawable.ic_stat_artwork).setContentTitle("今日一画《$paintingTitle》").setContentText(poemLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(poemLine)).setContentIntent(pi).setAutoCancel(true).build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
        prefs.edit {
            putInt(KEY_LAST_ID, paintingId)
            // KEY_LAST_DAY 仍要给补发窗口判断用，但它不再承担幂等职责。
            putLong(KEY_LAST_DAY, today) } }
    fun reschedule(context: Context, enabled: Boolean, time: String) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_ID)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!enabled) {
            cancelAlarm(context)
            // 已经排队的补发任务也必须撤掉，否则关闭推送后仍可能弹出今天的通知。
            WorkManager.getInstance(context).cancelUniqueWork(PUSH_ONCE_ID)
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            prefs.edit { remove(KEY_SCHEDULE) }
            return }
        prefs.edit { putString(KEY_SCHEDULE, time) }
        scheduleAlarm(context, time) }
    fun rearm(context: Context) {
        val time = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SCHEDULE, null) ?: return
        scheduleAlarm(context, time) }
    fun enqueueToday(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(PUSH_ONCE_ID, ExistingWorkPolicy.REPLACE, request) }
    private fun scheduleAlarm(context: Context, time: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val clock = context.appClock()
        val trigger = clock.millis() + millisUntilNext(context, time, clock)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, alarmIntent(context)) }
    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context)) }
    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast( context, ALARM_REQUEST, Intent(context, DailyPushReceiver::class.java).setAction(ACTION_DAILY_PUSH),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE )
    private fun millisUntilNext(context: Context, time: String, clock: Clock): Long = try {
        val target = LocalTime.parse(time)
        val now = LocalDateTime.now(clock)
        val next = now.toLocalDate().atTime(target)
        if (next.isAfter(now)) {
            Duration.between(now, next).toMillis()
        } else {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val today = now.toLocalDate().toEpochDay()
            val postedToday = prefs.getLong(KEY_LAST_DAY, Long.MIN_VALUE) == today
            val caughtUpToday = prefs.getLong(KEY_CATCH_UP_DAY, Long.MIN_VALUE) == today
            val hasHistory = prefs.contains(KEY_LAST_DAY)
            if (!postedToday && hasHistory && !caughtUpToday && Duration.between(next, now).toMinutes() <= CATCH_UP_MINUTES
            ) {
                prefs.edit { putLong(KEY_CATCH_UP_DAY, today) }
                Duration.ofSeconds(30).toMillis()
            } else {
                Duration.between(now, next.plusDays(1)).toMillis() } }
    } catch (e: DateTimeParseException) {
        Duration.ofHours(12).toMillis() } }

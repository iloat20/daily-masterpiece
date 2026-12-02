package com.dailymasterpiece.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

import com.dailymasterpiece.app.widget.WidgetSchedule

/**
 * Owns the daily push alarm: AlarmManager is the trigger, [NotificationWorker]
 * is the delivery. A broadcast gets about ten seconds, so nothing but the
 * enqueue and the re-arm happens here.
 */
class DailyPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            when (intent.action) {
                DailyNotifier.ACTION_DAILY_PUSH -> {
                    // Re-arm before the worker runs: a failure in the worker
                    // must not cost tomorrow's push.
                    DailyNotifier.enqueueToday(context)
                    DailyNotifier.rearm(context)
                }
                Intent.ACTION_MY_PACKAGE_REPLACED -> {
                    DailyNotifier.rearm(context)
                    // Upgrading invalidates the widget's render cache (the
                    // source and crop names carry a version), so the launcher
                    // would otherwise keep the old composition until its next
                    // half-hour tick. Repair it now, without waiting for the
                    // user to open the app.
                    WidgetSchedule.refreshNow(context)
                }
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> DailyNotifier.rearm(context)
            }
        }.onFailure { Log.e("DailyPushReceiver", "push alarm handling failed", it) }
    }
}

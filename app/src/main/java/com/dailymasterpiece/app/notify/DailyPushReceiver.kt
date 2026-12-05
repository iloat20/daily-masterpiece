package com.dailymasterpiece.app.notify
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dailymasterpiece.app.widget.WidgetSchedule
class DailyPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            when (intent.action) {
                DailyNotifier.ACTION_DAILY_PUSH -> {
                    DailyNotifier.enqueueToday(context)
                    DailyNotifier.rearm(context) }
                Intent.ACTION_MY_PACKAGE_REPLACED -> {
                    DailyNotifier.rearm(context)
                    WidgetSchedule.refreshNow(context) }
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> DailyNotifier.rearm(context) }
        }.onFailure { Log.e("DailyPushReceiver", "push alarm handling failed", it) } } }

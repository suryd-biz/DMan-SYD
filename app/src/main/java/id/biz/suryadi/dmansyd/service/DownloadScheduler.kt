package id.biz.suryadi.dmansyd.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import id.biz.suryadi.dmansyd.data.AppSettings
import java.util.Calendar

object DownloadScheduler {
    const val ACTION_START = "id.biz.suryadi.dmansyd.ACTION_SCHEDULE_START"
    const val ACTION_STOP = "id.biz.suryadi.dmansyd.ACTION_SCHEDULE_STOP"

    private const val REQ_START = 2001
    private const val REQ_STOP = 2002

    fun applySchedule(context: Context, settings: AppSettings) {
        cancel(context)
        if (!settings.schedulerEnabled) return

        scheduleDaily(context, ACTION_START, REQ_START, settings.scheduleStartHour, settings.scheduleStartMinute)
        scheduleDaily(context, ACTION_STOP, REQ_STOP, settings.scheduleStopHour, settings.scheduleStopMinute)
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(buildPendingIntent(context, ACTION_START, REQ_START))
        am.cancel(buildPendingIntent(context, ACTION_STOP, REQ_STOP))
    }

    private fun scheduleDaily(
        context: Context,
        action: String,
        reqCode: Int,
        hour: Int,
        minute: Int
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val pi = buildPendingIntent(context, action, reqCode)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    private fun buildPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

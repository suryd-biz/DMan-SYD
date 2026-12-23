package id.biz.suryadi.dmansyd.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.biz.suryadi.dmansyd.engine.DownloadEngine

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val engine = DownloadEngine.getInstance(context.applicationContext)
        val settings = engine.preferences.settings.value

        when (intent?.action) {
            DownloadScheduler.ACTION_START -> {
                if (settings.schedulerEnabled) {
                    engine.resumeAll()
                    DownloadScheduler.applySchedule(context.applicationContext, settings)
                }
            }
            DownloadScheduler.ACTION_STOP -> {
                if (settings.schedulerEnabled) {
                    engine.pauseAll()
                    DownloadScheduler.applySchedule(context.applicationContext, settings)
                }
            }
        }
    }
}

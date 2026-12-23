package id.biz.suryadi.dmansyd.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val isDarkMode: Boolean = false,
    val defaultParts: Int = 4,
    val maxConcurrent: Int = 2,
    val autoRetry: Boolean = true,
    val keepWakeLock: Boolean = true,
    val subFolder: String = "DMan SYD",
    val wifiOnly: Boolean = false,
    val minBatteryPercent: Int = 0,
    val speedLimitEnabled: Boolean = false,
    val speedLimitKBps: Int = 1024,
    val schedulerEnabled: Boolean = false,
    val scheduleStartHour: Int = 23,
    val scheduleStartMinute: Int = 0,
    val scheduleStopHour: Int = 6,
    val scheduleStopMinute: Int = 0
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("dman_syd_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        return AppSettings(
            isDarkMode = prefs.getBoolean("dark_mode", false),
            defaultParts = prefs.getInt("default_parts", 4).coerceIn(1, 8),
            maxConcurrent = prefs.getInt("max_concurrent", 2).coerceIn(1, 3),
            autoRetry = prefs.getBoolean("auto_retry", true),
            keepWakeLock = prefs.getBoolean("keep_wakelock", true),
            subFolder = prefs.getString("sub_folder", "DMan SYD")?.ifBlank { "DMan SYD" } ?: "DMan SYD",
            wifiOnly = prefs.getBoolean("wifi_only", false),
            minBatteryPercent = prefs.getInt("min_battery_percent", 0).coerceIn(0, 50),
            speedLimitEnabled = prefs.getBoolean("speed_limit_enabled", false),
            speedLimitKBps = prefs.getInt("speed_limit_kbps", 1024).coerceIn(64, 20480),
            schedulerEnabled = prefs.getBoolean("scheduler_enabled", false),
            scheduleStartHour = prefs.getInt("schedule_start_hour", 23).coerceIn(0, 23),
            scheduleStartMinute = prefs.getInt("schedule_start_minute", 0).coerceIn(0, 59),
            scheduleStopHour = prefs.getInt("schedule_stop_hour", 6).coerceIn(0, 23),
            scheduleStopMinute = prefs.getInt("schedule_stop_minute", 0).coerceIn(0, 59)
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putBoolean("dark_mode", updated.isDarkMode)
            .putInt("default_parts", updated.defaultParts.coerceIn(1, 8))
            .putInt("max_concurrent", updated.maxConcurrent.coerceIn(1, 3))
            .putBoolean("auto_retry", updated.autoRetry)
            .putBoolean("keep_wakelock", updated.keepWakeLock)
            .putString("sub_folder", updated.subFolder.ifBlank { "DMan SYD" })
            .putBoolean("wifi_only", updated.wifiOnly)
            .putInt("min_battery_percent", updated.minBatteryPercent.coerceIn(0, 50))
            .putBoolean("speed_limit_enabled", updated.speedLimitEnabled)
            .putInt("speed_limit_kbps", updated.speedLimitKBps.coerceIn(64, 20480))
            .putBoolean("scheduler_enabled", updated.schedulerEnabled)
            .putInt("schedule_start_hour", updated.scheduleStartHour.coerceIn(0, 23))
            .putInt("schedule_start_minute", updated.scheduleStartMinute.coerceIn(0, 59))
            .putInt("schedule_stop_hour", updated.scheduleStopHour.coerceIn(0, 23))
            .putInt("schedule_stop_minute", updated.scheduleStopMinute.coerceIn(0, 59))
            .apply()
        _settings.value = updated
    }
}

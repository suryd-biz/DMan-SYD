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
    val subFolder: String = "DMan SYD"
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
            subFolder = prefs.getString("sub_folder", "DMan SYD")?.ifBlank { "DMan SYD" } ?: "DMan SYD"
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
            .apply()
        _settings.value = updated
    }
}

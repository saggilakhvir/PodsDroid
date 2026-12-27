package com.example.podsdroid

import android.content.Context

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light");

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

data class UserSettings(
    val selectedDeviceAddress: String? = null,
    val autoConnectControlChannel: Boolean = true,
    val autoPlayPauseEarDetection: Boolean = true,
    val showAllBondedDevices: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lowBatteryThreshold: Int = 20,
    val demoMode: Boolean = false,
)

data class CachedBattery(
    val deviceAddress: String? = null,
    val displayName: String? = null,
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
    val leftCharging: Boolean = false,
    val rightCharging: Boolean = false,
    val caseCharging: Boolean = false,
    val noiseModeLabel: String? = null,
    val modelNumber: String? = null,
    val updatedAtMs: Long = 0L,
)

class PodsPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): UserSettings = UserSettings(
        selectedDeviceAddress = prefs.getString(KEY_SELECTED_ADDR, null),
        autoConnectControlChannel = prefs.getBoolean(KEY_AUTO_CONNECT, true),
        autoPlayPauseEarDetection = prefs.getBoolean(KEY_AUTO_PLAY_PAUSE, true),
        showAllBondedDevices = prefs.getBoolean(KEY_SHOW_ALL_DEVICES, false),
        themeMode = ThemeMode.fromName(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)),
        lowBatteryThreshold = prefs.getInt(KEY_LOW_BATTERY, 20).coerceIn(10, 40),
        demoMode = prefs.getBoolean(KEY_DEMO_MODE, false),
    )

    fun save(settings: UserSettings) {
        prefs.edit()
            .putString(KEY_SELECTED_ADDR, settings.selectedDeviceAddress)
            .putBoolean(KEY_AUTO_CONNECT, settings.autoConnectControlChannel)
            .putBoolean(KEY_AUTO_PLAY_PAUSE, settings.autoPlayPauseEarDetection)
            .putBoolean(KEY_SHOW_ALL_DEVICES, settings.showAllBondedDevices)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putInt(KEY_LOW_BATTERY, settings.lowBatteryThreshold)
            .putBoolean(KEY_DEMO_MODE, settings.demoMode)
            .apply()
    }

    fun loadCachedBattery(): CachedBattery = CachedBattery(
        deviceAddress = prefs.getString(KEY_CACHE_ADDR, null),
        displayName = prefs.getString(KEY_CACHE_NAME, null),
        left = prefs.getInt(KEY_CACHE_LEFT, -1).takeIf { it in 0..100 },
        right = prefs.getInt(KEY_CACHE_RIGHT, -1).takeIf { it in 0..100 },
        case = prefs.getInt(KEY_CACHE_CASE, -1).takeIf { it in 0..100 },
        leftCharging = prefs.getBoolean(KEY_CACHE_LEFT_CHG, false),
        rightCharging = prefs.getBoolean(KEY_CACHE_RIGHT_CHG, false),
        caseCharging = prefs.getBoolean(KEY_CACHE_CASE_CHG, false),
        noiseModeLabel = prefs.getString(KEY_CACHE_NOISE_MODE, null),
        modelNumber = prefs.getString(KEY_CACHE_MODEL, null),
        updatedAtMs = prefs.getLong(KEY_CACHE_TIME, 0L),
    )

    fun saveCachedBattery(cache: CachedBattery) {
        prefs.edit()
            .putString(KEY_CACHE_ADDR, cache.deviceAddress)
            .putString(KEY_CACHE_NAME, cache.displayName)
            .putInt(KEY_CACHE_LEFT, cache.left ?: -1)
            .putInt(KEY_CACHE_RIGHT, cache.right ?: -1)
            .putInt(KEY_CACHE_CASE, cache.case ?: -1)
            .putBoolean(KEY_CACHE_LEFT_CHG, cache.leftCharging)
            .putBoolean(KEY_CACHE_RIGHT_CHG, cache.rightCharging)
            .putBoolean(KEY_CACHE_CASE_CHG, cache.caseCharging)
            .putString(KEY_CACHE_NOISE_MODE, cache.noiseModeLabel)
            .putString(KEY_CACHE_MODEL, cache.modelNumber)
            .putLong(KEY_CACHE_TIME, cache.updatedAtMs)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "podsdroid_prefs"
        private const val KEY_SELECTED_ADDR = "selected_device_address"
        private const val KEY_AUTO_CONNECT = "auto_connect_control"
        private const val KEY_AUTO_PLAY_PAUSE = "auto_play_pause_ear"
        private const val KEY_SHOW_ALL_DEVICES = "show_all_bonded_devices"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LOW_BATTERY = "low_battery_threshold"
        private const val KEY_DEMO_MODE = "demo_mode"
        private const val KEY_CACHE_ADDR = "cache_device_address"
        private const val KEY_CACHE_NAME = "cache_display_name"
        private const val KEY_CACHE_LEFT = "cache_left"
        private const val KEY_CACHE_RIGHT = "cache_right"
        private const val KEY_CACHE_CASE = "cache_case"
        private const val KEY_CACHE_LEFT_CHG = "cache_left_chg"
        private const val KEY_CACHE_RIGHT_CHG = "cache_right_chg"
        private const val KEY_CACHE_CASE_CHG = "cache_case_chg"
        private const val KEY_CACHE_NOISE_MODE = "cache_noise_mode"
        private const val KEY_CACHE_MODEL = "cache_model"
        private const val KEY_CACHE_TIME = "cache_time"
    }
}

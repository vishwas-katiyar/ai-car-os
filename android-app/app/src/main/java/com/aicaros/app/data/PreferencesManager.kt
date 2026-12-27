package com.aicaros.app.data

import android.content.Context

class PreferencesManager(context: Context) {
    private val prefs = context.getSharedPreferences("ai_car_os_prefs", Context.MODE_PRIVATE)

    var targetCarBtName: String
        get() = prefs.getString("target_car_bt_name", "") ?: ""
        set(value) = prefs.edit().putString("target_car_bt_name", value.trim()).apply()

    var autoLaunchOnPower: Boolean
        get() = prefs.getBoolean("auto_launch_on_power", true)
        set(value) = prefs.edit().putBoolean("auto_launch_on_power", value).apply()

    var backendBaseUrl: String
        get() = prefs.getString("backend_base_url", "http://192.168.1.100:8000") ?: "http://192.168.1.100:8000"
        set(value) = prefs.edit().putString("backend_base_url", value.trim().trimEnd('/')).apply()

    var showDemoPresets: Boolean
        get() = prefs.getBoolean("show_demo_presets", true)
        set(value) = prefs.edit().putBoolean("show_demo_presets", value).apply()
}

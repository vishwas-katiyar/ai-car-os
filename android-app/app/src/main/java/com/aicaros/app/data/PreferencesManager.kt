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
        get() = prefs.getString("backend_base_url", "https://ai-car-os.vercel.app")
            ?: "https://ai-car-os.vercel.app"
        set(value) = prefs.edit().putString("backend_base_url", value.trim().trimEnd('/')).apply()

    var showDemoPresets: Boolean
        get() = prefs.getBoolean("show_demo_presets", true)
        set(value) = prefs.edit().putBoolean("show_demo_presets", value).apply()

    var drivingSafetyLock: Boolean
        get() = prefs.getBoolean("driving_safety_lock", true)
        set(value) = prefs.edit().putBoolean("driving_safety_lock", value).apply()

    fun saveParkingPin(lat: Double, lng: Double, timestampMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString("parked_lat", lat.toString())
            .putString("parked_lng", lng.toString())
            .putLong("parked_ts", timestampMs)
            .apply()
    }

    fun getParkingPin(): Pair<Double, Double>? {
        val lat = prefs.getString("parked_lat", null)?.toDoubleOrNull() ?: return null
        val lng = prefs.getString("parked_lng", null)?.toDoubleOrNull() ?: return null
        return lat to lng
    }

    fun getParkingTimestamp(): Long = prefs.getLong("parked_ts", 0L)
}

package com.aicaros.app.triggers

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.ui.CarDashboardActivity

class CarTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = PreferencesManager(context)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                if (prefs.autoLaunchOnPower) {
                    launchDashboard(context, "Car Power Connected")
                }
            }

            Intent.ACTION_POWER_DISCONNECTED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                saveLastLocationAsParkingPin(context, prefs)
                ActionExecutor.pauseMedia(context)
            }

            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                val deviceName = try { device?.name ?: "" } catch (_: SecurityException) { "" }
                val target = prefs.targetCarBtName

                if (target.isEmpty() || deviceName.contains(target, ignoreCase = true)) {
                    launchDashboard(context, "BT Connected: ${deviceName.ifEmpty { "Car Stereo" }}")
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun saveLastLocationAsParkingPin(context: Context, prefs: PreferencesManager) {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (loc != null) {
                prefs.saveParkingPin(loc.latitude, loc.longitude)
            }
        } catch (_: Exception) {
        }
    }

    private fun launchDashboard(context: Context, reason: String) {
        val launchIntent = Intent(context, CarDashboardActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("trigger_reason", reason)
        }
        try {
            context.startActivity(launchIntent)
        } catch (_: Exception) {
        }
    }
}

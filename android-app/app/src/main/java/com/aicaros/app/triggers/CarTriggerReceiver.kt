package com.aicaros.app.triggers

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.ui.CarDashboardActivity

class CarTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = PreferencesManager(context)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                if (prefs.autoLaunchOnPower) {
                    postCarReadyNotification(context, "Car Power Connected")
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
                    postCarReadyNotification(context, "Connected: ${deviceName.ifEmpty { "Car Stereo" }}")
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

    private fun postCarReadyNotification(context: Context, reason: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "ai_car_os_connect"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Car Connection Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, CarDashboardActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("trigger_reason", reason)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pendingIntent = PendingIntent.getActivity(context, 1001, openIntent, piFlags)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("AI Car OS Ready")
            .setContentText("$reason — Tap to open dashboard")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        try {
            nm.notify(1001, notification)
        } catch (_: SecurityException) {
        }
    }
}

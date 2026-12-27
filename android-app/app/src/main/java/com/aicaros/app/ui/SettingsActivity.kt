package com.aicaros.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.databinding.ActivitySettingsBinding
import com.aicaros.app.network.AiApiClient

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = PreferencesManager(this)

        binding.etBackendUrl.setText(prefs.backendBaseUrl)
        binding.etCarBtName.setText(prefs.targetCarBtName)
        binding.switchPowerAutoLaunch.isChecked = prefs.autoLaunchOnPower
        binding.switchDemoPresets.isChecked = prefs.showDemoPresets
        binding.switchDrivingLock.isChecked = prefs.drivingSafetyLock

        binding.btnTestBackend.setOnClickListener {
            prefs.backendBaseUrl = binding.etBackendUrl.text.toString()
            val api = AiApiClient { prefs.backendBaseUrl }
            api.checkHealth { ok, msg ->
                runOnUiThread {
                    Toast.makeText(this, if (ok) "Connected: $msg" else "Failed: $msg", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.btnPickBt.setOnClickListener { showPairedBtPicker() }

        binding.btnMediaAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        binding.btnGrantOverlay.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Overlay permission already granted", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnSaveBack.setOnClickListener {
            prefs.backendBaseUrl = binding.etBackendUrl.text.toString()
            prefs.targetCarBtName = binding.etCarBtName.text.toString()
            prefs.autoLaunchOnPower = binding.switchPowerAutoLaunch.isChecked
            prefs.showDemoPresets = binding.switchDemoPresets.isChecked
            prefs.drivingSafetyLock = binding.switchDrivingLock.isChecked
            finish()
        }
    }

    @SuppressLint("MissingPermission")
    private fun showPairedBtPicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 103)
            return
        }
        val bm = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val names = bm.adapter?.bondedDevices
            ?.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
            ?.sorted()
            ?: emptyList()
        if (names.isEmpty()) {
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Select Car Bluetooth")
            .setItems(names.toTypedArray()) { _, which ->
                binding.etCarBtName.setText(names[which])
            }
            .show()
    }
}

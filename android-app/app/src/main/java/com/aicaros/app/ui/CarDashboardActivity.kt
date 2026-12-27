package com.aicaros.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.databinding.ActivityCarDashboardBinding
import com.aicaros.app.network.AiApiClient
import com.aicaros.app.voice.VoiceManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CarDashboardActivity : AppCompatActivity(), LocationListener {

    private lateinit var binding: ActivityCarDashboardBinding
    private lateinit var locationManager: LocationManager
    private lateinit var prefs: PreferencesManager
    private lateinit var apiClient: AiApiClient
    private lateinit var voiceManager: VoiceManager
    private var currentSpeedKmh = 0

    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    private val clockRunnable = object : Runnable {
        override fun run() {
            binding.tvClock.text = clockFormat.format(Date())
            clockHandler.postDelayed(this, 15_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding = ActivityCarDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PreferencesManager(this)
        apiClient = AiApiClient { prefs.backendBaseUrl }
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager

        voiceManager = VoiceManager(
            context = this,
            onListeningChanged = { listening ->
                runOnUiThread {
                    binding.btnVoice.text = if (listening) "LISTENING..." else "TAP TO TALK"
                }
            },
            onTranscript = { text -> runOnUiThread { sendToAi(text) } },
            onVoiceError = { err -> runOnUiThread { binding.tvStatusMessage.text = err } }
        )

        binding.btnVoice.setOnClickListener {
            if (ensureMicPermission()) voiceManager.startListening()
        }
        binding.btnPrev.setOnClickListener { ActionExecutor.previousTrack(this) }
        binding.btnPlayPause.setOnClickListener { ActionExecutor.playPauseMedia(this) }
        binding.btnNext.setOnClickListener { ActionExecutor.nextTrack(this) }
        binding.btnMaps.setOnClickListener { ActionExecutor.openMaps(this) }
        binding.btnPhone.setOnClickListener { ActionExecutor.openDialer(this) }
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Demo preset quick triggers
        binding.btnPresetNav.setOnClickListener { sendToAi("Navigate to nearest petrol pump") }
        binding.btnPresetNext.setOnClickListener { sendToAi("Next song") }
        binding.btnPresetVol.setOnClickListener { sendToAi("Turn volume up") }

        handleTriggerReason(intent)
        requestLocationIfNeeded()
    }

    private fun sendToAi(commandText: String) {
        binding.tvStatusMessage.text = "Thinking: \"$commandText\""
        apiClient.sendCommand(
            text = commandText,
            speedKmh = currentSpeedKmh,
            onSuccess = { res ->
                runOnUiThread {
                    binding.tvStatusMessage.text = res.speech
                    voiceManager.speak(res.speech)
                    ActionExecutor.execute(this, res, this)
                }
            },
            onError = { err ->
                runOnUiThread { binding.tvStatusMessage.text = err }
            }
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTriggerReason(intent)
    }

    private fun handleTriggerReason(intent: Intent?) {
        val reason = intent?.getStringExtra("trigger_reason") ?: return
        binding.tvCarStatus.text = reason
        binding.tvStatusMessage.text = "Auto-launched: $reason"
        voiceManager.speak("AI Car OS ready.")
    }

    override fun onResume() {
        super.onResume()
        binding.demoPresetsRow.visibility = if (prefs.showDemoPresets) View.VISIBLE else View.GONE
        clockHandler.post(clockRunnable)
        startSpeedUpdates()
        apiClient.checkHealth { ok, msg ->
            runOnUiThread {
                binding.tvCarStatus.text = if (ok) "API: OK" else "API: Offline"
                if (!ok && binding.tvStatusMessage.text.toString().startsWith("Ready")) {
                    binding.tvStatusMessage.text = "Backend unreachable ($msg) — check Settings"
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockRunnable)
        voiceManager.stopListening()
        try {
            locationManager.removeUpdates(this)
        } catch (_: SecurityException) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voiceManager.release()
    }

    private fun ensureMicPermission(): Boolean {
        return if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 102)
            false
        } else true
    }

    private fun requestLocationIfNeeded() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 101)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startSpeedUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this)
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        currentSpeedKmh = if (location.hasSpeed()) (location.speed * 3.6f).toInt() else 0
        binding.tvSpeed.text = "$currentSpeedKmh km/h"
    }
}

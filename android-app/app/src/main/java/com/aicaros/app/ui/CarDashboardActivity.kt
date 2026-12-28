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
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.aicaros.app.R
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.databinding.ActivityCarDashboardBinding
import com.aicaros.app.media.MediaStateHolder
import com.aicaros.app.network.AiApiClient
import com.aicaros.app.voice.VoiceManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class CarDashboardActivity : AppCompatActivity(), LocationListener {

    private lateinit var binding: ActivityCarDashboardBinding
    private lateinit var locationManager: LocationManager
    private lateinit var prefs: PreferencesManager
    private lateinit var apiClient: AiApiClient
    private lateinit var voiceManager: VoiceManager

    private val sessionId = UUID.randomUUID().toString()
    private val sessionStartMs = System.currentTimeMillis()
    private var fatigueReminded = false
    private var isListening = false
    private var mapReady = false

    private var currentSpeedKmh = 0
    private var lastLat: Double? = null
    private var lastLng: Double? = null

    private val uiHandler = Handler(Looper.getMainLooper())
    private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    private val tickRunnable = object : Runnable {
        override fun run() {
            binding.tvClock.text = clockFormat.format(Date())
            refreshMediaUi()
            refreshSafetyLockUi()
            refreshAmbientTheme()
            checkFatigueReminder()
            uiHandler.postDelayed(this, 1000L)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding = ActivityCarDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PreferencesManager(this)
        apiClient = AiApiClient { prefs.backendBaseUrl }
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager

        // Embedded dark live map
        binding.mapWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
        }
        binding.mapWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                mapReady = true
                if (lastLat != null && lastLng != null) {
                    binding.mapWebView.evaluateJavascript("window.updateCarLocation($lastLat, $lastLng, $currentSpeedKmh);", null)
                }
                prefs.getParkingPin()?.let { pin ->
                    binding.mapWebView.evaluateJavascript("window.setParkingPin(${pin.first}, ${pin.second});", null)
                }
            }
        }
        binding.mapWebView.loadUrl("file:///android_asset/map.html")

        voiceManager = VoiceManager(
            context = this,
            onListeningChanged = { listening ->
                runOnUiThread {
                    isListening = listening
                    binding.tvVoiceTitle.text = if (listening) "Listening..." else "Tap to Talk"
                    refreshAmbientTheme()
                }
            },
            onTranscript = { text -> runOnUiThread { sendToAi(text) } },
            onVoiceError = { err -> runOnUiThread { binding.tvStatusMessage.text = err } }
        )

        binding.cardVoice.setOnClickListener {
            if (ensureMicPermission()) voiceManager.startListening()
        }

        binding.btnRecenter.setOnClickListener {
            if (mapReady) binding.mapWebView.evaluateJavascript("window.recenterCar();", null)
        }

        binding.btnDockHome.setOnClickListener {
            if (mapReady) binding.mapWebView.evaluateJavascript("window.clearRoute();", null)
        }
        binding.btnMaps.setOnClickListener {
            val i = Intent(this, MapActivity::class.java).apply {
                lastLat?.let { putExtra("lat", it) }
                lastLng?.let { putExtra("lng", it) }
            }
            startActivity(i)
        }
        binding.btnYouTube.setOnClickListener {
            if (isSafetyBlocked()) showSafetyToast("YouTube paused while driving (>15 km/h)")
            else ActionExecutor.openYouTube(this)
        }
        binding.btnBrowser.setOnClickListener {
            if (isSafetyBlocked()) showSafetyToast("Browser paused while driving (>15 km/h)")
            else ActionExecutor.openBrowser(this)
        }
        binding.btnPhone.setOnClickListener { ActionExecutor.openDialer(this) }
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnPrev.setOnClickListener {
            ActionExecutor.previousTrack(this)
            uiHandler.postDelayed({ refreshMediaUi() }, 300)
        }
        binding.btnPlayPause.setOnClickListener {
            ActionExecutor.playPauseMedia(this)
            uiHandler.postDelayed({ refreshMediaUi() }, 350)
        }
        binding.btnNext.setOnClickListener {
            ActionExecutor.nextTrack(this)
            uiHandler.postDelayed({ refreshMediaUi() }, 300)
        }

        binding.btnPresetNav.setOnClickListener { sendToAi("Navigate to nearest petrol pump") }
        binding.btnPresetYt.setOnClickListener { sendToAi("Open YouTube music") }
        binding.btnFindCar.setOnClickListener { openOrSaveParkingPin() }
        binding.btnFindCar.setOnLongClickListener {
            val lat = lastLat
            val lng = lastLng
            if (lat != null && lng != null) {
                prefs.saveParkingPin(lat, lng)
                if (mapReady) binding.mapWebView.evaluateJavascript("window.setParkingPin($lat, $lng);", null)
                Toast.makeText(this, "Parking pin saved on map!", Toast.LENGTH_SHORT).show()
                voiceManager.speak("Parking location saved.")
            } else {
                Toast.makeText(this, "Waiting for GPS fix...", Toast.LENGTH_SHORT).show()
            }
            true
        }

        handleTriggerReason(intent)
        requestLocationIfNeeded()
    }

    private fun routeInsideMap(destination: String) {
        if (mapReady) {
            val escaped = JSONObject.quote(destination)
            binding.mapWebView.evaluateJavascript("window.routeToQuery($escaped);", null)
        }
    }

    private fun openOrSaveParkingPin() {
        val pin = prefs.getParkingPin()
        if (pin != null) {
            voiceManager.speak("Showing your parked car on the map.")
            if (mapReady) binding.mapWebView.evaluateJavascript("window.setParkingPin(${pin.first}, ${pin.second});", null)
            ActionExecutor.openParkingPin(this, pin.first, pin.second)
        } else if (lastLat != null && lastLng != null) {
            prefs.saveParkingPin(lastLat!!, lastLng!!)
            if (mapReady) binding.mapWebView.evaluateJavascript("window.setParkingPin(${lastLat}, ${lastLng});", null)
            Toast.makeText(this, "Saved current spot as your parked car!", Toast.LENGTH_SHORT).show()
            voiceManager.speak("Saved your current spot as your parked car.")
        } else {
            Toast.makeText(this, "Waiting for GPS fix...", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isNightMode(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 19 || hour < 6
    }

    private fun refreshAmbientTheme() {
        val bgRes = when {
            isListening -> R.drawable.bg_hero_voice_active
            currentSpeedKmh > 80 -> R.drawable.bg_hero_voice_speed
            isNightMode() -> R.drawable.bg_hero_voice_night
            else -> R.drawable.bg_hero_voice
        }
        binding.cardVoice.setBackgroundResource(bgRes)
    }

    private fun checkFatigueReminder() {
        val minutesDriven = (System.currentTimeMillis() - sessionStartMs) / 60_000L
        if (!fatigueReminded && minutesDriven >= 90 && currentSpeedKmh > 10) {
            fatigueReminded = true
            val msg = "You've been driving for 90 minutes. Want to find a rest stop?"
            binding.tvStatusMessage.text = msg
            voiceManager.speak(msg)
        }
    }

    private fun isSafetyBlocked(): Boolean = prefs.drivingSafetyLock && currentSpeedKmh > 15

    private fun showSafetyToast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        voiceManager.speak(msg)
    }

    private fun refreshSafetyLockUi() {
        val alpha = if (isSafetyBlocked()) 0.4f else 1.0f
        binding.btnYouTube.alpha = alpha
        binding.btnBrowser.alpha = alpha
    }

    private fun refreshMediaUi() {
        val playing = ActionExecutor.isMusicActive(this)
        binding.tvMediaState.text = MediaStateHolder.summary(playing)
        binding.btnPlayPause.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun sendToAi(commandText: String) {
        binding.tvStatusMessage.text = "Thinking..."
        apiClient.sendCommand(
            text = commandText,
            speedKmh = currentSpeedKmh,
            lat = lastLat,
            lng = lastLng,
            sessionId = sessionId,
            onSuccess = { res ->
                runOnUiThread {
                    val isLive = res.mode != "offline_fallback"
                    binding.tvCarStatus.text = if (isLive) "AI: LIVE" else "AI: FALLBACK"
                    binding.tvCarStatus.setTextColor(
                        ContextCompat.getColor(this, if (isLive) R.color.accent_green else R.color.accent_amber)
                    )
                    binding.tvStatusMessage.text = res.speech
                    voiceManager.speak(res.speech)

                    if (res.action == "navigate" && !res.target.isNullOrBlank()) {
                        routeInsideMap(res.target)
                    } else if (isSafetyBlocked() && (res.action == "youtube" || res.action == "browser")) {
                        showSafetyToast("Distracting apps blocked while driving")
                    } else {
                        ActionExecutor.execute(this, res, this)
                    }
                    uiHandler.postDelayed({ refreshMediaUi() }, 400)
                }
            },
            onError = { err ->
                runOnUiThread {
                    binding.tvCarStatus.text = "AI: OFFLINE"
                    binding.tvCarStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
                    binding.tvStatusMessage.text = err
                }
            }
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTriggerReason(intent)
    }

    private fun handleTriggerReason(intent: Intent?) {
        val reason = intent?.getStringExtra("trigger_reason") ?: return
        binding.tvStatusMessage.text = reason
        voiceManager.speak("AI Car OS ready.")
    }

    override fun onResume() {
        super.onResume()
        binding.demoPresetsRow.visibility = if (prefs.showDemoPresets) View.VISIBLE else View.GONE
        uiHandler.post(tickRunnable)
        startSpeedUpdates()
        apiClient.checkHealth { ok, mode, err ->
            runOnUiThread {
                if (!ok) {
                    binding.tvCarStatus.text = "AI: OFFLINE"
                    binding.tvCarStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
                } else if (mode == "offline_fallback") {
                    binding.tvCarStatus.text = "NO API KEY"
                    binding.tvCarStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
                    if (err.isNotBlank()) binding.tvStatusMessage.text = err
                } else {
                    binding.tvCarStatus.text = "AI: LIVE"
                    binding.tvCarStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(tickRunnable)
        voiceManager.stopListening()
        try {
            locationManager.removeUpdates(this)
        } catch (_: SecurityException) {
        }
    }

    override fun onDestroy() {
        binding.mapWebView.destroy()
        voiceManager.release()
        super.onDestroy()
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
        lastLat = location.latitude
        lastLng = location.longitude
        currentSpeedKmh = if (location.hasSpeed()) (location.speed * 3.6f).toInt() else 0
        binding.tvSpeed.text = "$currentSpeedKmh km/h"
        if (mapReady) {
            binding.mapWebView.evaluateJavascript(
                "window.updateCarLocation(${location.latitude}, ${location.longitude}, $currentSpeedKmh);",
                null
            )
        }
    }
}

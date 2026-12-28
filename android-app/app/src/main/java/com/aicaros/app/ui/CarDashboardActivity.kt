package com.aicaros.app.ui

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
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
import com.aicaros.app.ui.widgets.VoicePulseView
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
    private var isThinking = false
    private var isMapExpanded = false
    private var isVoiceExpanded = false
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
        binding.mapWebView.setBackgroundColor(Color.parseColor("#0A1019"))
        binding.mapWebView.webChromeClient = android.webkit.WebChromeClient()
        binding.mapWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 AICarOS/3.0"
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
        val mapHtml = assets.open("map.html").bufferedReader().use { it.readText() }
        binding.mapWebView.loadDataWithBaseURL("https://aicaros.app/", mapHtml, "text/html", "UTF-8", null)

        voiceManager = VoiceManager(
            context = this,
            onListeningChanged = { listening ->
                runOnUiThread {
                    isListening = listening
                    binding.tvVoiceTitle.text = if (listening) "Listening..." else if (isThinking) "Thinking..." else "Tap to Talk"
                    refreshAmbientTheme()
                }
            },
            onTranscript = { text -> runOnUiThread { sendToAi(text) } },
            onVoiceError = { err -> runOnUiThread { binding.tvStatusMessage.text = err } }
        )

        // Tactile spring press physics on interactive OS surfaces
        attachSpringPress(binding.btnDockHome)
        attachSpringPress(binding.btnMaps)
        attachSpringPress(binding.btnYouTube)
        attachSpringPress(binding.btnBrowser)
        attachSpringPress(binding.btnPhone)
        attachSpringPress(binding.btnSettings)
        attachSpringPress(binding.btnPrev)
        attachSpringPress(binding.btnPlayPause)
        attachSpringPress(binding.btnNext)
        attachSpringPress(binding.btnExpandMap)
        attachSpringPress(binding.btnRecenter)
        attachSpringPress(binding.btnPresetNav)
        attachSpringPress(binding.btnFindCar)
        attachSpringPress(binding.btnPresetYt)

        binding.cardVoice.setOnClickListener {
            if (ensureMicPermission()) voiceManager.startListening()
        }
        // Long-press AI card to smoothly expand / restore its vertical height
        binding.cardVoice.setOnLongClickListener {
            toggleVoiceResize()
            true
        }

        // Smooth animated split-screen / fullscreen map resize
        binding.btnExpandMap.setOnClickListener { toggleMapExpand() }

        binding.btnRecenter.setOnClickListener {
            if (mapReady) binding.mapWebView.evaluateJavascript("window.recenterCar();", null)
        }

        binding.btnDockHome.setOnClickListener {
            setActiveDock(binding.btnDockHome)
            if (isMapExpanded) toggleMapExpand()
            if (mapReady) binding.mapWebView.evaluateJavascript("window.clearRoute();", null)
        }
        binding.btnMaps.setOnClickListener {
            setActiveDock(binding.btnMaps)
            val i = Intent(this, MapActivity::class.java).apply {
                lastLat?.let { putExtra("lat", it) }
                lastLng?.let { putExtra("lng", it) }
            }
            launchSmooth(i)
        }
        binding.btnYouTube.setOnClickListener {
            setActiveDock(binding.btnYouTube)
            if (isSafetyBlocked()) showSafetyToast("YouTube paused while driving (>15 km/h)")
            else ActionExecutor.openYouTube(this)
        }
        binding.btnBrowser.setOnClickListener {
            setActiveDock(binding.btnBrowser)
            if (isSafetyBlocked()) showSafetyToast("Browser paused while driving (>15 km/h)")
            else {
                launchSmooth(Intent(this, BrowserActivity::class.java))
            }
        }
        binding.btnPhone.setOnClickListener {
            setActiveDock(binding.btnPhone)
            ActionExecutor.openDialer(this)
        }
        binding.btnSettings.setOnClickListener {
            launchSmooth(Intent(this, SettingsActivity::class.java))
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
        attachSpringPress(binding.btnMusicSpotify)
        attachSpringPress(binding.btnMusicYt)
        attachSpringPress(binding.btnMusicDefault)
        binding.btnMusicSpotify.setOnClickListener { ActionExecutor.openMusicApp(this, "spotify") }
        binding.btnMusicYt.setOnClickListener { ActionExecutor.openMusicApp(this, "ytmusic") }
        binding.btnMusicDefault.setOnClickListener { ActionExecutor.openMusicApp(this, "auto") }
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
        playBootChoreography()
    }

    private fun playBootChoreography() {
        binding.dockRail.translationX = -90f
        binding.dockRail.alpha = 0f
        binding.mapCardContainer.scaleX = 0.94f
        binding.mapCardContainer.scaleY = 0.94f
        binding.mapCardContainer.alpha = 0f
        binding.cardVoice.translationY = 60f
        binding.cardVoice.alpha = 0f
        binding.mediaCard.translationY = 80f
        binding.mediaCard.alpha = 0f

        binding.dockRail.animate().translationX(0f).alpha(1f)
            .setDuration(420).setInterpolator(OvershootInterpolator(0.9f)).start()
        binding.mapCardContainer.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setStartDelay(90).setDuration(460).setInterpolator(OvershootInterpolator(0.75f)).start()
        binding.cardVoice.animate().translationY(0f).alpha(1f)
            .setStartDelay(160).setDuration(440).setInterpolator(OvershootInterpolator(0.85f)).start()
        binding.mediaCard.animate().translationY(0f).alpha(1f)
            .setStartDelay(240).setDuration(460).setInterpolator(OvershootInterpolator(0.85f)).start()
    }

    private fun toggleMapExpand() {
        isMapExpanded = !isMapExpanded
        val mapLp = binding.mapCardContainer.layoutParams as LinearLayout.LayoutParams
        val rightLp = binding.rightPanel.layoutParams as LinearLayout.LayoutParams
        val fromRight = if (binding.rightPanel.visibility == View.GONE) 0f else rightLp.weight
        val toRight = if (isMapExpanded) 0f else 0.95f
        val fromMap = mapLp.weight
        val toMap = if (isMapExpanded) 2.3f else 1.35f

        if (!isMapExpanded) {
            binding.rightPanel.visibility = View.VISIBLE
            binding.rightPanel.alpha = 0f
            binding.rightPanel.animate().alpha(1f).setDuration(280).start()
        } else {
            binding.rightPanel.animate().alpha(0f).setDuration(180).start()
        }

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 340L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                mapLp.weight = fromMap + (toMap - fromMap) * f
                rightLp.weight = fromRight + (toRight - fromRight) * f
                binding.mapCardContainer.layoutParams = mapLp
                binding.rightPanel.layoutParams = rightLp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (isMapExpanded) binding.rightPanel.visibility = View.GONE
                    if (mapReady) binding.mapWebView.evaluateJavascript("window.onMapResize && window.onMapResize();", null)
                }
            })
            start()
        }
    }

    private fun toggleVoiceResize() {
        isVoiceExpanded = !isVoiceExpanded
        val voiceLp = binding.cardVoice.layoutParams as LinearLayout.LayoutParams
        val mediaLp = binding.mediaCard.layoutParams as LinearLayout.LayoutParams
        val fromV = voiceLp.weight
        val toV = if (isVoiceExpanded) 1.85f else 1.25f
        val fromM = mediaLp.weight
        val toM = if (isVoiceExpanded) 0.55f else 0.92f

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 300L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                voiceLp.weight = fromV + (toV - fromV) * f
                mediaLp.weight = fromM + (toM - fromM) * f
                binding.cardVoice.layoutParams = voiceLp
                binding.mediaCard.layoutParams = mediaLp
            }
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSpringPress(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(190).setInterpolator(OvershootInterpolator(2.0f)).start()
                }
            }
            false
        }
    }

    private fun setActiveDock(selected: View) {
        val all = listOf(binding.btnDockHome, binding.btnMaps, binding.btnYouTube, binding.btnBrowser, binding.btnPhone)
        all.forEach { v ->
            v.setBackgroundResource(if (v == selected) R.drawable.bg_dock_active else R.drawable.bg_dock_idle)
        }
    }

    @Suppress("DEPRECATION")
    private fun launchSmooth(intent: Intent) {
        startActivity(intent)
        overridePendingTransition(R.anim.os_enter, R.anim.os_exit)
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
        val orbState = when {
            isListening -> VoicePulseView.OrbState.LISTENING
            isThinking -> VoicePulseView.OrbState.THINKING
            else -> VoicePulseView.OrbState.IDLE
        }
        binding.voicePulseView.setState(orbState)

        val (bgRes, accentHex) = when {
            isListening -> R.drawable.bg_hero_voice_active to "#00E5FF"
            currentSpeedKmh > 80 -> R.drawable.bg_hero_voice_speed to "#F59E0B"
            isNightMode() -> R.drawable.bg_hero_voice_night to "#FF7A45"
            else -> R.drawable.bg_hero_voice to "#00D4FF"
        }
        binding.cardVoice.setBackgroundResource(bgRes)
        binding.voicePulseView.setAccentColor(Color.parseColor(accentHex))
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
        isThinking = true
        binding.tvVoiceTitle.text = "Thinking..."
        binding.tvStatusMessage.text = commandText
        refreshAmbientTheme()

        apiClient.sendCommand(
            text = commandText,
            speedKmh = currentSpeedKmh,
            lat = lastLat,
            lng = lastLng,
            sessionId = sessionId,
            onSuccess = { res ->
                runOnUiThread {
                    isThinking = false
                    binding.tvVoiceTitle.text = "Tap to Talk"
                    val isLive = res.mode != "offline_fallback"
                    binding.tvCarStatus.text = if (isLive) "AI: LIVE" else "AI: FALLBACK"
                    binding.tvCarStatus.setTextColor(
                        ContextCompat.getColor(this, if (isLive) R.color.accent_green else R.color.accent_amber)
                    )
                    binding.tvStatusMessage.text = res.speech
                    voiceManager.speak(res.speech)
                    refreshAmbientTheme()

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
                    isThinking = false
                    binding.tvVoiceTitle.text = "Tap to Talk"
                    binding.tvCarStatus.text = "AI: OFFLINE"
                    binding.tvCarStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
                    binding.tvStatusMessage.text = err
                    refreshAmbientTheme()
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
        setActiveDock(binding.btnDockHome)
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

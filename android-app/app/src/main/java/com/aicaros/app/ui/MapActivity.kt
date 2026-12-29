package com.aicaros.app.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.databinding.ActivityMapFullscreenBinding
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.util.Locale

class MapActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMapFullscreenBinding
    private lateinit var prefs: PreferencesManager
    private var pendingQuery: String? = null
    private var pageReady = false
    private var tts: TextToSpeech? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding = ActivityMapFullscreenBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = PreferencesManager(this)

        pendingQuery = intent.getStringExtra("route_query")
        if (!pendingQuery.isNullOrBlank()) binding.etDestination.setText(pendingQuery)

        binding.fullMapWebView.setBackgroundColor(android.graphics.Color.parseColor("#0A1019"))
        binding.fullMapWebView.webChromeClient = android.webkit.WebChromeClient()
        binding.fullMapWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 AICarOS/3.0"
        }
        binding.fullMapWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                val lat = intent.getDoubleExtra("lat", Double.NaN)
                val lng = intent.getDoubleExtra("lng", Double.NaN)
                if (!lat.isNaN() && !lng.isNaN()) {
                    binding.fullMapWebView.evaluateJavascript("window.updateCarLocation($lat, $lng, 0);", null)
                }
                prefs.getParkingPin()?.let { pin ->
                    binding.fullMapWebView.evaluateJavascript("window.setParkingPin(${pin.first}, ${pin.second});", null)
                }
                pendingQuery?.takeIf { it.isNotBlank() }?.let { q -> runRoute(q) }
            }
        }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
        }
        binding.fullMapWebView.addJavascriptInterface(object {
            @JavascriptInterface
            fun speakNav(text: String) {
                runOnUiThread { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav_tts") }
            }
        }, "AndroidBridge")
        val mapHtml = assets.open("map.html").bufferedReader().use { it.readText() }
        binding.fullMapWebView.loadDataWithBaseURL("https://aicaros.app/", mapHtml, "text/html", "UTF-8", null)

        binding.btnMapHome.setOnClickListener { finish() }
        binding.btnRouteGo.setOnClickListener { runRoute(binding.etDestination.text.toString()) }
        binding.etDestination.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEARCH || id == EditorInfo.IME_ACTION_DONE) {
                runRoute(binding.etDestination.text.toString())
                true
            } else false
        }
        binding.btnExternalNav.setOnClickListener {
            ActionExecutor.openMaps(this, binding.etDestination.text.toString().ifBlank { null })
        }
    }

    private fun runRoute(query: String) {
        val q = query.trim()
        if (q.isEmpty() || !pageReady) return
        val escaped = JSONObject.quote(q)
        binding.fullMapWebView.evaluateJavascript("window.routeToQuery($escaped);", null)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        binding.fullMapWebView.destroy()
        super.onDestroy()
    }
}

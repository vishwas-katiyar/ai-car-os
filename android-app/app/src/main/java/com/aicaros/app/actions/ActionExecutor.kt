package com.aicaros.app.actions

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import com.aicaros.app.network.AiCommandResult
import com.aicaros.app.ui.BrowserActivity

object ActionExecutor {

    fun execute(context: Context, result: AiCommandResult, activity: Activity? = null) {
        when (result.action) {
            "navigate" -> openMaps(context, result.target)
            "youtube" -> openYouTube(context, result.target)
            "browser" -> openBrowser(context, result.target)
            "media" -> when (result.value) {
                "play" -> {
                    if (!isMusicActive(context)) openMusicApp(context, "auto")
                    sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
                }
                "pause" -> pauseMedia(context)
                "next" -> nextTrack(context)
                "previous" -> previousTrack(context)
                else -> playPauseMedia(context)
            }
            "call" -> openDialer(context, result.target)
            "system" -> handleSystem(context, result.target, result.value, activity)
            else -> Unit
        }
    }

    fun isMusicActive(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.isMusicActive
    }

    fun openParkingPin(context: Context, lat: Double, lng: Double) {
        val uri = Uri.parse("google.navigation:q=$lat,$lng&mode=w")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng(Parked+Car)")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    fun openMaps(context: Context, query: String? = null) {
        val uri = if (query.isNullOrBlank()) {
            Uri.parse("geo:0,0?q=")
        } else {
            Uri.parse("google.navigation:q=${Uri.encode(query)}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query ?: "")}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (fallback.resolveActivity(context.packageManager) != null) {
                context.startActivity(fallback)
            }
        }
    }

    fun openYouTube(context: Context, query: String? = null) {
        try {
            val intent = if (query.isNullOrBlank()) {
                context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")).apply {
                    setPackage("com.google.android.youtube")
                }
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            val web = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(
                    if (query.isNullOrBlank()) "https://www.youtube.com"
                    else "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
                )
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(web)
        }
    }

    fun openBrowser(context: Context, urlOrQuery: String? = null) {
        val intent = Intent(context, BrowserActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!urlOrQuery.isNullOrBlank()) putExtra("initial_url", urlOrQuery)
        }
        context.startActivity(intent)
    }

    fun openMusicApp(context: Context, preferred: String = "auto") {
        val candidates = when (preferred) {
            "spotify" -> listOf("com.spotify.music")
            "ytmusic" -> listOf("com.google.android.apps.youtube.music", "com.google.android.youtube")
            else -> listOf(
                "com.spotify.music",
                "com.google.android.apps.youtube.music",
                "com.sec.android.app.music",
                "com.gaana",
                "com.jio.media.jiobeats"
            )
        }
        for (pkg in candidates) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return
            }
        }
        // Fallback: system music player category
        try {
            val musicIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_MUSIC)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(musicIntent)
        } catch (_: Exception) {
            openYouTube(context, "music")
        }
    }

    fun openDialer(context: Context, number: String? = null) {
        val uri = if (number.isNullOrBlank()) Uri.parse("tel:") else Uri.parse("tel:$number")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun handleSystem(context: Context, target: String?, value: String?, activity: Activity?) {
        when (target) {
            "volume" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                when (value) {
                    "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    "mute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                }
            }
            "brightness" -> {
                val w = activity?.window ?: return
                val lp = w.attributes
                val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                lp.screenBrightness = when (value) {
                    "up" -> (cur + 0.25f).coerceAtMost(1f)
                    else -> (cur - 0.25f).coerceAtLeast(0.1f)
                }
                w.attributes = lp
            }
        }
    }

    fun sendMediaKey(context: Context, keyCode: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val eventTime = SystemClock.uptimeMillis()
        val down = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
        audioManager.dispatchMediaKeyEvent(down)
        audioManager.dispatchMediaKeyEvent(up)

        // Fallback broadcast for players that listen to ACTION_MEDIA_BUTTON
        try {
            val downIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                putExtra(Intent.EXTRA_KEY_EVENT, down)
            }
            val upIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                putExtra(Intent.EXTRA_KEY_EVENT, up)
            }
            context.sendBroadcast(downIntent)
            context.sendBroadcast(upIntent)
        } catch (_: Exception) {
        }
    }

    fun pauseMedia(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun playPauseMedia(context: Context) {
        val key = if (isMusicActive(context)) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY
        sendMediaKey(context, key)
    }
    fun nextTrack(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previousTrack(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
}

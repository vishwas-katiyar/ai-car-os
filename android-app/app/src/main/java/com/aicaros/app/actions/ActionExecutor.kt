package com.aicaros.app.actions

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import com.aicaros.app.network.AiCommandResult

object ActionExecutor {

    fun execute(context: Context, result: AiCommandResult, activity: Activity? = null) {
        when (result.action) {
            "navigate" -> openMaps(context, result.target)
            "media" -> when (result.value) {
                "play" -> sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
                "pause" -> pauseMedia(context)
                "next" -> nextTrack(context)
                "previous" -> previousTrack(context)
                else -> playPauseMedia(context)
            }
            "call" -> openDialer(context, result.target)
            "system" -> handleSystem(context, result.target, result.value, activity)
            else -> Unit // "answer" speaks via TTS only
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
                    "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                    "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                    "mute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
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
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
    }

    fun pauseMedia(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun playPauseMedia(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun nextTrack(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previousTrack(context: Context) = sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
}

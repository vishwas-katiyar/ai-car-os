package com.aicaros.app.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.data.PreferencesManager
import com.aicaros.app.network.AiApiClient

class CarMainScreen(carContext: CarContext) : Screen(carContext) {

    private val prefs = PreferencesManager(carContext)
    private val apiClient = AiApiClient { prefs.backendBaseUrl }
    private var lastStatus = "Ready — tap any control or AI command"

    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
            .addItem(
                Row.Builder()
                    .setTitle("AI: Navigate to Nearest Petrol Pump")
                    .addText(lastStatus)
                    .setOnClickListener { runAiCommand("Navigate to nearest petrol pump") }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Open Maps")
                    .addText("Launch navigation directly")
                    .setOnClickListener {
                        lastStatus = "Opening Maps..."
                        ActionExecutor.openMaps(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Play / Pause Music")
                    .addText("Toggle car media playback")
                    .setOnClickListener {
                        lastStatus = "Toggled playback"
                        ActionExecutor.playPauseMedia(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Next Track")
                    .addText("Skip to the next song")
                    .setOnClickListener {
                        lastStatus = "Skipped to next track"
                        ActionExecutor.nextTrack(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Previous Track")
                    .addText("Go back to previous song")
                    .setOnClickListener {
                        lastStatus = "Went to previous track"
                        ActionExecutor.previousTrack(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Check AI Backend Status")
                    .addText(prefs.backendBaseUrl)
                    .setOnClickListener {
                        apiClient.checkHealth { ok, msg ->
                            lastStatus = if (ok) "Backend connected ($msg)" else "Backend offline ($msg)"
                            invalidate()
                        }
                    }
                    .build()
            )
            .build()

        return ListTemplate.Builder()
            .setSingleList(list)
            .setTitle("AI Car OS")
            .setHeaderAction(Action.APP_ICON)
            .build()
    }

    private fun runAiCommand(text: String) {
        lastStatus = "Sending: $text"
        invalidate()
        apiClient.sendCommand(
            text = text,
            speedKmh = 0,
            onSuccess = { res ->
                lastStatus = res.speech
                ActionExecutor.execute(carContext, res, null)
                invalidate()
            },
            onError = { err ->
                lastStatus = err
                invalidate()
            }
        )
    }
}

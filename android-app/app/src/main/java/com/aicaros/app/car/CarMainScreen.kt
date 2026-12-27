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
import com.aicaros.app.media.MediaStateHolder
import com.aicaros.app.network.AiApiClient

class CarMainScreen(carContext: CarContext) : Screen(carContext) {

    private val prefs = PreferencesManager(carContext)
    private val apiClient = AiApiClient { prefs.backendBaseUrl }
    private var lastStatus = "Ready — tap any action"

    override fun onGetTemplate(): Template {
        val nowPlaying = MediaStateHolder.summary(ActionExecutor.isMusicActive(carContext))

        // Exactly 6 rows to comply with Android Auto ListTemplate limits on strict head units
        val list = ItemList.Builder()
            .addItem(
                Row.Builder()
                    .setTitle("AI: Navigate to Petrol Pump")
                    .addText(lastStatus)
                    .setOnClickListener { runAiCommand("Navigate to nearest petrol pump") }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Open Maps")
                    .addText("Launch turn-by-turn navigation")
                    .setOnClickListener {
                        lastStatus = "Opening Maps..."
                        ActionExecutor.openMaps(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Media Controls")
                    .addText(nowPlaying)
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(CarMediaScreen(carContext)) }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Open Browser (Phone)")
                    .addText("Launches built-in browser on phone")
                    .setOnClickListener {
                        lastStatus = "Opening Browser..."
                        ActionExecutor.openBrowser(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Open YouTube (Phone)")
                    .addText("Opens YouTube on phone while parked")
                    .setOnClickListener {
                        lastStatus = "Opening YouTube..."
                        ActionExecutor.openYouTube(carContext)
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
                            lastStatus = if (ok) "Backend OK ($msg)" else "Offline ($msg)"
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

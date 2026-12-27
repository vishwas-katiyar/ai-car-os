package com.aicaros.app.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.aicaros.app.actions.ActionExecutor
import com.aicaros.app.media.MediaStateHolder

class CarMediaScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val playing = ActionExecutor.isMusicActive(carContext)
        val nowPlaying = MediaStateHolder.summary(playing)

        val list = ItemList.Builder()
            .addItem(
                Row.Builder()
                    .setTitle(if (playing) "Pause Music" else "Play Music")
                    .addText(nowPlaying)
                    .setOnClickListener {
                        ActionExecutor.playPauseMedia(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Next Track")
                    .addText("Skip forward")
                    .setOnClickListener {
                        ActionExecutor.nextTrack(carContext)
                        invalidate()
                    }
                    .build()
            )
            .addItem(
                Row.Builder()
                    .setTitle("Previous Track")
                    .addText("Skip backward")
                    .setOnClickListener {
                        ActionExecutor.previousTrack(carContext)
                        invalidate()
                    }
                    .build()
            )
            .build()

        return ListTemplate.Builder()
            .setSingleList(list)
            .setTitle("Media Controls")
            .setHeaderAction(Action.BACK)
            .build()
    }
}

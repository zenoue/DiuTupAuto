package com.diutup.auto

import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class YouTubeSession : Session() {

    private lateinit var renderer: CarWebRenderer

    override fun onCreateScreen(intent: Intent): Screen {
        renderer = CarWebRenderer(carContext)
        CarBridge.attach(renderer)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                CarBridge.detach(renderer)
                renderer.release()
            }
        })
        return BrowserScreen(carContext, renderer)
    }
}

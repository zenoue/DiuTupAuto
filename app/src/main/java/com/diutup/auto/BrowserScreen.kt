package com.diutup.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * A navigation-style screen: the host hands us its full drawing surface,
 * on which [CarWebRenderer] draws the YouTube web UI.
 */
class BrowserScreen(
    carContext: CarContext,
    private val renderer: CarWebRenderer,
) : Screen(carContext) {

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                carContext.getCarService(androidx.car.app.AppManager::class.java)
                    .setSurfaceCallback(renderer)
            }
        })
    }

    override fun onGetTemplate(): Template {
        val actions = ActionStrip.Builder()
            .addAction(iconAction(R.drawable.ic_back) { renderer.goBack() })
            .addAction(iconAction(R.drawable.ic_home) { renderer.loadUrl(YouTubeUrls.HOME) })
            .addAction(iconAction(R.drawable.ic_search) {
                screenManager.push(SearchScreen(carContext, renderer))
            })
            .addAction(iconAction(R.drawable.ic_refresh) { renderer.reload() })
            .build()

        // Map action strip with PAN lets the host forward drag gestures to onScroll().
        val mapActions = ActionStrip.Builder()
            .addAction(Action.PAN)
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(actions)
            .setMapActionStrip(mapActions)
            .setPanModeListener { /* pan mode toggled; gestures still go to the surface */ }
            .build()
    }

    private fun iconAction(iconRes: Int, onClick: () -> Unit): Action =
        Action.Builder()
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, iconRes)).build())
            .setOnClickListener(onClick)
            .build()
}

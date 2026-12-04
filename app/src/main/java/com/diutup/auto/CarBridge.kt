package com.diutup.auto

import android.os.Handler
import android.os.Looper

/** Lets the phone UI push a URL to the WebView shown on the car screen. */
object CarBridge {
    private val main = Handler(Looper.getMainLooper())
    private var renderer: CarWebRenderer? = null
    private var pendingUrl: String? = null

    val isConnected: Boolean get() = renderer != null

    fun attach(r: CarWebRenderer) {
        renderer = r
        pendingUrl?.let { url ->
            pendingUrl = null
            r.loadUrl(url)
        }
    }

    fun detach(r: CarWebRenderer) {
        if (renderer === r) renderer = null
    }

    fun open(url: String) = main.post {
        val r = renderer
        if (r != null) r.loadUrl(url) else pendingUrl = url
    }
}

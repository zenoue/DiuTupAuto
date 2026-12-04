package com.diutup.auto

import android.annotation.SuppressLint
import android.app.Presentation
import android.graphics.Color
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer

/**
 * Renders a WebView (YouTube mobile site) onto the Android Auto surface.
 *
 * Pipeline: host Surface -> VirtualDisplay -> Presentation -> WebView.
 * Touch input from the car (click / scroll) is replayed as MotionEvents.
 */
class CarWebRenderer(private val carContext: CarContext) : SurfaceCallback {

    private val main = Handler(Looper.getMainLooper())

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var root: FrameLayout? = null
    private var webView: WebView? = null
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var pendingUrl: String? = YouTubeUrls.HOME
    private var visibleArea: Rect? = null

    // Virtual finger state for turning onScroll() calls into a drag gesture.
    private var dragDownTime = 0L
    private var dragX = 0f
    private var dragY = 0f
    private var dragging = false
    private val endDrag = Runnable { finishDrag() }

    // ---------------------------------------------------------------- SurfaceCallback

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        val w = container.width
        val h = container.height
        if (w <= 0 || h <= 0) return
        // Cap density so the page is at least TABLET_MIN_CSS_WIDTH CSS px wide -> tablet layout.
        val dpi = minOf(container.dpi, w * 160 / TABLET_MIN_CSS_WIDTH).coerceAtLeast(MIN_DPI)
        Log.d(TAG, "surface available ${w}x$h hostDpi=${container.dpi} dpi=$dpi")

        val existing = virtualDisplay
        if (existing != null) {
            // Keep the WebView (and its playback state) alive; just retarget the display.
            existing.resize(w, h, dpi)
            existing.surface = surface
            return
        }

        val dm = carContext.getSystemService(DisplayManager::class.java)
        val vd = dm.createVirtualDisplay(
            "DiuTupAuto",
            w, h, dpi,
            surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        virtualDisplay = vd

        val p = WebPresentation(vd)
        presentation = p
        try {
            p.show()
        } catch (e: WindowManager.InvalidDisplayException) {
            Log.e(TAG, "Cannot show presentation", e)
            presentation = null
        }
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        Log.d(TAG, "surface destroyed")
        // Detach the surface but keep the display + WebView so we resume where we left off.
        virtualDisplay?.surface = null
    }

    override fun onVisibleAreaChanged(area: Rect) {
        visibleArea = area
        applyVisibleArea()
    }

    override fun onStableAreaChanged(stableArea: Rect) = Unit

    override fun onClick(x: Float, y: Float) {
        finishDrag()
        val now = SystemClock.uptimeMillis()
        dispatch(MotionEvent.ACTION_DOWN, now, now, x, y)
        dispatch(MotionEvent.ACTION_UP, now, now + 50, x, y)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        val now = SystemClock.uptimeMillis()
        if (!dragging) {
            val area = visibleArea ?: Rect(0, 0, root?.width ?: 0, root?.height ?: 0)
            dragX = area.exactCenterX()
            dragY = area.exactCenterY()
            dragDownTime = now
            dragging = true
            dispatch(MotionEvent.ACTION_DOWN, dragDownTime, now, dragX, dragY)
        }
        // GestureDetector semantics: distance = previous - current, so the finger moves by -distance.
        dragX -= distanceX
        dragY -= distanceY
        dispatch(MotionEvent.ACTION_MOVE, dragDownTime, now, dragX, dragY)
        main.removeCallbacks(endDrag)
        main.postDelayed(endDrag, DRAG_IDLE_MS)
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        // The WebView derives fling velocity from the MOVE history; lifting the finger is enough.
        finishDrag()
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        webView?.zoomBy(scaleFactor.coerceIn(0.5f, 2f))
    }

    // ---------------------------------------------------------------- Commands

    fun loadUrl(url: String) {
        val wv = webView
        if (wv == null) {
            pendingUrl = url
        } else {
            exitFullscreen()
            wv.loadUrl(url)
        }
    }

    fun goBack() {
        if (customView != null) {
            exitFullscreen()
            return
        }
        webView?.let { if (it.canGoBack()) it.goBack() }
    }

    fun reload() {
        webView?.reload()
    }

    fun release() {
        main.removeCallbacksAndMessages(null)
        exitFullscreen()
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            destroy()
        }
        webView = null
        presentation?.dismiss()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
        root = null
    }

    // ---------------------------------------------------------------- Internals

    private fun finishDrag() {
        main.removeCallbacks(endDrag)
        if (!dragging) return
        dragging = false
        dispatch(MotionEvent.ACTION_UP, dragDownTime, SystemClock.uptimeMillis(), dragX, dragY)
    }

    private fun dispatch(action: Int, downTime: Long, eventTime: Long, x: Float, y: Float) {
        val target = presentation?.window?.decorView ?: return
        val ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        ev.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        target.dispatchTouchEvent(ev)
        ev.recycle()
    }

    /** Pads content so it is not hidden behind the host's action strips. */
    private fun applyVisibleArea() {
        val r = root ?: return
        val area = visibleArea ?: return
        if (area.isEmpty) return
        r.setPadding(area.left, area.top, (r.width - area.right).coerceAtLeast(0),
            (r.height - area.bottom).coerceAtLeast(0))
    }

    private fun exitFullscreen() {
        val v = customView ?: return
        (v.parent as? ViewGroup)?.removeView(v)
        customView = null
        webView?.visibility = View.VISIBLE
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
    }

    private inner class WebPresentation(vd: VirtualDisplay) : Presentation(carContext, vd.display) {

        @SuppressLint("SetJavaScriptEnabled")
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)

            val container = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
            val wv = WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = tabletUserAgent(userAgentString)
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView, request: WebResourceRequest,
                    ): Boolean {
                        // Stay inside the WebView for http(s); ignore intent:// app links.
                        val scheme = request.url.scheme ?: return true
                        return scheme != "http" && scheme != "https"
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        exitFullscreen()
                        customView = view
                        customViewCallback = callback
                        visibility = View.GONE
                        container.addView(view, FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ))
                    }

                    override fun onHideCustomView() = exitFullscreen()
                }
            }
            container.addView(wv, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ))
            setContentView(container)
            container.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyVisibleArea() }

            root = container
            webView = wv
            wv.loadUrl(pendingUrl ?: YouTubeUrls.HOME)
            pendingUrl = null
        }
    }

    private companion object {
        const val TAG = "CarWebRenderer"
        const val DRAG_IDLE_MS = 120L
        const val TABLET_MIN_CSS_WIDTH = 960
        const val MIN_DPI = 100

        /**
         * Turns the default WebView UA into an Android-tablet Chrome UA so YouTube serves
         * its tablet experience: drop the WebView markers ("; wv", "Version/4.0") and
         * the "Mobile" token, and use a tablet device model.
         */
        fun tabletUserAgent(defaultUa: String): String =
            defaultUa
                .replace("; wv", "")
                .replace(Regex("""Version/\S+ """), "")
                .replace(" Mobile", "")
                .replace(Regex("""\(Linux; Android ([\d.]+);[^)]*\)"""), "(Linux; Android $1; SM-X710)")
    }
}

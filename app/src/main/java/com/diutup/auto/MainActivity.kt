package com.diutup.auto

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

/** Phone-side screen: how to use it in the car, plus search & play from the phone. */
class MainActivity : AppCompatActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()

        val pad = (16 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            hint = getString(R.string.search_hint)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        val button = Button(this).apply { text = getString(R.string.search_play) }

        fun submit() {
            val query = input.text.toString().trim()
            if (query.isEmpty()) return
            Toast.makeText(this, R.string.searching, Toast.LENGTH_SHORT).show()
            playSearch(query)
        }
        button.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEARCH) { submit(); true } else false
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.app_name)
                textSize = 24f
            })
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.instructions)
                textSize = 15f
                setPadding(0, pad, 0, pad)
            })
            addView(input)
            addView(button)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onStop()
    }

    /** Sends the query to the service, which searches and queues the results. */
    private fun playSearch(query: String) {
        val future = controllerFuture ?: return
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            val item = MediaItem.Builder()
                .setRequestMetadata(
                    MediaItem.RequestMetadata.Builder().setSearchQuery(query).build(),
                )
                .build()
            controller.setMediaItem(item)
            controller.prepare()
            controller.play()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }
}

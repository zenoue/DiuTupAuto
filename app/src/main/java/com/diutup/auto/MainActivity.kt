package com.diutup.auto

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** Phone-side screen: setup instructions + a search box that pushes queries to the car. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val input = EditText(this).apply {
            hint = getString(R.string.search_hint)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_GO
        }
        val send = Button(this).apply { text = getString(R.string.send_to_car) }

        fun submit() {
            val text = input.text.toString()
            if (text.isBlank()) return
            val connected = CarBridge.isConnected
            CarBridge.open(YouTubeUrls.fromUserInput(text))
            Toast.makeText(
                this,
                if (connected) R.string.sent else R.string.not_connected,
                Toast.LENGTH_SHORT,
            ).show()
        }
        send.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO) { submit(); true } else false
        }

        val installer = InstallerCheck.installer(this)
        val installerView = TextView(this).apply {
            textSize = 15f
            setPadding(pad, pad, pad, pad)
            if (installer == InstallerCheck.PLAY_STORE) {
                text = getString(R.string.installer_ok, installer)
                setBackgroundColor(0x3322AA22)
            } else {
                text = getString(R.string.installer_bad, installer ?: getString(R.string.installer_none))
                setBackgroundColor(0x44FF5500)
            }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.app_name)
                textSize = 24f
            })
            addView(installerView)
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.instructions)
                textSize = 15f
                setPadding(0, pad, 0, pad)
            })
            addView(input)
            addView(send)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }
}

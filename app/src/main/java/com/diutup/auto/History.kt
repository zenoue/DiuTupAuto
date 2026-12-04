package com.diutup.auto

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Recently played videos, newest first. */
class History(context: Context) {

    private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    @Synchronized
    fun list(): List<Video> {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Video(
                id = o.getString("id"),
                title = o.optString("title"),
                channel = o.optString("channel"),
                views = o.optLong("views", -1),
                durationSec = o.optLong("duration", -1),
            )
        }
    }

    @Synchronized
    fun add(video: Video) {
        val items = listOf(video) + list().filter { it.id != video.id }
        val arr = JSONArray()
        items.take(MAX).forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("channel", it.channel)
                    .put("views", it.views)
                    .put("duration", it.durationSec),
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object {
        const val KEY = "items"
        const val MAX = 50
    }
}

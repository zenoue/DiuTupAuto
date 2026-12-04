package com.diutup.auto

import android.net.Uri

object YouTubeUrls {
    const val HOME = "https://m.youtube.com/"

    fun search(query: String): String =
        "https://m.youtube.com/results?search_query=" + Uri.encode(query.trim())

    /** Accepts a pasted YouTube link or treats the text as a search query. */
    fun fromUserInput(text: String): String {
        val t = text.trim()
        return if (t.startsWith("http://") || t.startsWith("https://")) t else search(t)
    }
}

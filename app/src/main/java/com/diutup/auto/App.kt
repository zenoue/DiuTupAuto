package com.diutup.auto

import android.app.Application
import okhttp3.OkHttpClient

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        YouTubeRepo.init(NpDownloader(http))
    }

    companion object {
        /** Shared HTTP client (extractor, thumbnails, playback). */
        val http: OkHttpClient by lazy { NpDownloader.defaultClient() }
    }
}

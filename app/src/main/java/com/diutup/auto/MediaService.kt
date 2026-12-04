package com.diutup.auto

import android.media.MediaDescription
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.os.Bundle
import android.service.media.MediaBrowserService

/**
 * Minimal media source. Android Auto always lists media apps, so if this entry appears in the car
 * but the navigation (video) entry does not, the installer is not recorded as Google Play.
 */
class MediaService : MediaBrowserService() {

    private lateinit var session: MediaSession

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "DiuTupAuto").apply { isActive = true }
        sessionToken = session.sessionToken
    }

    override fun onDestroy() {
        session.release()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) =
        BrowserRoot(ROOT, null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        val hint = MediaBrowser.MediaItem(
            MediaDescription.Builder()
                .setMediaId("hint")
                .setTitle(getString(R.string.app_name))
                .setSubtitle(getString(R.string.media_hint))
                .build(),
            MediaBrowser.MediaItem.FLAG_PLAYABLE,
        )
        result.sendResult(if (parentId == ROOT) mutableListOf(hint) else mutableListOf())
    }

    private companion object {
        const val ROOT = "root"
    }
}

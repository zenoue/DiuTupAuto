package com.diutup.auto

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.StringRes
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Android Auto media source with a YouTube-like browse UI:
 * tabs Trang chủ / Khám phá / Đã xem, grid of video thumbnails, and search.
 * Picking a video plays its audio; the queue continues with the rest of that list.
 */
class PlaybackService : MediaLibraryService() {

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var history: History
    private val io: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(4))

    /** Last list each video was shown in, so a tap queues its neighbours too. */
    private val siblings = ConcurrentHashMap<String, List<Video>>()
    private val videos = ConcurrentHashMap<String, Video>()
    private val searchResults = ConcurrentHashMap<String, List<Video>>()
    private var retriedId: String? = null

    override fun onCreate() {
        super.onCreate()
        history = History(this)

        // "yt:<videoId>" URIs are resolved to real stream URLs lazily, on the loader thread.
        val http = OkHttpDataSource.Factory(App.http)
        val resolving = ResolvingDataSource.Factory(http) { spec ->
            if (spec.uri.scheme != SCHEME) return@Factory spec
            val id = spec.uri.schemeSpecificPart
            val stream = try {
                YouTubeRepo.resolve(id)
            } catch (e: Exception) {
                throw IOException("Cannot resolve $id", e)
            }
            spec.withUri(Uri.parse(stream.url)).withAdditionalHeaders(stream.headers)
        }

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolving))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(PlayerEvents())

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session.release()
        player.release()
        io.shutdownNow()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ Browse tree

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val extras = Bundle().apply {
                putBoolean(SEARCH_SUPPORTED, true)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
            }
            val root = folder(ROOT, getString(R.string.app_name))
            return Futures.immediateFuture(
                LibraryResult.ofItem(root, LibraryParams.Builder().setExtras(extras).build()),
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = when {
            parentId == ROOT -> ok(
                listOf(
                    folder(HOME, getString(R.string.tab_home)),
                    folder(EXPLORE, getString(R.string.tab_explore), childrenAreFolders = true),
                    folder(HISTORY, getString(R.string.tab_history)),
                ),
            )

            parentId == EXPLORE -> ok(CATEGORIES.map { (key, cat) -> folder(CAT_PREFIX + key, getString(cat.title)) })

            parentId == HOME -> loadVideos { YouTubeRepo.home() }

            parentId.startsWith(CAT_PREFIX) -> {
                val cat = CATEGORIES[parentId.removePrefix(CAT_PREFIX)]
                if (cat == null) ok(emptyList()) else loadVideos { YouTubeRepo.search(cat.query) }
            }

            parentId == HISTORY -> {
                val list = history.list()
                if (list.isEmpty()) ok(listOf(message(R.string.empty_history))) else ok(remember(list))
            }

            else -> ok(emptyList())
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val video = videos[mediaId.removePrefix(VIDEO_PREFIX)]
            return Futures.immediateFuture(
                if (video != null) LibraryResult.ofItem(playable(video), null)
                else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE),
            )
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = io.submit<LibraryResult<Void>> {
            val results = runCatching { YouTubeRepo.search(query) }
                .onFailure { Log.w(TAG, "search failed", it) }
                .getOrDefault(emptyList())
            searchResults[query] = results
            session.notifySearchResultChanged(browser, query, results.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val cached = searchResults[query]
            return if (cached != null) ok(remember(cached)) else loadVideos { YouTubeRepo.search(query) }
        }

        // ------------------------------------------------------------------ Playback requests

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val single = mediaItems.singleOrNull()
            if (single != null) {
                // Voice / phone search: "play <query>" arrives as an item with only a search query.
                val query = single.requestMetadata.searchQuery
                if (single.mediaId.isEmpty() && !query.isNullOrBlank()) {
                    return io.submit<MediaSession.MediaItemsWithStartPosition> {
                        val results = remember(YouTubeRepo.search(query))
                        MediaSession.MediaItemsWithStartPosition(results, 0, C.TIME_UNSET)
                    }
                }
                // A tap in the grid: queue the whole list, starting at the tapped video.
                val id = single.mediaId.removePrefix(VIDEO_PREFIX)
                val list = siblings[id]
                if (list != null) {
                    val index = list.indexOfFirst { it.id == id }.coerceAtLeast(0)
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(list.map(::playable), index, startPositionMs),
                    )
                }
            }
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(mediaItems.map(::toPlayable), startIndex, startPositionMs),
            )
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map(::toPlayable).toMutableList())
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.removePrefix(VIDEO_PREFIX) ?: return
            if (id != retriedId) retriedId = null
            videos[id]?.let { video -> io.execute { history.add(video) } }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "playback error", error)
            val id = player.currentMediaItem?.mediaId?.removePrefix(VIDEO_PREFIX)
            if (id != null && id != retriedId) {
                // Stream URLs can expire or be rejected once: re-resolve and retry.
                retriedId = id
                YouTubeRepo.invalidate(id)
                player.prepare()
                player.play()
            } else if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }
        }
    }

    // ------------------------------------------------------------------ Item builders

    private fun ok(items: List<MediaItem>): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        Futures.immediateFuture(LibraryResult.ofItemList(items, null))

    private fun loadVideos(fetch: () -> List<Video>): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        io.submit<LibraryResult<ImmutableList<MediaItem>>> {
            val items = try {
                remember(fetch()).ifEmpty { listOf(message(R.string.load_failed)) }
            } catch (e: Exception) {
                Log.w(TAG, "load failed", e)
                listOf(message(R.string.load_failed))
            }
            LibraryResult.ofItemList(items, null)
        }

    /** Records the list for queueing/lookup and converts it to playable items. */
    private fun remember(list: List<Video>): List<MediaItem> {
        list.forEach {
            videos[it.id] = it
            siblings[it.id] = list
        }
        return list.map(::playable)
    }

    private fun playable(video: Video): MediaItem {
        val subtitle = listOfNotNull(
            video.channel.takeIf { it.isNotBlank() },
            Formatting.views(video.views, getString(R.string.views_suffix)),
            Formatting.duration(video.durationSec),
        ).joinToString(" • ")
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setDisplayTitle(video.title)
            .setArtist(video.channel)
            .setSubtitle(subtitle)
            .setArtworkUri(ThumbProvider.uri(video.id))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
            .apply { if (video.durationSec > 0) setDurationMs(video.durationSec * 1000) }
            .build()
        return MediaItem.Builder()
            .setMediaId(VIDEO_PREFIX + video.id)
            .setUri("$SCHEME:${video.id}")
            .setMediaMetadata(metadata)
            .build()
    }

    private fun toPlayable(item: MediaItem): MediaItem {
        val id = item.mediaId.removePrefix(VIDEO_PREFIX)
        val video = videos[id] ?: return item
        return playable(video)
    }

    private fun folder(id: String, title: String, childrenAreFolders: Boolean = false): MediaItem {
        val extras = Bundle().apply {
            if (childrenAreFolders) {
                putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            }
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }

    private fun message(@StringRes text: Int): MediaItem =
        MediaItem.Builder()
            .setMediaId("msg:$text")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(getString(text))
                    .setIsBrowsable(false)
                    .setIsPlayable(false)
                    .build(),
            )
            .build()

    private data class Category(@StringRes val title: Int, val query: String)

    private companion object {
        const val TAG = "PlaybackService"
        const val SCHEME = "yt"
        const val SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"

        const val ROOT = "root"
        const val HOME = "home"
        const val EXPLORE = "explore"
        const val HISTORY = "history"
        const val CAT_PREFIX = "cat:"
        const val VIDEO_PREFIX = "v:"

        val CATEGORIES = linkedMapOf(
            "music" to Category(R.string.cat_music, "nhạc việt mới nhất"),
            "bolero" to Category(R.string.cat_bolero, "nhạc bolero"),
            "news" to Category(R.string.cat_news, "tin tức hôm nay"),
            "podcast" to Category(R.string.cat_podcast, "podcast tiếng việt"),
            "story" to Category(R.string.cat_story, "truyện audio"),
            "comedy" to Category(R.string.cat_comedy, "hài mới nhất"),
            "sport" to Category(R.string.cat_sport, "bóng đá highlights"),
            "gaming" to Category(R.string.cat_gaming, "game việt"),
        )
    }
}

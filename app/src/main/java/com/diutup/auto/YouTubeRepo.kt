package com.diutup.auto

import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.ConcurrentHashMap

/** A YouTube video as shown in the car's browse grid. */
data class Video(
    val id: String,
    val title: String,
    val channel: String,
    val views: Long,
    val durationSec: Long,
)

/** A resolved, directly playable audio URL plus the HTTP headers it must be fetched with. */
data class PlayableStream(val url: String, val headers: Map<String, String>)

/** Pure-JVM access to YouTube via NewPipeExtractor (no Android dependencies, testable on the JVM). */
object YouTubeRepo {

    private val yt get() = ServiceList.YouTube
    private val streamCache = ConcurrentHashMap<String, Pair<Long, PlayableStream>>()
    private const val STREAM_TTL_MS = 60 * 60 * 1000L

    @Volatile private var initialized = false

    fun init(downloader: NpDownloader = NpDownloader()) {
        if (initialized) return
        NewPipe.init(downloader, Localization("vi", "VN"), ContentCountry("VN"))
        initialized = true
    }

    fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    fun thumbnailUrl(id: String) = "https://i.ytimg.com/vi/$id/mqdefault.jpg"

    /** Trending-like feed: the service's default kiosk, falling back to a popular search. */
    fun home(): List<Video> {
        val fromKiosk = runCatching {
            val ex = yt.kioskList.defaultKioskExtractor
            ex.fetchPage()
            ex.initialPage.items.toVideos()
        }.getOrDefault(emptyList())
        return fromKiosk.ifEmpty { search("thịnh hành hôm nay") }
    }

    fun search(query: String): List<Video> {
        val handler = yt.searchQHFactory.fromQuery(query, listOf("videos"), "")
        return SearchInfo.getInfo(yt, handler).relatedItems.toVideos()
    }

    /** Picks the best progressive audio stream (m4a preferred) for [id]; cached for an hour. */
    fun resolve(id: String): PlayableStream {
        streamCache[id]?.let { (time, stream) ->
            if (System.currentTimeMillis() - time < STREAM_TTL_MS) return stream
        }
        val info = StreamInfo.getInfo(yt, watchUrl(id))
        val audio = info.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .sortedWith(
                compareByDescending<AudioStream> { it.format?.mimeType == "audio/mp4" }
                    .thenByDescending { it.averageBitrate },
            )
            .firstOrNull()
        val url = audio?.content
            ?: info.videoStreams.firstOrNull {
                !it.isVideoOnly && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl
            }?.content
            ?: error("No playable stream for $id")
        val stream = PlayableStream(url, headersFor(url))
        streamCache[id] = System.currentTimeMillis() to stream
        return stream
    }

    fun invalidate(id: String) {
        streamCache.remove(id)
    }

    private fun headersFor(url: String): Map<String, String> = when {
        YoutubeParsingHelper.isVisionOsStreamingUrl(url) ->
            mapOf("User-Agent" to YoutubeParsingHelper.getVisionOsUserAgent(null))
        else -> mapOf(
            "User-Agent" to NpDownloader.DESKTOP_UA,
            "Origin" to "https://www.youtube.com",
            "Referer" to "https://www.youtube.com/",
        )
    }

    private fun List<InfoItem>.toVideos(): List<Video> =
        filterIsInstance<StreamInfoItem>()
            .filter { it.streamType == StreamType.VIDEO_STREAM && !it.isShortFormContent }
            .mapNotNull { item ->
                val id = videoId(item.url) ?: return@mapNotNull null
                Video(
                    id = id,
                    title = item.name.orEmpty(),
                    channel = item.uploaderName.orEmpty(),
                    views = item.viewCount,
                    durationSec = item.duration,
                )
            }
            .distinctBy { it.id }

    private val ID_REGEX = Regex("""(?:v=|youtu\.be/|/shorts/)([A-Za-z0-9_-]{11})""")

    fun videoId(url: String?): String? = url?.let { ID_REGEX.find(it)?.groupValues?.get(1) }
}

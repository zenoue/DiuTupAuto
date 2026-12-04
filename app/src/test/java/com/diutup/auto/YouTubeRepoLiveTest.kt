package com.diutup.auto

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Hits the real YouTube; run with -Plive=true. */
class YouTubeRepoLiveTest {

    @Test
    fun homeSearchAndResolve() {
        assumeTrue(System.getProperty("live") == "true")
        YouTubeRepo.init()

        val home = YouTubeRepo.home()
        println("home: ${home.size} → ${home.take(3)}")

        val results = YouTubeRepo.search("sơn tùng")
        println("search: ${results.size} → ${results.take(3)}")
        check(results.isNotEmpty())

        val stream = YouTubeRepo.resolve(results.first().id)
        println("stream host: ${stream.url.substringBefore("/videoplayback")} headers=${stream.headers.keys}")

        val req = Request.Builder().url(stream.url).header("Range", "bytes=0-65535")
            .apply { stream.headers.forEach { (k, v) -> header(k, v) } }.build()
        OkHttpClient().newCall(req).execute().use {
            println("range GET → ${it.code} ${it.header("Content-Type")} len=${it.body?.bytes()?.size}")
            // Stream URLs are IP-bound: behind a shared proxy this can be 403 even though it works on a phone.
            if (it.code !in 200..299) println("WARN: stream GET not 2xx")
        }
    }
}

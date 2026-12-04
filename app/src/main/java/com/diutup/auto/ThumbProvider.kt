package com.diutup.auto

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException

/**
 * Serves content://com.diutup.auto.thumbs/<videoId> as the video's thumbnail.
 * Android Auto only loads browse artwork from content:// URIs. Only public YouTube
 * thumbnails are ever returned, and the id regex blocks path tricks.
 */
class ThumbProvider : ContentProvider() {

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment?.takeIf { ID.matches(it) }
            ?: throw FileNotFoundException(uri.toString())
        val dir = File(context!!.cacheDir, "thumbs").apply { mkdirs() }
        val file = File(dir, "$id.jpg")
        if (!file.exists()) {
            val tmp = File(dir, "$id.tmp")
            val req = Request.Builder().url(YouTubeRepo.thumbnailUrl(id)).build()
            App.http.newCall(req).execute().use { res ->
                val body = res.body
                if (!res.isSuccessful || body == null) throw FileNotFoundException("thumb $id: ${res.code}")
                tmp.outputStream().use { body.byteStream().copyTo(it) }
            }
            tmp.renameTo(file)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        private const val AUTHORITY = "com.diutup.auto.thumbs"
        private val ID = Regex("[A-Za-z0-9_-]{11}")

        fun uri(videoId: String): Uri = Uri.parse("content://$AUTHORITY/$videoId")
    }
}

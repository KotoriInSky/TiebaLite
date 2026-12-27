package com.huanchengfly.tieba.post.repository

import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.GuestApi
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Keeps the stickers on the phone, so that they are there at once and without a connection. */
internal class StickerStore(
    private val directory: () -> File,
    private val fetchUrls: suspend () -> List<String>,
    private val download: suspend (url: String) -> ByteArray,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val listFile get() = File(directory(), "list.txt")

    /** The addresses from the last time. */
    suspend fun savedUrls(): List<String> = withContext(Dispatchers.IO) {
        runCatchingExceptions { listFile.readLines().filter { it.isNotBlank() } }
            .getOrDefault(emptyList())
    }

    /** Asks for the current stickers if the saved ones are old. Null if there is nothing new. */
    suspend fun refreshedUrls(): List<String>? = withContext(Dispatchers.IO) {
        val age = now() - listFile.lastModified()
        if (age in 0 until MAX_AGE_MILLIS) return@withContext null
        val urls = fetchUrls()
            .map { it.replaceFirst("http://", "https://") }
            .filter { it.startsWith("https://") }
            .distinct()
        if (urls.isEmpty()) throw TiebaUnknownException
        listFile.replaceWith(urls.joinToString("\n").toByteArray())
        listFile.setLastModified(now())
        urls
    }

    suspend fun file(url: String): File = withContext(Dispatchers.IO) {
        val name = url.substringAfterLast('/').filter { it.isLetterOrDigit() || it == '.' }
        val file = File(directory(), "picture_$name")
        if (!file.exists()) file.replaceWith(download(url))
        file
    }

    /** A half written file never gets the real name. */
    private fun File.replaceWith(data: ByteArray) {
        val temporary = File.createTempFile("new", null, parentFile)
        try {
            temporary.writeBytes(data)
            if (!temporary.renameTo(this)) {
                delete()
                if (!temporary.renameTo(this)) throw IOException("Cannot write $name")
            }
        } finally {
            temporary.delete()
        }
    }

    private companion object {
        val MAX_AGE_MILLIS = TimeUnit.DAYS.toMillis(7)
    }
}

/** The stickers that the official app has for editing pictures. */
internal val TiebaStickers by lazy {
    val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
    StickerStore(
        directory = { File(App.INSTANCE.filesDir, "stickers").apply { mkdirs() } },
        fetchUrls = { GuestApi.stickers().data_?.pic_info.orEmpty() },
        download = { url ->
            client.newCall(Request.Builder().url(url).build()).execute().use {
                if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                it.body.bytes()
            }
        }
    )
}

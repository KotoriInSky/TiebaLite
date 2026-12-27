package com.huanchengfly.tieba.post.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class StickerStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var urls = listOf("http://host/a.jpg", "https://host/b.jpg")
    private var isOffline = false
    private var time = 1_700_000_000_000L
    private val downloads = mutableListOf<String>()

    private val store by lazy {
        StickerStore(
            directory = { folder.root },
            fetchUrls = { if (isOffline) throw IOException() else urls },
            download = {
                if (isOffline) throw IOException()
                downloads += it
                it.toByteArray()
            },
            now = { time }
        )
    }

    @Test
    fun theListIsKeptForAWeek() = runBlocking {
        val expected = listOf("https://host/a.jpg", "https://host/b.jpg")
        assertEquals(emptyList<String>(), store.savedUrls())
        assertEquals(expected, store.refreshedUrls())
        assertEquals(expected, store.savedUrls())
        time += 6 * 86_400_000L
        assertNull(store.refreshedUrls())
        time += 2 * 86_400_000L
        urls = listOf("https://host/c.jpg")
        assertEquals(urls, store.refreshedUrls())
        assertEquals(urls, store.savedUrls())
    }

    @Test
    fun failuresKeepWhatIsThere() {
        runBlocking { store.refreshedUrls() }
        time += 30 * 86_400_000L
        isOffline = true
        assertThrows(IOException::class.java) { runBlocking { store.refreshedUrls() } }
        isOffline = false
        urls = emptyList()
        assertThrows(Exception::class.java) { runBlocking { store.refreshedUrls() } }
        assertEquals(2, runBlocking { store.savedUrls() }.size)
    }

    @Test
    fun picturesAreDownloadedOnce() {
        val url = "https://host/path/a.jpg"
        isOffline = true
        assertThrows(IOException::class.java) { runBlocking { store.file(url) } }
        isOffline = false
        runBlocking {
            assertArrayEquals(url.toByteArray(), store.file(url).readBytes())
            isOffline = true
            assertArrayEquals(url.toByteArray(), store.file(url).readBytes())
        }
        assertEquals(listOf(url), downloads)
        // Nothing half finished is left over
        assertEquals(1, folder.root.list()?.size)
    }
}

package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.img.DailyImageCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The daily wall must survive flight mode after one Wi-Fi preload. */
class DailyImageCacheTest {

    /** Bigger than MIN_IMAGE_BYTES and carrying a real JPEG magic header. */
    private val fakeJpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()
    ) + ByteArray(4096) { 1 }

    private fun client(onRequest: () -> Unit = {}) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            onRequest()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(fakeJpeg.toResponseBody("image/jpeg".toMediaType()))
                .build()
        }
        .build()

    @Test
    fun keyIsStableAndUrlSpecific() {
        val url = "https://api.nga.gov/iiif/abc/full/!800,800/0/default.jpg"
        val key = DailyImageCache.key(url)
        assertEquals(key, DailyImageCache.key(url))
        assertEquals(48, key.length)
        assertTrue(key.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun meteredNetworkKeepsTheWallOfflineUntilWifiArrives() = runTest {
        val root = Files.createTempDirectory("daily-cache").toFile()
        try {
            var requests = 0
            val dir = File(root, "daily/v${DailyImageCache.CACHE_VERSION}")
            val cache = DailyImageCache(dir, client { requests++ }, this, Dispatchers.Unconfined)
            val url = "https://api.nga.gov/iiif/abc/full/!800,800/0/default.jpg"

            cache.warm(url)
            advanceUntilIdle()
            assertEquals("a metered link must not fetch", 0, requests)
            assertNull("no file may be written before Wi-Fi", cache.cached(url))

            cache.setMetered(false)
            advanceUntilIdle()
            assertEquals(1, requests)
            assertNotNull(cache.cached(url))
            assertTrue(
                "a cached daily frame must lead the candidate chain",
                cache.candidates(url).first() is File
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun diskFrameIsLargerThanTheGalleryTile() {
        // Daily is the one full-bleed picture; exhibitions stay at 640.
        assertTrue(DailyImageCache.CACHE_WIDTH > 640)
        assertTrue(DailyImageCache.FALLBACK_WIDTH >= DailyImageCache.CACHE_WIDTH)
    }
}

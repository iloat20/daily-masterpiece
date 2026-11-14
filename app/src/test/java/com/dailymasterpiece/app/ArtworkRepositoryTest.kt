package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.data.repo.ArtworkRepository
import com.dailymasterpiece.app.data.repo.Downloader
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.repo.QualitySource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeDownloader : Downloader {
    var lastUrl: String? = null
    var lastName: String? = null
    override suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit> {
        lastUrl = url; lastName = fileName; onProgress(1f)
        return Result.success(Unit)
    }
}

class FakeSettings(private val q: Quality) : QualitySource {
    override suspend fun current() = q
}

class ArtworkRepositoryTest {
    private fun painting(id: Int, url: String) =
        Painting(id, "t", "en", "a", "ae", "y", "m", "s", "mus", "d", "acc", "油画", "desc", url, 1, 1, 1)

    @Test
    fun downloadUsesOriginalByDefault() = runBlocking {
        val url = "https://upload.wikimedia.org/wikipedia/commons/x.jpg"
        val fake = FakeDownloader()
        val repo = ArtworkRepository(FakePaintings(listOf(painting(0, url))), FakeSettings(Quality.ORIGINAL), fake)
        repo.download(0) {}
        assertEquals(url, fake.lastUrl)
        assertTrue(fake.lastName!!.endsWith(".jpg"))
    }

    @Test
    fun downloadLargeUsesCdnThumbnail() = runBlocking {
        val url = "https://upload.wikimedia.org/wikipedia/commons/c/ce/Sample.jpg"
        val fake = FakeDownloader()
        val repo = ArtworkRepository(FakePaintings(listOf(painting(0, url))), FakeSettings(Quality.LARGE), fake)
        repo.download(0) {}
        // FilePath's Commons-site entry point is blocked on some networks;
        // downloads now go straight to the static CDN like on-screen images.
        assertTrue(fake.lastUrl!!.startsWith("https://upload.wikimedia.org/wikipedia/commons/thumb/c/ce/"))
        assertTrue(fake.lastUrl!!.contains("/2048px-"))
    }

    @Test
    fun downloadMissingPaintingFails() = runBlocking {
        val repo = ArtworkRepository(FakePaintings(emptyList()), FakeSettings(Quality.ORIGINAL), FakeDownloader())
        val result = repo.download(99) { }
        assertTrue(result.isFailure)
    }

    @Test
    fun downloadSanitizesFileName() = runBlocking {
        val url = "https://upload.wikimedia.org/wikipedia/commons/x.jpg"
        val fake = FakeDownloader()
        val p = painting(0, url).copy(title = "神奈川/冲浪:里*?")
        val repo = ArtworkRepository(FakePaintings(listOf(p)), FakeSettings(Quality.ORIGINAL), fake)
        repo.download(0) {}
        assertTrue(fake.lastName!!.endsWith(".jpg"))
        org.junit.Assert.assertFalse(fake.lastName!!.contains("/"))
        org.junit.Assert.assertFalse(fake.lastName!!.contains(":"))
        org.junit.Assert.assertFalse(fake.lastName!!.contains("*"))
    }
}

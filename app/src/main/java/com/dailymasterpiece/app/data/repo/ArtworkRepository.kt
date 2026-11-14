package com.dailymasterpiece.app.data.repo

import com.dailymasterpiece.app.data.img.CommonsImage
import kotlinx.coroutines.flow.first

interface QualitySource {
    suspend fun current(): Quality
}

interface Downloader {
    suspend fun save(url: String, fileName: String, onProgress: (Float) -> Unit): Result<Unit>
}

class FlowQualitySource(private val settings: SettingsRepository) : QualitySource {
    override suspend fun current(): Quality = settings.qualityFlow.first()
}

class ArtworkRepository(
    private val paintings: PaintingSource,
    private val quality: QualitySource,
    private val downloader: Downloader
) {
    suspend fun download(id: Int, onProgress: (Float) -> Unit): Result<Unit> {
        val p = paintings.byId(id) ?: return Result.failure(IllegalArgumentException("no painting $id"))
        val url = CommonsImage.downloadUrl(p.commonsUrl, quality.current())
        return downloader.save(url, safeFileName(p.title), onProgress)
    }

    // Titles are user-visible Chinese text and may contain path separators or
    // characters MediaStore rejects; keep the extension and a readable stem.
    private fun safeFileName(title: String): String {
        val stem = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().ifBlank { "artwork" }
        return "$stem.jpg"
    }
}

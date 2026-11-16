package com.dailymasterpiece.app.data.download

/**
 * Writes a card that already exists as JPEG bytes into the user's gallery.
 *
 * Separate from [Downloader] because nothing is fetched: the share card is
 * drawn in memory, and only the MediaStore insert is shared with the artwork
 * download.
 */
interface CardSaver {
    suspend fun saveJpeg(bytes: ByteArray, fileName: String): Result<Unit>
}

/**
 * Titles are display text and may carry path separators or characters
 * MediaStore rejects; the file keeps a readable stem and the .jpg suffix.
 */
fun cardFileName(title: String): String {
    val stem = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().ifBlank { "画作" }
    return "每日一画-$stem.jpg"
}

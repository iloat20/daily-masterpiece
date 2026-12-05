package com.dailymasterpiece.app.data.download
interface CardSaver {
    suspend fun saveJpeg(bytes: ByteArray, fileName: String): Result<Unit> }
private val ILLEGAL_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
/** One title sanitizer for the gallery, the share card and the explore download. */
fun safeFileStem(title: String, fallback: String): String =
    title.replace(ILLEGAL_FILE_CHARS, "_").trim().ifBlank { fallback }
fun cardFileName(title: String): String = "每日一画-${safeFileStem(title, "画作")}.jpg"

package com.dailymasterpiece.app.data.content
import android.content.Context
import androidx.core.content.edit
import java.io.File
/**
 * Where a downloaded year lives. Files are written to siblings and renamed, so a
 * kill mid-write leaves the previous year intact and the digest check still
 * matches it. Nothing here is backed up: the bundle ships inside the APK.
 */
class ContentStore(context: Context) {
    private val dir = File(context.filesDir, DIR)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun installedVersion(): Long = prefs.getLong(KEY_VERSION, 0)
    fun lastCheck(): Long = prefs.getLong(KEY_CHECK, 0)
    fun markChecked(at: Long) = prefs.edit { putLong(KEY_CHECK, at) }
    fun paintingsText(): String? = read("paintings.json")
    fun poemsText(): String? = read("poems.json")
    fun exhibitionsText(): String? = read("exhibitions.json")
    fun install(manifest: ContentManifest, paintings: ByteArray, poems: ByteArray, exhibitions: ByteArray) {
        if (manifest.version <= installedVersion()) return
        dir.mkdirs()
        write("paintings.json", paintings)
        write("poems.json", poems)
        write("exhibitions.json", exhibitions)
        prefs.edit { putLong(KEY_VERSION, manifest.version) }
    }
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        prefs.edit { remove(KEY_VERSION) }
    }
    private fun read(name: String): String? {
        if (installedVersion() <= 0) return null
        val f = File(dir, name)
        return runCatching { if (f.isFile) f.readText() else null }.getOrNull()?.takeIf { it.isNotBlank() }
    }
    private fun write(name: String, bytes: ByteArray) {
        val target = File(dir, name)
        val temp = File(dir, "$name.tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "cannot replace $name" }
        }
    }
    private companion object {
        const val DIR = "content"
        const val PREFS = "content_meta"
        const val KEY_VERSION = "version"
        const val KEY_CHECK = "checked_at"
    }
}

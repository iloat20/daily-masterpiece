package com.dailymasterpiece.app.data.content
import android.content.Context
import androidx.core.content.edit
import com.dailymasterpiece.app.domain.EditionIds
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
/**
 * Where downloaded years live. Each year keeps its own folder and is written to
 * siblings then renamed, so a kill mid-write leaves the previous bundle intact
 * and the digest check still matches it. Years are never deleted: a favourite
 * from 2026 must still resolve to its painting after 2027 arrives.
 */
class ContentStore(context: Context) {
    private val dir = File(context.filesDir, DIR)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val flagJson = Json { ignoreUnknownKeys = true }
    private val flagMap = MapSerializer(String.serializer(), String.serializer())
    /** Manifest version of the last successful check; gates repeated checks. */
    fun installedVersion(): Long = prefs.getLong(KEY_VERSION, 0)
    fun lastCheck(): Long = prefs.getLong(KEY_CHECK, 0)
    fun markChecked(at: Long) = prefs.edit { putLong(KEY_CHECK, at) }
    fun installedYears(): Set<Int> =
        prefs.getStringSet(KEY_YEARS, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
    fun installedVersion(year: Int): Long = prefs.getLong(versionKey(year), 0L)
    /** `year -> installed version`, the input of [EditionInstallPlan]. */
    fun installedVersions(): Map<Int, Long> = installedYears().associateWith { installedVersion(it) }
    fun paintingsText(year: Int): String? = read(editionFile(year, "paintings.json"))
    fun poemsText(year: Int): String? = read(editionFile(year, "poems.json"))
    /** 不带年份的老调用：最新装进来的那一年。 */
    fun paintingsText(): String? = paintingsText(newestYear() ?: EditionIds.BASE_YEAR)
    fun poemsText(): String? = poemsText(newestYear() ?: EditionIds.BASE_YEAR)
    fun exhibitionsText(): String? = read(File(dir, "exhibitions.json"))
    private fun newestYear(): Int? = installedYears().maxOrNull()
    fun installEdition(edition: ContentEdition, paintings: ByteArray, poems: ByteArray) {
        val yearDir = File(dir, "editions/${edition.year}")
        yearDir.mkdirs()
        write(File(yearDir, "paintings.json"), paintings)
        write(File(yearDir, "poems.json"), poems)
        val years = installedYears() + edition.year
        prefs.edit {
            putStringSet(KEY_YEARS, years.map { it.toString() }.toSet())
            putLong(versionKey(edition.year), edition.version)
        }
    }
    /** 特展与开关是全局的，不分年份；清单版本等所有年份装完再记。 */
    fun installExhibitions(manifest: ContentManifest, exhibitions: ByteArray) {
        dir.mkdirs()
        write(File(dir, "exhibitions.json"), exhibitions)
        prefs.edit {
            putString(KEY_FLAGS, flagJson.encodeToString(flagMap, manifest.flags))
        }
    }
    /**
     * 只有当年份都落盘后才抬高清单版本。否则一次下载失败会被记成「已是最新」，
     * 新的一年要等到下一份清单才可能到达。
     */
    fun markManifestVersion(version: Long) = prefs.edit { putLong(KEY_VERSION, version) }
    /** 旧三件套路径：把它当作 2026 那一版的一次安装，仍供老内容仓库使用。 */
    fun install(manifest: ContentManifest, paintings: ByteArray, poems: ByteArray, exhibitions: ByteArray) {
        if (manifest.version <= installedVersion()) return
        installEdition(
            ContentEdition(EditionIds.BASE_YEAR, manifest.version, manifest.paintings, manifest.poems),
            paintings,
            poems
        )
        installExhibitions(manifest, exhibitions)
        markManifestVersion(manifest.version)
    }
    /** 最近一次安装的远端开关；没有内容或清单没写时为空表。 */
    fun flags(): Map<String, String> {
        val raw = prefs.getString(KEY_FLAGS, null) ?: return emptyMap()
        return runCatching { flagJson.decodeFromString(flagMap, raw) }.getOrDefault(emptyMap())
    }
    fun clear() {
        val years = installedYears()
        dir.deleteRecursively()
        prefs.edit {
            remove(KEY_VERSION)
            remove(KEY_FLAGS)
            remove(KEY_YEARS)
            years.forEach { remove(versionKey(it)) }
        }
    }
    private fun editionFile(year: Int, name: String) = File(dir, "editions/$year/$name")
    private fun read(file: File): String? =
        runCatching { if (file.isFile) file.readText() else null }.getOrNull()?.takeIf { it.isNotBlank() }
    private fun write(target: File, bytes: ByteArray) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "cannot replace ${target.name}" }
        }
    }
    private fun versionKey(year: Int) = "$KEY_VERSION_PREFIX$year"
    private companion object {
        const val DIR = "content"
        const val PREFS = "content_meta"
        const val KEY_VERSION = "version"
        const val KEY_VERSION_PREFIX = "version_"
        const val KEY_YEARS = "years"
        const val KEY_FLAGS = "flags"
        const val KEY_CHECK = "checked_at"
    }
}

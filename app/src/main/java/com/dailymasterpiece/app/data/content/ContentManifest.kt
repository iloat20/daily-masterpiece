package com.dailymasterpiece.app.data.content
import kotlinx.serialization.Serializable
import com.dailymasterpiece.app.domain.EditionIds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.MessageDigest
/**
 * The app can refresh its yearly content without a new APK: a small manifest
 * names three payloads (daily paintings, daily poems, monthly exhibitions) and
 * the checksum of each. Everything lives in one content branch of the repo and
 * is served as plain JSON over HTTPS, so the phone only needs a GET.
 */
@Serializable
data class ContentPart(
    val url: String = "",
    val sha256: String,
    val bytes: Long = 0,
    /**
     * Name of the payload inside the published folder. Kept separate from [url]
     * so a mirror can serve the same year: whichever host answered the manifest
     * also serves the three files, which matters where one CDN is unreachable.
     */
    val path: String = ""
) { val fileName: String get() = path.ifBlank { url.substringAfterLast('/') } }
/**
 * One year's daily bundle. The year is explicit rather than inferred from the
 * URL so a renamed folder cannot silently re-label a year's paintings.
 */
@Serializable
data class ContentEdition(
    val year: Int,
    val version: Long,
    val paintings: ContentPart,
    val poems: ContentPart
)
@Serializable
data class ContentManifest(
    val version: Long,
    val generated: String = "",
    val paintings: ContentPart,
    val poems: ContentPart,
    val exhibitions: ContentPart,
    /**
     * 每年一册。缺省为空时仍按旧的三件套走，让老客户端与老内容仓库继续可用。
     */
    val editions: List<ContentEdition> = emptyList(),
    /**
     * 远端灰度开关：发布方改一个键就能关掉某条行为，不必等发版。
     * 只认文档里列过的键（见 [ContentFlags]），未知键忽略。
     */
    val flags: Map<String, String> = emptyMap()
)
/**
 * Pure validation so it can be tested without Android. A payload either matches
 * the shape the repositories expect or it is refused whole — a half-written
 * year would break the calendar silently, which is worse than staying on last
 * year's bundle.
 */
object ContentRules {
    private val json = Json { ignoreUnknownKeys = true }
    const val VERSION_FLOOR = 1_000_000_000_000L
    fun parseManifest(text: String): ContentManifest? = runCatching {
        json.decodeFromString(ContentManifest.serializer(), text).takeIf { it.isSane() }
    }.getOrNull()
    private fun ContentManifest.isSane(): Boolean =
        version in VERSION_FLOOR..99_999_999_999_999L &&
            listOf(paintings, poems, exhibitions).all { it.isSane() } &&
            editions.map { it.year }.distinct().size == editions.size &&
            editions.all { it.isSane() }
    private fun ContentEdition.isSane(): Boolean =
        year >= EditionIds.BASE_YEAR &&
            version in VERSION_FLOOR..99_999_999_999_999L &&
            paintings.isSane() && poems.isSane()
    private fun ContentPart.isSane(): Boolean =
        sha256.length == 64 && sha256.all { it.isDigit() || it in 'a'..'f' } &&
            (url.startsWith("https://") || path.isNotBlank())
    /** 365 rows plus leap-day slack; each row must carry what the screens read. */
    fun checkPaintings(text: String, expected: Int? = null): Boolean = runCatching {
        val rows = json.parseToJsonElement(text).jsonArray
        val ok = rows.size >= 330 && (expected == null || rows.size == expected)
        ok && rows.all { row ->
            val o = row.jsonObject
            o["id"]?.jsonPrimitive?.intOrNull != null &&
                o["title"]?.jsonPrimitive?.content?.isNotBlank() == true &&
                o["image"]?.jsonPrimitive?.content?.startsWith("https://") == true
        }
    }.getOrDefault(false)
    /** A poem may be empty on a few rows but the indices must line up 1:1. */
    fun checkPoems(text: String, expected: Int? = null): Boolean = runCatching {
        val rows = json.parseToJsonElement(text).jsonArray
        val ok = rows.size >= 330 && (expected == null || rows.size == expected)
        ok && rows.all { it.jsonObject["id"]?.jsonPrimitive?.intOrNull != null }
    }.getOrDefault(false)
    /** Twelve rooms, one per month, each with a title and at least eight works. */
    fun checkExhibitions(text: String): Boolean = runCatching {
        val rows = json.parseToJsonElement(text).jsonArray
        rows.size == 12 && rows.map { it.jsonObject.monthOf() }.toSet() == (1..12).toSet() &&
            rows.all { room ->
                val o = room.jsonObject
                o["title"]?.jsonPrimitive?.content?.contains("：") == true &&
                    o["credit"]?.jsonPrimitive?.content?.isNotBlank() == true &&
                    (o["works"] as? JsonArray)?.size ?: 0 >= 8 &&
                    (o["works"]!!.jsonArray).all {
                        it.jsonObject["image"]?.jsonPrimitive?.content?.startsWith("https://") == true
                    }
            }
    }.getOrDefault(false)
    private fun JsonObject.monthOf(): Int =
        this["month"]?.jsonPrimitive?.intOrNull ?: (this["month"]?.jsonPrimitive?.longOrNull?.toInt() ?: -1)
    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

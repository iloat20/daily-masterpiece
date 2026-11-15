package com.dailymasterpiece.app.data.repo

import android.util.Log
import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.db.ExploreDao
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import com.dailymasterpiece.app.data.net.DpmApi
import com.dailymasterpiece.app.data.net.DpmQuery
import com.dailymasterpiece.app.data.net.DpmRow
import com.dailymasterpiece.app.data.net.GettyApi
import com.dailymasterpiece.app.data.net.GettyRecord
import com.dailymasterpiece.app.data.net.MetApi
import com.dailymasterpiece.app.data.net.MetObject
import com.dailymasterpiece.app.data.net.MiaApi
import com.dailymasterpiece.app.data.net.MiaObject
import com.dailymasterpiece.app.data.net.TretyakovApi
import com.dailymasterpiece.app.data.net.TretyakovItem
import com.dailymasterpiece.app.data.net.LuxApi
import com.dailymasterpiece.app.data.net.LuxObject
import com.dailymasterpiece.app.data.net.RijksApi
import com.dailymasterpiece.app.data.net.SmkApi
import com.dailymasterpiece.app.data.net.SmkItem
import com.dailymasterpiece.app.data.net.SiRow
import com.dailymasterpiece.app.data.net.SiText
import com.dailymasterpiece.app.data.net.SmithsonianApi
import com.dailymasterpiece.app.data.net.VaApi
import com.dailymasterpiece.app.data.net.VaRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.random.Random

data class ExploreItem(
    val id: String,
    val title: String,
    val artist: String,
    val imageUrl: String,
    val printUrl: String,
    val category: String
)

/**
 * Result of a browse/search call.
 * [degraded] means the network path failed (or returned nothing) and the list
 * comes from the offline cache instead.
 */
data class ExploreResult(
    val items: List<ExploreItem>,
    val degraded: Boolean = false
)

object ExploreFilter {
    fun apply(items: List<ExploreItem>, category: String, query: String): List<ExploreItem> {
        val q = query.trim().lowercase()
        return items.filter {
            (category == "全部" || it.category == category) &&
                (q.isEmpty() || (it.title + " " + it.artist + " " + it.category).lowercase().contains(q))
        }
    }
}

// Classify by the artwork's `type` (what the query filters on). Department is
// only a fallback for responses without `type`; "Chinese" is the sole signal
// for 中国画 — Japanese/Asian works used to be mislabelled as Chinese paintings.
// Cleveland sends singular forms ("Painting"), Mia plural ones ("Paintings").
private fun classify(type: String, department: String): String = when {
    department.contains("Chinese", true) -> "中国画"
    type.equals("Painting", true) || type.equals("Paintings", true) -> "油画"
    type.equals("Print", true) || type.equals("Prints", true) ||
        type.equals("Drawing", true) || type.equals("Drawings", true) -> "版画"
    department.contains("Painting", true) -> "油画"
    department.contains("Print", true) || department.contains("Drawing", true) ||
        department.contains("Photograph", true) || department.contains("Textile", true) -> "版画"
    else -> "其他"
}

// Met departments cover both Chinese and Japanese works, so they are grouped
// as 其他 rather than being mislabelled 中国画 (same policy as `classify`).
private fun classifyMet(department: String): String = when {
    department.contains("Drawings", true) || department.contains("Prints", true) -> "版画"
    department.contains("Paintings", true) -> "油画"
    else -> "其他"
}

private fun hasWebImage(a: ClevelandArtwork): Boolean = !a.images?.web?.url.isNullOrBlank()

private fun ClevelandArtwork.toItem(): ExploreItem {
    val web = images?.web?.url.orEmpty()
    val print = images?.print?.url?.takeIf { it.isNotBlank() } ?: web
    val artist = creators.firstOrNull { it.description.isNotBlank() }?.description ?: ""
    return ExploreItem(
        id = id.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artist,
        imageUrl = web,
        printUrl = print,
        category = classify(type, department)
    )
}

// ---------------------------------------------------------------------------
// V&A (api.vam.ac.uk) — the only source that returns its IIIF image id inline.
// ---------------------------------------------------------------------------
private fun classifyVa(type: String, place: String): String {
    if (place.contains("China", true)) return "中国画"
    if (place.contains("Japan", true)) return "日本画"
    val t = type.lowercase()
    return when {
        t.contains("painting") -> "油画"
        t.contains("print") || t.contains("drawing") || t.contains("etching") ||
            t.contains("engraving") || t.contains("watercolo") || t.contains("poster") ||
            t.contains("illustration") || t.contains("lithograph") || t.contains("woodcut") -> "版画"
        else -> "其他"
    }
}

private fun VaRecord.toItem(): ExploreItem? {
    if (imageId.isBlank()) return null
    val base = "https://framemark.vam.ac.uk/collections/$imageId/full"
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_VA}-$systemNumber",
        title = title.ifBlank { "Untitled" },
        artist = maker?.name.orEmpty(),
        imageUrl = "$base/!800,800/0/default.jpg",
        printUrl = "$base/!2400,2400/0/default.jpg",
        category = classifyVa(objectType, place)
    )
}

// ---------------------------------------------------------------------------
// Rijksmuseum (data.rijksmuseum.nl) — Linked Art, browse-only.
// ---------------------------------------------------------------------------
private fun JsonObject.arr(name: String): List<JsonElement> = (this[name] as? JsonArray)?.toList() ?: emptyList()

private fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

/** Linked Art values are sometimes a string, a list, or {content|_label}. */
private fun rijksText(el: JsonElement?): String = when (el) {
    null -> ""
    is JsonPrimitive -> el.contentOrNull ?: ""
    is JsonArray -> el.firstNotNullOfOrNull { rijksText(it).takeIf(String::isNotBlank) } ?: ""
    is JsonObject -> el.str("content") ?: el.str("_label") ?: ""
    // JsonElement's only remaining subclass is JsonNull, which the exhaustive
    // `when` already routes to the empty string (Kotlin 2.4 flags a redundant else).
}

private fun rijksImage(root: JsonObject): String =
    root.arr("subject_of")
        .flatMap { (it as? JsonObject)?.arr("digitally_carried_by") ?: emptyList() }
        .flatMap { (it as? JsonObject)?.arr("access_point") ?: emptyList() }
        .mapNotNull { (it as? JsonObject)?.str("id") }
        .firstOrNull { it.contains("iiif.micr.io") }
        ?: ""

// `access_point.id` is either the bare IIIF service ("…/mPymb") or a full
// image URL ("…/mPymb/full/max/0/default.jpg"); both must yield a sized URL.
private val IIIF_SIZE_RE = Regex("""/full/[^/]+/""")

private fun rijksSized(id: String, size: String): String =
    if (id.contains("/full/")) {
        id.replace(IIIF_SIZE_RE, "/full/$size/")
    } else {
        "$id/full/$size/0/default.jpg"
    }

private fun rijksTitle(root: JsonObject): String =
    root.arr("identified_by")
        .mapNotNull { it as? JsonObject }
        .firstOrNull { it.str("type") == "Name" }
        ?.let { rijksText(it["content"]) }
        ?.takeIf { it.isNotBlank() }
        ?: ""

private fun rijksArtist(root: JsonObject): String {
    val parts = (root["produced_by"] as? JsonObject)?.arr("part") ?: emptyList()
    val persons = parts.mapNotNull { it as? JsonObject }.flatMap { p ->
        p.arr("carried_out_by") +
            p.arr("assigned_by").flatMap { (it as? JsonObject)?.arr("assigned") ?: emptyList() }
    }.mapNotNull { it as? JsonObject }.filter { it.str("type") == "Person" }

    for (p in persons) {
        when (val n = p["notation"]) {
            is JsonArray -> {
                val en = n.mapNotNull { it as? JsonObject }
                    .firstOrNull { it.str("@language") == "en" }?.str("@value")
                if (!en.isNullOrBlank()) return en
                val any = n.mapNotNull { (it as? JsonObject)?.str("@value") }.firstOrNull { it.isNotBlank() }
                if (!any.isNullOrBlank()) return any
            }
            is JsonPrimitive -> {
                val s = n.contentOrNull?.trim()
                if (!s.isNullOrBlank()) return s
            }
            else -> Unit
        }
    }
    return ""
}

private fun rijksYear(root: JsonObject): String {
    val produced = root["produced_by"] as? JsonObject ?: return ""
    val ts = ((produced.arr("part").firstOrNull() as? JsonObject)?.get("timespan") as? JsonObject)
        ?: (produced["timespan"] as? JsonObject) ?: return ""
    val raw = ts.str("begin_of_the_begin") ?: ts.str("end_of_the_end") ?: return ""
    return raw.take(4)
}

private fun rijksAccession(root: JsonObject): String =
    root.arr("identified_by").mapNotNull { it as? JsonObject }
        .firstOrNull { it["classified_as"]?.toString()?.contains("object number") == true }
        ?.let { rijksText(it["content"]) }
        ?: ""

// ---------------------------------------------------------------------------
// Getty — search hits carry no image URL; the IIIF id lives in the manifest.
// ---------------------------------------------------------------------------
private val GETTY_IMAGE_RE = Regex("""media\.getty\.edu/iiif/image/([0-9a-fA-F-]{8,})""")

private fun gettyStrings(el: JsonElement?): List<String> =
    (el as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

private fun gettyMeta(root: JsonElement, needle: String): String {
    val md = (root as? JsonObject)?.get("metadata") as? JsonArray ?: return ""
    for (entry in md) {
        val o = entry as? JsonObject ?: continue
        val label = gettyStrings((o["label"] as? JsonObject)?.get("en")).joinToString(" ")
        if (label.contains(needle, true)) {
            return gettyStrings((o["value"] as? JsonObject)?.get("en")).joinToString(" ")
        }
    }
    return ""
}

private fun classifyGetty(objectType: String, material: String): String {
    val s = "$objectType $material".lowercase()
    return when {
        s.contains("painting") || s.contains("oil") || s.contains("canvas") ||
            s.contains("tempera") || s.contains("watercolo") -> "油画"
        s.contains("print") || s.contains("drawing") || s.contains("etching") -> "版画"
        else -> "其他"
    }
}

private fun GettyRecord.toItem(imageId: String, category: String): ExploreItem {
    val artist = producers.firstOrNull { p -> p.role.any { it.equals("Artist", true) } }?.primary_name
        ?: producers.firstOrNull()?.primary_name.orEmpty()
    val base = "https://media.getty.edu/iiif/image/$imageId/full"
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_GETTY}-${object_number.ifBlank { accession_number }}",
        title = primary_name.ifBlank { "Untitled" },
        artist = artist,
        imageUrl = "$base/!800,800/0/default.jpg",
        printUrl = "$base/!2400,2400/0/default.jpg",
        category = category
    )
}

// ---------------------------------------------------------------------------
// SMK (Denmark) — anonymous API with real keyword search.
// ---------------------------------------------------------------------------
private fun classifySmk(names: List<String>): String {
    val s = names.joinToString(" ").lowercase()
    return when {
        s.contains("maleri") || s.contains("akvarel") -> "油画"
        s.contains("grafik") || s.contains("radering") || s.contains("tegning") ||
            s.contains("træsnit") || s.contains("litografi") || s.contains("stik") -> "版画"
        else -> "其他"
    }
}

private fun SmkItem.toItem(): ExploreItem? {
    if (imageIiifId.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_SMK}-$objectNumber",
        title = titles.firstOrNull()?.title.orEmpty().ifBlank { "Untitled" },
        artist = artist.firstOrNull().orEmpty(),
        imageUrl = "$imageIiifId/full/!800,800/0/default.jpg",
        printUrl = "$imageIiifId/full/!2400,2400/0/default.jpg",
        category = classifySmk(objectNames.map { it.name })
    )
}

// ---------------------------------------------------------------------------
// 故宫博物院 数字文物库 — Chinese paintings, no maker field in the list API.
// ---------------------------------------------------------------------------
private val HTML_TAG_RE = Regex("<[^>]*>")

/**
 * `name` carries the search highlight (`<span style="color:#e5ba87">…`), so the
 * clean `suggestName` is preferred; older records only fill `name`.
 */
private fun DpmRow.toItem(): ExploreItem? {
    if (hasImage != "1" || centerImage.isBlank()) return null
    val cleanTitle = suggestName.ifBlank { name.replace(HTML_TAG_RE, "") }.trim()
    if (cleanTitle.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_DPM}-$uuid",
        title = cleanTitle,
        // The collection API exposes no maker; the title usually names the
        // painter ("郎世宁狮子玉轴"), so an empty artist beats a wrong "佚名".
        artist = "",
        imageUrl = "$centerImage?imageMogr2/thumbnail/800x/format/jpg",
        printUrl = centerImage,
        category = "中国画"
    )
}

// ---------------------------------------------------------------------------
// Smithsonian Open Access (EDAN) — 19 museums behind one endpoint, CC0 images.
// ---------------------------------------------------------------------------
/**
 * The endpoint silently ignores `fq` — `q=monet&fq=unit_code:SAAM` still came
 * back with Smithsonian Libraries records — so every restriction has to live
 * inside `q`. Only the three art museums are asked for: the other units index
 * archives, oral histories and natural-history specimens under the same query
 * language, and `object_type` alone still returns 10k "paintings" from them.
 */
internal const val SI_PAINTING_QUERY =
    "(unit_code:SAAM OR unit_code:NPG OR unit_code:HMSG) AND " +
        "online_media_type:Images AND object_type:Paintings"

/** Lucene reserves these; a typed `(monet)` must not become a syntax error. */
private val SI_RESERVED_RE = Regex("""[+\-&|!(){}\[\]^"~*?:\\/]""")
private val SI_WHITESPACE_RE = Regex("\\s+")

internal fun siQuery(raw: String): String {
    val cleaned = SI_RESERVED_RE.replace(raw, " ").replace(SI_WHITESPACE_RE, " ").trim()
    if (cleaned.isBlank()) return SI_PAINTING_QUERY
    return "$cleaned AND $SI_PAINTING_QUERY"
}

/** `freetext.name` reads "Alphonse Jongers, born Mezieres, France 1872-died …". */
private fun siArtist(names: List<SiText>): String {
    val artist = names.firstOrNull { it.label.equals("Artist", true) }?.content?.trim().orEmpty()
    if (artist.isBlank() || artist.startsWith("Unidentified", true)) return ""
    return artist.substringBefore(", born").trim()
}

private fun siCategory(medium: String): String = when {
    medium.contains("oil", true) -> "油画"
    medium.contains("print", true) -> "版画"
    else -> "其他"
}

private fun SiRow.toItem(): ExploreItem? {
    val dnr = content.descriptiveNonRepeating ?: return null
    val media = dnr.onlineMedia?.media?.firstOrNull { it.content.isNotBlank() } ?: return null
    val medium = content.freetext?.physicalDescription
        ?.firstOrNull { it.label.equals("Medium", true) }?.content.orEmpty()
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_SI}-${dnr.recordId.ifBlank { id }}",
        title = title.replace(HTML_TAG_RE, "").trim().ifBlank { "Untitled" },
        artist = siArtist(content.freetext?.name.orEmpty()),
        imageUrl = media.content,
        printUrl = media.content,
        category = siCategory(medium)
    )
}

// ---------------------------------------------------------------------------
// Minneapolis Institute of Art (Mia) — anonymous Elasticsearch wrapper, CC0.
// ---------------------------------------------------------------------------
/**
 * The search response carries no image link: the URL is assembled from
 * `Cache_Location` (`010000\400\30\10436`) and `Primary_RenditionNumber`
 * (`mia_4000303.jpg`) into `img.artsmia.org/web_objects_cache/{cache}/{stem}_{size}.jpg`.
 * Two sizes exist: `_400.jpg` (grid) and `_full.jpg` (largest available).
 */
private fun miaImage(obj: MiaObject, size: String): String {
    val cache = obj.cacheLocation.replace('\\', '/')
    val stem = obj.primaryRendition.removeSuffix(".jpg")
    if (cache.isBlank() || stem.isBlank()) return ""
    return "https://img.artsmia.org/web_objects_cache/$cache/${stem}_$size.jpg"
}

/** The endpoint mixes licensed works into every query; CC0-with-image only. */
private val MiaObject.isUsable: Boolean
    get() = publicAccess == 1 && image == "valid" &&
        rightsType == "Public Domain" && title.isNotBlank()

private fun MiaObject.toItem(): ExploreItem? {
    val thumb = miaImage(this, "400")
    val full = miaImage(this, "full")
    if (thumb.isBlank() || full.isBlank()) return null
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_MIA}-$id",
        title = title,
        artist = artist.trim(),
        imageUrl = thumb,
        printUrl = full,
        category = classify(classification, department)
    )
}

/**
 * The query is a path segment, so it must survive URL encoding: keep letters,
 * digits and spaces, then encode spaces manually (%20).
 */
internal fun miaQuery(raw: String): String =
    raw.filter { it.isLetterOrDigit() || it.isWhitespace() }.trim()
        .replace(Regex("\\s+"), "%20")

// ---------------------------------------------------------------------------
// Tretyakov Gallery (my.tretyakov.ru) — unofficial API, English subset,
// browse-only (its `q`/`author` params are stored but never applied).
// ---------------------------------------------------------------------------
/** Style English names ("Genre Art", "Graphic Art"…) stand in for a medium
 *  field the list API does not carry; empty styles are sculpture/photo frames. */
private fun classifyTretyakov(styles: List<String>): String {
    val s = styles.joinToString(" ").lowercase()
    return when {
        s.contains("graphic") || s.contains("print") || s.contains("drawing") -> "版画"
        s.isBlank() -> "其他"
        else -> "油画"
    }
}

private fun TretyakovItem.toItem(): ExploreItem? {
    if (name.isBlank() || author.isEmpty()) return null
    val thumb = pictureThumb.firstOrNull() ?: picture.firstOrNull() ?: return null
    val full = pictureBig.firstOrNull() ?: picture.firstOrNull() ?: thumb
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_TRETYAKOV}-$id",
        title = name,
        artist = author.first().name,
        imageUrl = thumb,
        printUrl = full,
        category = classifyTretyakov(style.map { it.propertyNameEnValue })
    )
}

// ---------------------------------------------------------------------------
// Yale Lux (ycba + yuag) — Linked Art catalogue; pixels and rights in manifests
// ---------------------------------------------------------------------------
/** The IIIF image service inside a Yale manifest (with scheme — the service
 *  id is joined with size suffixes, so a bare host would break every URL). */
private val YALE_IIIF_RE = Regex("""https://images\.collections\.yale\.edu/iiif/2/[a-z0-9:.-]+""")

/** `media.../thumbnail/{unit}/obj/{id}` → the manifest `{unit}/obj/{id}`. */
private val YALE_THUMB_RE = Regex("""/thumbnail/(ycba|yuag|ypm|ylc)/obj/([0-9]+)""")

/** Only these Yale units hang paintings; libraries and archives do not. */
private val YALE_UNITS = setOf("ycba", "yuag")

/** Only rights statements this open pass the public-domain bar. */
private val YALE_OPEN_RIGHTS = listOf("No Copyright", "CC0", "Public Domain")

private fun classifyLux(labels: List<String>): String {
    val s = labels.joinToString(" ").lowercase()
    return when {
        s.contains("painting") -> "油画"
        s.contains("drawing") || s.contains("print") -> "版画"
        else -> "其他"
    }
}

private fun LuxObject.toItem(iiifBase: String): ExploreItem? {
    if (_label.isBlank()) return null
    val artist = produced_by.part.firstOrNull()?.carried_out_by
        ?.firstOrNull { it._label.isNotBlank() }?._label.orEmpty()
    val year = produced_by.timespan.begin_of_the_begin.take(4)
    return ExploreItem(
        id = "${ExploreRepository.SOURCE_YALE}-${id.substringAfterLast('/')}",
        title = _label,
        artist = artist,
        imageUrl = "$iiifBase/full/!800,800/0/default.jpg",
        printUrl = "$iiifBase/full/!2400,2400/0/default.jpg",
        category = classifyLux(classified_as.map { it._label })
    )
}

class ExploreRepository(
    private val api: ClevelandApi,
    private val dao: ExploreDao,
    private val metApi: MetApi? = null,
    private val metMirror: MetMirror = MetMirror.empty(),
    private val vaApi: VaApi? = null,
    private val rijksApi: RijksApi? = null,
    private val gettyApi: GettyApi? = null,
    private val smkApi: SmkApi? = null,
    private val dpmApi: DpmApi? = null,
    private val ngaIndex: NgaIndex? = null,
    private val siApi: SmithsonianApi? = null,
    private val miaApi: MiaApi? = null,
    private val tretyakovApi: TretyakovApi? = null,
    private val luxApi: LuxApi? = null
) {
    /** Cache key: the same source can hold browse results and per-query results. */
    fun sourceKey(source: String, query: String = ""): String =
        if (query.isBlank()) "$source:" else "$source:${query.trim().lowercase()}"

    /** Browse a source (no keyword), falling back to its cache. */
    suspend fun browse(source: String, limit: Int = 24): ExploreResult = try {
        val items = when (source) {
            SOURCE_MET -> refreshMet(limit)
            SOURCE_VA -> refreshVa(limit)
            SOURCE_RIJKS -> refreshRijks(limit)
            SOURCE_GETTY -> refreshGetty(limit)
            SOURCE_SMK -> refreshSmk(limit)
            SOURCE_DPM -> refreshDpm(limit)
            SOURCE_NGA -> ngaIndex?.browse(limit) ?: emptyList()
            SOURCE_SI -> refreshSi(limit)
            SOURCE_MIA -> refreshMia(limit)
            SOURCE_TRETYAKOV -> refreshTretyakov(limit)
            SOURCE_YALE -> refreshYale(limit)
            else -> refresh(limit)
        }
        ExploreResult(items, degraded = items.isEmpty())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Local indexes and the JSON/asset path can fail too; browse used to be
        // the only unguarded repository entry point on the UI's main path.
        Log.w(TAG, "browse failed for $source", e)
        ExploreResult(cached(sourceKey(source)), degraded = true)
    }

    /**
     * Free-text search. Results are cached under `source:query`, so repeating a
     * search is instant and works offline.
     */
    suspend fun search(source: String, query: String): ExploreResult {
        val q = query.trim()
        if (q.isBlank()) return browse(source)
        val key = sourceKey(source, q)
        return try {
            val items = when (source) {
                SOURCE_MET -> searchMet(q)
                SOURCE_VA -> searchVa(q)
                SOURCE_RIJKS -> searchRijks(q)
                SOURCE_GETTY -> searchGetty(q)
                SOURCE_SMK -> searchSmk(q)
                SOURCE_DPM -> searchDpm(q)
                SOURCE_NGA -> ngaIndex?.search(q, SEARCH_LIMIT) ?: emptyList()
                SOURCE_SI -> searchSi(q)
                SOURCE_MIA -> searchMia(q)
                SOURCE_TRETYAKOV -> searchTretyakov(q)
                SOURCE_YALE -> searchYale(q)
                else -> searchCleveland(q)
            }
            if (items.isEmpty()) {
                // Rijks has no keyword endpoint, NGA is searched locally
                // against a bundled index, and Smithsonian's keyword search is
                // narrow (3 Monet canvases exist in the whole institution): for
                // these a miss must not masquerade as the browse list, or
                // unrelated works would look like results. Tretyakov's `q` is
                // likewise stored but ignored server-side.
                val fallback = if (source == SOURCE_RIJKS || source == SOURCE_NGA ||
                    source == SOURCE_SI || source == SOURCE_TRETYAKOV
                ) {
                    emptyList()
                } else {
                    // Prefer this query's cache, then the source's browse cache.
                    cached(key).ifEmpty { cached(sourceKey(source)) }
                }
                ExploreResult(fallback, degraded = fallback.isNotEmpty())
            } else {
                store(items, key)
                ExploreResult(items)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = cached(key).ifEmpty { cached(sourceKey(source)) }
            ExploreResult(fallback, degraded = true)
        }
    }

    // Query pictorial types only; a bare has_image/department query also returns
    // sculptures, portrait miniatures and other artifacts.
    suspend fun refresh(limit: Int = 24): List<ExploreItem> {
        return try {
            val batches: List<List<ClevelandArtwork>> = supervisorScope {
                PICTORIAL_TYPES.map { type ->
                    async {
                        try {
                            fetchType(type)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // One failing type must not discard the successful ones.
                            emptyList()
                        }
                    }
                }.awaitAll()
            }
            val merged = LinkedHashMap<Int, ClevelandArtwork>()
            for (batch in batches) {
                for (a in batch) {
                    if (hasWebImage(a)) merged.putIfAbsent(a.id, a)
                }
            }
            val items = merged.values.map { it.toItem() }.shuffled().take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_CLEVELAND))
            } else {
                store(items, sourceKey(SOURCE_CLEVELAND))
                items
            }
        } catch (e: CancellationException) {
            // CancellationException extends IllegalStateException -> Exception.
            // Swallowing it breaks structured concurrency.
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_CLEVELAND))
        }
    }

    /**
     * M2 explore source: Met highlights. Metadata comes from the Met v1.1
     * search + objects API; images prefer the verified Commons mirror because
     * images.metmuseum.org is blocked on some networks.
     */
    suspend fun refreshMet(limit: Int = 24): List<ExploreItem> {
        val met = metApi ?: return cached(sourceKey(SOURCE_MET))
        return try {
            val ids = (metMirror.knownIds() + met.search().objectIDs.orEmpty())
                .distinct().take(limit * 2)
            val items = metItems(met, ids, limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_MET))
            } else {
                store(items, sourceKey(SOURCE_MET))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_MET))
        }
    }

    private suspend fun searchCleveland(query: String): List<ExploreItem> {
        val resp = api.list(limit = SEARCH_LIMIT, skip = 0, q = query)
        return resp.data
            .filter { hasWebImage(it) }
            .map { it.toItem() }
            .distinctBy { it.id }
            .take(SEARCH_LIMIT)
    }

    private suspend fun searchMet(query: String): List<ExploreItem> {
        val met = metApi ?: return emptyList()
        // Each id costs one objects request; cap the fan-out to keep search snappy.
        val ids = met.search(isHighlight = false, hasImages = true, q = query)
            .objectIDs.orEmpty().distinct().take(SEARCH_LIMIT)
        return metItems(met, ids, SEARCH_LIMIT)
    }

    private suspend fun metItems(met: MetApi, ids: List<Int>, limit: Int): List<ExploreItem> {
        // Every other detail-heavy source is capped at DETAIL_CONCURRENCY.
        // Met used to fire 40-48 requests at once, which both triggered 429s
        // and starved the shared OkHttp dispatcher.
        val objects: List<MetObject> = mapCapped(ids, DETAIL_CONCURRENCY) { id ->
            met.objectById(id)
        }.filter { it.isPublicDomain && it.title.isNotBlank() }
            .take(limit)

        return objects.mapNotNull { o ->
            // Both legacy sources are dead on this network: the Commons mirrors
            // sit on upload.wikimedia.org and `primaryImageSmall` points at the
            // Imperva-fronted images.metmuseum.org. The API host serves the
            // pixels itself, and CachedArtworkImage retries its cold 500s.
            val image = CommonsImage.metApiImage(o.objectID)
            ExploreItem(
                id = "$SOURCE_MET-${o.objectID}",
                title = o.title,
                artist = o.artistDisplayName,
                imageUrl = image,
                printUrl = image,
                category = classifyMet(o.department)
            )
        }
    }

    /** V&A: one request per page carries both metadata and the IIIF image id. */
    suspend fun refreshVa(limit: Int = 24): List<ExploreItem> {
        val va = vaApi ?: return cached(sourceKey(SOURCE_VA))
        return try {
            val q = VA_BROWSE_QUERIES.random()
            // A probe gives the page count so the random page stays in range.
            val first = va.search(q = q, pageSize = PAGE_SIZE * 2, page = 1)
            val pages = first.info.pages.coerceAtLeast(1)
            val page = if (pages <= 1) 1 else Random.nextInt(1, minOf(pages, VA_MAX_PAGE) + 1)
            val resp = if (page == 1) first else va.search(q = q, pageSize = PAGE_SIZE * 2, page = page)
            val items = resp.records.mapNotNull { it.toItem() }.distinctBy { it.id }.shuffled().take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_VA))
            } else {
                store(items, sourceKey(SOURCE_VA))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_VA))
        }
    }

    /**
     * Rijksmuseum: browse-only. Its Linked Art search rejects `q` and only pages
     * forward with an opaque token, so a random sample of the painting stream is
     * fetched by id (one detail request per work).
     */
    suspend fun refreshRijks(limit: Int = 24): List<ExploreItem> {
        val rijks = rijksApi ?: return cached(sourceKey(SOURCE_RIJKS))
        return try {
            val page = rijks.search("painting")
            val ids = page.orderedItems.map { it.id }
                .filter { it.isNotBlank() }
                .shuffled()
                .take(RIJKS_SAMPLE)
            val items = mapCapped(ids, DETAIL_CONCURRENCY) { id ->
                val root = rijks.objectById(id).jsonObject
                val image = rijksImage(root)
                val title = rijksTitle(root)
                if (image.isBlank() || title.isBlank()) {
                    null
                } else {
                    ExploreItem(
                        id = "$SOURCE_RIJKS-${id.substringAfterLast('/')}",
                        title = title,
                        artist = rijksArtist(root),
                        imageUrl = rijksSized(image, "!800,800"),
                        printUrl = rijksSized(image, "!2400,2400"),
                        category = "油画"
                    )
                }
            }.take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_RIJKS))
            } else {
                store(items, sourceKey(SOURCE_RIJKS))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_RIJKS))
        }
    }

    /** Getty: every work needs its manifest resolved before an image URL exists. */
    suspend fun refreshGetty(limit: Int = 24): List<ExploreItem> {
        val getty = gettyApi ?: return cached(sourceKey(SOURCE_GETTY))
        return try {
            val resp = getty.search(GETTY_BROWSE_QUERIES.random(), GETTY_MAX)
            val items = gettyItems(getty, resp.data.take(GETTY_MAX), limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_GETTY))
            } else {
                store(items, sourceKey(SOURCE_GETTY))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_GETTY))
        }
    }

    /**
     * SMK: anonymous and generous — one probe for `found`, then a random offset
     * page. Both browse and keyword search come back in a single request.
     */
    suspend fun refreshSmk(limit: Int = 24): List<ExploreItem> {
        val smk = smkApi ?: return cached(sourceKey(SOURCE_SMK))
        return try {
            val rows = PAGE_SIZE * 2
            val probe = smk.search(keys = "*", rows = 1, offset = 0)
            val maxOffset = (probe.found - rows).coerceAtLeast(0)
            val offset = if (maxOffset == 0) 0 else Random.nextInt(0, maxOffset + 1)
            val resp = smk.search(keys = "*", rows = rows, offset = offset)
            val items = resp.items
                .filter { it.publicDomain }
                .mapNotNull { it.toItem() }
                .distinctBy { it.id }
                .shuffled()
                .take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_SMK))
            } else {
                store(items, sourceKey(SOURCE_SMK))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_SMK))
        }
    }

    /**
     * 故宫: 13.8k paintings behind a POST + page number. A probe reads the page
     * count so the random page stays inside 绘画 (category 17).
     */
    suspend fun refreshDpm(limit: Int = 24): List<ExploreItem> {
        val dpm = dpmApi ?: return cached(sourceKey(SOURCE_DPM))
        return try {
            val probe = dpm.query(DpmQuery(page = 1, categoryList = listOf(DPM_PAINTING_CATEGORY)))
            val pages = probe.pagecount.coerceAtLeast(1)
            val page = if (pages <= 1) 1 else Random.nextInt(1, pages + 1)
            val resp = if (page == 1) probe else
                dpm.query(DpmQuery(page = page, categoryList = listOf(DPM_PAINTING_CATEGORY)))
            val items = resp.rows.mapNotNull { it.toItem() }.distinctBy { it.id }.shuffled().take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_DPM))
            } else {
                store(items, sourceKey(SOURCE_DPM))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_DPM))
        }
    }

    private suspend fun searchDpm(query: String): List<ExploreItem> {
        val dpm = dpmApi ?: return emptyList()
        val resp = dpm.query(
            DpmQuery(page = 1, keyWord = query, categoryList = listOf(DPM_PAINTING_CATEGORY))
        )
        return resp.rows.mapNotNull { it.toItem() }.distinctBy { it.id }.take(SEARCH_LIMIT)
    }

    /**
     * Smithsonian: ~4.9k paintings across the three art museums. A probe reads
     * `rowCount` so the random `start` stays inside the result set — the
     * endpoint caps deep paging, and a blind offset would sometimes land on an
     * empty page and look like a broken hall.
     */
    suspend fun refreshSi(limit: Int = 24): List<ExploreItem> {
        val si = siApi ?: return cached(sourceKey(SOURCE_SI))
        return try {
            val probe = si.search(q = SI_PAINTING_QUERY, rows = 1, start = 0)
            val total = probe.response?.rowCount ?: 0
            if (total <= 0) return cached(sourceKey(SOURCE_SI))
            val rows = PAGE_SIZE * 2
            val maxStart = (total - rows).coerceAtLeast(0)
            val start = if (maxStart == 0) 0 else Random.nextInt(0, maxStart + 1)
            val page = si.search(q = SI_PAINTING_QUERY, rows = rows, start = start)
            val items = page.response?.rows.orEmpty()
                .mapNotNull { it.toItem() }
                .distinctBy { it.id }
                .shuffled()
                .take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_SI))
            } else {
                store(items, sourceKey(SOURCE_SI))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_SI))
        }
    }

    private suspend fun searchSi(query: String): List<ExploreItem> {
        val si = siApi ?: return emptyList()
        val first = si.search(q = siQuery(query), rows = SEARCH_LIMIT, start = 0)
            .response?.rows.orEmpty()
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
        if (first.isNotEmpty()) return first.take(SEARCH_LIMIT)
        // "van gogh" is passed through as an AND of two terms, which matches
        // nothing here; retry on the longest token before reporting a miss.
        val longest = query.split(SI_WHITESPACE_RE).maxByOrNull { it.length } ?: return emptyList()
        if (longest.equals(query.trim(), true)) return emptyList()
        return si.search(q = siQuery(longest), rows = SEARCH_LIMIT, start = 0)
            .response?.rows.orEmpty()
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
            .take(SEARCH_LIMIT)
    }

    /**
     * Mia: browse walks a random page of a painting-shaped query. The probe
     * reads the query's own total — deep `from` past the result set returns
     * zero hits instead of an error, and the endpoint caps `total` at 10k.
     */
    suspend fun refreshMia(limit: Int = 24): List<ExploreItem> {
        val mia = miaApi ?: return cached(sourceKey(SOURCE_MIA))
        return try {
            val query = MIA_BROWSE_QUERIES.random()
            val rows = PAGE_SIZE * 2
            val total = mia.search(query, size = 1, from = 0).hits.total.value
            val maxFrom = (total - rows).coerceAtLeast(0)
            val from = if (maxFrom == 0) 0 else Random.nextInt(0, maxFrom + 1)
            val items = mia.search(query, size = rows, from = from).hits.hits
                .map { it.source }
                .filter { it.isUsable }
                .mapNotNull { it.toItem() }
                .distinctBy { it.id }
                .shuffled()
                .take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_MIA))
            } else {
                store(items, sourceKey(SOURCE_MIA))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_MIA))
        }
    }

    private suspend fun searchMia(query: String): List<ExploreItem> {
        val mia = miaApi ?: return emptyList()
        val q = miaQuery(query)
        if (q.isBlank()) return emptyList()
        return mia.search(q, size = SEARCH_LIMIT * 2, from = 0).hits.hits
            .map { it.source }
            .filter { it.isUsable }
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
            .take(SEARCH_LIMIT)
    }

    /**
     * Tretyakov: a random page of the English-translated subset (~1.7k works
     * across 36 pages of 50). The API carries no usable search param, so
     * keyword search filters this browsable pool locally, like Rijks.
     */
    suspend fun refreshTretyakov(limit: Int = 24): List<ExploreItem> {
        val tretyakov = tretyakovApi ?: return cached(sourceKey(SOURCE_TRETYAKOV))
        return try {
            val probe = tretyakov.get(pageNum = 1)
            val pages = probe.data.pageCount.coerceAtLeast(1)
            val page = if (pages <= 1) 1 else Random.nextInt(1, pages + 1)
            val resp = if (page == 1) probe else tretyakov.get(pageNum = page)
            val items = resp.data.items
                .mapNotNull { it.toItem() }
                .distinctBy { it.id }
                .shuffled()
                .take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_TRETYAKOV))
            } else {
                store(items, sourceKey(SOURCE_TRETYAKOV))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_TRETYAKOV))
        }
    }

    /** No keyword endpoint: filter the browsable page instead of pretending. */
    private suspend fun searchTretyakov(query: String): List<ExploreItem> {
        if (tretyakovApi == null) return emptyList()
        val pool = cached(sourceKey(SOURCE_TRETYAKOV)).ifEmpty { refreshTretyakov(RIJKS_SAMPLE) }
        return ExploreFilter.apply(pool, "全部", query)
    }

    /**
     * Yale: a random page of a museum-strong artist name, then two hops per
     * work — object detail (label, maker, painting classification) and the
     * IIIF manifest (rights + image service). Works whose "Image Use Rights"
     * is not one of the open statements are skipped, like Whitney would have
     * been.
     */
    suspend fun refreshYale(limit: Int = 24): List<ExploreItem> {
        val lux = luxApi ?: return cached(sourceKey(SOURCE_YALE))
        return try {
            val term = YALE_BROWSE_ARTISTS.random()
            // Lux pages from 1; the probe also counts the result set.
            val probe = lux.search(miaQuery(term), page = 1)
            val total = probe.partOf.firstOrNull()?.totalItems ?: 0
            val pages = ((total / 20).coerceAtLeast(1)).coerceAtMost(YALE_MAX_PAGE)
            val page = Random.nextInt(1, pages + 1)
            val refs = (if (page == 1) probe else lux.search(miaQuery(term), page = page))
                .orderedItems
                .filter { it.type == "HumanMadeObject" }
            val items = mapCapped(refs, DETAIL_CONCURRENCY) { ref ->
                luxWorkToItem(lux, ref.id)
            }.take(limit)
            if (items.isEmpty()) {
                cached(sourceKey(SOURCE_YALE))
            } else {
                store(items, sourceKey(SOURCE_YALE))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(sourceKey(SOURCE_YALE))
        }
    }

    private suspend fun searchYale(query: String): List<ExploreItem> {
        val lux = luxApi ?: return emptyList()
        val q = miaQuery(query)
        if (q.isBlank()) return emptyList()
        val refs = lux.search(q, page = 1).orderedItems
            .filter { it.type == "HumanMadeObject" }
        return mapCapped(refs, DETAIL_CONCURRENCY) { ref ->
            luxWorkToItem(lux, ref.id)
        }.take(SEARCH_LIMIT)
    }

    /** Detail → institution check → manifest → rights → IIIF service → item. */
    private suspend fun luxWorkToItem(lux: LuxApi, refId: String): ExploreItem? {
        val obj = lux.objectById(refId.substringAfterLast('/'))
        val thumb = obj.representation.firstOrNull()?.digitally_shown_by
            ?.firstOrNull()?.access_point?.firstOrNull()?.id.orEmpty()
        val m = YALE_THUMB_RE.find(thumb) ?: return null
        if (m.groupValues[1] !in YALE_UNITS) return null
        val manifest = lux.manifest(
            "https://manifests.collections.yale.edu/${m.groupValues[1]}/obj/${m.groupValues[2]}"
        )
        val rights = yaleRights(manifest) ?: return null
        if (YALE_OPEN_RIGHTS.none { rights.contains(it, true) }) return null
        val iiif = YALE_IIIF_RE.find(manifest.toString())?.value ?: return null
        return obj.toItem(iiif)
    }

    /**
     * Yale's IIIF manifest keeps "Image Use Rights" on the canvas image
     * (`items[].images[].metadata`); the top-level `metadata` only carries
     * "Copyright Statement". Walk the whole document so both shapes resolve,
     * and accept a top-level CC0 / Public Domain Mark URI when the label is
     * absent. Checking only the top level silently rejects every real work.
     */
    private fun yaleRights(manifest: JsonObject): String? = findImageUseRights(manifest)
        ?: (manifest["rights"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf {
                it.contains("creativecommons.org/publicdomain/zero", true) ||
                    it.contains("creativecommons.org/publicdomain/mark", true)
            }
            ?.let { "CC0" }

    /** Depth-first scan for any metadata block labelled "Image Use Rights". */
    private fun findImageUseRights(el: JsonElement): String? {
        when (el) {
            is JsonObject -> {
                val label = gettyStrings((el["label"] as? JsonObject)?.get("en")).joinToString(" ")
                if (label.contains("Image Use Rights", true)) {
                    val value = gettyStrings((el["value"] as? JsonObject)?.get("en")).joinToString(" ")
                    if (value.isNotBlank()) return value
                }
                for (value in el.values) findImageUseRights(value)?.let { return it }
            }
            is JsonArray -> for (value in el) findImageUseRights(value)?.let { return it }
            else -> Unit
        }
        return null
    }

    private suspend fun gettyItems(
        getty: GettyApi,
        records: List<GettyRecord>,
        limit: Int
    ): List<ExploreItem> = mapCapped(records, DETAIL_CONCURRENCY) { rec ->
        val url = rec.manifest?.url
        if (url.isNullOrBlank()) return@mapCapped null
        val manifest = getty.manifest(url)
        val imageId = GETTY_IMAGE_RE.find(manifest.toString())?.groupValues?.get(1)
        if (imageId.isNullOrBlank()) return@mapCapped null
        val category = classifyGetty(gettyMeta(manifest, "object type"), gettyMeta(manifest, "material"))
        rec.toItem(imageId, category)
    }.take(limit)

    private suspend fun searchVa(query: String): List<ExploreItem> {
        val va = vaApi ?: return emptyList()
        return va.search(q = query, pageSize = SEARCH_LIMIT, page = 1)
            .records.mapNotNull { it.toItem() }.distinctBy { it.id }.take(SEARCH_LIMIT)
    }

    private suspend fun searchGetty(query: String): List<ExploreItem> {
        val getty = gettyApi ?: return emptyList()
        val resp = getty.search(query, GETTY_MAX)
        return gettyItems(getty, resp.data.take(GETTY_MAX), GETTY_MAX)
    }

    private suspend fun searchSmk(query: String): List<ExploreItem> {
        val smk = smkApi ?: return emptyList()
        return smk.search(keys = query, rows = PAGE_SIZE * 2, offset = 0).items
            .filter { it.publicDomain }
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
            .take(SEARCH_LIMIT)
    }

    /** No keyword endpoint: filter the browsable page instead of pretending. */
    private suspend fun searchRijks(query: String): List<ExploreItem> {
        if (rijksApi == null) return emptyList()
        val pool = cached(sourceKey(SOURCE_RIJKS)).ifEmpty { refreshRijks(RIJKS_SAMPLE) }
        return ExploreFilter.apply(pool, "全部", query)
    }

    /** Runs [block] over [items] in small waves so museum APIs are not flooded. */
    private suspend fun <T, R> mapCapped(items: List<T>, cap: Int, block: suspend (T) -> R?): List<R> {
        val out = mutableListOf<R>()
        for (chunk in items.chunked(cap)) {
            val part = supervisorScope {
                chunk.map { item ->
                    async {
                        try {
                            block(item)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }
                }.awaitAll()
            }
            out += part.filterNotNull()
        }
        return out
    }

    private suspend fun store(items: List<ExploreItem>, key: String) {
        val now = System.currentTimeMillis()
        // A REPLACE by primary key never removes rows that dropped out of the
        // new result, and the table used to grow with every distinct query.
        dao.deleteBySource(key)
        dao.pruneOlderThan(now - CACHE_TTL_MS)
        dao.insertAll(items.map {
            ExploreCache(it.id, key, it.title, it.artist, it.imageUrl, it.printUrl, it.category, now)
        })
    }

    private suspend fun fetchType(type: String): List<ClevelandArtwork> {
        val collected = LinkedHashMap<Int, ClevelandArtwork>()
        // A limit=1 probe returns info.total for this type; the old hardcoded
        // skip=0..8000 exceeded the Drawing (2000) and Painting (3907) totals,
        // so most random pages came back empty.
        val probe = api.list(limit = 1, skip = 0, type = type)
        // Only use the probe for `total`: including its first artwork would
        // pin the same painting to the top of every random refresh.
        val maxSkip = (probe.info.total - PAGE_SIZE).coerceAtLeast(0)
        val skip = if (maxSkip == 0) 0 else Random.nextInt(0, maxSkip + 1)
        api.list(limit = PAGE_SIZE, skip = skip, type = type)
            .data.forEach { if (hasWebImage(it)) collected[it.id] = it }
        return collected.values.toList()
    }

    suspend fun cached(source: String? = null): List<ExploreItem> {
        val rows = if (source == null) {
            dao.recent(CACHE_SCAN_LIMIT)
        } else {
            dao.bySource(source, source.removeSuffix(":"), 24)
        }
        return rows
            .distinctBy { it.sourceId }
            .take(24)
            .map { ExploreItem(it.sourceId, it.title, it.artist, it.imageUrl, it.printUrl, it.category) }
    }

    /**
     * Caches curated works under their own key so [byId] resolves them and the
     * existing detail screen opens without knowing where they came from.
     */
    suspend fun remember(items: List<ExploreItem>, key: String) = store(items, key)

    suspend fun byId(sourceId: String): ExploreItem? {
        val c = dao.byId(sourceId) ?: return null
        return ExploreItem(c.sourceId, c.title, c.artist, c.imageUrl, c.printUrl, c.category)
    }

    companion object {
        private const val TAG = "ExploreRepository"
        const val PAGE_SIZE = 12
        const val SEARCH_LIMIT = 40
        const val CACHE_SCAN_LIMIT = 400
        // Only prune genuinely stale rows; cached() must still work after a
        // long offline stretch, so it deliberately has no TTL filter.
        const val CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000
        const val SOURCE_CLEVELAND = "cleveland"
        const val SOURCE_MET = "met"
        const val SOURCE_VA = "va"
        const val SOURCE_RIJKS = "rijks"
        const val SOURCE_GETTY = "getty"
        const val SOURCE_SMK = "smk"
        const val SOURCE_DPM = "dpm"
        const val SOURCE_NGA = "nga"
        const val SOURCE_SI = "si"
        const val SOURCE_MIA = "mia"
        const val SOURCE_TRETYAKOV = "tretyakov"
        const val SOURCE_YALE = "yale"
        val PICTORIAL_TYPES = listOf("Painting", "Print", "Drawing")

        /** Deepest page a random V&A browse may land on (60 × 24 ≈ 1.4k works). */
        private const val VA_MAX_PAGE = 60
        private const val RIJKS_SAMPLE = 24
        private const val GETTY_MAX = 16
        private const val DETAIL_CONCURRENCY = 6
        /** `/categoryList` id for 绘画. */
        private const val DPM_PAINTING_CATEGORY = 17
        private val VA_BROWSE_QUERIES =
            listOf("painting", "portrait", "landscape", "watercolour", "oil painting", "still life")
        private val GETTY_BROWSE_QUERIES =
            listOf("monet", "van gogh", "rembrandt", "landscape", "portrait", "still life")
        /** Mia browse terms: painting-shaped queries with real keyword hits. */
        private val MIA_BROWSE_QUERIES =
            listOf("painting", "portrait", "landscape", "oil painting", "still life", "watercolor")
        /** Yale browse terms: the joint catalogue is strongest on these makers. */
        private val YALE_BROWSE_ARTISTS =
            listOf("turner", "constable", "monet", "whistler", "manet", "degas", "homer")
        private const val YALE_MAX_PAGE = 40
    }
}

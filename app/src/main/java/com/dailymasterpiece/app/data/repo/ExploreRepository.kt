package com.dailymasterpiece.app.data.repo

import android.util.Log
import com.dailymasterpiece.app.data.db.ExploreCache
import com.dailymasterpiece.app.data.db.ExploreDao
import com.dailymasterpiece.app.data.img.CommonsImage
import com.dailymasterpiece.app.data.net.ClevelandApi
import com.dailymasterpiece.app.data.net.ClevelandArtwork
import com.dailymasterpiece.app.data.net.DpmApi
import com.dailymasterpiece.app.data.net.DpmQuery
import com.dailymasterpiece.app.data.net.GettyApi
import com.dailymasterpiece.app.data.net.GettyRecord
import com.dailymasterpiece.app.data.net.MetApi
import com.dailymasterpiece.app.data.net.MetObject
import com.dailymasterpiece.app.data.net.MiaApi
import com.dailymasterpiece.app.data.net.TretyakovApi
import com.dailymasterpiece.app.data.net.LuxApi
import com.dailymasterpiece.app.data.net.RijksApi
import com.dailymasterpiece.app.data.net.SmkApi
import com.dailymasterpiece.app.data.net.SmithsonianApi
import com.dailymasterpiece.app.data.net.VaApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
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
 * [degraded] means the network path failed and the list comes from the offline
 * cache instead. A search that simply found nothing is empty and *not*
 * degraded — substituting the hall's browse list there made unrelated works
 * look like matches.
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
    private val luxApi: LuxApi? = null,
    private val nationalmuseumIndex: NationalmuseumIndex? = null,
    private val famousIndex: FamousIndex? = null
) {
    /** Cache key: the same source can hold browse results and per-query results. */
    fun sourceKey(source: String, query: String = ""): String =
        if (query.isBlank()) "$source:" else "$source:${query.trim().lowercase()}"

    /**
     * A wing's opening wall. Curated highlights are the product surface; live
     * API browse remains the fallback for halls whose bundled set is shorter
     * than a screen (Met, Rijks) and for any source without a curated list.
     *
     * Curated rows must be written through [remember] before returning:
     * `ExploreDetailViewModel` resolves a tapped card by id from the cache, not
     * from the browse response.
     */
    suspend fun browse(source: String, limit: Int = 24): ExploreResult = try {
        val curated = famousIndex?.items(source, limit).orEmpty()
        val items = if (curated.isNotEmpty()) {
            val selected = if (curated.size >= limit) {
                curated
            } else {
                // Met bundles 6 and Rijks 18; ask the live path for enough
                // candidates that duplicates cannot leave the wall short.
                val live = liveBrowse(source, (limit + curated.size).coerceAtLeast(limit))
                mergeCurated(source, curated, live, limit)
            }
            remember(selected, sourceKey(source))
            selected
        } else {
            val live = liveBrowse(source, limit)
            // A local-index hall (Nationalmuseum) has no curated rows, but the
            // detail screen still resolves the tapped card through byId(). Keep
            // the same write-through contract as the curated branch; an empty
            // offline result must not erase the previous cache.
            if (live.isNotEmpty()) remember(live, sourceKey(source))
            live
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

    private suspend fun liveBrowse(source: String, limit: Int): List<ExploreItem> = when (source) {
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
        SOURCE_NATIONALMUSEUM -> nationalmuseumIndex?.browse(limit) ?: emptyList()
        else -> refresh(limit)
    }

    /**
     * Curated first, live second. Both ids and image URLs are deduplicated:
     * the local seed and a museum API can name the same work differently.
     * Tretyakov's pinned 1882 Dnieper reproduction is re-applied last so it
     * stays the first card even after the live fallback.
     */
    private fun mergeCurated(
        source: String,
        curated: List<ExploreItem>,
        live: List<ExploreItem>,
        limit: Int
    ): List<ExploreItem> {
        val ids = HashSet<String>()
        val images = HashSet<String>()
        val out = ArrayList<ExploreItem>(limit)
        fun add(list: List<ExploreItem>) {
            for (item in list) {
                val image = item.imageUrl.substringBefore("?").lowercase()
                if (item.id in ids || (image.isNotBlank() && image in images)) continue
                ids += item.id
                if (image.isNotBlank()) images += image
                out += item
            }
        }
        add(curated)
        add(live)
        return if (source == SOURCE_TRETYAKOV) {
            TretyakovHighlights.merge(out, limit)
        } else {
            out.take(limit)
        }
    }

    /** Cache key for one query, reused by the view-model's session memo. */
    fun searchAllKey(query: String): String = "all:${query.trim().lowercase()}"

    /**
     * Searches every hall in the switcher instead of the currently selected
     * wing. The flow emits after each hall settles, so the local NGA /
     * Nationalmuseum indexes and the one-request halls paint before a slow
     * Met fan-out finishes; the last emission is the stable merge.
     *
     * [browseFallback] is false here on purpose: an offline query that has no
     * cached result must stay empty. Borrowing each hall's browse list would
     * turn "no match" into hundreds of unrelated works across ten museums.
     */
    fun searchAll(query: String): Flow<ExploreResult> = channelFlow {
        val q = query.trim()
        if (q.isBlank()) {
            send(ExploreResult(emptyList()))
            return@channelFlow
        }
        val lock = Mutex()
        val bySource = LinkedHashMap<String, List<ExploreItem>>()
        val failed = mutableSetOf<String>()
        supervisorScope {
            SEARCH_ALL_SOURCES.forEach { source ->
                launch {
                    val outcome = withTimeoutOrNull(SEARCH_ALL_TIMEOUT_MS) {
                        search(source, q, browseFallback = false)
                    } ?: ExploreResult(emptyList(), degraded = true)
                    val snapshot = lock.withLock {
                        bySource[source] = outcome.items
                        if (outcome.degraded) failed += source else failed -= source
                        allHallResult(bySource, failed)
                    }
                    send(snapshot)
                }
            }
        }
        send(lock.withLock { allHallResult(bySource, failed) })
    }

    /**
     * Free-text search. Results are cached under `source:query` (the query the
     * reader typed, not the translated one), so repeating a search is instant
     * and works offline.
     *
     * [browseFallback] keeps the single-hall path's old offline behaviour for
     * direct callers; [searchAll] turns it off so a miss is not dressed up as
     * a hall's browse wall.
     */
    suspend fun search(
        source: String,
        query: String,
        browseFallback: Boolean = true
    ): ExploreResult {
        val q = query.trim()
        if (q.isBlank()) return browse(source)
        val key = sourceKey(source, q)
        val term = searchTerm(source, q) ?: return ExploreResult(emptyList())
        return try {
            val items = when (source) {
                SOURCE_MET -> searchMet(term)
                SOURCE_VA -> searchVa(term)
                SOURCE_RIJKS -> searchRijks(term)
                SOURCE_GETTY -> searchGetty(term)
                SOURCE_SMK -> searchSmk(term)
                SOURCE_DPM -> searchDpm(term)
                SOURCE_NGA -> ngaIndex?.search(term, SEARCH_LIMIT) ?: emptyList()
                SOURCE_SI -> searchSi(term)
                SOURCE_MIA -> searchMia(term)
                SOURCE_TRETYAKOV -> searchTretyakov(term)
                SOURCE_YALE -> searchYale(term)
                SOURCE_NATIONALMUSEUM -> nationalmuseumIndex?.search(term, SEARCH_LIMIT) ?: emptyList()
                else -> searchCleveland(term)
            }
            if (items.isEmpty()) {
                // An honest miss. Rijks has no keyword endpoint, NGA is a
                // bundled index and Smithsonian's keyword search is narrow, but
                // the same rule now applies everywhere: borrowing the browse
                // cache here used to dress a no-result query up as
                // "离线 · 24 件" of completely unrelated works.
                ExploreResult(emptyList())
            } else {
                store(items, key, keepExisting = true)
                ExploreResult(items)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = cached(key).ifEmpty {
                if (browseFallback) cached(sourceKey(source)) else emptyList()
            }
            ExploreResult(fallback, degraded = true)
        }
    }

    /**
     * The spelling a hall can actually match. 故宫's catalogue is Chinese and
     * keeps the query verbatim; every other hall indexes Latin names, so a
     * known Chinese transliteration is translated and an unknown Chinese-only
     * term becomes a clean miss rather than a free-text hit on some work whose
     * description merely mentions the word.
     */
    private fun searchTerm(source: String, query: String): String? {
        if (source == SOURCE_DPM) return query
        // The Tretyakov pin has a Chinese display title, so a Chinese query
        // for it must reach the local pool even though the API is Latin-only.
        if (source == SOURCE_TRETYAKOV && TretyakovHighlights.matches(query)) return query
        ArtistAliases.english(query)?.let { return it }
        return if (ArtistAliases.isUnsearchableHan(query)) null else query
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
            val items = TretyakovHighlights.merge(
                resp.data.items
                    .mapNotNull { it.toItem() }
                    .distinctBy { it.id }
                    .shuffled(),
                limit
            )
            if (items.isEmpty()) {
                TretyakovHighlights.merge(cached(sourceKey(SOURCE_TRETYAKOV)), limit)
            } else {
                store(items, sourceKey(SOURCE_TRETYAKOV))
                items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TretyakovHighlights.merge(cached(sourceKey(SOURCE_TRETYAKOV)), limit)
        }
    }

    /** No keyword endpoint: filter the browsable page instead of pretending. */
    private suspend fun searchTretyakov(query: String): List<ExploreItem> {
        if (tretyakovApi == null) return emptyList()
        val pool = TretyakovHighlights.merge(
            cached(sourceKey(SOURCE_TRETYAKOV)).ifEmpty { refreshTretyakov(RIJKS_SAMPLE) },
            RIJKS_SAMPLE
        )
        val filtered = ExploreFilter.apply(pool, "全部", query)
        // A specific pinned work must survive the text filter: its display
        // title is Chinese while the API title is English.
        return if (TretyakovHighlights.matches(query)) {
            TretyakovHighlights.merge(filtered, SEARCH_LIMIT)
        } else {
            filtered.take(SEARCH_LIMIT)
        }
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

    // findImageUseRights now lives in YaleMapper.kt (shared shape walker).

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

    /**
     * One work from each hall, then the second from each, so a global search
     * does not open with forty Cleveland works before the other museums appear.
     */
    private fun interleave(lists: List<List<ExploreItem>>): List<ExploreItem> {
        val out = ArrayList<ExploreItem>(lists.sumOf { it.size })
        var index = 0
        while (true) {
            var added = false
            for (list in lists) {
                if (index < list.size) {
                    out += list[index]
                    added = true
                }
            }
            if (!added) break
            index++
        }
        return out.distinctBy { it.id }
    }

    /**
     * A global search is degraded when every hall failed, or when at least one
     * hall failed and the merged result is empty. The second clause matters
     * offline: the local NGA / Nationalmuseum indexes keep working and would
     * otherwise turn "no network, no cache" into a clean-looking miss.
     */
    private fun allHallResult(
        bySource: Map<String, List<ExploreItem>>,
        failed: Set<String>
    ): ExploreResult {
        val items = interleave(SEARCH_ALL_SOURCES.mapNotNull { bySource[it] })
        return ExploreResult(
            items = items,
            degraded = failed.size == SEARCH_ALL_SOURCES.size ||
                (failed.isNotEmpty() && items.isEmpty())
        )
    }

    /**
     * [keepExisting] is used for query results: [ExploreCache]'s primary key is
     * the artwork id, so a plain REPLACE would move a work that the browse pool
     * already owns into the query key and slowly erode the hall's offline list.
     * Browse stores still replace — they are the canonical copy.
     */
    private suspend fun store(items: List<ExploreItem>, key: String, keepExisting: Boolean = false) {
        val now = System.currentTimeMillis()
        // A REPLACE by primary key never removes rows that dropped out of the
        // new result, and the table used to grow with every distinct query.
        dao.deleteBySource(key)
        dao.pruneOlderThan(now - CACHE_TTL_MS)
        val rows = items.map {
            ExploreCache(it.id, key, it.title, it.artist, it.imageUrl, it.printUrl, it.category, now)
        }
        if (keepExisting) dao.insertIfAbsent(rows) else dao.insertAll(rows)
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
        const val SOURCE_NATIONALMUSEUM = "nationalmuseum"

        /**
         * Every hall the explorer offers, in switcher order. [searchAll] fans
         * out over exactly this list; `WingsTest` pins it against `Wings.all`
         * so a newly added chip cannot be silently left out of search.
         */
        val SEARCH_ALL_SOURCES = listOf(
            SOURCE_CLEVELAND,
            SOURCE_VA,
            SOURCE_RIJKS,
            SOURCE_GETTY,
            SOURCE_MET,
            SOURCE_TRETYAKOV,
            SOURCE_DPM,
            SOURCE_NGA,
            SOURCE_NATIONALMUSEUM,
            SOURCE_MIA
        )
        private const val SEARCH_ALL_TIMEOUT_MS = 15_000L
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

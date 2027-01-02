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
import com.dailymasterpiece.app.data.search.SearchIndex
import com.dailymasterpiece.app.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.random.Random
import java.time.Clock
data class ExploreItem( val id: String, val title: String, val artist: String, val imageUrl: String, val printUrl: String, val category: String )
data class ExploreResult( val items: List<ExploreItem>, val degraded: Boolean = false )

/** 两次裁剪之间至少隔一小时。用单调时钟度量，见 [pruneIsDue]。 */
internal const val PRUNE_INTERVAL_MS = 60L * 60 * 1000
object ExploreFilter {
    fun apply(items: List<ExploreItem>, category: String, query: String): List<ExploreItem> {
        val q = query.trim().lowercase()
        return items.filter {
            (category == "全部" || it.category == category) &&
                (q.isEmpty() || (it.title + " " + it.artist + " " + it.category).lowercase().contains(q)) } } }
class ExploreRepository( private val api: ClevelandApi, private val dao: ExploreDao, private val metApi: MetApi? = null, private val metMirror: MetMirror = MetMirror.empty(), private val vaApi: VaApi? = null,
    private val rijksApi: RijksApi? = null, private val gettyApi: GettyApi? = null, private val smkApi: SmkApi? = null, private val dpmApi: DpmApi? = null, private val ngaIndex: NgaIndex? = null,
    private val siApi: SmithsonianApi? = null, private val siEnabled: Boolean = false, private val miaApi: MiaApi? = null, private val tretyakovApi: TretyakovApi? = null, private val luxApi: LuxApi? = null,
    private val nationalmuseumIndex: NationalmuseumIndex? = null, private val famousIndex: FamousIndex? = null,
    private val collections: CollectionIndex? = null, private val paintings: PaintingSource? = null, private val seedReady: Deferred<Unit>? = null,
    private val yaleIndex: YaleIndex? = null, private val clock: Clock = Clock.systemDefaultZone(), private val elapsed: Elapsed = Elapsed.Default,
    private val staedelIndex: StaedelIndex? = null, private val pushkinIndex: PushkinIndex? = null,
    private val louvreIndex: LouvreIndex? = null,
    private val nationalGalleryIndex: NationalGalleryIndex? = null,
    private val whitneyIndex: WhitneyIndex? = null, private val pinakothekIndex: PinakothekIndex? = null, private val capodimonteIndex: CapodimonteIndex? = null,
    private val wgaIndex: WgaIndex? = null
) {
    /** 单调值，不是壁钟：壁钟倒退会让节流永久停摆，见 [Elapsed]。 */
    @Volatile
    private var lastPruneAt = Long.MIN_VALUE
    @Volatile
    private var legacyPurged = false
    private val localIndex by lazy { SearchIndex(collections, famousIndex, paintings, seedReady) }
    fun sourceKey(source: String, query: String = ""): String =
        if (query.isBlank()) "$source:" else "$source:${query.trim().lowercase()}"
    suspend fun browse(source: String, limit: Int = 24): ExploreResult = try {
        val curated = famousIndex?.items(source, limit).orEmpty()
        val items = if (curated.isNotEmpty()) {
            val selected = if (curated.size >= limit) {
                curated
            } else {
                val live = liveBrowse(source, (limit + curated.size).coerceAtLeast(limit))
                mergeCurated(source, curated, live, limit) }
            remember(selected, sourceKey(source))
            selected
        } else {
            val live = liveBrowse(source, limit)
            if (live.isNotEmpty()) remember(live, sourceKey(source))
            live }
        ExploreResult(items, degraded = items.isEmpty())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "browse failed for $source", e)
        ExploreResult(cached(sourceKey(source)), degraded = true) }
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
        SOURCE_STAEDEL -> staedelIndex?.browse(limit) ?: emptyList()
        SOURCE_LOUVRE -> louvreIndex?.browse(limit) ?: emptyList()
        SOURCE_NGL -> nationalGalleryIndex?.browse(limit) ?: emptyList()
        SOURCE_PUSHKIN -> pushkinIndex?.browse(limit) ?: emptyList()
        SOURCE_WHITNEY -> whitneyIndex?.browse(limit) ?: emptyList()
        SOURCE_PINAKOTHEK -> pinakothekIndex?.browse(limit) ?: emptyList()
        SOURCE_CAPODIMONTE -> capodimonteIndex?.browse(limit) ?: emptyList()
        else -> if (source in WgaIndex.SOURCES) wgaIndex?.browse(source, limit) ?: emptyList() else refresh(limit) }
    private fun mergeCurated( source: String, curated: List<ExploreItem>, live: List<ExploreItem>, limit: Int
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
                out += item } }
        add(curated)
        add(live)
        return if (source == SOURCE_TRETYAKOV) {
            TretyakovHighlights.merge(out, limit)
        } else {
            out.take(limit) } }
    fun searchAllKey(query: String): String = "all:${query.trim().lowercase()}"
    /** 注册表保留全部门店；未配置 Key 时 SI 只是不参与网络扇出（入口隐藏语义不变）。 */
    private fun activeSearchSources(): List<String> =
        SEARCH_ALL_SOURCES.filter { it != SOURCE_SI || siEnabled }
    fun searchAll(query: String): Flow<ExploreResult> = channelFlow {
        val q = query.trim()
        if (q.isBlank()) {
            send(ExploreResult(emptyList()))
            return@channelFlow }
        val lock = Mutex()
        val bySource = LinkedHashMap<String, List<ExploreItem>>()
        val failed = mutableSetOf<String>()
        supervisorScope {
            activeSearchSources().forEach { source ->
                launch {
                    val outcome = withTimeoutOrNull(SEARCH_ALL_TIMEOUT_MS) {
                        search(source, q, browseFallback = false, limit = SEARCH_ALL_LIMIT)
                    } ?: ExploreResult(emptyList(), degraded = true)
                    val snapshot = lock.withLock {
                        bySource[source] = outcome.items
                        if (outcome.degraded) failed += source else failed -= source
                        allHallResult(bySource, failed) }
                    send(snapshot) } } }
        send(lock.withLock { allHallResult(bySource, failed) }) }.flowOn(Dispatchers.Default)
    suspend fun search( source: String, query: String, browseFallback: Boolean = true, limit: Int = SEARCH_LIMIT
    ): ExploreResult {
        val q = query.trim()
        if (q.isBlank()) return browse(source)
        val key = sourceKey(source, q)
        val term = searchTerm(source, q) ?: return ExploreResult(emptyList())
        return try {
            val items = when (source) {
                SOURCE_MET -> searchMet(term, limit)
                SOURCE_VA -> searchVa(term, limit)
                SOURCE_RIJKS -> searchRijks(term, limit)
                SOURCE_GETTY -> searchGetty(term, limit)
                SOURCE_SMK -> searchSmk(term, limit)
                SOURCE_DPM -> searchDpm(term, limit)
                SOURCE_NGA -> ngaIndex?.search(term, limit) ?: emptyList()
                SOURCE_SI -> searchSi(term, limit)
                SOURCE_MIA -> searchMia(term, limit)
                SOURCE_TRETYAKOV -> searchTretyakov(term, limit)
                SOURCE_YALE -> searchYale(term, limit)
                SOURCE_NATIONALMUSEUM -> nationalmuseumIndex?.search(term, limit) ?: emptyList()
                SOURCE_STAEDEL -> staedelIndex?.search(term, limit) ?: emptyList()
                SOURCE_LOUVRE -> louvreIndex?.search(term, limit) ?: emptyList()
                SOURCE_NGL -> nationalGalleryIndex?.search(term, limit) ?: emptyList()
                SOURCE_PUSHKIN -> pushkinIndex?.search(term, limit) ?: emptyList()
                SOURCE_WHITNEY -> whitneyIndex?.search(term, limit) ?: emptyList()
                SOURCE_PINAKOTHEK -> pinakothekIndex?.search(term, limit) ?: emptyList()
                SOURCE_CAPODIMONTE -> capodimonteIndex?.search(term, limit) ?: emptyList()
                else -> if (source in WgaIndex.SOURCES) wgaIndex?.search(source, term, limit) ?: emptyList() else searchCleveland(term, limit) }
            if (items.isEmpty()) {
                ExploreResult(emptyList())
            } else {
                store(items, key, keepExisting = true)
                ExploreResult(items) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = cached(key).ifEmpty {
                if (browseFallback) cached(sourceKey(source)) else emptyList() }
            ExploreResult(fallback, degraded = true) } }
    private fun searchTerm(source: String, query: String): String? {
        if (source == SOURCE_DPM) return query
        if (source == SOURCE_TRETYAKOV && TretyakovHighlights.matches(query)) return query
        ArtistAliases.english(query)?.let { return it }
        return if (ArtistAliases.isUnsearchableHan(query)) null else query }
    private suspend fun refresh(source: String, block: suspend () -> List<ExploreItem>): List<ExploreItem> {
        val key = sourceKey(source)
        return try {
            val items = block()
            if (items.isEmpty()) {
                // 空成功结果 = 该馆当前确实没有内容：清掉陈旧缓存并返回空，
                // 而不是回退上一轮已下架的数据；只有网络异常才走缓存回退。
                dao.deleteBySource(key)
                emptyList()
            } else {
                store(items, key)
                items }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached(key) } }
    suspend fun refresh(limit: Int = 24): List<ExploreItem> = refresh(SOURCE_CLEVELAND) {
        val outcomes = supervisorScope {
            PICTORIAL_TYPES.map { type ->
                async {
                    try {
                        Result.success(fetchType(type))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e) } }
            }.awaitAll() }
        val merged = LinkedHashMap<Int, ClevelandArtwork>()
        for (batch in outcomes.map { it.getOrDefault(emptyList()) }) {
            for (a in batch) {
                if (hasWebImage(a)) merged.putIfAbsent(a.id, a) } }
        // 全部类型都失败时，空结果是网络失败而不是「该馆没有作品」：抛出由上层走缓存回退；
        // 部分失败仍只保留成功批次的作品。
        val failures = outcomes.mapNotNull { it.exceptionOrNull() }
        if (merged.isEmpty() && failures.isNotEmpty()) throw failures.first()
        merged.values.map { it.toItem() }.shuffled().take(limit) }
    suspend fun refreshMet(limit: Int = 24): List<ExploreItem> {
        val met = metApi ?: return cached(sourceKey(SOURCE_MET))
        return refresh(SOURCE_MET) {
            val ids = (metMirror.knownIds() + met.search().objectIDs.orEmpty()).distinct().take(limit * 2)
            metItems(met, ids, limit) } }
    private suspend fun searchCleveland(query: String, limit: Int): List<ExploreItem> {
        val resp = api.list(limit = limit, skip = 0, q = query)
        return resp.data
            .filter { hasWebImage(it) }
            .map { it.toItem() }
            .distinctBy { it.id }
            .take(limit) }
    private suspend fun searchMet(query: String, limit: Int): List<ExploreItem> {
        val met = metApi ?: return emptyList()
        val ids = met.search(isHighlight = false, hasImages = true, q = query).objectIDs.orEmpty().distinct().take(limit)
        return metItems(met, ids, limit) }
    private suspend fun metItems(met: MetApi, ids: List<Int>, limit: Int): List<ExploreItem> {
        val objects: List<MetObject> = mapCapped(ids, DETAIL_CONCURRENCY) { id ->
            met.objectById(id)
        }.filter { it.isPublicDomain && it.title.isNotBlank() }.take(limit)
        return objects.mapNotNull { o ->
            val image = CommonsImage.metApiImage(o.objectID)
            ExploreItem(
                id = "$SOURCE_MET-${o.objectID}", title = o.title, artist = o.artistDisplayName, imageUrl = image, printUrl = image, category = classifyMet(o.department)
            ) } }
    suspend fun refreshVa(limit: Int = 24): List<ExploreItem> {
        val va = vaApi ?: return cached(sourceKey(SOURCE_VA))
        return refresh(SOURCE_VA) {
            val q = VA_BROWSE_QUERIES.random()
            val first = va.search(q = q, pageSize = PAGE_SIZE * 2, page = 1)
            val pages = first.info.pages.coerceAtLeast(1)
            val page = if (pages <= 1) 1 else Random.nextInt(1, minOf(pages, VA_MAX_PAGE) + 1)
            val resp = if (page == 1) first else va.search(q = q, pageSize = PAGE_SIZE * 2, page = page)
            resp.records.mapNotNull { it.toItem() }.distinctBy { it.id }.shuffled().take(limit) } }
    suspend fun refreshRijks(limit: Int = 24): List<ExploreItem> {
        val rijks = rijksApi ?: return cached(sourceKey(SOURCE_RIJKS))
        return refresh(SOURCE_RIJKS) {
            val page = rijks.search("painting")
            val ids = page.orderedItems.map { it.id }
                .filter { it.isNotBlank() }.shuffled().take(minOf(limit, RIJKS_SAMPLE))
            mapCapped(ids, DETAIL_CONCURRENCY) { id ->
                val root = rijks.objectById(id).jsonObject
                val image = rijksImage(root)
                val title = rijksTitle(root)
                if (image.isBlank() || title.isBlank()) null else ExploreItem(
                    id = "$SOURCE_RIJKS-${id.substringAfterLast('/')}", title = title, artist = rijksArtist(root), imageUrl = rijksSized(image, "!800,800"), printUrl = rijksSized(image, "!2400,2400"), category = "油画" )
            }.take(limit) } }
    suspend fun refreshGetty(limit: Int = 24): List<ExploreItem> {
        val getty = gettyApi ?: return cached(sourceKey(SOURCE_GETTY))
        return refresh(SOURCE_GETTY) {
            val resp = getty.search(GETTY_BROWSE_QUERIES.random(), GETTY_MAX)
            gettyItems(getty, resp.data.take(GETTY_MAX), limit) } }
    suspend fun refreshSmk(limit: Int = 24): List<ExploreItem> {
        val smk = smkApi ?: return cached(sourceKey(SOURCE_SMK))
        return refresh(SOURCE_SMK) {
            val rows = PAGE_SIZE * 2
            val probe = smk.search(keys = "*", rows = 1, offset = 0)
            val maxOffset = (probe.found - rows).coerceAtLeast(0)
            val offset = if (maxOffset == 0) 0 else Random.nextInt(0, maxOffset + 1)
            smk.search(keys = "*", rows = rows, offset = offset).items
                .filter { it.publicDomain }
                .mapNotNull { it.toItem() }
                .distinctBy { it.id }.shuffled()
                .take(limit) } }
    suspend fun refreshDpm(limit: Int = 24): List<ExploreItem> {
        val dpm = dpmApi ?: return cached(sourceKey(SOURCE_DPM))
        return refresh(SOURCE_DPM) {
            val probe = dpm.query(DpmQuery(page = 1, categoryList = listOf(DPM_PAINTING_CATEGORY)))
            val pages = probe.pagecount.coerceAtLeast(1)
            val page = if (pages <= 1) 1 else Random.nextInt(1, pages + 1)
            val resp = if (page == 1) probe else
                dpm.query(DpmQuery(page = page, categoryList = listOf(DPM_PAINTING_CATEGORY)))
            resp.rows.mapNotNull { it.toItem() }.distinctBy { it.id }.shuffled().take(limit) } }
    private suspend fun searchDpm(query: String, limit: Int): List<ExploreItem> {
        val dpm = dpmApi ?: return emptyList()
        val resp = dpm.query( DpmQuery(page = 1, keyWord = query, categoryList = listOf(DPM_PAINTING_CATEGORY)) )
        return resp.rows.mapNotNull { it.toItem() }.distinctBy { it.id }.take(limit) }
    suspend fun refreshSi(limit: Int = 24): List<ExploreItem> {
        if (!siEnabled) return cached(sourceKey(SOURCE_SI))
        val si = siApi ?: return cached(sourceKey(SOURCE_SI))
        return refresh(SOURCE_SI) {
            val probe = si.search(q = SI_PAINTING_QUERY, rows = 1, start = 0)
            val total = probe.response?.rowCount ?: 0
            if (total <= 0) emptyList() else {
                val rows = PAGE_SIZE * 2
                val maxStart = (total - rows).coerceAtLeast(0)
                val start = if (maxStart == 0) 0 else Random.nextInt(0, maxStart + 1)
                val page = si.search(q = SI_PAINTING_QUERY, rows = rows, start = start)
                page.response?.rows.orEmpty()
                    .mapNotNull { it.toItem() }
                    .distinctBy { it.id }.shuffled()
                    .take(limit) } } }
    private suspend fun searchSi(query: String, limit: Int): List<ExploreItem> {
        if (!siEnabled) return emptyList()
        val si = siApi ?: return emptyList()
        val first = si.search(q = siQuery(query), rows = limit, start = 0).response?.rows.orEmpty()
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
        if (first.isNotEmpty()) return first.take(limit)
        val longest = query.split(SI_WHITESPACE_RE).maxByOrNull { it.length } ?: return emptyList()
        if (longest.equals(query.trim(), true)) return emptyList()
        return si.search(q = siQuery(longest), rows = limit, start = 0).response?.rows.orEmpty()
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
            .take(limit) }
    suspend fun refreshMia(limit: Int = 24): List<ExploreItem> {
        val mia = miaApi ?: return cached(sourceKey(SOURCE_MIA))
        return refresh(SOURCE_MIA) {
            val query = MIA_BROWSE_QUERIES.random()
            val rows = PAGE_SIZE * 2
            val total = mia.search(query, size = 1, from = 0).hits.total.value
            val maxFrom = (total - rows).coerceAtLeast(0)
            val from = if (maxFrom == 0) 0 else Random.nextInt(0, maxFrom + 1)
            mia.search(query, size = rows, from = from).hits.hits
                .map { it.source }
                .filter { it.isUsable }
                .mapNotNull { it.toItem() }
                .distinctBy { it.id }.shuffled()
                .take(limit) } }
    private suspend fun searchMia(query: String, limit: Int): List<ExploreItem> {
        val mia = miaApi ?: return emptyList()
        val q = miaQuery(query)
        if (q.isBlank()) return emptyList()
        return mia.search(q, size = limit * 2, from = 0).hits.hits
            .map { it.source }
            .filter { it.isUsable }
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
            .take(limit) }
    suspend fun refreshTretyakov(limit: Int = 24): List<ExploreItem> {
        val tretyakov = tretyakovApi ?: return cached(sourceKey(SOURCE_TRETYAKOV))
        return try {
            val probe = tretyakov.get(pageNum = 1)
            val pages = probe.data.pageCount.coerceAtLeast(1)
            val page = if (pages <= 1) 1 else Random.nextInt(1, pages + 1)
            val resp = if (page == 1) probe else tretyakov.get(pageNum = page)
            val items = TretyakovHighlights.merge( resp.data.items
                    .mapNotNull { it.toItem() }
                    .distinctBy { it.id }.shuffled(), limit )
            if (items.isEmpty()) {
                TretyakovHighlights.merge(cached(sourceKey(SOURCE_TRETYAKOV)), limit)
            } else {
                store(items, sourceKey(SOURCE_TRETYAKOV))
                items }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TretyakovHighlights.merge(cached(sourceKey(SOURCE_TRETYAKOV)), limit) } }
    private suspend fun searchTretyakov(query: String, limit: Int): List<ExploreItem> {
        if (tretyakovApi == null) return emptyList()
        val pool = TretyakovHighlights.merge(
            cached(sourceKey(SOURCE_TRETYAKOV)).ifEmpty { refreshTretyakov(RIJKS_SAMPLE) }, RIJKS_SAMPLE )
        val filtered = ExploreFilter.apply(pool, "全部", query)
        return if (TretyakovHighlights.matches(query)) {
            TretyakovHighlights.merge(filtered, limit)
        } else {
            filtered.take(limit) } }
    suspend fun refreshYale(limit: Int = 24): List<ExploreItem> {
        val fallback = yaleIndex?.browse(limit).orEmpty()
        val lux = luxApi ?: return fallback.ifEmpty { cached(sourceKey(SOURCE_YALE)) }
        return refresh(SOURCE_YALE) {
            // Same cancellation tolerance as purgeLegacyOnce: searchAll() wraps
            // each source in withTimeoutOrNull, so a timeout must degrade this
            // source to the bundled index rather than fail the fan-out.
            try {
                val term = YALE_BROWSE_ARTISTS.random()
                val probe = lux.search(miaQuery(term), page = 1)
                val total = probe.partOf.firstOrNull()?.totalItems ?: 0
                val pages = ((total / 20).coerceAtLeast(1)).coerceAtMost(YALE_MAX_PAGE)
                val page = Random.nextInt(1, pages + 1)
                val refs = (if (page == 1) probe else lux.search(miaQuery(term), page = page)).orderedItems
                    .filter { it.type == "HumanMadeObject" }
                mapCapped(refs, DETAIL_CONCURRENCY) { ref -> luxWorkToItem(lux, ref.id) }.take(limit)
            } catch (_: Exception) {
                emptyList()
            }.ifEmpty { fallback } } }
    private suspend fun searchYale(query: String, limit: Int): List<ExploreItem> {
        val local = yaleIndex?.search(query, limit).orEmpty()
        val lux = luxApi ?: return local
        val q = miaQuery(query)
        if (q.isBlank()) return local
        val items = try {
            val refs = lux.search(q, page = 1).orderedItems
                .filter { it.type == "HumanMadeObject" }.take(limit)
            mapCapped(refs, DETAIL_CONCURRENCY) { ref -> luxWorkToItem(lux, ref.id) }.take(limit)
        } catch (_: Exception) {
            emptyList()
        }
        return items.ifEmpty { local } }
    private suspend fun luxWorkToItem(lux: LuxApi, refId: String): ExploreItem? {
        val obj = lux.objectById(refId.substringAfterLast('/'))
        val thumb = obj.representation.firstOrNull()?.digitally_shown_by
            ?.firstOrNull()?.access_point?.firstOrNull()?.id.orEmpty()
        val m = YALE_THUMB_RE.find(thumb) ?: return null
        if (m.groupValues[1] !in YALE_UNITS) return null
        val manifest = lux.manifest(
            "https://manifests.collections.yale.edu/${m.groupValues[1]}/obj/${m.groupValues[2]}" )
        val rights = yaleRights(manifest) ?: return null
        if (YALE_OPEN_RIGHTS.none { rights.contains(it, true) }) return null
        val iiif = YALE_IIIF_RE.find(manifest.toString())?.value ?: return null
        return obj.toItem(iiif) }
    private fun yaleRights(manifest: JsonObject): String? = findImageUseRights(manifest) ?: (manifest["rights"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf {
                it.contains("creativecommons.org/publicdomain/zero", true) ||
                    it.contains("creativecommons.org/publicdomain/mark", true) }
            ?.let { "CC0" }
    private suspend fun gettyItems( getty: GettyApi, records: List<GettyRecord>, limit: Int
    ): List<ExploreItem> = mapCapped(records, DETAIL_CONCURRENCY) { rec ->
        val url = rec.manifest?.url
        if (url.isNullOrBlank()) return@mapCapped null
        val manifest = getty.manifest(url)
        val imageId = GETTY_IMAGE_RE.find(manifest.toString())?.groupValues?.get(1)
        if (imageId.isNullOrBlank()) return@mapCapped null
        val category = classifyGetty(gettyMeta(manifest, "object type"), gettyMeta(manifest, "material"))
        rec.toItem(imageId, category)
    }.take(limit)
    private suspend fun searchVa(query: String, limit: Int): List<ExploreItem> {
        val va = vaApi ?: return emptyList()
        return va.search(q = query, pageSize = limit, page = 1)
            .records.mapNotNull { it.toItem() }.distinctBy { it.id }.take(limit) }
    private suspend fun searchGetty(query: String, limit: Int): List<ExploreItem> {
        val getty = gettyApi ?: return emptyList()
        val cap = minOf(GETTY_MAX, limit)
        val resp = getty.search(query, cap)
        return gettyItems(getty, resp.data.take(cap), cap) }
    private suspend fun searchSmk(query: String, limit: Int): List<ExploreItem> {
        val smk = smkApi ?: return emptyList()
        return smk.search(keys = query, rows = minOf(limit, PAGE_SIZE * 2), offset = 0).items
            .filter { it.publicDomain }
            .mapNotNull { it.toItem() }
            .distinctBy { it.id }
            .take(limit) }
    private suspend fun searchRijks(query: String, limit: Int): List<ExploreItem> {
        if (rijksApi == null) return emptyList()
        val pool = cached(sourceKey(SOURCE_RIJKS)).ifEmpty { refreshRijks(limit) }
        return ExploreFilter.apply(pool, "全部", query).take(limit) }
    private suspend fun purgeLegacyOnce() {
        if (legacyPurged) return
        legacyPurged = true
        // Deliberately cancellation-tolerant: this runs at the head of `search()`,
        // which callers wrap in `withTimeoutOrNull`. Re-throwing a timeout's
        // cancellation here would fail the whole fan-out instead of letting the
        // timed-out source degrade. Nothing downstream depends on the purge
        // having finished -- it only drops pre-`source:` cache keys.
        try {
            dao.deleteLegacySourceKeys()
        } catch (_: Exception) {
        } }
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
                            null } }
                }.awaitAll() }
            out += part.filterNotNull() }
        return out }
    private fun interleave(lists: List<List<ExploreItem>>): List<ExploreItem> {
        val out = ArrayList<ExploreItem>(lists.sumOf { it.size })
        var index = 0
        while (true) {
            var added = false
            for (list in lists) {
                if (index < list.size) {
                    out += list[index]
                    added = true } }
            if (!added) break
            index++ }
        return out.distinctBy { it.id } }
    private fun allHallResult( bySource: Map<String, List<ExploreItem>>, failed: Set<String>
    ): ExploreResult {
        val sources = activeSearchSources()
        val items = interleave(sources.mapNotNull { bySource[it] })
        return ExploreResult( items = items, degraded = failed.size == sources.size || (failed.isNotEmpty() && items.isEmpty())
        ) }
    private suspend fun store(items: List<ExploreItem>, key: String, keepExisting: Boolean = false) {
        purgeLegacyOnce()
        val nowWall = clock.millis()
        // 两个 now 语义不同：节流用秒表，TTL 截止点用壁钟（库里的 fetchedAt 是壁钟写的）。
        val nowElapsed = elapsed.millis()
        if (pruneIsDue(nowElapsed, lastPruneAt, PRUNE_INTERVAL_MS)) {
            lastPruneAt = nowElapsed
            dao.pruneOlderThan(nowWall - CACHE_TTL_MS) }
        val rows = items.map {
            ExploreCache(it.id, key, it.title, it.artist, it.imageUrl, it.printUrl, it.category, nowWall) }
        if (keepExisting) dao.insertIfAbsent(rows) else dao.replaceBySource(key, rows) }
    private suspend fun fetchType(type: String): List<ClevelandArtwork> {
        val collected = LinkedHashMap<Int, ClevelandArtwork>()
        val probe = api.list(limit = 1, skip = 0, type = type)
        val maxSkip = (probe.info.total - PAGE_SIZE).coerceAtLeast(0)
        val skip = if (maxSkip == 0) 0 else Random.nextInt(0, maxSkip + 1)
        api.list(limit = PAGE_SIZE, skip = skip, type = type)
            .data.forEach { if (hasWebImage(it)) collected[it.id] = it }
        return collected.values.toList() }
    suspend fun localSearch(query: String, limit: Int = LOCAL_SEARCH_LIMIT): List<ExploreItem> =
        localIndex.search(query, limit)
    fun invalidateLocalSearch() = localIndex.invalidate()
    suspend fun cached(source: String? = null): List<ExploreItem> {
        purgeLegacyOnce()
        val rows = if (source == null) {
            dao.recent(CACHE_SCAN_LIMIT)
        } else {
            val bare = source.removeSuffix(":")
            dao.bySource(if (source.endsWith(":")) source else "$bare:", bare, 24) }
        return rows
            .distinctBy { it.sourceId }.take(24)
            .map { ExploreItem(it.sourceId, it.title, it.artist, it.imageUrl, it.printUrl, it.category) } }
    suspend fun remember(items: List<ExploreItem>, key: String) = store(items, key)
    suspend fun byId(sourceId: String): ExploreItem? {
        val c = dao.byId(sourceId)
        if (c != null) {
            return ExploreItem(c.sourceId, c.title, c.artist, c.imageUrl, c.printUrl, c.category) }
        return withContext(Dispatchers.Default) { localIndex.byId(sourceId) } }
    companion object {
        private const val TAG = "ExploreRepository"
        const val PAGE_SIZE = 12
        const val SEARCH_LIMIT = 40
        const val LOCAL_SEARCH_LIMIT = 24
        private const val SEARCH_ALL_LIMIT = 16
        const val CACHE_SCAN_LIMIT = 400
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
        const val SOURCE_STAEDEL = "staedel"
        const val SOURCE_LOUVRE = "louvre"
        const val SOURCE_NGL = "ngl"
        const val SOURCE_PUSHKIN = "pushkin"
        const val SOURCE_WHITNEY = "whitney"
        const val SOURCE_PINAKOTHEK = "pinakothek"
        const val SOURCE_CAPODIMONTE = "capodimonte"
        const val SOURCE_HERMITAGE = "hermitage"
        const val SOURCE_PRADO = "prado"
        const val SOURCE_UFFIZI = "uffizi"
        const val SOURCE_SMB = "smb"
        const val SOURCE_ORSAY = "orsay"
        const val SOURCE_KHM = "khm"
        const val SOURCE_THYSSEN = "thyssen"
        const val SOURCE_ACCADEMIA = "accademia"
        const val SOURCE_PITTI = "pitti"
        const val SOURCE_DRESDEN = "dresden"
        const val SOURCE_BRERA = "brera"
        const val SOURCE_MFA = "mfa"
        const val SOURCE_BORGHESE = "borghese"
        const val SOURCE_ARTIC = "artic"
        const val SOURCE_MAURITSHUIS = "mauritshuis"
        const val SOURCE_VANGOGH = "vangogh"
        /** Search-only halls backed by the WGA catalogue: no museum door, global search only. */
        val SEARCH_ONLY_SOURCES = listOf( SOURCE_HERMITAGE, SOURCE_PRADO, SOURCE_UFFIZI, SOURCE_SMB, SOURCE_ORSAY, SOURCE_KHM,
            SOURCE_THYSSEN, SOURCE_ACCADEMIA, SOURCE_PITTI, SOURCE_DRESDEN, SOURCE_BRERA, SOURCE_MFA, SOURCE_BORGHESE, SOURCE_ARTIC,
            SOURCE_MAURITSHUIS, SOURCE_VANGOGH )
        val SEARCH_ALL_SOURCES = listOf( SOURCE_CLEVELAND, SOURCE_VA, SOURCE_RIJKS, SOURCE_GETTY, SOURCE_MET, SOURCE_TRETYAKOV, SOURCE_DPM, SOURCE_NGA, SOURCE_NATIONALMUSEUM, SOURCE_MIA,
            SOURCE_SMK, SOURCE_SI, SOURCE_YALE, SOURCE_STAEDEL, SOURCE_LOUVRE, SOURCE_NGL, SOURCE_PUSHKIN, SOURCE_WHITNEY, SOURCE_PINAKOTHEK, SOURCE_CAPODIMONTE ) +
            SEARCH_ONLY_SOURCES
        private const val SEARCH_ALL_TIMEOUT_MS = 15_000L
        val PICTORIAL_TYPES = listOf("Painting", "Print", "Drawing")
        private const val VA_MAX_PAGE = 60
        private const val RIJKS_SAMPLE = 24
        private const val GETTY_MAX = 16
        private const val DETAIL_CONCURRENCY = 6
        private const val DPM_PAINTING_CATEGORY = 17
        private val VA_BROWSE_QUERIES = listOf("painting", "portrait", "landscape", "watercolour", "oil painting", "still life")
        private val GETTY_BROWSE_QUERIES = listOf("monet", "van gogh", "rembrandt", "landscape", "portrait", "still life")
        private val MIA_BROWSE_QUERIES = listOf("painting", "portrait", "landscape", "oil painting", "still life", "watercolor")
        private val YALE_BROWSE_ARTISTS = listOf("turner", "constable", "monet", "whistler", "manet", "degas", "homer")
        private const val YALE_MAX_PAGE = 40 } }

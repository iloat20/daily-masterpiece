package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.net.GettyApi
import com.dailymasterpiece.app.data.net.DpmApi
import com.dailymasterpiece.app.data.net.DpmQuery
import com.dailymasterpiece.app.data.net.DpmResponse
import com.dailymasterpiece.app.data.net.DpmRow
import com.dailymasterpiece.app.data.net.GettyManifestRef
import com.dailymasterpiece.app.data.net.GettyRecord
import com.dailymasterpiece.app.data.net.GettyResponse
import com.dailymasterpiece.app.data.net.MiaApi
import com.dailymasterpiece.app.data.net.MiaHit
import com.dailymasterpiece.app.data.net.MiaHits
import com.dailymasterpiece.app.data.net.MiaObject
import com.dailymasterpiece.app.data.net.MiaSearchResponse
import com.dailymasterpiece.app.data.net.MiaTotal
import com.dailymasterpiece.app.data.net.LuxAccessPoint
import com.dailymasterpiece.app.data.net.LuxAgent
import com.dailymasterpiece.app.data.net.LuxApi
import com.dailymasterpiece.app.data.net.LuxConcept
import com.dailymasterpiece.app.data.net.LuxDigitalObject
import com.dailymasterpiece.app.data.net.LuxObject
import com.dailymasterpiece.app.data.net.LuxPartOf
import com.dailymasterpiece.app.data.net.LuxProduction
import com.dailymasterpiece.app.data.net.LuxProductionPart
import com.dailymasterpiece.app.data.net.LuxRef
import com.dailymasterpiece.app.data.net.LuxRepresentation
import com.dailymasterpiece.app.data.net.LuxSearchResponse
import com.dailymasterpiece.app.data.net.LuxTimespan
import com.dailymasterpiece.app.data.net.TretyakovApi
import com.dailymasterpiece.app.data.net.TretyakovAuthor
import com.dailymasterpiece.app.data.net.TretyakovItem
import com.dailymasterpiece.app.data.net.TretyakovPage
import com.dailymasterpiece.app.data.net.TretyakovResponse
import com.dailymasterpiece.app.data.net.TretyakovStyle
import com.dailymasterpiece.app.data.repo.TretyakovHighlights
import com.dailymasterpiece.app.data.net.RijksApi
import com.dailymasterpiece.app.data.net.RijksPage
import com.dailymasterpiece.app.data.net.RijksRef
import com.dailymasterpiece.app.data.net.SiContent
import com.dailymasterpiece.app.data.net.SiEnvelope
import com.dailymasterpiece.app.data.net.SiFreetext
import com.dailymasterpiece.app.data.net.SiMedia
import com.dailymasterpiece.app.data.net.SiNonRepeating
import com.dailymasterpiece.app.data.net.SiOnlineMedia
import com.dailymasterpiece.app.data.net.SiPage
import com.dailymasterpiece.app.data.net.SiRow
import com.dailymasterpiece.app.data.net.SiText
import com.dailymasterpiece.app.data.net.SmithsonianApi
import com.dailymasterpiece.app.data.net.SmkApi
import com.dailymasterpiece.app.data.net.SmkItem
import com.dailymasterpiece.app.data.net.SmkName
import com.dailymasterpiece.app.data.net.SmkResponse
import com.dailymasterpiece.app.data.net.SmkTitle
import com.dailymasterpiece.app.data.net.VaApi
import com.dailymasterpiece.app.data.net.VaInfo
import com.dailymasterpiece.app.data.net.VaMaker
import com.dailymasterpiece.app.data.net.VaRecord
import com.dailymasterpiece.app.data.net.VaResponse
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.data.repo.SI_PAINTING_QUERY
import com.dailymasterpiece.app.data.repo.miaQuery
import com.dailymasterpiece.app.data.repo.siQuery
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeVaApi(private val records: List<VaRecord>) : VaApi {
    val queries = mutableListOf<String?>()
    override suspend fun search(q: String?, pageSize: Int, page: Int, imagesExist: Int): VaResponse {
        queries.add(q)
        return VaResponse(VaInfo(records.size, 1, 1), records)
    }
}

class FakeGettyApi(
    private val records: List<GettyRecord>,
    private val manifest: JsonElement
) : GettyApi {
    var manifestCalls = 0
    override suspend fun search(q: String, size: Int) = GettyResponse(records.size, records)
    override suspend fun manifest(url: String): JsonElement {
        manifestCalls++
        return manifest
    }
}

class FakeRijksApi(private val ids: List<String>, private val detail: JsonElement) : RijksApi {
    override suspend fun search(type: String) = RijksPage(ids.map { RijksRef(it) })
    override suspend fun objectById(url: String) = detail
}

class FakeSmkApi(private val items: List<SmkItem>) : SmkApi {
    val keysUsed = mutableListOf<String>()
    override suspend fun search(keys: String, filters: String, rows: Int, offset: Int): SmkResponse {
        keysUsed.add(keys)
        return SmkResponse(found = items.size, rows = rows, offset = offset, items = items)
    }
}

class FakeDpmApi(private val rows: List<DpmRow>, private val pages: Int = 1) : DpmApi {
    val queries = mutableListOf<DpmQuery>()
    override suspend fun query(body: DpmQuery): DpmResponse {
        queries.add(body)
        return DpmResponse(
            recordcount = rows.size, pagesize = 32, pagecount = pages,
            currentPage = body.page, rows = rows
        )
    }
}

class FakeSiApi(
    private val browseRows: List<SiRow>,
    private val searchRows: Map<String, List<SiRow>> = emptyMap()
) : SmithsonianApi {
    val queries = mutableListOf<String>()
    override suspend fun search(q: String, rows: Int, start: Int, key: String): SiEnvelope {
        queries.add(q)
        // EDAN writes every restriction inside `q`; the browse call is exactly
        // the painting filter, a keyword call is "<term> AND <filter>".
        val matched = if (q == SI_PAINTING_QUERY) browseRows
        else searchRows[q.substringBefore(" AND ")].orEmpty()
        return SiEnvelope(status = 200, response = SiPage(rowCount = matched.size, rows = matched))
    }
}

/**
 * Fixtures below are trimmed copies of live responses, keeping the exact field
 * shapes that the mappers depend on (snake_case, Linked Art nesting, IIIF ids).
 */
class MuseumSourcesTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val vaPayload = """
        {"info":{"record_count":113649,"pages":9970,"page":1},
         "records":[{"systemNumber":"O429002","accessionNumber":"IS.58-1963","objectType":"Painting",
         "_primaryTitle":"Krishna painting Radha",
         "_primaryMaker":{"name":"Keyt, George","association":"maker"},
         "_primaryImageId":"2006AM2326","_primaryDate":"1948","_primaryPlace":"Sri Lanka"}]}
    """.trimIndent()

    private val gettyManifest = """
        {"metadata":[
          {"label":{"en":["Artist/Maker"]},"value":{"en":["Claude Monet"]}},
          {"label":{"en":["Material"]},"value":{"en":["Oil on canvas"]}}],
         "thumbnail":[{"id":"https://media.getty.edu/iiif/image/6d1d6b93-71bb-41f1-9ffd-48e49f3adbe8/full/!600,600/0/default.jpg",
           "service":[{"id":"https://media.getty.edu/iiif/image/6d1d6b93-71bb-41f1-9ffd-48e49f3adbe8"}]}]}
    """.trimIndent()

    private fun rijksDetail(imageId: String) = """
        {"id":"https://id.rijksmuseum.nl/200100988",
         "identified_by":[
           {"type":"Identifier","classified_as":[{"notation":[{"@language":"en","@value":"object number"}]}],"content":"SK-C-1726"},
           {"type":"Name","content":"Misty Sea"}],
         "produced_by":{"part":[{"timespan":{"begin_of_the_begin":"1899-01-01T00:00:00Z"},
           "carried_out_by":[{"type":"Person","notation":[{"@language":"en","@value":"Jan Toorop"}]}]}]},
         "subject_of":[{"digitally_carried_by":[{"access_point":[{"id":"$imageId"}]}]}]}
    """.trimIndent()

    @Test
    fun vaPayloadParsesLiveShape() {
        val decoded = json.decodeFromString(VaResponse.serializer(), vaPayload)
        assertEquals(113649, decoded.info.recordCount)
        val rec = decoded.records.single()
        assertEquals("O429002", rec.systemNumber)
        assertEquals("Krishna painting Radha", rec.title)
        assertEquals("2006AM2326", rec.imageId)
        assertEquals("Keyt, George", rec.maker?.name)
        assertEquals("Painting", rec.objectType)
        assertEquals("Sri Lanka", rec.place)
    }

    @Test
    fun vaBrowseBuildsIiiifUrlsAndCategory() = runBlocking {
        val api = FakeVaApi(
            listOf(
                VaRecord(
                    systemNumber = "O1", title = "Portrait", maker = VaMaker("Rembrandt"),
                    imageId = "2006AM2326", objectType = "Painting", place = "Netherlands"
                ),
                VaRecord(systemNumber = "O2", title = "Block print", imageId = "2015HK9614", objectType = "Woodblock print"),
                VaRecord(systemNumber = "O3", title = "No image", imageId = "")
            )
        )
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), vaApi = api)
        val items = repo.browse(ExploreRepository.SOURCE_VA).items

        assertEquals(2, items.size) // the record without an image id is dropped
        val first = items.first { it.id == "va-O1" }
        assertEquals("https://framemark.vam.ac.uk/collections/2006AM2326/full/!800,800/0/default.jpg", first.imageUrl)
        assertEquals("https://framemark.vam.ac.uk/collections/2006AM2326/full/!2400,2400/0/default.jpg", first.printUrl)
        assertEquals("油画", first.category)
        assertEquals("版画", items.first { it.id == "va-O2" }.category)
    }

    @Test
    fun vaSearchForwardsQueryAndCachesUnderQueryKey() = runBlocking {
        val api = FakeVaApi(listOf(VaRecord(systemNumber = "O9", title = "Monet study", imageId = "X1", objectType = "Painting")))
        val dao = FakeExploreDao()
        val res = ExploreRepository(FakeClevelandApi(emptyMap()), dao, vaApi = api)
            .search(ExploreRepository.SOURCE_VA, "Monet")
        assertEquals(1, res.items.size)
        assertEquals(listOf("Monet"), api.queries)
        assertEquals("va:monet", dao.store["va-O9"]?.source)
    }

    @Test
    fun gettyManifestResolvesImageAndCategory() = runBlocking {
        val rec = GettyRecord(
            primary_name = "Water Lilies", object_number = "98.PA.164",
            producers = emptyList(),
            manifest = GettyManifestRef(url = "https://media.getty.edu/iiif/manifest/3/9b0ac82e")
        )
        val api = FakeGettyApi(listOf(rec), Json.parseToJsonElement(gettyManifest))
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), gettyApi = api)
            .browse(ExploreRepository.SOURCE_GETTY).items

        assertEquals(1, items.size)
        val item = items.single()
        assertEquals("getty-98.PA.164", item.id)
        assertEquals(
            "https://media.getty.edu/iiif/image/6d1d6b93-71bb-41f1-9ffd-48e49f3adbe8/full/!800,800/0/default.jpg",
            item.imageUrl
        )
        assertEquals(
            "https://media.getty.edu/iiif/image/6d1d6b93-71bb-41f1-9ffd-48e49f3adbe8/full/!2400,2400/0/default.jpg",
            item.printUrl
        )
        // "Oil on canvas" from the manifest, not the (missing) object type.
        assertEquals("油画", item.category)
        assertEquals(1, api.manifestCalls)
    }

    @Test
    fun gettyRecordWithoutManifestIsDropped() = runBlocking {
        val api = FakeGettyApi(listOf(GettyRecord(primary_name = "Untitled")), Json.parseToJsonElement("{}"))
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), gettyApi = api)
            .browse(ExploreRepository.SOURCE_GETTY).items
        assertTrue(items.isEmpty())
        assertEquals(0, api.manifestCalls)
    }

    @Test
    fun rijksFullImageUrlIsRewrittenNotAppended() = runBlocking {
        val full = "https://iiif.micr.io/mPymb/full/max/0/default.jpg"
        val api = FakeRijksApi(listOf("https://id.rijksmuseum.nl/200100988"), Json.parseToJsonElement(rijksDetail(full)))
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), rijksApi = api)
            .browse(ExploreRepository.SOURCE_RIJKS).items

        val item = items.single()
        assertEquals("Misty Sea", item.title)
        assertEquals("Jan Toorop", item.artist)
        assertEquals("https://iiif.micr.io/mPymb/full/!800,800/0/default.jpg", item.imageUrl)
        assertEquals("https://iiif.micr.io/mPymb/full/!2400,2400/0/default.jpg", item.printUrl)
        assertEquals("油画", item.category)
    }

    @Test
    fun rijksBareServiceIdGetsSizedPath() = runBlocking {
        val api = FakeRijksApi(listOf("https://id.rijksmuseum.nl/200100988"), Json.parseToJsonElement(rijksDetail("https://iiif.micr.io/abc123")))
        val item = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), rijksApi = api)
            .browse(ExploreRepository.SOURCE_RIJKS).items.single()
        assertEquals("https://iiif.micr.io/abc123/full/!800,800/0/default.jpg", item.imageUrl)
    }

    @Test
    fun rijksSearchFiltersTheBrowsePool() = runBlocking {
        val api = FakeRijksApi(
            listOf("https://id.rijksmuseum.nl/1"),
            Json.parseToJsonElement(rijksDetail("https://iiif.micr.io/abc123"))
        )
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), rijksApi = api)
        repo.browse(ExploreRepository.SOURCE_RIJKS)

        val hit = repo.search(ExploreRepository.SOURCE_RIJKS, "Misty")
        assertEquals(1, hit.items.size)
        assertFalse(hit.degraded)

        val miss = repo.search(ExploreRepository.SOURCE_RIJKS, "monet")
        assertTrue(miss.items.isEmpty())
    }

    @Test
    fun smkBrowseKeepsPublicDomainAndMapsDanishTypes() = runBlocking {
        val api = FakeSmkApi(
            listOf(
                SmkItem(
                    objectNumber = "KKS1", titles = listOf(SmkTitle("Møns Klint")),
                    artist = listOf("Søren L. Lange"), objectNames = listOf(SmkName("Maleri")),
                    imageIiifId = "https://iip.smk.dk/iiif/jp2/a.jp2", publicDomain = true
                ),
                SmkItem(
                    objectNumber = "KKS2", titles = listOf(SmkTitle("Radering")),
                    objectNames = listOf(SmkName("Grafik")),
                    imageIiifId = "https://iip.smk.dk/iiif/jp2/b.jp2", publicDomain = true
                ),
                SmkItem(
                    objectNumber = "KKS3", titles = listOf(SmkTitle("Not PD")),
                    imageIiifId = "https://iip.smk.dk/iiif/jp2/c.jp2", publicDomain = false
                )
            )
        )
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), smkApi = api)
            .browse(ExploreRepository.SOURCE_SMK).items

        assertEquals(2, items.size)
        val painting = items.first { it.id == "smk-KKS1" }
        assertEquals("Møns Klint", painting.title)
        assertEquals("Søren L. Lange", painting.artist)
        assertEquals("https://iip.smk.dk/iiif/jp2/a.jp2/full/!800,800/0/default.jpg", painting.imageUrl)
        assertEquals("https://iip.smk.dk/iiif/jp2/a.jp2/full/!2400,2400/0/default.jpg", painting.printUrl)
        assertEquals("油画", painting.category)
        assertEquals("版画", items.first { it.id == "smk-KKS2" }.category)
    }

    @Test
    fun smkSearchForwardsKeys() = runBlocking {
        val api = FakeSmkApi(
            listOf(
                SmkItem(
                    objectNumber = "KKS9", titles = listOf(SmkTitle("Aften i stuen")),
                    objectNames = listOf(SmkName("Maleri")),
                    imageIiifId = "https://iip.smk.dk/iiif/jp2/z.jp2", publicDomain = true
                )
            )
        )
        val res = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), smkApi = api)
            .search(ExploreRepository.SOURCE_SMK, "Hammershøi")
        assertEquals(1, res.items.size)
        assertTrue(api.keysUsed.contains("Hammershøi"))
    }

    @Test
    fun dpmBrowseStripsHighlightMarkupAndResizesImages() = runBlocking {
        val api = FakeDpmApi(
            listOf(
                DpmRow(
                    uuid = "u1",
                    name = """明人<span style="color: #e5ba87;">清明上河图</span>卷""",
                    suggestName = "明人清明上河图卷",
                    categoryName = "绘画", dynastyName = "明", hasImage = "1",
                    centerImage = "https://cos.example/relic/1/a.png"
                ),
                DpmRow(uuid = "u2", suggestName = "无图", hasImage = "0")
            )
        )
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), dpmApi = api)
            .browse(ExploreRepository.SOURCE_DPM).items

        val item = items.single()
        assertEquals("dpm-u1", item.id)
        assertEquals("明人清明上河图卷", item.title)
        assertEquals("", item.artist) // 故宫 list API has no maker field
        assertEquals("中国画", item.category)
        assertEquals("https://cos.example/relic/1/a.png?imageMogr2/thumbnail/800x/format/jpg", item.imageUrl)
        assertEquals("https://cos.example/relic/1/a.png", item.printUrl)
    }

    @Test
    fun dpmSearchScopesToPaintings() = runBlocking {
        val api = FakeDpmApi(
            listOf(
                DpmRow(
                    uuid = "u9", suggestName = "千里江山图", categoryName = "绘画",
                    hasImage = "1", centerImage = "https://cos.example/relic/9/z.png"
                )
            )
        )
        val res = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), dpmApi = api)
            .search(ExploreRepository.SOURCE_DPM, "江山")
        assertEquals(1, res.items.size)
        val body = api.queries.first { it.keyWord != null }
        assertEquals("江山", body.keyWord)
        assertEquals(listOf(17), body.categoryList)
    }

    // -----------------------------------------------------------------------
    // Smithsonian (EDAN) — payload from api.si.edu, 2026-11-14.
    // -----------------------------------------------------------------------

    private val siPayload = """
        {"status":200,"response":{"rowCount":4904,"rows":[
          {"id":"ld1-1643399857816-1643399863630-0","title":"William T. Evans","unitCode":"SAAM",
           "content":{
             "descriptiveNonRepeating":{
               "record_ID":"saam_1909.7.35","unit_code":"SAAM",
               "record_link":"https://americanart.si.edu/artwork/william-t-evans-19945",
               "metadata_usage":{"access":"CC0"},
               "online_media":{"media":[{"idsId":"SAAM-1909.7.35_1",
                 "guid":"http://n2t.net/ark:/65665/bj94dd1c2f8","type":"Images",
                 "usage":{"access":"CC0"},"width":2279,"height":2880,
                 "content":"https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1",
                 "maxsize":3000,"thumbnail":"https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1",
                 "resources":[{"label":"High-resolution TIFF","url":"https://ids.si.edu/ids/download?id=SAAM-1909.7.35_1.tif"}]}]}},
             "freetext":{
               "name":[{"label":"Artist","content":"Alphonse Jongers, born Mezieres, France 1872-died Montreal, Quebec, Canada 1945"},
                       {"label":"Sitter","content":"William Thomas Evans"}],
               "date":[{"label":"Date","content":"(c. 1900)"}],
               "physicalDescription":[{"label":"Medium","content":"Oil on canvas"},{"label":"Dimensions","content":"30 x 25 in."}],
               "objectType":[{"label":"Type","content":"Painting"}]},
             "indexedStructured":{"object_type":["Paintings"],"name":["Evans, William Thomas","Jongers, Alphonse"]}}}]}}
    """.trimIndent()

    private val siBrowseRows = listOf(
        SiRow(
            id = "ld1-a", title = "William T. Evans",
            content = SiContent(
                descriptiveNonRepeating = SiNonRepeating(
                    recordId = "saam_1909.7.35", unitCode = "SAAM",
                    onlineMedia = SiOnlineMedia(listOf(SiMedia(idsId = "SAAM-1909.7.35_1", content = "https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1")))
                ),
                freetext = SiFreetext(
                    name = listOf(SiText("Artist", "Alphonse Jongers, born Mezieres, France 1872-died Montreal, Quebec, Canada 1945")),
                    physicalDescription = listOf(SiText("Medium", "Oil on canvas"))
                )
            )
        ),
        SiRow(
            id = "ld1-b", title = "Young Girl",
            content = SiContent(
                descriptiveNonRepeating = SiNonRepeating(
                    recordId = "npg_x",
                    onlineMedia = SiOnlineMedia(listOf(SiMedia(idsId = "NPG-X_1", content = "https://ids.si.edu/ids/deliveryService?id=NPG-X_1")))
                ),
                freetext = SiFreetext(
                    name = listOf(SiText("Artist", "Unidentified Artist"), SiText("Sitter", "A Girl")),
                    physicalDescription = listOf(SiText("Medium", "Watercolor on ivory"))
                )
            )
        )
    )

    @Test
    fun siPayloadParsesLiveShape() {
        val decoded = json.decodeFromString(SiEnvelope.serializer(), siPayload)
        assertEquals(200, decoded.status)
        val page = decoded.response!!
        assertEquals(4904, page.rowCount)
        val dnr = page.rows.single().content.descriptiveNonRepeating!!
        assertEquals("saam_1909.7.35", dnr.recordId)
        assertEquals("SAAM", dnr.unitCode)
        val media = dnr.onlineMedia?.media?.single()
        assertEquals("SAAM-1909.7.35_1", media?.idsId)
        assertEquals("https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1", media?.content)
    }

    @Test
    fun siBrowseMapsArtistMediumAndCategory() = runBlocking {
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), siApi = FakeSiApi(siBrowseRows), siEnabled = true)
            .browse(ExploreRepository.SOURCE_SI).items

        assertEquals(2, items.size)
        val signed = items.first { it.id == "si-saam_1909.7.35" }
        assertEquals("William T. Evans", signed.title)
        // The bio ("born Mezieres, France 1872-died …") is not part of the name.
        assertEquals("Alphonse Jongers", signed.artist)
        assertEquals("https://ids.si.edu/ids/deliveryService?id=SAAM-1909.7.35_1&max=800", signed.imageUrl)
        assertEquals("油画", signed.category)
        val anonymous = items.first { it.id == "si-npg_x" }
        assertEquals("", anonymous.artist)
        assertEquals("其他", anonymous.category) // watercolor is not an oil painting
    }

    @Test
    fun siQueryStripsLuceneSyntaxAndPassesCleanTerms() {
        assertEquals(SI_PAINTING_QUERY, siQuery("   "))
        val q = siQuery("(monet):\"water lilies\"")
        assertTrue(q.startsWith("monet water lilies AND "))
        assertTrue(q.endsWith(SI_PAINTING_QUERY))
    }

    @Test
    fun siSearchRetriesOnTheLongestToken() = runBlocking {
        val hit = siBrowseRows.first().copy()
        val api = FakeSiApi(siBrowseRows, mapOf("whistler" to listOf(hit)))
        val res = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), siApi = api, siEnabled = true)
            .search(ExploreRepository.SOURCE_SI, "john singer whistler")

        assertEquals(1, res.items.size)
        assertEquals(2, api.queries.size)
        assertTrue(api.queries[0].startsWith("john singer whistler AND "))
        assertTrue(api.queries[1].startsWith("whistler AND "))
    }

    @Test
    fun siMissDoesNotFallBackToBrowseCache() = runBlocking {
        val api = FakeSiApi(siBrowseRows, mapOf("whistler" to emptyList()))
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), siApi = api, siEnabled = true)
        repo.browse(ExploreRepository.SOURCE_SI)
        assertTrue(repo.search(ExploreRepository.SOURCE_SI, "whistler").items.isEmpty())
    }

    // Mia's list response mixes licensed and image-less records into every
    // query, and carries no ready-made image URL — only the cache coordinates.
    private val miaRows = listOf(
        MiaObject(
            id = 10436, title = "Grainstack, Sun in the Mist", artist = "Claude Monet",
            lifeDate = "French, 1840–1926", dated = "1891", medium = "Oil on canvas",
            classification = "Paintings", department = "European Art",
            creditline = "Gift of Ruth and Bruce Dayton",
            publicAccess = 1, image = "valid", rightsType = "Public Domain",
            cacheLocation = "010000\\400\\30\\10436", primaryRendition = "mia_4000303.jpg"
        ),
        MiaObject(
            id = 2, title = "Modern Work", classification = "Paintings",
            publicAccess = 1, image = "valid", rightsType = "In Copyright",
            cacheLocation = "010000\\000\\10\\2", primaryRendition = "mia_2.jpg"
        ),
        MiaObject(
            id = 3, title = "No Image", classification = "Paintings",
            publicAccess = 1, image = "", rightsType = "Public Domain"
        )
    )

    @Test
    fun miaBrowseFiltersNonPdAndBuildsImageUrls() = runBlocking {
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), miaApi = FakeMiaApi(miaRows))
            .browse(ExploreRepository.SOURCE_MIA).items

        assertEquals(1, items.size)
        val monet = items.single()
        assertEquals("mia-10436", monet.id)
        assertEquals("Grainstack, Sun in the Mist", monet.title)
        assertEquals("Claude Monet", monet.artist)
        assertEquals("油画", monet.category)
        assertEquals(
            "https://img.artsmia.org/web_objects_cache/010000/400/30/10436/mia_4000303_400.jpg",
            monet.imageUrl
        )
        assertTrue(monet.printUrl.endsWith("mia_4000303_full.jpg"))
    }

    @Test
    fun miaQueryKeepsLettersDigitsAndEncodesSpaces() {
        assertEquals("monet", miaQuery("(monet):"))
        assertEquals("van%20gogh", miaQuery("  van   gogh! "))
        assertEquals("", miaQuery("???"))
    }

    @Test
    fun miaSearchPassesTheEncodedTerm() = runBlocking {
        val api = FakeMiaApi(miaRows, mapOf("monet" to miaRows.take(1)))
        val res = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), miaApi = api)
            .search(ExploreRepository.SOURCE_MIA, "monet!!")

        assertEquals(1, res.items.size)
        assertEquals("monet", api.queries.single())
    }

    // Tretyakov list rows: picture URLs are separate arrays, style English
    // names replace a missing medium field.
    private val tretyakovRows = listOf(
        TretyakovItem(
            id = 8409, name = "Pines Illuminated by the Sun",
            author = listOf(TretyakovAuthor(id = "1", name = "Ivan Shishkin")),
            style = listOf(TretyakovStyle(name = "пейзаж", propertyNameEnValue = "Landscape")),
            picture = listOf("https://cdn.tretyakov.ru/mytretyakov/1/a/1.jpg"),
            pictureBig = listOf("https://cdn.tretyakov.ru/mytretyakov/1/a/big.jpg"),
            pictureThumb = listOf("https://cdn.tretyakov.ru/mytretyakov/1/a/thumb/1_x1.jpg")
        ),
        TretyakovItem(
            id = 8471, name = "Print Study",
            author = listOf(TretyakovAuthor(id = "2", name = "Anna Ostroukhova")),
            style = listOf(TretyakovStyle(name = "графика", propertyNameEnValue = "Graphic Art")),
            picture = listOf("https://cdn.tretyakov.ru/mytretyakov/2/b/2.jpg")
        ),
        // No author -> not attributable, must be skipped like Cleveland rows.
        TretyakovItem(id = 8472, name = "Sculpture", style = emptyList())
    )

    @Test
    fun tretyakovBrowseMapsAuthorStyleAndImageTiers() = runBlocking {
        val api = FakeTretyakovApi(mapOf(1 to tretyakovRows))
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), tretyakovApi = api)
            .browse(ExploreRepository.SOURCE_TRETYAKOV).items

        assertEquals(3, items.size)
        assertEquals(TretyakovHighlights.pinned.id, items.first().id)
        val shishkin = items.first { it.id == "tretyakov-8409" }
        assertEquals("Ivan Shishkin", shishkin.artist)
        assertEquals("油画", shishkin.category)
        assertEquals("https://cdn.tretyakov.ru/mytretyakov/1/a/thumb/1_x1.jpg", shishkin.imageUrl)
        assertEquals("https://cdn.tretyakov.ru/mytretyakov/1/a/big.jpg", shishkin.printUrl)
        val graphic = items.first { it.id == "tretyakov-8471" }
        // pictureThumb missing -> falls back to picture for the grid.
        assertEquals(graphic.imageUrl, graphic.printUrl)
        assertEquals("版画", graphic.category)
    }

    @Test
    fun tretyakovBrowseWalksRandomPages() = runBlocking {
        val p1 = listOf(tretyakovRows[0])
        val p2 = listOf(tretyakovRows[1])
        val api = FakeTretyakovApi(mapOf(1 to p1, 2 to p2))
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), tretyakovApi = api)
        // The walk picks a page at random, so ten draws hit only one page about
        // once in five hundred runs. Forty makes that a rounding error.
        val ids = (1..40).map { repo.browse(ExploreRepository.SOURCE_TRETYAKOV).items }
        val pageFirstIds = ids.mapNotNull { items ->
            items.firstOrNull { it.id != TretyakovHighlights.pinned.id }?.id
        }

        // A two-page gallery must eventually show both pages' works; the
        // pinned highlight is first on every draw and must not mask that.
        assertEquals(2, pageFirstIds.distinct().size)
        assertTrue(api.pageNumbers.any { it == 2 })
    }

    @Test
    fun tretyakovSearchFiltersTheLocalPool() = runBlocking {
        val api = FakeTretyakovApi(mapOf(1 to tretyakovRows))
        val repo = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), tretyakovApi = api)
        repo.browse(ExploreRepository.SOURCE_TRETYAKOV)
        val res = repo.search(ExploreRepository.SOURCE_TRETYAKOV, "swan")

        assertTrue(res.items.isEmpty()) // "swan" not in the 2-work pool + pin
        val hit = repo.search(ExploreRepository.SOURCE_TRETYAKOV, "shishkin")
        assertEquals(1, hit.items.size)
        val dnieper = repo.search(ExploreRepository.SOURCE_TRETYAKOV, "第聂伯")
        assertEquals(1, dnieper.items.size)
        assertEquals(TretyakovHighlights.pinned.id, dnieper.items.single().id)
    }

    // Yale Lux fixtures: the search returns bare references; the object detail
    // carries the maker inline and the media thumbnail URL that names the
    // institution; the manifest carries rights and the IIIF service.
    private val luxObject = LuxObject(
        id = "https://lux.collections.yale.edu/data/object/1111",
        _label = "Dort, or Dordrecht",
        classified_as = listOf(LuxConcept(_label = "painting")),
        representation = listOf(
            LuxRepresentation(
                digitally_shown_by = listOf(
                    LuxDigitalObject(
                        access_point = listOf(
                            LuxAccessPoint(id = "https://media.collections.yale.edu/thumbnail/ycba/obj/34")
                        )
                    )
                )
            )
        ),
        produced_by = LuxProduction(
            part = listOf(
                LuxProductionPart(carried_out_by = listOf(LuxAgent(_label = "Joseph Mallord William Turner")))
            ),
            timespan = LuxTimespan(begin_of_the_begin = "1817")
        )
    )

    private fun luxRepo(rights: String?, thumbnailUnit: String = "ycba"): FakeLuxApi {
        val obj = if (thumbnailUnit == "ycba") luxObject else luxObject.copy(
            representation = listOf(
                LuxRepresentation(
                    digitally_shown_by = listOf(
                        LuxDigitalObject(
                            access_point = listOf(
                                LuxAccessPoint(id = "https://media.collections.yale.edu/thumbnail/$thumbnailUnit/obj/9")
                            )
                        )
                    )
                )
            )
        )
        return FakeLuxApi(
            refs = listOf(LuxRef(id = "https://lux.collections.yale.edu/data/object/1111", type = "HumanMadeObject")),
            objects = mapOf("1111" to obj),
            manifests = mapOf(
                "https://manifests.collections.yale.edu/ycba/obj/34" to
                    luxManifestJson("https://images.collections.yale.edu/iiif/2/ycba:4f227f08", rights),
                "https://manifests.collections.yale.edu/ylc/obj/9" to
                    luxManifestJson("https://images.collections.yale.edu/iiif/2/ylc:x", rights)
            )
        )
    }

    @Test
    fun luxBrowseResolvesRightsAndIiifImages() = runBlocking {
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), luxApi = luxRepo("No Copyright - United States"))
            .browse(ExploreRepository.SOURCE_YALE).items

        assertEquals(1, items.size)
        val turner = items.single()
        assertEquals("yale-1111", turner.id)
        assertEquals("Dort, or Dordrecht", turner.title)
        assertEquals("Joseph Mallord William Turner", turner.artist)
        assertEquals("油画", turner.category)
        assertEquals(
            "https://images.collections.yale.edu/iiif/2/ycba:4f227f08/full/!800,800/0/default.jpg",
            turner.imageUrl
        )
        assertTrue(turner.printUrl.endsWith("/full/!2400,2400/0/default.jpg"))
    }

    @Test
    fun luxSkipsWorksWithoutAnOpenRightsStatement() = runBlocking {
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), luxApi = luxRepo("Copyright Yale University"))
            .browse(ExploreRepository.SOURCE_YALE).items
        assertTrue(items.isEmpty())
    }

    @Test
    fun luxSkipsNonMuseumUnits() = runBlocking {
        val items = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), luxApi = luxRepo("No Copyright - United States", thumbnailUnit = "ylc"))
            .browse(ExploreRepository.SOURCE_YALE).items
        assertTrue(items.isEmpty())
    }

    @Test
    fun luxSearchPassesTheCleanedTerm() = runBlocking {
        val api = luxRepo("No Copyright - United States")
        val res = ExploreRepository(FakeClevelandApi(emptyMap()), FakeExploreDao(), luxApi = api)
            .search(ExploreRepository.SOURCE_YALE, "turner!!")

        assertEquals(1, res.items.size)
        assertEquals("turner", api.queries.single())
    }

    /** The shape Yale actually serves: "Image Use Rights" is on the canvas
     *  image, while top-level metadata only says "Copyright Statement". */
    private fun luxCanvasRightsManifest(iiifId: String, rights: String): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(iiifId))
        put("rights", JsonPrimitive("https://creativecommons.org/publicdomain/zero/1.0/"))
        putJsonArray("metadata") {
            add(buildJsonObject {
                put("label", buildJsonObject { putJsonArray("en") { add(JsonPrimitive("Copyright Statement")) } })
                put("value", buildJsonObject { putJsonArray("en") { add(JsonPrimitive("Public Domain")) } })
            })
        }
        putJsonArray("items") {
            add(buildJsonObject {
                putJsonArray("images") {
                    add(buildJsonObject {
                        put("id", JsonPrimitive(iiifId))
                        putJsonArray("metadata") {
                            add(buildJsonObject {
                                put("label", buildJsonObject { putJsonArray("en") { add(JsonPrimitive("Image Use Rights")) } })
                                put("value", buildJsonObject { putJsonArray("en") { add(JsonPrimitive(rights)) } })
                            })
                        }
                    })
                }
            })
        }
    }

    private fun luxRepoWithManifest(manifest: JsonObject): ExploreRepository =
        ExploreRepository(
            FakeClevelandApi(emptyMap()), FakeExploreDao(),
            luxApi = FakeLuxApi(
                refs = listOf(LuxRef(id = "https://lux.collections.yale.edu/data/object/1111", type = "HumanMadeObject")),
                objects = mapOf("1111" to luxObject),
                manifests = mapOf("https://manifests.collections.yale.edu/ycba/obj/34" to manifest)
            )
        )

    @Test
    fun luxReadsCanvasLevelImageUseRights() = runBlocking {
        val manifest = luxCanvasRightsManifest(
            "https://images.collections.yale.edu/iiif/2/ycba:4f227f08",
            "No Copyright: You can copy, modify, distribute and perform the work. (CC0 1.0)"
        )
        val items = luxRepoWithManifest(manifest).browse(ExploreRepository.SOURCE_YALE).items
        assertEquals(1, items.size)
        assertEquals("Dort, or Dordrecht", items.single().title)
    }

    @Test
    fun luxAcceptsTopLevelCc0RightsUri() = runBlocking {
        val manifest = buildJsonObject {
            put("id", JsonPrimitive("https://images.collections.yale.edu/iiif/2/ycba:4f227f08"))
            put("rights", JsonPrimitive("https://creativecommons.org/publicdomain/zero/1.0/"))
        }
        assertEquals(1, luxRepoWithManifest(manifest).browse(ExploreRepository.SOURCE_YALE).items.size)
    }

    @Test
    fun luxRejectsRestrictedCanvasRightsEvenWithCc0Uri() = runBlocking {
        val manifest = luxCanvasRightsManifest(
            "https://images.collections.yale.edu/iiif/2/ycba:4f227f08",
            "Copyright Yale University"
        )
        assertTrue(luxRepoWithManifest(manifest).browse(ExploreRepository.SOURCE_YALE).items.isEmpty())
    }
}

class FakeMiaApi(
    private val browseRows: List<MiaObject>,
    private val searchRows: Map<String, List<MiaObject>> = emptyMap()
) : MiaApi {
    val queries = mutableListOf<String>()
    override suspend fun search(query: String, size: Int, from: Int): MiaSearchResponse {
        queries.add(query)
        val matched = searchRows[query] ?: browseRows
        val window = matched.drop(from).take(size)
        return MiaSearchResponse(MiaHits(MiaTotal(matched.size), window.map { MiaHit(it) }))
    }
}

class FakeTretyakovApi(private val pages: Map<Int, List<TretyakovItem>>) : TretyakovApi {
    val pageNumbers = mutableListOf<Int>()
    override suspend fun get(lang: String, pageNum: Int): TretyakovResponse {
        pageNumbers.add(pageNum)
        val items = pages[pageNum] ?: emptyList()
        return TretyakovResponse(true, TretyakovPage(items, pageCount = pages.size, count = pages.values.sumOf { it.size }))
    }
}

class FakeLuxApi(
    private val refs: List<LuxRef>,
    private val objects: Map<String, LuxObject>,
    private val manifests: Map<String, JsonObject>
) : LuxApi {
    val queries = mutableListOf<String>()
    override suspend fun search(q: String, page: Int): LuxSearchResponse {
        queries.add(q)
        return LuxSearchResponse(partOf = listOf(LuxPartOf(refs.size)), orderedItems = refs)
    }

    override suspend fun objectById(uuid: String): LuxObject = objects[uuid] ?: LuxObject()
    override suspend fun manifest(url: String): JsonObject = manifests[url] ?: JsonObject(emptyMap())
}

private fun luxManifestJson(iiifId: String, rights: String?): JsonObject = buildJsonObject {
    put("id", JsonPrimitive(iiifId))
    val md = buildJsonArray {
        if (rights != null) {
            add(buildJsonObject {
                put("label", buildJsonObject { putJsonArray("en") { add(JsonPrimitive("Image Use Rights")) } })
                put("value", buildJsonObject { putJsonArray("en") { add(JsonPrimitive(rights)) } })
            })
        }
    }
    put("metadata", md)
}

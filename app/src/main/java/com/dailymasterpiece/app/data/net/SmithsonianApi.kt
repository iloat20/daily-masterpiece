package com.dailymasterpiece.app.data.net

import com.dailymasterpiece.app.BuildConfig
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@Serializable
data class SiText(val label: String = "", val content: String = "")

@Serializable
data class SiMedia(
    val idsId: String = "",
    /** Ready-made delivery URL; `&max=` controls the rendition size. */
    val content: String = "",
    val width: Int = 0,
    val height: Int = 0
)

@Serializable
data class SiOnlineMedia(val media: List<SiMedia> = emptyList())

@Serializable
data class SiNonRepeating(
    @SerialName("record_ID") val recordId: String = "",
    @SerialName("unit_code") val unitCode: String = "",
    @SerialName("online_media") val onlineMedia: SiOnlineMedia? = null
)

@Serializable
data class SiFreetext(
    val name: List<SiText> = emptyList(),
    val date: List<SiText> = emptyList(),
    val physicalDescription: List<SiText> = emptyList()
)

@Serializable
data class SiContent(
    val descriptiveNonRepeating: SiNonRepeating? = null,
    val freetext: SiFreetext? = null
)

@Serializable
data class SiRow(
    val id: String = "",
    val title: String = "",
    val content: SiContent = SiContent()
)

@Serializable
data class SiPage(
    @SerialName("rowCount") val rowCount: Int = 0,
    val rows: List<SiRow> = emptyList()
)

@Serializable
data class SiEnvelope(val status: Int = 0, val response: SiPage? = null)

/**
 * Smithsonian Open Access (EDAN). One endpoint covers 19 museums; the key comes
 * from api.data.gov and is injected through local.properties, never committed.
 *
 * Note on filters: the documented `fq` parameter is silently ignored by this
 * endpoint — `q=monet&fq=unit_code:SAAM` still returns library records — so
 * every restriction has to be written inside [q] as `field:value`.
 */
interface SmithsonianApi {
    @GET("openaccess/api/v1.0/search")
    suspend fun search(
        @Query("q") q: String,
        @Query("rows") rows: Int,
        @Query("start") start: Int = 0,
        @Query("api_key") key: String = BuildConfig.SI_API_KEY
    ): SiEnvelope
}

object SmithsonianModule {
    /** A hall that cannot authenticate must not appear as an empty room. */
    val isConfigured: Boolean get() = BuildConfig.SI_API_KEY.isNotBlank()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: SmithsonianApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.si.edu/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SmithsonianApi::class.java)
    }
}

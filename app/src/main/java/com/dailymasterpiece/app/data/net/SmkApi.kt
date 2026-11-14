package com.dailymasterpiece.app.data.net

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
data class SmkTitle(val title: String = "")

@Serializable
data class SmkName(val name: String = "")

@Serializable
data class SmkDate(val period: String = "", val start: String = "")

/**
 * SMK (Statens Museum for Kunst, Denmark) open art API. Anonymous, no key, and
 * `keys=` gives real keyword search — `image_iiifId` is already the IIIF
 * service base, so a grid renders without extra requests.
 */
@Serializable
data class SmkItem(
    @SerialName("object_number") val objectNumber: String = "",
    val titles: List<SmkTitle> = emptyList(),
    val artist: List<String> = emptyList(),
    @SerialName("production_date") val productionDate: List<SmkDate> = emptyList(),
    @SerialName("object_names") val objectNames: List<SmkName> = emptyList(),
    val techniques: List<String> = emptyList(),
    @SerialName("image_iiif_id") val imageIiifId: String = "",
    @SerialName("image_thumbnail") val imageThumbnail: String = "",
    @SerialName("public_domain") val publicDomain: Boolean = false
)

@Serializable
data class SmkResponse(
    val found: Int = 0,
    val rows: Int = 0,
    val offset: Int = 0,
    val items: List<SmkItem> = emptyList()
)

interface SmkApi {
    @GET("api/v1/art/search/")
    suspend fun search(
        @Query("keys") keys: String = "*",
        @Query("filters") filters: String = """[has_image:true]""",
        @Query("rows") rows: Int = 24,
        @Query("offset") offset: Int = 0
    ): SmkResponse
}

object SmkModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: SmkApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.smk.dk/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SmkApi::class.java)
    }
}

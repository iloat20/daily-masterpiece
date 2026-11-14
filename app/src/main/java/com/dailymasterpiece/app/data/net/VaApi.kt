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
data class VaInfo(
    @SerialName("record_count") val recordCount: Int = 0,
    val pages: Int = 0,
    val page: Int = 1
)

@Serializable
data class VaMaker(val name: String = "")

/**
 * A V&A search hit. The API is the only source used here that returns the
 * IIIF image id inline, so one request per page is enough to render a grid.
 */
@Serializable
data class VaRecord(
    val systemNumber: String = "",
    @SerialName("_primaryTitle") val title: String = "",
    @SerialName("_primaryMaker") val maker: VaMaker? = null,
    @SerialName("_primaryDate") val date: String = "",
    @SerialName("_primaryPlace") val place: String = "",
    @SerialName("_primaryImageId") val imageId: String = "",
    val objectType: String = "",
    val accessionNumber: String = ""
)

@Serializable
data class VaResponse(
    val info: VaInfo = VaInfo(),
    val records: List<VaRecord> = emptyList()
)

interface VaApi {
    @GET("v2/objects/search")
    suspend fun search(
        @Query("q") q: String? = null,
        @Query("page_size") pageSize: Int = 50,
        @Query("page") page: Int = 1,
        @Query("images_exist") imagesExist: Int = 1
    ): VaResponse
}

object VaModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: VaApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.vam.ac.uk/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(VaApi::class.java)
    }
}

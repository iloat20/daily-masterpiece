package com.dailymasterpiece.app.data.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/**
 * Minneapolis Institute of Art (Mia). The endpoint is a thin Elasticsearch
 * wrapper whose query is a path segment (`/monet`, `/painting`), so keyword
 * search and browse (`/painting`) share one call. Paging is plain `from/size`.
 */
@Serializable
data class MiaTotal(val value: Int = 0)

@Serializable
data class MiaHits(
    val total: MiaTotal = MiaTotal(),
    val hits: List<MiaHit> = emptyList()
)

@Serializable
data class MiaHit(@SerialName("_source") val source: MiaObject = MiaObject())

/**
 * One object record. [cacheLocation] and [primaryRendition] build the image
 * URL — the search response carries no ready-made image link:
 * `img.artsmia.org/web_objects_cache/{cache}/{rendition minus .jpg}_{size}.jpg`.
 */
@Serializable
data class MiaObject(
    val id: Int = 0,
    val title: String = "",
    val artist: String = "",
    @SerialName("life_date") val lifeDate: String = "",
    val dated: String = "",
    val medium: String = "",
    val dimension: String = "",
    val classification: String = "",
    val department: String = "",
    val creditline: String = "",
    val culture: String = "",
    @SerialName("public_access") val publicAccess: Int = 0,
    val image: String = "",
    @SerialName("rights_type") val rightsType: String = "",
    @SerialName("Cache_Location") val cacheLocation: String = "",
    @SerialName("Primary_RenditionNumber") val primaryRendition: String = ""
)

@Serializable
data class MiaSearchResponse(val hits: MiaHits = MiaHits())

interface MiaApi {
    @GET("{query}")
    suspend fun search(
        @Path("query", encoded = true) query: String,
        @Query("size") size: Int = 24,
        @Query("from") from: Int = 0
    ): MiaSearchResponse
}

object MiaModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: MiaApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://search.artsmia.org/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MiaApi::class.java)
    }
}

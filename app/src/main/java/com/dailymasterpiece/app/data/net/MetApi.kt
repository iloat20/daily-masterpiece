package com.dailymasterpiece.app.data.net

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@Serializable
data class MetSearchResponse(val total: Int = 0, val objectIDs: List<Int>? = null)

@Serializable
data class MetObject(
    val objectID: Int = 0,
    val title: String = "",
    val artistDisplayName: String = "",
    val objectDate: String = "",
    val medium: String = "",
    val department: String = "",
    val accessionNumber: String = "",
    val isPublicDomain: Boolean = false,
    val primaryImageSmall: String = "",
    val objectURL: String = ""
)

interface MetApi {
    // v1 search was retired on 2026-10-01; v1.1 is the supported endpoint.
    @GET("public/collection/v1.1/search")
    suspend fun search(
        @Query("isHighlight") isHighlight: Boolean = true,
        @Query("hasImages") hasImages: Boolean = true,
        @Query("q") q: String? = null
    ): MetSearchResponse

    @GET("public/collection/v1/objects/{id}")
    suspend fun objectById(@Path("id") id: Int): MetObject
}

object MetModule {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: MetApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://collectionapi.metmuseum.org/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MetApi::class.java)
    }
}

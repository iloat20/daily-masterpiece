package com.dailymasterpiece.app.data.net

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

@Serializable
data class GettyProducer(
    val primary_name: String = "",
    val role: List<String> = emptyList()
)

@Serializable
data class GettyManifestRef(
    val url: String = "",
    val attribution: List<String> = emptyList()
)

@Serializable
data class GettyRecord(
    val primary_name: String = "",
    val object_number: String = "",
    val accession_number: String = "",
    val date_created: String = "",
    val producers: List<GettyProducer> = emptyList(),
    val manifest: GettyManifestRef? = null
)

@Serializable
data class GettyResponse(
    val total: Int = 0,
    val data: List<GettyRecord> = emptyList()
)

interface GettyApi {
    @GET("art/collection/api/search")
    suspend fun search(
        @Query("q") q: String,
        @Query("size") size: Int = 24
    ): GettyResponse

    /**
     * The search hit carries no image URL: the IIIF image id only appears
     * inside the manifest, so each work costs one extra request.
     */
    @GET
    suspend fun manifest(@Url url: String): JsonElement
}

object GettyModule {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: GettyApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.getty.edu/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GettyApi::class.java)
    }
}

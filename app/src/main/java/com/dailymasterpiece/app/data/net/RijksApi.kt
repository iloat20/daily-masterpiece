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

/** Linked Art reference: only the id is needed before fetching the object. */
@Serializable
data class RijksRef(val id: String = "")

@Serializable
data class RijksPage(
    val orderedItems: List<RijksRef> = emptyList(),
    val next: RijksRef? = null
)

/**
 * Rijksmuseum Linked Art. Its search endpoint rejects `q` (400 Unsupported
 * query parameter) and only pages forward with an opaque token, so this source
 * is browse-only: pick a page of paintings and fetch details for a sample.
 */
interface RijksApi {
    @GET("search/collection")
    suspend fun search(@Query("type") type: String = "painting"): RijksPage

    @GET
    suspend fun objectById(@Url url: String): JsonElement
}

object RijksModule {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: RijksApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://data.rijksmuseum.nl/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RijksApi::class.java)
    }
}

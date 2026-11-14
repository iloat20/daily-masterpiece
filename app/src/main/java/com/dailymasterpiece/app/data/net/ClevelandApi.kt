package com.dailymasterpiece.app.data.net

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface ClevelandApi {
    @GET("api/artworks/")
    suspend fun list(
        @Query("has_image") hasImage: Int = 1,
        @Query("limit") limit: Int = 24,
        @Query("skip") skip: Int = 0,
        @Query("type") type: String? = null,
        // Free-text search across title / creator / description.
        @Query("q") q: String? = null
    ): ClevelandResponse
}

object NetModule {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * One connection pool, dispatcher and DNS cache for every museum API.
     * Each module derives its own timeouts with `newBuilder()`, which shares
     * those resources instead of paying for a dozen private thread pools.
     */
    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(UserAgentInterceptor())
            .addInterceptor(RetryInterceptor())
            .build()
    }

    val clevelandApi: ClevelandApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://openaccess-api.clevelandart.org/")
            .client(shared)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ClevelandApi::class.java)
    }
}

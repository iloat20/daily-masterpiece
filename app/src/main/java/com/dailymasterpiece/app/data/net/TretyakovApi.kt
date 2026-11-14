package com.dailymasterpiece.app.data.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/**
 * "My Tretyakov" (my.tretyakov.ru) — the Tretyakov Gallery's virtual-gallery
 * API. Unofficial (no published contract), but live and stable enough that the
 * museum's own app depends on it.
 *
 * Verified request language (the `debug` block echoes accepted filter keys):
 *  - `lang=en` switches to the English-translated subset (~1.7k works, English
 *    titles/authors) — far more useful for display than the full Russian set.
 *  - `pageNum` pages through it (50 works per page, `pageCount` from the body).
 *    `page`, `author`, `q` are accepted into the filter but ignored by query
 *    logic — so this is a browse-only source, keyword search is local.
 */
@Serializable
data class TretyakovAuthor(val id: String = "", val name: String = "", val nameRaw: String = "")

@Serializable
data class TretyakovStyle(val id: Int = 0, val name: String = "", val propertyNameEnValue: String = "")

@Serializable
data class TretyakovItem(
    val id: Int = 0,
    val code: String? = null,
    val name: String = "",
    val author: List<TretyakovAuthor> = emptyList(),
    val style: List<TretyakovStyle> = emptyList(),
    val picture: List<String> = emptyList(),
    val pictureBig: List<String> = emptyList(),
    val pictureThumb: List<String> = emptyList(),
    val period: String? = null
)

@Serializable
data class TretyakovPage(
    val items: List<TretyakovItem> = emptyList(),
    val pageCount: Int = 0,
    val count: Int = 0
)

@Serializable
data class TretyakovResponse(val status: Boolean = false, val data: TretyakovPage = TretyakovPage())

interface TretyakovApi {
    @GET("api/v1/gallery/get/")
    suspend fun get(
        @Query("lang") lang: String = "en",
        @Query("pageNum") pageNum: Int = 1
    ): TretyakovResponse
}

object TretyakovModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    // The Tretyakov endpoint is slow; newBuilder() keeps the shared pool.
    private val client by lazy {
        NetModule.shared.newBuilder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .build()
    }

    val api: TretyakovApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://my.tretyakov.ru/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TretyakovApi::class.java)
    }
}

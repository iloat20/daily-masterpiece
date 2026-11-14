package com.dailymasterpiece.app.data.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/**
 * Yale Lux (lux.collections.yale.edu) — the joint catalogue of Yale's museums
 * and libraries. Linked Art JSON-LD, anonymous. The museums' paintings live on
 * `item` records: an [LuxObject] carries the maker inline
 * (produced_by → part → carried_out_by → _label) and its image through
 * representation → digitally_shown_by → access_point, whose URL encodes the
 * institution (`/thumbnail/ycba/obj/34`).
 *
 * High-resolution pixels and the rights statement live one hop away, in the
 * IIIF manifest `manifests.collections.yale.edu/{unit}/obj/{id}`: its metadata
 * carries "Image Use Rights" (e.g. "No Copyright - United States") and the
 * `images.collections.yale.edu/iiif/2/{unit}:{uuid}` service, which serves any
 * size. Two requests per work — the price of Linked Art.
 */
@Serializable
data class LuxRef(val id: String = "", val type: String = "", val _label: String = "")

@Serializable
data class LuxPartOf(val totalItems: Int = 0)

@Serializable
data class LuxSearchResponse(
    val partOf: List<LuxPartOf> = emptyList(),
    val orderedItems: List<LuxRef> = emptyList()
)

@Serializable
data class LuxConcept(val id: String = "", val _label: String = "")

@Serializable
data class LuxAccessPoint(val id: String = "")

@Serializable
data class LuxDigitalObject(val access_point: List<LuxAccessPoint> = emptyList())

@Serializable
data class LuxRepresentation(val digitally_shown_by: List<LuxDigitalObject> = emptyList())

@Serializable
data class LuxAgent(val id: String = "", val type: String = "", val _label: String = "")

@Serializable
data class LuxProductionPart(val carried_out_by: List<LuxAgent> = emptyList())

@Serializable
data class LuxProduction(
    val part: List<LuxProductionPart> = emptyList(),
    val timespan: LuxTimespan = LuxTimespan()
)

@Serializable
data class LuxTimespan(val begin_of_the_begin: String = "")

@Serializable
data class LuxObject(
    val id: String = "",
    val _label: String = "",
    val classified_as: List<LuxConcept> = emptyList(),
    val representation: List<LuxRepresentation> = emptyList(),
    val produced_by: LuxProduction = LuxProduction()
)

interface LuxApi {
    /** Lux pages are 1-based — `page=0` answers with an empty collection. */
    @GET("api/search/item")
    suspend fun search(
        @Query("q") q: String,
        @Query("page") page: Int = 1
    ): LuxSearchResponse

    @GET("data/object/{uuid}")
    suspend fun objectById(@Path("uuid") uuid: String): LuxObject

    /** The manifest lives on another host; the full URL is built by the caller. */
    @GET
    suspend fun manifest(@Url url: String): JsonObject
}

object LuxModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: LuxApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://lux.collections.yale.edu/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(LuxApi::class.java)
    }
}

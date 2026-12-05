package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
@Serializable
data class LuxRef(val id: String = "", val type: String = "", val _label: String = "")
@Serializable
data class LuxPartOf(val totalItems: Int = 0)
@Serializable
data class LuxSearchResponse( val partOf: List<LuxPartOf> = emptyList(), val orderedItems: List<LuxRef> = emptyList() )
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
data class LuxProduction( val part: List<LuxProductionPart> = emptyList(), val timespan: LuxTimespan = LuxTimespan() )
@Serializable
data class LuxTimespan(val begin_of_the_begin: String = "")
@Serializable
data class LuxObject( val id: String = "", val _label: String = "", val classified_as: List<LuxConcept> = emptyList(), val representation: List<LuxRepresentation> = emptyList(),
    val produced_by: LuxProduction = LuxProduction() )
interface LuxApi {
    @GET("api/search/item")
    suspend fun search( @Query("q") q: String, @Query("page") page: Int = 1 ): LuxSearchResponse
    @GET("data/object/{uuid}")
    suspend fun objectById(@Path("uuid") uuid: String): LuxObject
    @GET
    suspend fun manifest(@Url url: String): JsonObject }
object LuxModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    val api: LuxApi by lazy {
        NetModule.create("https://lux.collections.yale.edu/", LuxApi::class.java, json) } }

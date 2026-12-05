package com.dailymasterpiece.app.data.net
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
@Serializable
data class MiaTotal(val value: Int = 0)
@Serializable
data class MiaHits( val total: MiaTotal = MiaTotal(), val hits: List<MiaHit> = emptyList() )
@Serializable
data class MiaHit(@SerialName("_source") val source: MiaObject = MiaObject())
@Serializable
data class MiaObject( val id: Int = 0, val title: String = "", val artist: String = "", @SerialName("life_date") val lifeDate: String = "", val dated: String = "", val medium: String = "", val dimension: String = "",
    val classification: String = "", val department: String = "", val creditline: String = "", val culture: String = "", @SerialName("public_access") val publicAccess: Int = 0, val image: String = "",
    @SerialName("rights_type") val rightsType: String = "", @SerialName("Cache_Location") val cacheLocation: String = "", @SerialName("Primary_RenditionNumber") val primaryRendition: String = "" )
@Serializable
data class MiaSearchResponse(val hits: MiaHits = MiaHits())
interface MiaApi {
    @GET("{query}")
    suspend fun search( @Path("query", encoded = true) query: String, @Query("size") size: Int = 24, @Query("from") from: Int = 0
    ): MiaSearchResponse }
object MiaModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    val api: MiaApi by lazy { NetModule.create("https://search.artsmia.org/", MiaApi::class.java, json) } }

package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
@Serializable
data class MetSearchResponse(val total: Int = 0, val objectIDs: List<Int>? = null)
@Serializable
data class MetObject( val objectID: Int = 0, val title: String = "", val artistDisplayName: String = "", val objectDate: String = "", val medium: String = "", val department: String = "", val accessionNumber: String = "",
    val isPublicDomain: Boolean = false, val primaryImageSmall: String = "", val objectURL: String = "" )
interface MetApi {
    @GET("public/collection/v1.1/search")
    suspend fun search( @Query("isHighlight") isHighlight: Boolean = true, @Query("hasImages") hasImages: Boolean = true, @Query("q") q: String? = null ): MetSearchResponse
    @GET("public/collection/v1/objects/{id}")
    suspend fun objectById(@Path("id") id: Int): MetObject }
object MetModule {
    private val json = Json { ignoreUnknownKeys = true }
    val api: MetApi by lazy {
        NetModule.create("https://collectionapi.metmuseum.org/", MetApi::class.java, json) } }

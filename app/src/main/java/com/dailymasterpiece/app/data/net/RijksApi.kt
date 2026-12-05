package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
@Serializable
data class RijksRef(val id: String = "")
@Serializable
data class RijksPage( val orderedItems: List<RijksRef> = emptyList(), val next: RijksRef? = null )
interface RijksApi {
    @GET("search/collection")
    suspend fun search(@Query("type") type: String = "painting"): RijksPage
    @GET
    suspend fun objectById(@Url url: String): JsonElement }
object RijksModule {
    private val json = Json { ignoreUnknownKeys = true }
    val api: RijksApi by lazy {
        NetModule.create("https://data.rijksmuseum.nl/", RijksApi::class.java, json) } }

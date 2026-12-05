package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit
@Serializable
data class GettyProducer( val primary_name: String = "", val role: List<String> = emptyList() )
@Serializable
data class GettyManifestRef( val url: String = "", val attribution: List<String> = emptyList() )
@Serializable
data class GettyRecord( val primary_name: String = "", val object_number: String = "", val accession_number: String = "", val date_created: String = "", val producers: List<GettyProducer> = emptyList(),
    val manifest: GettyManifestRef? = null )
@Serializable
data class GettyResponse( val total: Int = 0, val data: List<GettyRecord> = emptyList() )
interface GettyApi {
    @GET("art/collection/api/search")
    suspend fun search( @Query("q") q: String, @Query("size") size: Int = 24 ): GettyResponse
    @GET
    suspend fun manifest(@Url url: String): JsonElement }
object GettyModule {
    private val json = Json { ignoreUnknownKeys = true }
    private val client by lazy {
        NetModule.shared.newBuilder().readTimeout(35, TimeUnit.SECONDS).build() }
    val api: GettyApi by lazy {
        NetModule.create("https://www.getty.edu/", GettyApi::class.java, json, client) } }

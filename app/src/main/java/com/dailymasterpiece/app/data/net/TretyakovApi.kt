package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
@Serializable
data class TretyakovAuthor(val id: String = "", val name: String = "", val nameRaw: String = "")
@Serializable
data class TretyakovStyle(val id: Int = 0, val name: String = "", val propertyNameEnValue: String = "")
@Serializable
data class TretyakovItem( val id: Int = 0, val code: String? = null, val name: String = "", val author: List<TretyakovAuthor> = emptyList(), val style: List<TretyakovStyle> = emptyList(),
    val picture: List<String> = emptyList(), val pictureBig: List<String> = emptyList(), val pictureThumb: List<String> = emptyList(), val period: String? = null )
@Serializable
data class TretyakovPage( val items: List<TretyakovItem> = emptyList(), val pageCount: Int = 0, val count: Int = 0 )
@Serializable
data class TretyakovResponse(val status: Boolean = false, val data: TretyakovPage = TretyakovPage())
interface TretyakovApi {
    @GET("api/v1/gallery/get/")
    suspend fun get( @Query("lang") lang: String = "en", @Query("pageNum") pageNum: Int = 1
    ): TretyakovResponse }
object TretyakovModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client by lazy {
        NetModule.shared.newBuilder().connectTimeout(25, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS)
            .build() }
    val api: TretyakovApi by lazy {
        NetModule.create("https://my.tretyakov.ru/", TretyakovApi::class.java, json, client) } }

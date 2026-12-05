package com.dailymasterpiece.app.data.net
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.http.Body
import retrofit2.http.POST
@Serializable
data class DpmQuery( val page: Int = 1, val keyWord: String? = null, val categoryList: List<Int>? = null )
@Serializable
data class DpmRow( val uuid: String = "", val name: String = "", val suggestName: String = "", val categoryName: String = "", val dynastyName: String = "", val hasImage: String = "0", val centerImage: String = "",
    val centerImgWidth: Double = 0.0, val centerImgHeight: Double = 0.0 )
@Serializable
data class DpmResponse( val recordcount: Int = 0, val pagesize: Int = 32, val pagecount: Int = 0, val currentPage: Int = 1, val rows: List<DpmRow> = emptyList() )
interface DpmApi {
    @POST("cultural/queryList")
    suspend fun query(@Body body: DpmQuery): DpmResponse }
object DpmModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    val api: DpmApi by lazy {
        NetModule.create("https://digicol.dpm.org.cn/", DpmApi::class.java, json) } }

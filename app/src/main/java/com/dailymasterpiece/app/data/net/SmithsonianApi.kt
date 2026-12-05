package com.dailymasterpiece.app.data.net
import com.dailymasterpiece.app.BuildConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.http.GET
import retrofit2.http.Query
@Serializable
data class SiText(val label: String = "", val content: String = "")
@Serializable
data class SiMedia( val idsId: String = "", val content: String = "", val width: Int = 0, val height: Int = 0 )
@Serializable
data class SiOnlineMedia(val media: List<SiMedia> = emptyList())
@Serializable
data class SiNonRepeating( @SerialName("record_ID") val recordId: String = "", @SerialName("unit_code") val unitCode: String = "", @SerialName("online_media") val onlineMedia: SiOnlineMedia? = null )
@Serializable
data class SiFreetext( val name: List<SiText> = emptyList(), val date: List<SiText> = emptyList(), val physicalDescription: List<SiText> = emptyList() )
@Serializable
data class SiContent( val descriptiveNonRepeating: SiNonRepeating? = null, val freetext: SiFreetext? = null )
@Serializable
data class SiRow( val id: String = "", val title: String = "", val content: SiContent = SiContent() )
@Serializable
data class SiPage( @SerialName("rowCount") val rowCount: Int = 0, val rows: List<SiRow> = emptyList() )
@Serializable
data class SiEnvelope(val status: Int = 0, val response: SiPage? = null)
interface SmithsonianApi {
    @GET("openaccess/api/v1.0/search")
    suspend fun search( @Query("q") q: String, @Query("rows") rows: Int, @Query("start") start: Int = 0, @Query("api_key") key: String = BuildConfig.SI_API_KEY
    ): SiEnvelope }
object SmithsonianModule {
    val isConfigured: Boolean get() = BuildConfig.SI_API_KEY.isNotBlank()
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false }
    val api: SmithsonianApi by lazy {
        NetModule.create("https://api.si.edu/", SmithsonianApi::class.java, json) } }

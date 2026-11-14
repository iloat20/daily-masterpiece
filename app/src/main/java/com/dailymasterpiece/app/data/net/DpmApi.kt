package com.dailymasterpiece.app.data.net

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@Serializable
data class DpmQuery(
    val page: Int = 1,
    val keyWord: String? = null,
    /** 17 = 绘画; see `/categoryList`. */
    val categoryList: List<Int>? = null
)

@Serializable
data class DpmRow(
    val uuid: String = "",
    /** Contains the search highlight markup, e.g. `<span …>山水</span>`. */
    val name: String = "",
    /** Clean title without markup. */
    val suggestName: String = "",
    val categoryName: String = "",
    val dynastyName: String = "",
    val hasImage: String = "0",
    val centerImage: String = "",
    val centerImgWidth: Double = 0.0,
    val centerImgHeight: Double = 0.0
)

@Serializable
data class DpmResponse(
    val recordcount: Int = 0,
    val pagesize: Int = 32,
    val pagecount: Int = 0,
    val currentPage: Int = 1,
    val rows: List<DpmRow> = emptyList()
)

/**
 * 故宫博物院「数字文物库」. The site posts JSON to `/cultural/queryList` and
 * answers `text/plain`, so this interface is declared as a plain body call.
 * Images live on a Tencent COS bucket; appending `?imageMogr2/…` resizes them.
 */
interface DpmApi {
    @POST("cultural/queryList")
    suspend fun query(@Body body: DpmQuery): DpmResponse
}

object DpmModule {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(UserAgentInterceptor())
        .addInterceptor(RetryInterceptor())
        .build()

    val api: DpmApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://digicol.dpm.org.cn/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(DpmApi::class.java)
    }
}

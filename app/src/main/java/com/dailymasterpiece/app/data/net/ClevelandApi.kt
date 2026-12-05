package com.dailymasterpiece.app.data.net
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
interface ClevelandApi {
    @GET("api/artworks/")
    suspend fun list( @Query("has_image") hasImage: Int = 1, @Query("limit") limit: Int = 24, @Query("skip") skip: Int = 0, @Query("type") type: String? = null, @Query("q") q: String? = null
    ): ClevelandResponse }
object NetModule {
    private val defaultJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).retryOnConnectionFailure(true).addInterceptor(UserAgentInterceptor()).addInterceptor(RetryInterceptor())
            .build() }
    fun <T> create( baseUrl: String, type: Class<T>, json: Json = defaultJson, client: OkHttpClient = shared
    ): T = Retrofit.Builder().baseUrl(baseUrl).client(client).addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build().create(type)
    val clevelandApi: ClevelandApi by lazy {
        create("https://openaccess-api.clevelandart.org/", ClevelandApi::class.java) } }

package com.dailymasterpiece.app.data.net
import com.dailymasterpiece.app.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response
class UserAgentInterceptor(private val userAgent: String = USER_AGENT) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder().header("User-Agent", userAgent).build()
        return chain.proceed(request) }
    companion object {
        val USER_AGENT: String = "DailyMasterpieceApp/${BuildConfig.VERSION_NAME} (Android; contact: dailymasterpiece.app)" } }

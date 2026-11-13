package com.dailymasterpiece.app.data.net

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Wikimedia (upload/commons) rejects requests without a descriptive User-Agent,
 * and the app's images/downloads depend on it. Applies one UA to every request.
 */
class UserAgentInterceptor(private val userAgent: String = USER_AGENT) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("User-Agent", userAgent)
            .build()
        return chain.proceed(request)
    }

    companion object {
        const val USER_AGENT = "DailyMasterpieceApp/1.0 (Android; contact: dailymasterpiece.app)"
    }
}

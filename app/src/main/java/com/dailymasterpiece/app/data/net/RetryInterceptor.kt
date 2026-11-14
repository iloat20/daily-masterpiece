package com.dailymasterpiece.app.data.net

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class RetryInterceptor(private val maxRetries: Int = 2) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // Only replay idempotent requests; a future POST/PUT must not be sent
        // twice after an ambiguous network failure.
        if (request.method != "GET" && request.method != "HEAD") return chain.proceed(request)
        var attempt = 0
        while (true) {
            try {
                return chain.proceed(request)
            } catch (e: IOException) {
                if (attempt >= maxRetries) throw e
                attempt++
                try {
                    Thread.sleep(500L * attempt)
                } catch (ie: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw e
                }
            }
        }
    }
}

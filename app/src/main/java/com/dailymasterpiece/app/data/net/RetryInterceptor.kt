package com.dailymasterpiece.app.data.net
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import kotlin.math.min
class RetryInterceptor(private val maxRetries: Int = 2) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET" && request.method != "HEAD") return chain.proceed(request)
        var attempt = 0
        while (true) {
            if (chain.call().isCanceled()) throw IOException("call cancelled before retry")
            val response = try {
                chain.proceed(request)
            } catch (e: IOException) {
                if (attempt >= maxRetries || chain.call().isCanceled()) throw e
                backoff(++attempt)
                continue }
            if (response.code in RETRYABLE && attempt < maxRetries) {
                response.close()
                backoff(++attempt)
                continue }
            return response } }
    private fun backoff(attempt: Int) {
        try {
            Thread.sleep(min(500L * attempt, 1500L))
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("retry interrupted", ie) } }
    private companion object {
        val RETRYABLE = setOf(408, 429, 500, 502, 503, 504) } }

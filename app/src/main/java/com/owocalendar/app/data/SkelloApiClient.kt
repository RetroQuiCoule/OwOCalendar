package com.owocalendar.app.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed class FetchError {
    data object HttpsRequired : FetchError()
    data object InvalidIcs : FetchError()
    data class HttpStatus(val code: Int) : FetchError()
    data class Network(val detail: String?) : FetchError()
}

sealed class FetchResult {
    data object NotModified : FetchResult()
    data class Success(
        val rawIcs: String,
        val etag: String?,
        val lastModified: String?,
        val contentHash: String
    ) : FetchResult()
    data class Error(val error: FetchError) : FetchResult()
}

/**
 * Minimal, zero-bloat HTTPS client using standard HttpURLConnection with ETag/If-Modified-Since
 * conditional GET support to minimize battery & mobile data usage.
 */
object SkelloApiClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    fun fetchIcs(
        urlString: String,
        etag: String? = null,
        lastModified: String? = null
    ): FetchResult {
        val trimmed = urlString.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return FetchResult.Error(FetchError.HttpsRequired)
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(trimmed)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Accept", "text/calendar, text/plain, */*")
                setRequestProperty("User-Agent", "OwOCalendar/1.0 (Android)")
                if (!etag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", etag)
                }
                if (!lastModified.isNullOrBlank()) {
                    setRequestProperty("If-Modified-Since", lastModified)
                }
            }

            when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> FetchResult.NotModified
                in 200..299 -> {
                    val body = conn.inputStream.use { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                    }
                    if (!body.contains("BEGIN:VCALENDAR")) {
                        return FetchResult.Error(FetchError.InvalidIcs)
                    }
                    FetchResult.Success(
                        rawIcs = body,
                        etag = conn.getHeaderField("ETag"),
                        lastModified = conn.getHeaderField("Last-Modified"),
                        contentHash = sha256Hex(body)
                    )
                }
                else -> FetchResult.Error(FetchError.HttpStatus(code))
            }
        } catch (e: Exception) {
            FetchResult.Error(FetchError.Network(e.localizedMessage))
        } finally {
            conn?.disconnect()
        }
    }

    private fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

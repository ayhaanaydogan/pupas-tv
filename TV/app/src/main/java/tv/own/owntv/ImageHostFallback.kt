package tv.own.owntv

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * TV build: TMDB's texts come from api.themoviedb.org but its photos from another host, image.tmdb.org.
 * On a network whose DNS blocks or misdirects only the photo host, titles are filled in and every picture
 * stays empty. When that host does not answer with a picture, the request is made once more through
 * [alternative], a client that looks the address up elsewhere. Every other host is left alone.
 */
internal class ImageHostFallback(private val alternative: OkHttpClient) : Interceptor {
    /** The alternative worked last time: go there first instead of waiting for the failure on every photo. */
    @Volatile
    private var preferAlternative = false

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != HOST) return chain.proceed(request)
        if (preferAlternative) {
            val response = runCatching { alternative.newCall(request).execute() }.getOrNull()
            if (response != null && !response.isBlockPage()) return response
            response?.close()
            preferAlternative = false
        }
        val failure = try {
            val response = chain.withConnectTimeout(CONNECT_TIMEOUT_SECS, TimeUnit.SECONDS).proceed(request)
            if (!response.isBlockPage()) return response
            response.close()
            IOException("$HOST answered with a web page instead of a picture")
        } catch (e: IOException) {
            if (chain.call().isCanceled()) throw e
            e
        }
        val response = try {
            alternative.newCall(request).execute()
        } catch (e: IOException) {
            failure.addSuppressed(e)
            throw failure
        }
        preferAlternative = response.isSuccessful && !response.isBlockPage()
        return response
    }

    /** A provider's "this site is blocked" page: a success, but not a picture. */
    private fun Response.isBlockPage(): Boolean = isSuccessful && body.contentType()?.type == "text"

    companion object {
        const val HOST = "image.tmdb.org"

        /** Asked by address, so a DNS server that blocks names cannot block this one too. */
        const val DOH_URL = "https://8.8.8.8/dns-query"
        private const val CONNECT_TIMEOUT_SECS = 6
    }
}

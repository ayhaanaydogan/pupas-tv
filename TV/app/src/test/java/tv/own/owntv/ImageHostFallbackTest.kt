package tv.own.owntv

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

/** TV build: photos fall back to another address lookup only for TMDB's photo host. No network is used. */
class ImageHostFallbackTest {
    private var mainCalls = 0
    private var alternativeCalls = 0
    private val photo = "https://image.tmdb.org/t/p/w1280/a.jpg"

    private fun client(onCall: () -> Unit, type: String?): OkHttpClient.Builder = OkHttpClient.Builder().addInterceptor { chain ->
        onCall()
        if (type == null) throw IOException("unreachable")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(type.toResponseBody(type.toMediaType())).build()
    }

    private fun images(main: String?, alternative: String?): OkHttpClient {
        val fallback = ImageHostFallback(client({ alternativeCalls++ }, alternative).build())
        return client({ mainCalls++ }, main).apply { interceptors().add(0, fallback) }.build()
    }

    private fun OkHttpClient.load(url: String): String = newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    @Test fun `a working photo host is used directly`() {
        assertEquals("image/jpeg", images("image/jpeg", "image/png").load(photo))
        assertEquals(0, alternativeCalls)
    }

    @Test fun `an unreachable photo host is asked again, then the working way is remembered`() {
        val client = images(null, "image/jpeg")
        assertEquals("image/jpeg", client.load(photo))
        assertEquals("image/jpeg", client.load(photo))
        assertEquals(1, mainCalls)
        assertEquals(2, alternativeCalls)
    }

    @Test fun `a block page counts as a failure`() = assertEquals("image/jpeg", images("text/html", "image/jpeg").load(photo))

    @Test fun `the first failure is reported when both ways fail`() {
        assertThrows(IOException::class.java) { images(null, null).load(photo) }
        assertEquals(1, alternativeCalls)
    }

    @Test fun `other hosts are left alone`() {
        assertThrows(IOException::class.java) { images(null, "image/jpeg").load("http://provider.example/cover.jpg") }
        assertEquals(0, alternativeCalls)
    }
}

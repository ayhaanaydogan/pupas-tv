package tv.own.owntv.features.weblink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSniffingTest {
    @Test fun classifiesByExtensionIgnoringQueryAndCase() {
        assertEquals(SniffKind.HLS, classifyMediaUrl("https://cdn.x/a/master.M3U8?token=1"))
        assertEquals(SniffKind.DASH, classifyMediaUrl("https://cdn.x/a/manifest.mpd#t"))
        assertEquals(SniffKind.MP4, classifyMediaUrl("https://cdn.x/a/film.mp4"))
        assertNull(classifyMediaUrl("https://cdn.x/a/seg1.ts"))
        assertNull(classifyMediaUrl("https://cdn.x/page?file=a.m3u8"))
    }

    @Test fun adClipsAreRejected() {
        assertTrue(isLikelyAd("https://pubads.g.doubleclick.net/x.mp4"))
        assertFalse(isLikelyAd("https://cdn.x/film/master.m3u8"))
    }

    @Test fun headersPreferTheRequestsOwnRefererAndFallBackToThePage() {
        val own = playbackHeaders("https://site.to/film/1", mapOf("referer" to "https://player.x/embed/9"), "UA", "cf=1")
        assertEquals("https://player.x/embed/9", own["Referer"])
        assertEquals("https://player.x", own["Origin"])
        assertEquals("UA", own["User-Agent"])
        assertEquals("cf=1", own["Cookie"])
        val bare = playbackHeaders("https://site.to/film/1", emptyMap(), "UA", null)
        assertEquals("https://site.to/film/1", bare["Referer"])
        assertEquals("https://site.to", bare["Origin"])
        assertFalse("Cookie" in bare)
    }

    @Test fun normalizesTypedLinks() {
        assertEquals("https://filmmakinesi.to/film/x", normalizeLink("  filmmakinesi.to/film/x "))
        assertEquals("http://a.b/c", normalizeLink("http://a.b/c"))
        assertNull(normalizeLink(""))
        assertNull(normalizeLink("not a link"))
        assertNull(normalizeLink("ftp://a.b/c"))
        assertNull(normalizeLink("hello"))
    }
}

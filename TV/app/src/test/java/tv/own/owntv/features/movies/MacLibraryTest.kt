package tv.own.owntv.features.movies

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.own.owntv.core.database.entity.SourceEntity
import tv.own.owntv.core.model.SourceType

/** TV build: only the Mac server's playlist is the Mac library; provider playlists never are. */
class MacLibraryTest {

    @Test
    fun `the Mac server playlist is the Mac library`() {
        assertTrue(source("http://192.168.1.2:8097/tv.m3u").isMacLibrary())
        assertTrue(source(" http://192.168.1.2:8097/tv.m3u/ ").isMacLibrary())
    }

    @Test
    fun `provider playlists are not the Mac library`() {
        assertFalse(source("http://iptv.example.com:8080").isMacLibrary())
        assertFalse(source("http://example.com/get.php?type=m3u_plus").isMacLibrary())
        assertFalse(source("http://example.com/mytv.m3u").isMacLibrary())
    }

    private fun source(url: String) = SourceEntity(name = "Test", type = SourceType.M3U, url = url)
}

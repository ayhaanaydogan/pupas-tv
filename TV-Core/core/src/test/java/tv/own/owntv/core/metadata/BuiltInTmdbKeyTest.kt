package tv.own.owntv.core.metadata

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import tv.own.owntv.core.CoreBuildInfo

class BuiltInTmdbKeyTest {

    @After
    fun reset() {
        CoreBuildInfo.tmdbKey = ""
    }

    private fun tier(stored: String?, server: String = "") =
        MetadataConfig(tmdbApiKey = MetadataConfig.keyOrBuiltIn(stored), customServerUrl = server).tier

    @Test
    fun `built-in key is used when the user has none`() {
        CoreBuildInfo.tmdbKey = "built-in"
        assertEquals("built-in", MetadataConfig.keyOrBuiltIn(null))
        assertEquals("built-in", MetadataConfig.keyOrBuiltIn(""))
        assertEquals(MetadataConfig.Tier.OWN_KEY, tier(null))
    }

    @Test
    fun `the user's own key and server win over the built-in key`() {
        CoreBuildInfo.tmdbKey = "built-in"
        assertEquals("mine", MetadataConfig.keyOrBuiltIn("mine"))
        assertEquals(MetadataConfig.Tier.SELF_HOST, tier(null, server = "https://example.test"))
    }

    @Test
    fun `a build without a key keeps the default Worker`() {
        assertEquals(MetadataConfig.Tier.DEFAULT_WORKER, tier(null))
    }
}

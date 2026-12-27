package tv.own.owntv.features.shell.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VodBackgroundArtTest {
    private fun info(backdrop: String?, poster: String?) = VodTitleInfo(
        title = "Title", logoUrl = null, backdropUrl = backdrop, posterUrl = poster, year = null,
        genres = emptyList(), runtimeSecs = null, rating = null, tags = emptyList(), plot = null, cast = emptyList(),
    )

    @Test fun `backdrop wins over the cover`() = assertEquals("b", info("b", "p").backgroundArts.firstOrNull())

    @Test fun `cover stands in without a backdrop`() {
        assertEquals("p", info(null, "p").backgroundArts.firstOrNull())
        assertEquals("p", info(" ", "p").backgroundArts.firstOrNull())
    }

    @Test fun `nothing to draw without either`() = assertNull(info(null, "").backgroundArts.firstOrNull())

    @Test fun `a picture that does not load gives way to the next one`() {
        val arts = info("b", "p").copy(providerPosterUrl = "own").backgroundArts
        val fallback = ArtFallback()
        assertEquals("b", fallback.pick(arts))
        fallback.markFailed("b")
        assertEquals("p", fallback.pick(arts))
        fallback.markFailed("p")
        assertEquals("own", fallback.pick(arts))
        fallback.markFailed("own")
        assertNull(fallback.pick(arts))
    }
}

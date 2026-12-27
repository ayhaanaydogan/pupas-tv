package tv.own.owntv.features.shell.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VodBackgroundArtTest {
    private fun info(backdrop: String?, poster: String?) = VodTitleInfo(
        title = "Title", logoUrl = null, backdropUrl = backdrop, posterUrl = poster, year = null,
        genres = emptyList(), runtimeSecs = null, rating = null, tags = emptyList(), plot = null, cast = emptyList(),
    )

    @Test fun `backdrop wins over the cover`() = assertEquals("b", info("b", "p").backgroundArt)

    @Test fun `cover stands in without a backdrop`() {
        assertEquals("p", info(null, "p").backgroundArt)
        assertEquals("p", info(" ", "p").backgroundArt)
    }

    @Test fun `nothing to draw without either`() = assertNull(info(null, "").backgroundArt)
}

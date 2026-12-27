package tv.own.owntv.core.metadata

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.own.owntv.core.database.entity.MetadataCacheEntity

class SearchHitOnlyTest {
    private fun row(type: String) = MetadataCacheEntity(
        key = "$type:1", tmdbId = 1, imdbId = null, type = type, title = "Title", year = 2024,
        overview = "Text", posterPath = "/p.jpg", backdropPath = null, rating = null, genresJson = null,
        castJson = null, trailerKey = null, logoPath = null, updatedAt = 1L,
    )

    @Test
    fun `a row without its details is fetched again`() {
        assertTrue(row("movie").isSearchHitOnly())
        assertTrue(row("tv").isSearchHitOnly())
    }

    @Test
    fun `a row with details stays, even when TMDB has no backdrop`() {
        assertFalse(row("movie").copy(originalLanguage = "tr").isSearchHitOnly())
        assertFalse(row("movie").copy(backdropPath = "/b.jpg").isSearchHitOnly())
    }

    @Test
    fun `episode rows are left alone`() {
        assertFalse(row("episode").isSearchHitOnly())
    }
}

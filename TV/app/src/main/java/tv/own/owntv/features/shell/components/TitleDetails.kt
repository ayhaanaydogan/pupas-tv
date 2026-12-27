package tv.own.owntv.features.shell.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import tv.own.owntv.features.movies.isMacLibrary
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import tv.own.owntv.core.database.entity.MetadataCacheEntity
import tv.own.owntv.core.database.entity.MovieEntity
import tv.own.owntv.core.database.entity.SeriesEntity
import tv.own.owntv.core.metadata.MetadataRepository
import tv.own.owntv.features.movies.movieTitleInfo
import tv.own.owntv.features.series.seriesTitleInfo

/**
 * TV build: what the details panel shows for a film or a show focused outside Movies / Series (Home's
 * Keep watching, Favourites): the provider's data at once, TMDB's (logo, plot, genres, cast) when the
 * lookup lands. A short wait first, so moving across cards costs nothing.
 */
@Composable
internal fun rememberTitleInfo(movie: MovieEntity?, series: SeriesEntity?): VodTitleInfo? {
    val metadata = koinInject<MetadataRepository>()
    val sourceDao = koinInject<tv.own.owntv.core.database.dao.SourceDao>()
    val first = remember { booleanArrayOf(true) }
    val meta by produceState<MetadataCacheEntity?>(null, movie?.id, series?.id) {
        value = null
        if (movie == null && series == null) return@produceState
        // The first title shown loads at once; moving across cards waits a moment.
        if (!first[0]) delay(250)
        first[0] = false
        // Local's home videos are never looked up on TMDB (a name search finds another film).
        if (movie != null && sourceDao.getById(movie.sourceId)?.isMacLibrary() == true) return@produceState
        value = runCatching { if (movie != null) metadata.resolveMovie(movie) else metadata.resolveSeries(series!!) }.getOrNull()
    }
    return movie?.let { movieTitleInfo(it, meta, tmdbWins = false) } ?: series?.let { seriesTitleInfo(it, meta, tmdbWins = false) }
}

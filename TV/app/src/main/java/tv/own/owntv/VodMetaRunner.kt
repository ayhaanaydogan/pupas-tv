package tv.own.owntv

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import tv.own.owntv.core.database.dao.SourceDao
import tv.own.owntv.core.metadata.VodMetaBackfill
import tv.own.owntv.core.settings.SettingsRepository
import tv.own.owntv.features.movies.isMacLibrary

/**
 * Keeps `vod_tmdb_meta` filling in the background for the Movies / Series year and rating filters.
 * Re-starts whenever the set of playlists changes; retries after an hour when the day's TMDB allowance
 * is spent and after ten minutes when TMDB does not answer. Starts after a delay so launch stays quiet.
 */
internal class VodMetaRunner(
    private val scope: CoroutineScope,
    private val sourceDao: SourceDao,
    private val backfill: VodMetaBackfill,
    private val settings: SettingsRepository,
) {
    fun start() {
        scope.launch {
            sourceDao.observeAll()
                .map { all -> all.filter { !it.isMacLibrary() && (it.syncMovies || it.syncSeries) }.map { it.id }.sorted() }
                .distinctUntilChanged()
                .collectLatest { ids ->
                    delay(START_DELAY_MS)
                    while (isActive) {
                        if (!runCatching { settings.metadataConfig().enabled }.getOrDefault(false)) {
                            delay(OFF_RETRY_MS)
                            continue
                        }
                        when (backfill.run(ids)) {
                            VodMetaBackfill.Result.DONE -> return@collectLatest
                            VodMetaBackfill.Result.ALLOWANCE_SPENT -> delay(HOUR_MS)
                            VodMetaBackfill.Result.OFFLINE -> delay(OFFLINE_RETRY_MS)
                        }
                    }
                }
        }
    }

    private companion object {
        const val START_DELAY_MS = 45_000L
        const val OFF_RETRY_MS = 10 * 60_000L
        const val OFFLINE_RETRY_MS = 10 * 60_000L
        const val HOUR_MS = 60 * 60_000L
    }
}

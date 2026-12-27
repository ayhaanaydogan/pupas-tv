package tv.own.owntv.features.more

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import tv.own.owntv.R
import tv.own.owntv.ui.theme.mpx
import org.koin.androidx.compose.koinViewModel

/**
 * TV build: the rail's Favourites section — the More hub's Favourites page (channels, movies and
 * series favourited anywhere, in one list) as a section of its own.
 */
@Composable
fun FavouritesScreen(
    onPlayChannel: (Long) -> Unit,
    onPlayMovie: (Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
    /** Hands the shell this screen's way in from the rail (the first card, or the filter). */
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    vm: MoreCountsViewModel = koinViewModel(),
) {
    var entry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    DisposableEffect(onEntryHook) {
        onEntryHook?.invoke { entry?.invoke() ?: false }
        onDispose { onEntryHook?.invoke(null) }
    }
    // The focused film or show: its backdrop behind the page and its details on the right.
    var focusedMovie by remember { mutableStateOf<tv.own.owntv.core.database.entity.MovieEntity?>(null) }
    var focusedSeries by remember { mutableStateOf<tv.own.owntv.core.database.entity.SeriesEntity?>(null) }
    val info = tv.own.owntv.features.shell.components.rememberTitleInfo(focusedMovie, focusedSeries)
    Box(modifier) {
        if (info != null) {
            tv.own.owntv.features.shell.components.VodCinematicBackdrop(info.backgroundArts, series = focusedSeries != null, Modifier.align(Alignment.TopEnd))
            tv.own.owntv.features.shell.components.VodDetailsPanel(
                info = info,
                hints = listOf(
                    stringResource(R.string.common_ok) to stringResource(R.string.content_play),
                    stringResource(R.string.content_key_hold_ok) to stringResource(R.string.content_key_options),
                ),
                series = focusedSeries != null,
                drawArt = false,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 174.mpx, end = 64.mpx).width(DetailsWidth).height(720.mpx),
            )
        }
        Box(Modifier.padding(start = 84.mpx, top = 52.mpx, end = 64.mpx)) {
            FavouritesPage(
                vm = vm,
                setEntry = { entry = it },
                onPlayChannel = onPlayChannel,
                onPlayMovie = onPlayMovie,
                onOpenSeries = onOpenSeries,
                onVodFocused = { m, s -> focusedMovie = m; focusedSeries = s },
                gridEnd = DetailsWidth + 30.mpx,
            )
        }
    }
}

private val DetailsWidth get() = 470.mpx

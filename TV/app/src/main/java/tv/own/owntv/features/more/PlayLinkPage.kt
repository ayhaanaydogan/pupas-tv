package tv.own.owntv.features.more

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.R
import tv.own.owntv.features.weblink.PlayLinkState
import tv.own.owntv.features.weblink.PlayLinkViewModel
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StageSearchField
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.mpxSp
import tv.own.owntv.ui.theme.stageText

/** More → Play a link: paste a page or stream URL; the hidden WebView finds the stream and the player plays it. */
@Composable
internal fun PlayLinkPage(entry: FocusRequester, onPlaying: () -> Unit, vm: PlayLinkViewModel = koinViewModel()) {
    val link by vm.link.collectAsState()
    val state by vm.state.collectAsState()
    Column(
        Modifier.focusRequester(entry).focusGroup().widthIn(max = 900.mpx),
        verticalArrangement = Arrangement.spacedBy(18.mpx),
    ) {
        Text(stringResource(R.string.more_play_link_title), style = stageText(42, 800, (-1).mpxSp), color = StageColors.Text)
        Text(stringResource(R.string.more_play_link_hint), style = stageText(18, 400), color = StageColors.Dim)
        StageSearchField(
            query = link,
            onQueryChange = vm::setLink,
            placeholder = stringResource(R.string.more_play_link_placeholder),
            modifier = Modifier.fillMaxWidth().padding(top = 8.mpx),
        )
        val searching = state is PlayLinkState.Searching
        StageButton(
            text = stringResource(if (searching) R.string.more_play_link_cancel else R.string.more_play_link_play),
            onClick = { if (searching) vm.cancel() else vm.start(onPlaying) },
            icon = OwnTVIcon.PLAY,
            height = 56.mpx,
            textSize = 19,
        )
        val status = when (state) {
            PlayLinkState.Searching -> R.string.more_play_link_searching
            PlayLinkState.InvalidLink -> R.string.more_play_link_invalid
            PlayLinkState.NothingFound -> R.string.more_play_link_nothing
            PlayLinkState.Idle -> null
        }
        if (status != null) Text(stringResource(status), style = stageText(18, 500), color = StageColors.Dim)
    }
}

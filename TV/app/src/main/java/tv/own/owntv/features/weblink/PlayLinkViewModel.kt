package tv.own.owntv.features.weblink

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import tv.own.owntv.core.network.StreamHeaders
import tv.own.owntv.player.OwnTVPlayer

/** The Play-link page's state. */
sealed interface PlayLinkState {
    data object Idle : PlayLinkState
    data object Searching : PlayLinkState
    data object InvalidLink : PlayLinkState
    data object NothingFound : PlayLinkState
}

/**
 * Plays a link from any website: a direct media URL plays as is, a page URL is opened in a hidden WebView
 * ([WebSniffer]) and the stream the page requests plays with that page's Referer, Origin, User-Agent and cookies.
 */
class PlayLinkViewModel(
    context: Context,
    private val player: OwnTVPlayer,
) : ViewModel() {
    private val sniffer = WebSniffer(context)
    private val _link = MutableStateFlow("")
    val link: StateFlow<String> = _link
    private val _state = MutableStateFlow<PlayLinkState>(PlayLinkState.Idle)
    val state: StateFlow<PlayLinkState> = _state
    private var job: Job? = null

    fun setLink(value: String) {
        _link.value = value
        if (_state.value !is PlayLinkState.Searching) _state.value = PlayLinkState.Idle
    }

    fun cancel() {
        job?.cancel()
        _state.value = PlayLinkState.Idle
    }

    /** [onPlaying] runs once the player has the stream (the shell then opens the full-screen player). */
    fun start(onPlaying: () -> Unit) {
        if (_state.value is PlayLinkState.Searching) return
        val url = normalizeLink(_link.value) ?: run { _state.value = PlayLinkState.InvalidLink; return }
        job = viewModelScope.launch {
            _state.value = PlayLinkState.Searching
            val direct = classifyMediaUrl(url)
            val stream = if (direct != null) SniffedStream(url, direct, emptyMap()) else sniffer.sniff(url)
            if (stream == null) {
                _state.value = PlayLinkState.NothingFound
                return@launch
            }
            val headers = StreamHeaders.encode(stream.headers)
            player.play(
                stream.url,
                title = originOf(url)?.substringAfter("://") ?: url,
                isLive = false,
                userAgent = StreamHeaders.userAgentOf(stream.headers),
                httpHeaders = headers,
            )
            _state.value = PlayLinkState.Idle
            onPlaying()
        }
    }

    override fun onCleared() {
        job?.cancel()
    }
}

package tv.own.owntv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.own.owntv.ui.format.rememberBestDateFormatter
import tv.own.owntv.ui.format.rememberSystemTimeFormatter
import tv.own.owntv.ui.theme.OwnTVTheme

/**
 * The player's clock, centred at the top of the HUD.
 *
 * Sits in the middle rather than a corner because that band is empty in every mode — so the guide card
 * on the right keeps exactly the position it has always had, and on movies and episodes nothing moves
 * at all. A corner clock would have pushed the guide down on live channels for no gain.
 *
 * One panel, one or two columns. Normally it holds only **Current time**. When [watchingMs] is non-null
 * an archive is on screen, and **Programme time** joins it on the left: the recording's own date and
 * time, advancing as it plays. Both are needed at once — a lone real clock reads 10:00 over a picture
 * from yesterday afternoon, which is worse than showing no clock at all.
 *
 * Both columns are labelled, including when only one is present. The label is what stops a lone
 * "13:00" from being read as a broken device clock, and it costs one small line.
 */
/**
 * TV build: a compact one-line pill — "15:43 · Sat 17 Oct", plus the programme's own time in the
 * accent on an archive — instead of the labelled two-row panel, which was too large on screen.
 */
@Composable
internal fun PlayerClock(watchingMs: Long?, modifier: Modifier = Modifier) {
    val colors = OwnTVTheme.colors
    val formatTime = rememberSystemTimeFormatter()
    val formatDate = rememberBestDateFormatter("EEEdMMM")
    // Minute precision is all that is displayed, so a 10 s tick keeps it honest without waking the
    // frame loop pointlessly. The HUD is only on screen in bursts anyway.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(10_000); nowMs = System.currentTimeMillis() } }

    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.32f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (watchingMs != null) {
            Text(formatTime(watchingMs), style = MaterialTheme.typography.labelLarge, color = colors.primary, fontWeight = FontWeight.SemiBold)
            Text("·", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.35f))
        }
        Text(formatTime(nowMs), style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(formatDate(nowMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
    }
}

package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// ランチャーのお知らせ（SumahoClaw の GlassSnackbarHost と同じ作り。マスター指定 2026-12-18）。
// M3 の反転色の Snackbar や Toast は使わず、メニューと同じ透過効果のピルで描く。

/** お知らせのピルの最大の幅（読みやすい長さ）。 */
private val SNACKBAR_MAX_WIDTH = 560.dp

@Composable
fun LauncherSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier) { data ->
        val spec = menuSpec()
        val band = rememberGlassBand()
        Row(
            modifier = Modifier
                .padding(horizontal = Spacing.l, vertical = Spacing.s)
                .widthIn(max = SNACKBAR_MAX_WIDTH)
                .glassSurface(spec, CircleShape)
                .glassBand(band)
                .heightIn(min = Dimens.minTouchTarget)
                .padding(start = Spacing.xl, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            GlassInk(spec, band) {
                Text(
                    data.visuals.message,
                    modifier = Modifier.weight(1f, fill = false).padding(vertical = Spacing.m),
                    style = MaterialTheme.typography.bodyMedium.onGlass(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val action = data.visuals.actionLabel
                if (action != null) TextButton(onClick = data::performAction) { Text(action) } else Spacer(Modifier.width(Spacing.m))
            }
        }
    }
}

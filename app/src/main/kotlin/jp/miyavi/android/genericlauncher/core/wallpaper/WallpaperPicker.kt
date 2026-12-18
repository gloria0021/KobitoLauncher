package jp.miyavi.android.genericlauncher.core.wallpaper

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.designsystem.Dimens
import jp.miyavi.android.genericlauncher.core.designsystem.Spacing
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.launch

/**
 * ランチャーで壁紙を選ぶ（案 A。マスター選択 2026-12-18）。Android の写真の選択画面（許可は要らない）で画像を選び、
 * 設定する場所（ホーム画面／ホーム画面とロック画面）を聞いてから、手元に保存してシステムの壁紙にも設定する。
 * こうして選んだ壁紙だけ、ガラスとぼかしが壁紙まで届く。
 */
@Stable
class WallpaperPicker internal constructor(private val launch: () -> Unit) {
    /** 壁紙を設定している間 true（設定の行に「設定しています」を出す）。 */
    var busy by mutableStateOf(false)
        internal set

    fun pick() = launch()
}

/** [onResult] は設定し終えたとき（成功なら true）。 */
@Composable
fun rememberWallpaperPicker(onResult: (Boolean) -> Unit = {}): WallpaperPicker {
    val app = LocalContext.current.launcherApp
    val result by rememberUpdatedState(onResult)
    var picked by remember { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> picked = uri }
    val picker = remember {
        WallpaperPicker { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    picked?.let { uri ->
        fun choose(target: WallpaperTarget) {
            picked = null
            picker.busy = true
            // 画面を離れても最後まで設定する（アプリの寿命のスコープ）
            app.scope.launch {
                val ok = app.wallpaper.apply(uri, target)
                picker.busy = false
                result(ok)
            }
        }
        AlertDialog(
            onDismissRequest = { picked = null },
            icon = { Icon(painterResource(R.drawable.ic_huge_image), contentDescription = null) },
            title = { Text(stringResource(R.string.wallpaper_target_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    TargetRow(R.drawable.ic_huge_home, stringResource(R.string.wallpaper_target_home), first = true) { choose(WallpaperTarget.Home) }
                    TargetRow(R.drawable.ic_huge_lock, stringResource(R.string.wallpaper_target_home_lock), first = false) { choose(WallpaperTarget.HomeAndLock) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picked = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    return picker
}

/** 選択肢の 1 行（M3 Expressive のつながったリストの形。外側の角を大きく、内側を小さく）。 */
@Composable
private fun TargetRow(icon: Int, label: String, first: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val outer = 20.dp
    val inner = 4.dp
    val shape = if (first) RoundedCornerShape(outer, outer, inner, inner) else RoundedCornerShape(inner, inner, outer, outer)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .heightIn(min = Dimens.minTouchTarget + Spacing.s)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
    }
}

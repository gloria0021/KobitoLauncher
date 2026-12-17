package jp.miyavi.android.genericlauncher.core.wallpaper

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import jp.miyavi.android.genericlauncher.R

/** ガラスとぼかしに要る許可（壁紙を読む。Android 13 以降は「すべてのファイルへのアクセス」）があるか。 */
fun hasBlurPermission(): Boolean = Environment.isExternalStorageManager()

/** その許可の画面（このアプリのページ）。 */
fun Context.blurPermissionIntent(): Intent =
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/**
 * 「ぼかしを有効にする」を聞く（マスター指定 2026-12-18）。初めて起動したときと、
 * ガラス・ぼかしの設定を触ったときに、許可が無ければ出す。許可があれば何もしない。
 */
@Stable
class BlurPermissionPrompt internal constructor() {
    internal var visible by mutableStateOf(false)

    /** 許可が無ければダイアログを出して true。 */
    fun askIfNeeded(): Boolean {
        if (hasBlurPermission()) return false
        visible = true
        return true
    }
}

/** [onAnswered] は「許可する」「あとで」のどちらでも 1 回呼ぶ。 */
@Composable
fun rememberBlurPermissionPrompt(onAnswered: () -> Unit = {}): BlurPermissionPrompt {
    val prompt = remember { BlurPermissionPrompt() }
    val context = LocalContext.current
    val answered by rememberUpdatedState(onAnswered)
    if (prompt.visible) {
        AlertDialog(
            onDismissRequest = { prompt.visible = false; answered() },
            icon = { Icon(painterResource(R.drawable.ic_huge_image), contentDescription = null) },
            title = { Text(stringResource(R.string.blur_permission_title)) },
            text = { Text(stringResource(R.string.blur_permission_summary)) },
            confirmButton = {
                TextButton(onClick = {
                    prompt.visible = false
                    answered()
                    runCatching { context.startActivity(context.blurPermissionIntent()) }
                }) { Text(stringResource(R.string.blur_permission_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { prompt.visible = false; answered() }) { Text(stringResource(R.string.blur_permission_later)) }
            },
        )
    }
    return prompt
}

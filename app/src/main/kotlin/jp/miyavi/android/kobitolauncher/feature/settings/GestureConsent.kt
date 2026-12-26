package jp.miyavi.android.kobitolauncher.feature.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import kotlinx.coroutines.launch

/*
 * ジェスチャーに使う「ユーザー補助」の説明と同意（マスター選択 2026-12-26）。許可を求める直前に出し、「同意する」を押したときだけ端末の設定を開く。
 * Google Play の決まり（AccessibilityService を使うアプリは、アプリの中で用途と扱う情報を説明し、同意を得る）に合わせる。
 * 出すのは設定の「ジェスチャー」だけ。ホームを触っている途中にも、はじめての起動の準備にも出さない（準備が長く感じる。マスター指定 2026-12-26）。
 */

/** 何に使うか・何を読まないか。 */
@Composable
private fun GestureDisclosure() {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text(stringResource(R.string.gesture_consent_why), style = MaterialTheme.typography.bodyMedium, color = quiet)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Use(R.drawable.ic_huge_notification, R.string.gesture_consent_notifications, RoundedCornerShape(OUTER, OUTER, INNER, INNER))
            Use(R.drawable.ic_huge_lock, R.string.gesture_consent_lock, RoundedCornerShape(INNER, INNER, OUTER, OUTER))
        }
        Text(stringResource(R.string.gesture_consent_never), style = MaterialTheme.typography.bodyMedium, color = quiet)
        Text(stringResource(R.string.gesture_consent_next, stringResource(R.string.gesture_service_label)), style = MaterialTheme.typography.bodyMedium, color = quiet)
    }
}

@Composable
private fun Use(icon: Int, text: Int, shape: RoundedCornerShape) = Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, shape).padding(horizontal = Spacing.l, vertical = Spacing.m),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
}

/** 設定で「許可する」を押したときのシート。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GestureConsentSheet(onAgree: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(stringResource(R.string.gesture_consent_title), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
                GestureDisclosure()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                FilledTonalButton(onClick = { close {} }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.gesture_consent_later)) }
                Button(onClick = { close(onAgree) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.gesture_consent_agree)) }
            }
        }
    }
}

/** 端末の「ユーザー補助」を開く。同意を得てから呼ぶ。 */
internal fun Context.openGesturePermission() { runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

private val OUTER = 20.dp
private val INNER = 6.dp

package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import jp.miyavi.android.kobitolauncher.feature.drawer.SearchField

/**
 * スワイプ設定（マスター指定 2026-12-18）: [source] のアイコンを上へスワイプしたときに開くアプリを選ぶ。
 * 上に検索欄、下にアプリの一覧。割り当て済みなら先頭に「割り当てない」。
 */
@Composable
fun SwipeAppPicker(
    source: AppEntry,
    current: AppKey?,
    apps: List<AppEntry>,
    spec: IconSpec,
    onPick: (AppKey?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val q = SearchMatcher.normalize(query)
    val list = remember(apps, q, source) {
        apps.filter { it.key != source.key && (q.isEmpty() || it.searchKey.contains(q)) }
    }
    val plain = remember(spec) { spec.copy(glass = false, themed = false) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(vertical = Spacing.l)) {
                Text(stringResource(R.string.swipe_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = Spacing.l))
                Text(
                    stringResource(R.string.swipe_summary, source.label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
                )
                SearchField(
                    query = query,
                    onQuery = { query = it },
                    focus = focus,
                    onSubmit = { list.firstOrNull()?.let { onPick(it.key) } },
                    hint = stringResource(R.string.swipe_search),
                    modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
                )
                LazyColumn(Modifier.heightIn(max = PICKER_LIST_MAX)) {
                    if (current != null && q.isEmpty()) {
                        item(key = "none") {
                            PickerRow(onClick = { onPick(null) }) {
                                Box(Modifier.size(PICKER_ICON).clip(CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(painterResource(R.drawable.ic_huge_close), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(stringResource(R.string.swipe_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    items(list, key = { it.key.toString() }) { app ->
                        PickerRow(onClick = { onPick(app.key) }) {
                            val image = rememberAppIcon(app, plain)
                            Box(Modifier.size(PICKER_ICON)) { if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(PICKER_ICON)) }
                            Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (app.key == current) {
                                Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        content = content,
    )
}

private val PICKER_ICON = 40.dp
private val PICKER_LIST_MAX = 420.dp

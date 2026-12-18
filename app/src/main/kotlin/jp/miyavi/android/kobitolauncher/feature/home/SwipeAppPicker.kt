package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import jp.miyavi.android.kobitolauncher.feature.drawer.SearchField

/**
 * スワイプ設定（マスター指定 2026-12-18）: [source] のアイコンを上へスワイプしたときに開くアプリを選ぶ。
 * 一番上に今の割り当てを図で見せる（上に開くアプリ、矢印、下に元のアプリ。上へスワイプするという動きそのもの）。
 * その下に検索欄と一覧。選んでいるアプリは丸い面とチェックで示す（色と形の両方）。選ぶとその場で図が変わり、そのまま閉じない。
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
    var selected by remember(current) { mutableStateOf(current) }
    val focus = remember { FocusRequester() }
    val q = SearchMatcher.normalize(query)
    val list = remember(apps, q, source) {
        apps.filter { it.key != source.key && (q.isEmpty() || it.searchKey.contains(q)) }
    }
    val plain = remember(spec) { spec.copy(glass = false, themed = false) }
    val target = selected?.let { key -> apps.firstOrNull { it.key == key } }
    val toggle = withToggleHaptics { }
    fun choose(key: AppKey?) {
        if (key == selected) return
        toggle(key != null)
        selected = key
        onPick(key)
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(SHEET_CORNER), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(vertical = Spacing.l)) {
                Text(
                    stringResource(R.string.swipe_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = Spacing.xl),
                )
                Spacer(Modifier.height(Spacing.m))
                Hero(source, target, plain, onClear = { choose(null) })
                SearchField(
                    query = query,
                    onQuery = { query = it },
                    focus = focus,
                    onSubmit = { list.firstOrNull()?.let { choose(it.key) } },
                    hint = stringResource(R.string.swipe_search),
                    modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
                )
                LazyColumn(Modifier.heightIn(max = PICKER_LIST_MAX)) {
                    items(list, key = { it.key.toString() }) { app ->
                        PickerRow(app, plain, selected = app.key == selected) { choose(app.key) }
                    }
                }
            }
        }
    }
}

/** 今の割り当ての図（primaryContainer の大きな面）。 */
@Composable
private fun Hero(source: AppEntry, target: AppEntry?, spec: IconSpec, onClear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    Surface(
        shape = RoundedCornerShape(HERO_CORNER),
        color = if (target != null) colors.primaryContainer else colors.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l),
    ) {
        Row(Modifier.padding(Spacing.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            // 上に開くアプリ、上向きの矢印、下に元のアプリ
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                AnimatedContent(
                    targetState = target,
                    transitionSpec = {
                        (scaleIn(motion.defaultSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.defaultEffectsSpec()))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    },
                    contentKey = { it?.key },
                    label = "swipeTarget",
                ) { t ->
                    if (t != null) AppIcon(t, spec, HERO_ICON)
                    else Box(
                        Modifier.size(HERO_ICON).border(BorderStroke(EMPTY_BORDER, colors.outline), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_huge_plus), contentDescription = null, tint = colors.outline, modifier = Modifier.size(20.dp))
                    }
                }
                Box(
                    Modifier.size(ARROW_SIZE).background(if (target != null) colors.primary else colors.outlineVariant, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_huge_arrow_left),
                        contentDescription = null,
                        tint = if (target != null) colors.onPrimary else colors.onSurfaceVariant,
                        modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = 90f },
                    )
                }
                AppIcon(source, spec, SOURCE_ICON)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    stringResource(R.string.swipe_from, source.label),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (target != null) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    target?.label ?: stringResource(R.string.swipe_unset),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (target != null) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(if (target != null) R.string.swipe_opens else R.string.swipe_unset_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (target != null) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                )
                if (target != null) {
                    FilledTonalButton(onClick = onClear, modifier = Modifier.padding(top = Spacing.xs)) {
                        Text(stringResource(R.string.swipe_clear))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(app: AppEntry, spec: IconSpec, size: Dp) {
    val image = rememberAppIcon(app, spec)
    Box(Modifier.size(size)) { if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(size)) }
}

/** 一覧の 1 行。選んでいる行は丸い面（secondaryContainer）とチェック。角の丸みも選ぶと丸くなる。 */
@Composable
private fun PickerRow(app: AppEntry, spec: IconSpec, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val corner by animateDpAsState(if (selected) ROW_HEIGHT / 2 else ROW_CORNER, motion.fastSpatialSpec(), label = "swipeRowCorner")
    val bg by animateColorAsState(if (selected) colors.secondaryContainer else colors.secondaryContainer.copy(alpha = 0f), motion.defaultEffectsSpec(), label = "swipeRowColor")
    val shape = RoundedCornerShape(corner)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs)
            .heightIn(min = ROW_HEIGHT)
            .clip(shape)
            .background(bg, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        AppIcon(app, spec, PICKER_ICON)
        Text(
            app.label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(20.dp))
    }
}

private val SHEET_CORNER = 32.dp
private val HERO_CORNER = 28.dp
private val HERO_ICON = 52.dp
private val SOURCE_ICON = 40.dp
private val ARROW_SIZE = 24.dp
private val EMPTY_BORDER = 1.5.dp
private val PICKER_ICON = 40.dp
private val ROW_HEIGHT = 56.dp
private val ROW_CORNER = 16.dp
private val PICKER_LIST_MAX = 360.dp

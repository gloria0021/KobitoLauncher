package jp.miyavi.android.genericlauncher.feature.home

import android.content.pm.ShortcutInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import jp.miyavi.android.genericlauncher.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.IconButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import jp.miyavi.android.genericlauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.genericlauncher.core.designsystem.Dimens
import jp.miyavi.android.genericlauncher.core.designsystem.Spacing
import jp.miyavi.android.genericlauncher.core.designsystem.commonSpec
import jp.miyavi.android.genericlauncher.core.designsystem.glassSurface
import jp.miyavi.android.genericlauncher.core.designsystem.menuSpec
import jp.miyavi.android.genericlauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.genericlauncher.core.icons.IconSpec
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** メニューの 1 行。 */
data class MenuAction(val icon: Int, val label: String, val toggle: Boolean? = null, val onClick: () -> Unit)

/**
 * ガラスのメニュー（AGENTS.md 2.7。Pixel のランチャーと同じ形。マスター指定 2026-12-18）。長押しした所から出る（FR-043）。外を押すと閉じる。
 * 操作の面と、アプリ別の項目（ショートカット）の面を分け、ショートカットの面をアイコンの近くに置く。
 * ショートカットは押すと開き、「＋」でホームに置き、長押しでホームへドラッグできる（FR-050）。
 * [COLLAPSE_SHORTCUTS_OVER] より多いときは「ショートカット」の行に畳み、押すと開く。
 */
@Composable
fun GlassMenu(
    anchor: Rect,
    visible: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
    actions: List<MenuAction>,
    /** メニューの一番下に、左から並べる丸いボタン（印だけ。マスター指定 2026-12-18）。 */
    quickActions: List<MenuAction> = emptyList(),
    shortcuts: List<ShortcutInfo> = emptyList(),
    shortcutSpec: IconSpec? = null,
    onShortcut: (ShortcutInfo, Rect) -> Unit = { _, _ -> },
    onShortcutLongPress: (ShortcutInfo, Rect, Offset) -> Unit = { _, _, _ -> },
    onShortcutAdd: ((ShortcutInfo) -> Unit)? = null,
) {
    val motion = MaterialTheme.motionScheme
    val shape = RoundedCornerShape(MENU_CORNER)
    var above by remember { mutableStateOf(true) }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } },
    ) {
        AnchoredLayout(anchor, onPlaced = { above = it }) {
            AnimatedVisibility(
                visibleState = visible,
                enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f, transformOrigin = TransformOrigin(0.5f, if (above) 1f else 0f)) + fadeIn(motion.defaultEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
                label = "glassMenu",
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    val actionCard: @Composable () -> Unit = {
                        if (actions.isNotEmpty()) MenuCard(shape) { actions.forEach { ActionRow(it) } }
                    }
                    val quickRow: @Composable () -> Unit = {
                        if (quickActions.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(QUICK_GAP)) { quickActions.forEach { QuickButton(it) } }
                        }
                    }
                    val shortcutCard: @Composable () -> Unit = {
                        if (shortcuts.isNotEmpty()) {
                            MenuCard(shape) { ShortcutSection(shortcuts, shortcutSpec, onShortcut, onShortcutLongPress, onShortcutAdd) }
                        }
                    }
                    // ショートカットの面をアイコンの近くに（上に出すときは下、下に出すときは上）
                    Column(Modifier.width(MENU_WIDTH), verticalArrangement = Arrangement.spacedBy(MENU_CARD_GAP)) {
                        if (above) { actionCard(); shortcutCard() } else { shortcutCard(); actionCard() }
                        // 丸いボタンは、どちらに出すときもメニューの一番下（ショートカットの下。マスター指定 2026-12-18）
                        quickRow()
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuCard(shape: RoundedCornerShape, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .glassSurface(menuSpec(), shape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(vertical = Spacing.xs),
    ) { content() }
}

@Composable
private fun ShortcutSection(
    shortcuts: List<ShortcutInfo>,
    spec: IconSpec?,
    onClick: (ShortcutInfo, Rect) -> Unit,
    onLongPress: (ShortcutInfo, Rect, Offset) -> Unit,
    onAdd: ((ShortcutInfo) -> Unit)?,
) {
    val collapsible = shortcuts.size > COLLAPSE_SHORTCUTS_OVER
    var expanded by remember(shortcuts) { mutableStateOf(!collapsible) }
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    if (collapsible) {
        val turn by animateFloatAsState(if (expanded) -90f else 90f, motion.defaultSpatialSpec(), label = "shortcutToggle")
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MENU_ROW_HEIGHT)
                .clickable { expanded = !expanded }
                .padding(start = Spacing.l, end = Spacing.s),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.menu_shortcuts), style = MenuTextStyle, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(width = 52.dp, height = 36.dp).background(colors.primaryContainer, CircleShape),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_huge_chevron_right),
                    contentDescription = stringResource(if (expanded) R.string.menu_shortcuts_collapse else R.string.menu_shortcuts_expand),
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn },
                )
            }
        }
    }
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
        exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        label = "shortcutList",
    ) {
        Column { shortcuts.forEach { info -> ShortcutRow(info, spec, onClick, onLongPress, onAdd) } }
    }
}

/** 押した要素の上（入らなければ下）に置く。左右は画面の中に収める。どちらに置いたかを [onPlaced]（上なら true）で返す。 */
@Composable
private fun AnchoredLayout(anchor: Rect, onPlaced: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable ?: return@layout
            val margin = Spacing.s.roundToPx()
            val x = (anchor.center.x - placeable.width / 2f).toInt().coerceIn(margin, (constraints.maxWidth - placeable.width - margin).coerceAtLeast(margin))
            val aboveY = anchor.top - placeable.height - margin
            val above = aboveY > margin * 4
            onPlaced(above)
            val y = if (above) aboveY.toInt() else (anchor.bottom + margin).toInt().coerceAtMost(constraints.maxHeight - placeable.height - margin)
            placeable.place(x, y)
        }
    }
}

/** 印だけの丸いボタン。面はメニューと同じ透過効果。名前は読み上げに渡す。 */
@Composable
private fun QuickButton(action: MenuAction) {
    Box(
        Modifier
            .size(MENU_ROW_HEIGHT)
            .glassSurface(menuSpec(), CircleShape)
            .clip(CircleShape)
            .clickable(onClickLabel = action.label, role = androidx.compose.ui.semantics.Role.Button) { action.onClick() }
            .semantics { contentDescription = action.label },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ActionRow(action: MenuAction) {
    var on by remember(action.toggle) { mutableStateOf(action.toggle ?: false) }
    val toggle = withToggleHaptics { v -> on = v; action.onClick() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MENU_ROW_HEIGHT)
            .clickable { if (action.toggle != null) toggle(!on) else action.onClick() }
            .padding(horizontal = Spacing.l),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Text(action.label, style = MenuTextStyle, modifier = Modifier.weight(1f))
        if (action.toggle != null) Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun ShortcutRow(
    info: ShortcutInfo,
    spec: IconSpec?,
    onClick: (ShortcutInfo, Rect) -> Unit,
    onLongPress: (ShortcutInfo, Rect, Offset) -> Unit,
    onAdd: ((ShortcutInfo) -> Unit)?,
) {
    val context = LocalContext.current
    val app = context.launcherApp
    val colors = MaterialTheme.colorScheme
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val image by produceState<ImageBitmap?>(null, info.id, spec) {
        if (spec != null) value = withContext(Dispatchers.IO) {
            app.icons.get("menu:${info.`package`}/${info.id}@${info.lastChangedTimestamp}", spec) { app.shortcuts.icon(info) }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MENU_ROW_HEIGHT)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .pointerInput(info.id) {
                detectTapGestures(onTap = { onClick(info, bounds) }, onLongPress = { p -> onLongPress(info, bounds, bounds.topLeft + p) })
            }
            .padding(start = Spacing.m, end = Spacing.xs),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Box(Modifier.size(28.dp)) { image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
        Text(info.label(), style = MenuTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onAdd != null) {
            IconButton(onClick = { onAdd(info) }) {
                Box(Modifier.size(24.dp).background(colors.onSurfaceVariant, CircleShape), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_huge_plus), contentDescription = stringResource(R.string.menu_shortcut_add, info.label()), tint = colors.surface, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/** メニューを閉じきってから消す（AGENTS.md 2.8 の消える側は手早く）。 */
@Composable
fun rememberMenuVisibility(key: Any?, onGone: () -> Unit): MutableTransitionState<Boolean> {
    val state = remember(key) { MutableTransitionState(false).apply { targetState = true } }
    LaunchedEffect(state.isIdle, state.currentState) {
        if (state.isIdle && !state.currentState && !state.targetState) onGone()
    }
    return state
}

private val MENU_WIDTH = 232.dp
/** メニューの文字（14sp。Pixel のランチャーのメニューと同じ大きさ。マスター指摘 2026-12-18: 16sp は大きい）。 */
private val MenuTextStyle @Composable get() = MaterialTheme.typography.bodyMedium

/** 面の角丸・面どうしの間・行の高さ（Pixel のメニューに合わせる）。 */
private val MENU_CORNER = 28.dp
private val MENU_CARD_GAP = 4.dp
private val MENU_ROW_HEIGHT = 52.dp
/** 丸いボタンどうしの間。 */
private val QUICK_GAP = 8.dp
/** これより多いショートカットは畳む。 */
private const val COLLAPSE_SHORTCUTS_OVER = 3

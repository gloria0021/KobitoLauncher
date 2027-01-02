package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.draw.drawBehind
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import androidx.compose.material3.toShape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.focus.focusRequester
import android.content.pm.ShortcutInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import jp.miyavi.android.kobitolauncher.R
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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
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
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** メニューの 1 行。 */
/** [shortLabel] は丸いボタンの下に出す短い名前（無ければ [label]）。 */
data class MenuAction(val icon: Int, val label: String, val toggle: Boolean? = null, val shortLabel: String? = null, val onClick: () -> Unit)

/**
 * ガラスのメニュー（AGENTS.md 2.7。Pixel のランチャーと同じ形。マスター指定 2026-12-18）。長押しした所から出る（FR-043）。外を押すと閉じる。
 * アプリの長押しは、操作とアプリ別の項目（ショートカット）を 1 枚の面に収める（[AppMenuPanel]。マスター選択 2027-01-02）。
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
    /** 丸いボタンを一番上に出す（ウィジェットの「スタックを編集」。マスター指定 2026-12-20）。 */
    quickActionsOnTop: Boolean = false,
    /** アプリの長押しの面（[AppMenuPanel]）の一番上の段（アプリ設定・削除。マスター選択 2026-12-23、案 B）。 */
    appActions: List<MenuAction> = emptyList(),
    /** 同じ面の一番下の段（バブル・画面分割。マスター指定 2027-01-02）。 */
    windowActions: List<MenuAction> = emptyList(),
    shortcuts: List<ShortcutInfo> = emptyList(),
    shortcutSpec: IconSpec? = null,
    onShortcut: (ShortcutInfo, Rect) -> Unit = { _, _ -> },
    onShortcutLongPress: (ShortcutInfo, Rect, Offset) -> Unit = { _, _, _ -> },
    onShortcutAdd: ((ShortcutInfo) -> Unit)? = null,
    /** 操作の面の前に置く面（フォルダの名前と大きさ）。 */
    header: (@Composable () -> Unit)? = null,
    /** 操作の面の項目を横一行に並べる（アプリの長押し。マスター指定 2026-12-18）。 */
    actionsInRow: Boolean = false,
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
                        header?.invoke()
                        if (actions.isNotEmpty()) MenuCard(shape) {
                            if (actionsInRow) {
                                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(horizontal = Spacing.xxs)) {
                                    actions.forEachIndexed { i, a ->
                                        if (i > 0) androidx.compose.foundation.layout.Box(
                                            Modifier.width(1.dp).padding(vertical = Spacing.m).fillMaxHeight()
                                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = ROW_DIVIDER_ALPHA)),
                                        )
                                        CompactAction(a, Modifier.weight(1f))
                                    }
                                }
                            } else actions.forEach { ActionRow(it) }
                        }
                    }
                    val quickRow: @Composable () -> Unit = {
                        if (quickActions.isNotEmpty()) {
                            // 中身に合わせた大きさで左に寄せる（マスター指定 2026-12-18）
                            Row(horizontalArrangement = Arrangement.spacedBy(QUICK_GAP)) {
                                quickActions.forEach { QuickButton(it) }
                            }
                        }
                    }
                    val section: (@Composable () -> Unit)? = if (shortcuts.isEmpty()) null else {
                        { ShortcutSection(shortcuts, shortcutSpec, onShortcut, onShortcutLongPress, onShortcutAdd) }
                    }
                    val appMenu = appActions.isNotEmpty() || windowActions.isNotEmpty()
                    val shortcutCard: @Composable () -> Unit = { if (!appMenu) section?.let { MenuCard(shape, it) } }
                    // ショートカットの面をアイコンの近くに（上に出すときは下、下に出すときは上）
                    Column(Modifier.width(MENU_WIDTH), verticalArrangement = Arrangement.spacedBy(MENU_CARD_GAP)) {
                        if (appMenu) AppMenuPanel(appActions, windowActions, section)
                        if (quickActionsOnTop) quickRow()
                        if (above) { actionCard(); shortcutCard() } else { shortcutCard(); actionCard() }
                        // 丸いボタンは、どちらに出すときもメニューの一番下（ショートカットの下。マスター指定 2026-12-18）
                        if (!quickActionsOnTop) quickRow()
                    }
                }
            }
        }
    }
}

@Composable
internal fun MenuCard(shape: RoundedCornerShape, content: @Composable () -> Unit) {
    // 文字と印の明暗は、面の後ろに実際に見える色で決める（ライトで暗い壁紙の上で沈んだ。マスター指摘 2026-12-19）
    val spec = menuSpec()
    val band = rememberGlassBand()
    Column(
        Modifier
            .fillMaxWidth()
            .glassPanel(spec, shape, band)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(vertical = Spacing.xs),
    ) { GlassInk(spec, band) { content() } }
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
    val crease = LocalCrease.current
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable ?: return@layout
            val margin = Spacing.s.roundToPx()
            // 広い画面では、押した物のある面の中に収める（折り目をまたがない）
            val from = if (crease != null && anchor.center.x >= crease) crease.toInt() else 0
            val to = if (crease != null && anchor.center.x < crease) crease.toInt() else constraints.maxWidth
            val x = (anchor.center.x - placeable.width / 2f).toInt().coerceIn(from + margin, (to - placeable.width - margin).coerceAtLeast(from + margin))
            val aboveY = anchor.top - placeable.height - margin
            val above = aboveY > margin * 4
            onPlaced(above)
            val y = if (above) aboveY.toInt() else (anchor.bottom + margin).toInt().coerceAtMost(constraints.maxHeight - placeable.height - margin)
            placeable.place(x, y)
        }
    }
}

/**
 * メニューの一番下に並ぶ横長のピル（案 A。マスター選択 2026-12-18。モック kobitolauncher-quick-labels）。印と短い名前を
 * 面の中に入れるので、どの壁紙の上でも読める。面はメニューと同じ透過効果。
 */
@Composable
private fun QuickButton(action: MenuAction, modifier: Modifier = Modifier) {
    val text = action.shortLabel ?: action.label
    val spec = menuSpec()
    val band = rememberGlassBand()
    Row(
        modifier
            .heightIn(min = QUICK_HEIGHT)
            .glassPanel(spec, CircleShape, band)
            .clip(CircleShape)
            .clickable(onClickLabel = action.label, role = androidx.compose.ui.semantics.Role.Button) { action.onClick() }
            .semantics(mergeDescendants = true) { contentDescription = action.label }
            .padding(horizontal = Spacing.m),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s, androidx.compose.ui.Alignment.CenterHorizontally),
    ) {
        GlassInk(spec, band) {
            Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.labelLarge.onGlass(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * アプリの長押しのメニューの面（案 A「1 枚の面にボタンを並べる」。マスター選択 2027-01-02。モック kobitolauncher-menu-one）。
 * 上から、アプリの操作（アプリ設定・削除）、ショートカット、開き方（バブル・画面分割）。離れて浮く面だと、間から後ろのアイコンが
 * のぞいて散らかって見えた。操作が 1 つだけでほかに何も無ければ（使えなくなったショートカットなど）、中身の幅のピル。
 */
@Composable
private fun AppMenuPanel(top: List<MenuAction>, bottom: List<MenuAction>, shortcuts: (@Composable () -> Unit)?) {
    if (shortcuts == null && top.size + bottom.size == 1) return QuickButton((top + bottom).single())
    val spec = menuSpec()
    val band = rememberGlassBand()
    val topRows = actionRows(top)
    val bottomRows = actionRows(bottom)
    Column(
        Modifier
            .fillMaxWidth()
            .glassPanel(spec, RoundedCornerShape(MENU_CORNER), band)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(PANEL_PADDING),
    ) {
        GlassInk(spec, band) {
            Column(verticalArrangement = Arrangement.spacedBy(APP_ACTION_GAP)) {
                topRows.forEachIndexed { i, row ->
                    ActionButtonRow(row, atTop = i == 0, atBottom = shortcuts == null && bottomRows.isEmpty() && i == topRows.lastIndex)
                }
                if (shortcuts != null) Column(Modifier.fillMaxWidth()) { shortcuts() }
                bottomRows.forEachIndexed { i, row ->
                    ActionButtonRow(row, atTop = shortcuts == null && topRows.isEmpty() && i == 0, atBottom = i == bottomRows.lastIndex)
                }
            }
        }
    }
}

/** 段の中のボタンと、名前の長さから決めた幅の割合。文字が大きくて横に入らなければ、1 つずつの段に分ける。 */
@Composable
private fun actionRows(actions: List<MenuAction>): List<List<Pair<MenuAction, Float>>> {
    if (actions.isEmpty()) return emptyList()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelLarge
    val widths = actions.map { a ->
        val text = a.shortLabel ?: a.label
        remember(measurer, text, style, density) { with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() } } +
            Dimens.actionIcon + APP_ACTION_ICON_GAP + APP_ACTION_PADDING * 2
    }
    val spare = MENU_WIDTH - PANEL_PADDING * 2 - APP_ACTION_GAP * (actions.size - 1) - widths.fold(0.dp) { sum, w -> sum + w }
    return if (spare < 0.dp) actions.map { listOf(it to 1f) } else listOf(actions.mapIndexed { i, a -> a to (widths[i] + spare / actions.size).value })
}

/** つながったボタンの 1 段。丸い角は、面の外側の角に当たる所だけ。 */
@Composable
private fun ActionButtonRow(row: List<Pair<MenuAction, Float>>, atTop: Boolean, atBottom: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(APP_ACTION_GAP)) {
        row.forEachIndexed { i, (action, weight) ->
            AppActionButton(action, Modifier.weight(weight)) { inner ->
                fun corner(outer: Boolean) = if (outer) PANEL_OUTER_CORNER else inner
                RoundedCornerShape(
                    topStart = corner(atTop && i == 0), topEnd = corner(atTop && i == row.lastIndex),
                    bottomStart = corner(atBottom && i == 0), bottomEnd = corner(atBottom && i == row.lastIndex),
                )
            }
        }
    }
}

/** つながったボタンの 1 つ。[shape] は内側の角の丸みから形を作る（押している間は内側も丸くなる。M3 Expressive）。 */
@Composable
private fun AppActionButton(action: MenuAction, modifier: Modifier, shape: (androidx.compose.ui.unit.Dp) -> RoundedCornerShape) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val inner by animateDpAsState(if (pressed) PANEL_OUTER_CORNER else APP_ACTION_INNER_CORNER, MaterialTheme.motionScheme.fastSpatialSpec(), label = "appActionCorner")
    val outline = shape(inner.coerceAtLeast(0.dp))
    Row(
        modifier
            .heightIn(min = QUICK_HEIGHT)
            .clip(outline)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = PANEL_BUTTON_ALPHA))
            .clickable(touch, LocalIndication.current, onClickLabel = action.label, role = androidx.compose.ui.semantics.Role.Button) { action.onClick() }
            .semantics(mergeDescendants = true) { contentDescription = action.label }
            .padding(horizontal = APP_ACTION_PADDING),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(APP_ACTION_ICON_GAP, androidx.compose.ui.Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(Dimens.actionIcon))
        Text(action.shortLabel ?: action.label, style = MaterialTheme.typography.labelLarge.onGlass(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 横一行に並べる項目（印と名前を横に。行の半分の幅）。 */
@Composable
private fun CompactAction(action: MenuAction, modifier: Modifier = Modifier) {
    Row(
        modifier
            .heightIn(min = MENU_ROW_HEIGHT)
            .clip(RoundedCornerShape(MENU_CORNER - Spacing.xs))
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { action.onClick() }
            .padding(horizontal = Spacing.xs),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(COMPACT_GAP, androidx.compose.ui.Alignment.CenterHorizontally),
    ) {
        // 文字と印はほかの行と同じ大きさ。名前を短くして入れる（「スワイプ」。マスター指定 2026-12-18）
        Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(COMPACT_ICON))
        Text(action.label, style = MenuTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private val MenuTextStyle @Composable get() = MaterialTheme.typography.bodyMedium.onGlass()

/** 面の角丸・面どうしの間・行の高さ（Pixel のメニューに合わせる）。 */
private val MENU_CORNER = 28.dp
private val MENU_CARD_GAP = 4.dp
private val MENU_ROW_HEIGHT = 52.dp
/** 丸いボタンどうしの間。 */
private val QUICK_GAP = 6.dp
private const val ROW_DIVIDER_ALPHA = 0.12f
private val COMPACT_GAP = 6.dp
private val COMPACT_ICON = 20.dp
/** ピルの高さ（押せる所 48dp 以上）。 */
private val QUICK_HEIGHT = 48.dp
/** つながったアプリの操作のボタン（間・内側の角・左右の余白・印と名前の間）。英語の「App settings」「Remove」も 1 段に入る値。 */
private val APP_ACTION_GAP = 3.dp
private val APP_ACTION_INNER_CORNER = 8.dp
private val APP_ACTION_PADDING = 10.dp
/** アプリの長押しの面の内側の余白と、その中のボタンの外側の角（面の角と同じ中心になる丸み）・面の濃さ（持ち上げたときの置き場と同じ）。 */
private val PANEL_PADDING = 5.dp
private val PANEL_OUTER_CORNER = MENU_CORNER - PANEL_PADDING
private const val PANEL_BUTTON_ALPHA = 0.08f
private val APP_ACTION_ICON_GAP = 7.dp
/** これより多いショートカットは畳む。 */
private const val COLLAPSE_SHORTCUTS_OVER = 3

/**
 * フォルダの長押しのメニューの面（マスター指定 2026-12-18。モック kobitolauncher-folder-sizes）。
 * 「名前を変更」は押すと行がそのまま入力欄に変わる（ダイアログを出さない）。サイズは小・大のつながったボタンで、
 * 選んだものは丸くなってテーマの色、印の大きさでも分かる。[showSize] が false（ドック）ならサイズを出さない。
 */
@Composable
fun FolderMenuCards(
    name: String,
    large: Boolean,
    showSize: Boolean,
    canGrow: Boolean,
    onRename: (String) -> Unit,
    onSize: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(MENU_CORNER)
    var editing by remember { mutableStateOf(false) }
    var text by remember(name) { mutableStateOf(name) }
    val latestText = androidx.compose.runtime.rememberUpdatedState(text)
    val latestName = androidx.compose.runtime.rememberUpdatedState(name)
    // 入力の途中でメニューを閉じても、打った名前は残す
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { if (editing && latestText.value != latestName.value) onRename(latestText.value.trim()) }
    }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    MenuCard(shape) {
        // 色は面の中で読む（面の後ろが暗いと明暗の役割が反転する）
        val colors = MaterialTheme.colorScheme
        if (!editing) {
            ActionRow(MenuAction(R.drawable.ic_huge_edit, stringResource(R.string.folder_rename)) { editing = true })
        } else {
            LaunchedEffect(Unit) { focus.requestFocus() }
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.m, end = Spacing.s, top = Spacing.xs, bottom = Spacing.xs),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(FOLDER_NAME_MAX) },
                    singleLine = true,
                    textStyle = MenuTextStyle.copy(color = colors.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onRename(text.trim()); editing = false }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .heightIn(min = FIELD_HEIGHT)
                                .background(colors.onSurface.copy(alpha = FIELD_ALPHA), CircleShape)
                                .padding(horizontal = Spacing.m),
                            contentAlignment = androidx.compose.ui.Alignment.CenterStart,
                        ) {
                            if (text.isEmpty()) Text(stringResource(R.string.folder_unnamed), style = MenuTextStyle, color = colors.onSurfaceVariant)
                            inner()
                        }
                    },
                )
                Box(
                    Modifier
                        .size(FIELD_HEIGHT)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .clickable(onClickLabel = stringResource(R.string.folder_rename_done)) { onRename(text.trim()); editing = false },
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_huge_check), contentDescription = stringResource(R.string.folder_rename_done), tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    if (showSize) {
        MenuCard(shape) {
            val colors = MaterialTheme.colorScheme
            Text(
                stringResource(R.string.folder_size),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.l, top = Spacing.xs, bottom = Spacing.xxs),
            )
            val toggle = withToggleHaptics { on -> onSize(on) }
            // 広げる所が無くても押せる。押すと「スペースがありません」を出す（切り替わらないので、スイッチの触感は鳴らさない。マスター指定 2026-12-22）
            FolderSizeButtons(large, Modifier.padding(horizontal = Spacing.s).padding(bottom = Spacing.s)) { to -> if (!to || canGrow) toggle(to) else onSize(true) }
        }
    }
}

/** フォルダの大きさ（小・大）のつながったボタン。[onPick] は、今と違う方を押したとき。 */
@Composable
fun FolderSizeButtons(large: Boolean, modifier: Modifier = Modifier, onPick: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SIZE_BUTTON_GAP)) {
        SizeButton(stringResource(R.string.folder_size_small), SMALL_GLYPH, selected = !large, enabled = true, first = true, onClick = { if (large) onPick(false) })
        SizeButton(stringResource(R.string.folder_size_large), LARGE_GLYPH, selected = large, enabled = true, first = false, onClick = { if (!large) onPick(true) })
    }
}

/** つながったボタンの 1 つ（外側の角だけ大きく丸め、選ぶと全部丸くなる。M3 Expressive）。 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.SizeButton(
    label: String,
    glyph: androidx.compose.ui.unit.Dp,
    selected: Boolean,
    enabled: Boolean,
    first: Boolean,
    onClick: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val outer = SIZE_BUTTON_HEIGHT / 2
    val inner by androidx.compose.animation.core.animateDpAsState(if (selected) outer else SIZE_BUTTON_INNER_CORNER, motion.fastSpatialSpec(), label = "folderSizeCorner")
    val shape = if (first) RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    else RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
    val container by androidx.compose.animation.animateColorAsState(if (selected) colors.primary else colors.onSurface.copy(alpha = FIELD_ALPHA), motion.defaultEffectsSpec(), label = "folderSizeColor")
    val content = if (selected) colors.onPrimary else colors.onSurface
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = SIZE_BUTTON_HEIGHT)
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA }
            .clip(shape)
            .background(container, shape)
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(LARGE_GLYPH), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Icon(painterResource(R.drawable.ic_huge_folder), contentDescription = null, tint = content, modifier = Modifier.size(glyph))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

private const val FOLDER_NAME_MAX = 40
private val FIELD_HEIGHT = 40.dp
private const val FIELD_ALPHA = 0.08f
private val SIZE_BUTTON_HEIGHT = 60.dp
private val SIZE_BUTTON_INNER_CORNER = 8.dp
private val SIZE_BUTTON_GAP = 3.dp
private val SMALL_GLYPH = 16.dp
private val LARGE_GLYPH = 24.dp
private const val DISABLED_ALPHA = 0.38f

/**
 * ホームの長押しのメニュー（案 A「タイルと帯」。マスター選択 2026-12-19。モック kobitolauncher-home-menu）。
 * よく使うウィジェットと壁紙をテーマの色のタイル、スタイルと設定を面の色のタイル、ロックはスイッチの帯に分ける。
 * 開くもの（タイル）と切り替えるもの（スイッチ）が形で分かる。コンテキストメニューに見える大きさに抑える（マスター指定）。
 * ロック中はウィジェットのタイルを薄くして触れなくする（隠さない。AGENTS.md 2.9.1 と同じ）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeMenuCards(
    locked: Boolean,
    canAddWidgets: Boolean,
    onWidgets: () -> Unit,
    onWallpaper: () -> Unit,
    onStyle: (() -> Unit)?,
    onSettings: () -> Unit,
    onLock: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(MENU_CARD_GAP)) {
        HomeTile(
            R.drawable.ic_huge_widgets, stringResource(R.string.menu_widgets), null,
            androidx.compose.material3.MaterialShapes.Cookie9Sided,
            container = colors.primaryContainer, onContainer = colors.onPrimaryContainer, badge = colors.primary, onBadge = colors.onPrimary,
            enabled = canAddWidgets, onClick = onWidgets, modifier = Modifier.weight(1f),
        )
        HomeTile(
            R.drawable.ic_huge_image, stringResource(R.string.menu_pick_wallpaper), null,
            androidx.compose.material3.MaterialShapes.Clover4Leaf,
            container = colors.tertiaryContainer, onContainer = colors.onTertiaryContainer, badge = colors.tertiary, onBadge = colors.onTertiary,
            onClick = onWallpaper, modifier = Modifier.weight(1f),
        )
    }
    val toggle = withToggleHaptics { on -> onLock(on) }
    Row(horizontalArrangement = Arrangement.spacedBy(MENU_CARD_GAP)) {
        // スタイルが無い端末（Pixel・AOSP の壁紙とスタイルが無い）では、その場所にロックをスイッチ付きのタイルで置き、帯を省く（マスター指定 2026-12-20）
        if (onStyle == null) HomeTile(
            if (locked) R.drawable.ic_huge_lock else R.drawable.ic_huge_unlock, stringResource(R.string.menu_lock), null,
            androidx.compose.material3.MaterialShapes.SoftBurst,
            container = null, onContainer = null, badge = colors.secondaryContainer, onBadge = colors.onSecondaryContainer,
            onClick = { toggle(!locked) }, modifier = Modifier.weight(1f), checked = locked,
        ) else HomeTile(
            R.drawable.ic_huge_paint, stringResource(R.string.menu_style_short), stringResource(R.string.wallpaper_change),
            androidx.compose.material3.MaterialShapes.SoftBurst,
            container = null, onContainer = null, badge = colors.secondaryContainer, onBadge = colors.onSecondaryContainer,
            onClick = onStyle, modifier = Modifier.weight(1f),
        )
        HomeTile(
            R.drawable.ic_huge_settings, stringResource(R.string.menu_settings_short), stringResource(R.string.menu_settings),
            androidx.compose.material3.MaterialShapes.Cookie4Sided,
            container = null, onContainer = null, badge = colors.secondaryContainer, onBadge = colors.onSecondaryContainer,
            onClick = onSettings, modifier = Modifier.weight(1f),
        )
    }
    if (onStyle == null) return
    // ロックはその場で切り替える（閉じない）。スイッチのつまみに錠の印
    val spec = menuSpec()
    val band = rememberGlassBand()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HOME_LOCK_HEIGHT)
            .glassPanel(spec, RoundedCornerShape(HOME_TILE_CORNER), band)
            .clip(RoundedCornerShape(HOME_TILE_CORNER))
            .toggleable(value = locked, role = androidx.compose.ui.semantics.Role.Switch) { toggle(it) }
            .padding(start = Spacing.l, end = Spacing.s),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        GlassInk(spec, band) {
            val ink = LocalContentColor.current
            Icon(painterResource(if (locked) R.drawable.ic_huge_lock else R.drawable.ic_huge_unlock), contentDescription = null, tint = ink, modifier = Modifier.size(COMPACT_ICON))
            Text(stringResource(R.string.menu_lock), style = MenuTextStyle, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = Spacing.m))
            Switch(
                checked = locked,
                onCheckedChange = null,
                thumbContent = if (locked) ({ Icon(painterResource(R.drawable.ic_huge_lock), contentDescription = null, modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)) }) else null,
            )
        }
    }
}

/**
 * ホームのメニューのタイル。[container] が null なら面（透過効果）のタイル。印は Expressive の形の台に載せ、
 * 押すと角が締まって少し縮み、台が回る（M3 Expressive の形の変化）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeTile(
    icon: Int,
    label: String,
    description: String?,
    polygon: androidx.graphics.shapes.RoundedPolygon,
    container: androidx.compose.ui.graphics.Color?,
    onContainer: androidx.compose.ui.graphics.Color?,
    badge: androidx.compose.ui.graphics.Color,
    onBadge: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** null でなければ切り替えのタイル（右上にスイッチ。押してもメニューを閉じない）。 */
    checked: Boolean? = null,
) {
    val motion = MaterialTheme.motionScheme
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 角の締まりは描く所で読む（面の形を変えると、透過効果と影を毎フレーム作り直して重かった。コードレビュー 2026-12-19）。
    // 透過効果の面の形は固定し、押した反応は締まった角の薄い層で見せる
    val corner = remember { androidx.compose.animation.core.Animatable(HOME_TILE_CORNER, androidx.compose.ui.unit.Dp.VectorConverter) }
    val cornerSpec = motion.fastSpatialSpec<androidx.compose.ui.unit.Dp>()
    LaunchedEffect(pressed) { corner.animateTo(if (pressed) HOME_TILE_PRESSED_CORNER else HOME_TILE_CORNER, cornerSpec) }
    val scale by animateFloatAsState(if (pressed) jp.miyavi.android.kobitolauncher.core.designsystem.PRESS_SCALE else 1f, motion.fastSpatialSpec(), label = "homeTileScale")
    val turn by animateFloatAsState(if (pressed) HOME_BADGE_TURN else 0f, motion.defaultSpatialSpec(), label = "homeTileBadgeTurn")
    val badgeShape = polygon.toShape()
    val spec = menuSpec()
    val band = rememberGlassBand()
    val pressLayer = MaterialTheme.colorScheme.onSurface.copy(alpha = HOME_TILE_PRESS_ALPHA)
    // 透過効果を切っていれば、色の付いたタイルも透かさない（後ろのウィジェットが透けて見えた。マスター指摘 2026-12-21）
    val plain = jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass.current.plain
    // 色の付いたタイルも、ほかのタイルと同じ透過効果の面に、テーマの色を重ねた色付きのガラスにする（色だけを 92% で塗っていて、
    // 後ろの時計がぼけずにうっすら透け、透過効果が効いていないように見えた。マスター指摘 2026-12-21）
    val fill = container?.copy(alpha = if (plain) 1f else HOME_TILE_ALPHA)
    val surface = if (fill != null && plain) Modifier else Modifier.glassPanel(spec, HOME_TILE_SHAPE, band)
    Column(
        modifier
            .heightIn(min = HOME_TILE_HEIGHT)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else DISABLED_ALPHA }
            .then(surface)
            .drawBehind {
                val r = corner.value.toPx()
                val radius = androidx.compose.ui.geometry.CornerRadius(r, r)
                if (fill != null) drawRoundRect(fill, cornerRadius = radius)
                else if (corner.value < HOME_TILE_CORNER) {
                    val k = (HOME_TILE_CORNER - corner.value) / (HOME_TILE_CORNER - HOME_TILE_PRESSED_CORNER)
                    drawRoundRect(pressLayer, cornerRadius = radius, alpha = k.coerceIn(0f, 1f))
                }
            }
            .then(
                if (checked != null) Modifier.toggleable(checked, interaction, indication = null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch) { onClick() }
                else Modifier.clickable(interactionSource = interaction, indication = null, enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
            )
            .semantics(mergeDescendants = true) { contentDescription = description ?: label }
            .padding(HOME_TILE_PADDING),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val content: @Composable () -> Unit = {
          Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(HOME_BADGE)
                    .graphicsLayer { rotationZ = turn }
                    .background(badge, badgeShape),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = onBadge, modifier = Modifier.size(HOME_BADGE_ICON).graphicsLayer { rotationZ = -turn })
            }
            if (checked != null) {
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    thumbContent = if (checked) ({ Icon(painterResource(R.drawable.ic_huge_lock), contentDescription = null, modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)) }) else null,
                )
            }
          }
            Text(
                label,
                style = MenuTextStyle.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                color = onContainer ?: LocalContentColor.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
        if (container == null) GlassInk(spec, band) { Column { content() } } else Column { content() }
    }
}

/** ホームのメニューのタイル（小さめ。コンテキストメニューに見える大きさ。マスター指定 2026-12-19）。 */
private val HOME_TILE_HEIGHT = 72.dp
private val HOME_TILE_CORNER = 24.dp
private val HOME_TILE_PRESSED_CORNER = 14.dp
private val HOME_TILE_SHAPE = RoundedCornerShape(HOME_TILE_CORNER)
/** 透過効果のタイルを押したときの層の濃さ。 */
private const val HOME_TILE_PRESS_ALPHA = 0.08f
private val HOME_TILE_PADDING = 10.dp
private val HOME_BADGE = 30.dp
private val HOME_BADGE_ICON = 18.dp
private val HOME_LOCK_HEIGHT = 48.dp
/** テーマの色のタイルで、透過効果の面に重ねる色の不透明度（後ろはガラスでぼけて、色の付いたガラスに見える）。 */
private const val HOME_TILE_ALPHA = 0.72f
/** 押したときに印の台が回る角度。 */
private const val HOME_BADGE_TURN = 30f

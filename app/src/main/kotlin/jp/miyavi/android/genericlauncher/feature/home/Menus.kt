package jp.miyavi.android.genericlauncher.feature.home

import android.content.pm.ShortcutInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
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
import androidx.compose.material3.HorizontalDivider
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
import jp.miyavi.android.genericlauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.genericlauncher.core.icons.IconSpec
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** メニューの 1 行。 */
data class MenuAction(val icon: Int, val label: String, val toggle: Boolean? = null, val onClick: () -> Unit)

/**
 * ガラスのメニュー（AGENTS.md 2.7）。長押しした所から出る（FR-043）。外を押すと閉じる。
 * [shortcuts] はアプリ別の項目（押すと開く・長押しでホームへドラッグ。FR-050）。
 */
@Composable
fun GlassMenu(
    anchor: Rect,
    visible: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
    actions: List<MenuAction>,
    shortcuts: List<ShortcutInfo> = emptyList(),
    shortcutSpec: IconSpec? = null,
    onShortcut: (ShortcutInfo, Rect) -> Unit = { _, _ -> },
    onShortcutLongPress: (ShortcutInfo, Rect, Offset) -> Unit = { _, _, _ -> },
) {
    val motion = MaterialTheme.motionScheme
    val shape = MaterialTheme.shapes.large as? RoundedCornerShape ?: RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } },
    ) {
        AnchoredLayout(anchor) {
            AnimatedVisibility(
                visibleState = visible,
                enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeIn(motion.defaultEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
                label = "glassMenu",
            ) {
                Column(
                    Modifier
                        .width(MENU_WIDTH)
                        .glassSurface(commonSpec(CommonOpacity.menu), shape)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .padding(vertical = Spacing.xs),
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        shortcuts.forEach { info -> ShortcutRow(info, shortcutSpec, onShortcut, onShortcutLongPress) }
                        if (shortcuts.isNotEmpty() && actions.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = Spacing.xs), color = MaterialTheme.colorScheme.outline)
                        actions.forEach { ActionRow(it) }
                    }
                }
            }
        }
    }
}

/** 押した要素の上（入らなければ下）に置く。左右は画面の中に収める。 */
@Composable
private fun AnchoredLayout(anchor: Rect, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable ?: return@layout
            val margin = Spacing.s.roundToPx()
            val x = (anchor.center.x - placeable.width / 2f).toInt().coerceIn(margin, (constraints.maxWidth - placeable.width - margin).coerceAtLeast(margin))
            val above = anchor.top - placeable.height - margin
            val y = if (above > margin * 4) above.toInt() else (anchor.bottom + margin).toInt().coerceAtMost(constraints.maxHeight - placeable.height - margin)
            placeable.place(x, y)
        }
    }
}

@Composable
private fun ActionRow(action: MenuAction) {
    var on by remember(action.toggle) { mutableStateOf(action.toggle ?: false) }
    val toggle = withToggleHaptics { v -> on = v; action.onClick() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .clickable { if (action.toggle != null) toggle(!on) else action.onClick() }
            .padding(horizontal = Spacing.l),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Text(action.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (action.toggle != null) Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun ShortcutRow(info: ShortcutInfo, spec: IconSpec?, onClick: (ShortcutInfo, Rect) -> Unit, onLongPress: (ShortcutInfo, Rect, Offset) -> Unit) {
    val context = LocalContext.current
    val app = context.launcherApp
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val image by produceState<ImageBitmap?>(null, info.id, spec) {
        if (spec != null) value = withContext(Dispatchers.IO) {
            app.icons.get("menu:${info.`package`}/${info.id}@${info.lastChangedTimestamp}", spec) { app.shortcuts.icon(info) }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .pointerInput(info.id) {
                detectTapGestures(onTap = { onClick(info, bounds) }, onLongPress = { p -> onLongPress(info, bounds, bounds.topLeft + p) })
            }
            .padding(horizontal = Spacing.l),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Box(Modifier.size(28.dp)) { image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
        Text(info.label(), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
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

private val MENU_WIDTH = 248.dp

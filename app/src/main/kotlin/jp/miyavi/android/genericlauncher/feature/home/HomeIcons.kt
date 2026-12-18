package jp.miyavi.android.genericlauncher.feature.home

import android.content.pm.ShortcutInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.apps.AppEntry
import jp.miyavi.android.genericlauncher.core.designsystem.CountBadge
import jp.miyavi.android.genericlauncher.core.designsystem.badgeOffset
import jp.miyavi.android.genericlauncher.core.designsystem.Dimens
import jp.miyavi.android.genericlauncher.core.designsystem.FOLDER_TARGET_SCALE
import jp.miyavi.android.genericlauncher.core.designsystem.LabelShadow
import jp.miyavi.android.genericlauncher.core.designsystem.composeShape
import jp.miyavi.android.genericlauncher.core.icons.IconSpec
import jp.miyavi.android.genericlauncher.core.model.AppItem
import jp.miyavi.android.genericlauncher.core.model.BadgeStyle
import jp.miyavi.android.genericlauncher.core.model.FolderItem
import jp.miyavi.android.genericlauncher.core.model.IconShape
import jp.miyavi.android.genericlauncher.core.model.ItemAppearance
import jp.miyavi.android.genericlauncher.core.model.LauncherSettings
import jp.miyavi.android.genericlauncher.core.model.LeafItem
import jp.miyavi.android.genericlauncher.core.model.ShortcutItem
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 絵は一番大きい設定（130%）の大きさで 1 回だけ描き、表示の大きさは縮めて合わせる。 */
private val ICON_RENDER_SIZE = Dimens.iconBase * 1.3f

@Composable
fun rememberIconSpec(shape: IconShape, themed: Boolean): IconSpec {
    val px = with(LocalDensity.current) { ICON_RENDER_SIZE.roundToPx() }
    // テーマアイコンの色は Pixel のホームに合わせる（ライト: 淡い面に灰色の線、ダーク: 暗い面にテーマの淡い色の線）
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val bg = colors.surfaceContainerHighest.toArgb()
    val fg = (if (dark) colors.primary else colors.onSurfaceVariant).toArgb()
    return remember(shape, themed, px, bg, fg) { IconSpec(shape, themed, px, bg, fg) }
}

@Composable
fun rememberAppIcon(entry: AppEntry?, spec: IconSpec): ImageBitmap? {
    val context = LocalContext.current
    val cache = context.launcherApp.icons
    val dpi = context.resources.displayMetrics.densityDpi
    val key = entry?.let(::appIconKey)
    val image by produceState(initialValue = key?.let { cache.peek(it, spec) }, key, spec) {
        if (key != null && entry != null) value = cache.get(key, spec) { entry.info.getIcon(dpi) }
    }
    return image
}

/** ホームに置いたショートカットの今の姿（名前・絵・使えるか）。 */
data class ShortcutVisual(val label: String, val image: ImageBitmap?, val enabled: Boolean, val disabledMessage: String?)

@Composable
fun rememberShortcutVisual(item: ShortcutItem, spec: IconSpec, version: Int): ShortcutVisual? {
    val context = LocalContext.current
    val app = context.launcherApp
    val visual by produceState<ShortcutVisual?>(initialValue = null, item.packageName, item.shortcutId, spec, version) {
        value = withContext(Dispatchers.IO) {
            val info = app.shortcuts.pinned(item.packageName, item.shortcutId) ?: return@withContext null
            val key = "shortcut:${item.packageName}/${item.shortcutId}@${info.lastChangedTimestamp}"
            val image = app.icons.get(key, spec) { app.shortcuts.icon(info) }
            ShortcutVisual(info.label(), image, info.isEnabled, info.disabledMessage?.toString())
        }
    }
    return visual
}

fun ShortcutInfo.label(): String = (shortLabel ?: longLabel)?.toString().orEmpty()

/** アイコンの大きさ。設定の割合を掛け、セルに入る大きさを上限にする（FR-037）。 */
fun iconSizeFor(appearance: ItemAppearance, cellWidth: Dp, cellHeight: Dp, labelHeight: Dp): Dp {
    val wanted = Dimens.iconBase * (appearance.iconScale / 100f)
    val room = if (appearance.showLabel) cellHeight - labelHeight - Dimens.iconLabelGap - 4.dp else cellHeight - 4.dp
    return min(wanted, min(cellWidth - 8.dp, room)).coerceAtLeast(16.dp)
}

@Composable
fun labelStyle(appearance: ItemAppearance, shadow: Boolean): TextStyle {
    val base = MaterialTheme.typography.labelMedium
    val scaled = base.copy(fontSize = base.fontSize * (appearance.labelScale / 100f), textAlign = TextAlign.Center)
    return if (shadow) {
        scaled.copy(
            shadow = Shadow(MaterialTheme.colorScheme.scrim.copy(alpha = LabelShadow.ALPHA), LabelShadow.offset, LabelShadow.BLUR),
        )
    } else scaled
}

@Composable
fun labelHeightFor(style: TextStyle): Dp = with(LocalDensity.current) { (style.fontSize * 1.45f).toDp() }

/**
 * アイコン 1 つ（絵・名前・件数）。押した反応の縮みは [pressed] から graphicsLayer で掛ける。
 * [mergeTarget] はフォルダの台になっている間、少し大きくする。
 */
@Composable
fun ItemTile(
    image: ImageBitmap?,
    label: String,
    iconSize: Dp,
    style: TextStyle,
    showLabel: Boolean,
    labelColor: androidx.compose.ui.graphics.Color,
    shape: IconShape,
    badge: Int,
    badgeStyle: BadgeStyle,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    mergeTarget: Boolean = false,
    pressed: Boolean = false,
    cover: (@Composable () -> Unit)? = null,
) {
    val motion = MaterialTheme.motionScheme
    val scale by animateFloatAsState(
        targetValue = when {
            mergeTarget -> FOLDER_TARGET_SCALE
            pressed -> jp.miyavi.android.genericlauncher.core.designsystem.PRESS_SCALE
            else -> 1f
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "tileScale",
    )
    val description = if (badge > 0 && badgeStyle != BadgeStyle.None) stringResource(R.string.badge_cd, label, badge) else label
    Column(
        modifier = modifier.semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(iconSize).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (dimmed) 0.45f else 1f }) {
            when {
                cover != null -> cover()
                image != null -> Image(image, contentDescription = null, modifier = Modifier.size(iconSize))
                else -> Box(Modifier.size(iconSize).clip(shape.composeShape()).background(MaterialTheme.colorScheme.surfaceVariant))
            }
            CountBadge(
                count = badge,
                style = badgeStyle,
                modifier = Modifier.align(Alignment.TopEnd).offset(badgeOffset(iconSize, shape, badgeStyle).x, badgeOffset(iconSize, shape, badgeStyle).y),
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(Dimens.iconLabelGap))
            Text(
                label,
                style = style,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(iconSize + 24.dp).padding(horizontal = 2.dp),
            )
        }
    }
}

/** フォルダの表紙（中の先頭 4 つを小さく並べる。FR-059）。 */
@Composable
fun FolderCover(folder: FolderItem, state: HomeUiState, spec: IconSpec, size: Dp) {
    val shape = state.settings.iconShape.composeShape()
    val gap = Dimens.folderTileGap
    val tile = (size - gap * 3) / 2
    Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))) {
        folder.contents.take(4).forEachIndexed { i, leaf ->
            val x = gap + (tile + gap) * (i % 2)
            val y = gap + (tile + gap) * (i / 2)
            Box(Modifier.offset(x, y).size(tile)) { LeafImage(leaf, state, spec, tile) }
        }
    }
}

@Composable
fun LeafImage(leaf: LeafItem, state: HomeUiState, spec: IconSpec, size: Dp) {
    val image = when (leaf) {
        is AppItem -> rememberAppIcon(state.app(leaf.app), spec)
        is ShortcutItem -> rememberShortcutVisual(leaf, spec, state.shortcutsVersion)?.image
    }
    if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(size))
}

/** 設定から、その面の名前の見た目の要否。 */
fun LauncherSettings.homeAppearance() = home

/** アプリのアイコンの絵のキャッシュの鍵（版が変われば変わる）。 */
fun appIconKey(entry: AppEntry): String = "${entry.componentKey()}@${entry.versionStamp}"

package jp.miyavi.android.genericlauncher.feature.widgets

import android.appwidget.AppWidgetProviderInfo
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.genericlauncher.core.designsystem.GlassSource
import jp.miyavi.android.genericlauncher.core.designsystem.Spacing
import jp.miyavi.android.genericlauncher.core.designsystem.commonSpec
import jp.miyavi.android.genericlauncher.core.designsystem.glassSurface
import jp.miyavi.android.genericlauncher.core.model.WidgetItem
import jp.miyavi.android.genericlauncher.core.widgets.WidgetProviderGroup
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** システムのウィジェットの角丸に合わせる。 */
@Composable
fun widgetShape(): RoundedCornerShape = RoundedCornerShape(dimensionResource(android.R.dimen.system_app_widget_background_radius))

/**
 * 置いたウィジェット（FR-021・022）。台は敷かない（マスター指定 2026-12-18）。
 * [translucent]（ウィジェットに透過効果を適用する）がオンなら、ウィジェットの背景を 50% にし、
 * その背景とぴったり同じ所にだけ透過効果を敷く（壁紙だけを透かす。はみ出した縁は作らない）。
 * 長押しはホストビューで拾い、ランチャーのメニューとドラッグへ渡す。
 */
@Composable
fun WidgetFrame(
    item: WidgetItem,
    widthDp: Dp,
    heightDp: Dp,
    translucent: Boolean,
    onLongPress: (rootBounds: androidx.compose.ui.geometry.Rect, pointerInRoot: Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val host = context.launcherApp.widgets
    val shape = widgetShape()
    var bounds = remember { androidx.compose.ui.geometry.Rect.Zero }
    var background by remember(item.appWidgetId) { mutableStateOf<android.graphics.RectF?>(null) }
    val density = LocalDensity.current
    Box(
        modifier
            .fillMaxSize()
            .padding(Spacing.xs)
            .onGloballyPositioned { bounds = it.boundsInRoot() },
    ) {
        val bg = background
        if (translucent && bg != null) {
            with(density) {
                Box(
                    Modifier
                        .offset { IntOffset(bg.left.toInt(), bg.top.toInt()) }
                        .size(bg.width().toDp(), bg.height().toDp())
                        .glassSurface(commonSpec(CommonOpacity.widgetPlate, GlassSource.WallpaperOnly), shape),
                )
            }
        }
        AndroidView(
            factory = { ctx -> host.createView(ctx, item.appWidgetId) ?: android.view.View(ctx) },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                (view as? jp.miyavi.android.genericlauncher.core.widgets.LauncherAppWidgetHostView)?.let { hv ->
                    hv.onBackgroundBounds = { background = it }
                    hv.translucent = translucent
                    hv.onLongPress = { x, y -> onLongPress(bounds, Offset(bounds.left + x, bounds.top + y)) }
                    val w = (widthDp - Spacing.xs * 2).value
                    val h = (heightDp - Spacing.xs * 2).value
                    hv.updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
                }
            },
        )
    }
}

/** 提供元の大きさから、格子のセルの数を決める（targetCell があればそれを使う）。 */
fun spanFor(info: AppWidgetProviderInfo, cellWidthPx: Float, cellHeightPx: Float, cols: Int, rows: Int): Pair<Int, Int> {
    val w = if (info.targetCellWidth > 0) info.targetCellWidth else ceil(info.minWidth / cellWidthPx).toInt()
    val h = if (info.targetCellHeight > 0) info.targetCellHeight else ceil(info.minHeight / cellHeightPx).toInt()
    return w.coerceIn(1, cols) to h.coerceIn(1, rows)
}

/** 大きさを変えられる下限（セル）。 */
fun minSpanFor(info: AppWidgetProviderInfo?, cellWidthPx: Float, cellHeightPx: Float): Pair<Int, Int> {
    if (info == null) return 1 to 1
    val minW = if (info.minResizeWidth > 0) info.minResizeWidth else info.minWidth
    val minH = if (info.minResizeHeight > 0) info.minResizeHeight else info.minHeight
    return ceil(minW / cellWidthPx).toInt().coerceAtLeast(1) to ceil(minH / cellHeightPx).toInt().coerceAtLeast(1)
}

/** ウィジェットを選ぶシート（FR-020）。アプリごとにまとめる。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPicker(onPick: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val groups by produceState<List<WidgetProviderGroup>>(emptyList()) {
        value = withContext(Dispatchers.IO) { context.launcherApp.widgets.providerGroups() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.widget_picker_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.s),
        )
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            groups.forEach { group ->
                item(key = "h:${group.packageName}") {
                    Text(
                        group.appLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = Spacing.xl, top = Spacing.l, bottom = Spacing.xs),
                    )
                }
                items(group.providers, key = { it.provider.flattenToString() }) { info -> ProviderRow(info) { onPick(info) } }
            }
        }
    }
}

@Composable
private fun ProviderRow(info: AppWidgetProviderInfo, onClick: () -> Unit) {
    val context = LocalContext.current
    val dpi = context.resources.displayMetrics.densityDpi
    val preview by produceState<ImageBitmap?>(null, info) {
        value = withContext(Dispatchers.IO) {
            runCatching { (info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi))?.toBitmap(maxW(info), maxH(info))?.asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick).padding(horizontal = Spacing.xl, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            preview?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f)) {
            Text(info.loadLabel(context.packageManager), style = MaterialTheme.typography.bodyLarge)
            val (w, h) = (if (info.targetCellWidth > 0) info.targetCellWidth else 0) to (if (info.targetCellHeight > 0) info.targetCellHeight else 0)
            if (w > 0 && h > 0) Text("$w × $h", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun maxW(info: AppWidgetProviderInfo) = 288
private fun maxH(info: AppWidgetProviderInfo) = 288

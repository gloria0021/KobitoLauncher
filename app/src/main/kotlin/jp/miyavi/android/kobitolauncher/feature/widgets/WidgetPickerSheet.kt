package jp.miyavi.android.kobitolauncher.feature.widgets

import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.effectiveColor
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.widget.RemoteViews
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.ReportWindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.backdropBlur
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import jp.miyavi.android.kobitolauncher.core.widgets.WidgetProviderGroup
import jp.miyavi.android.kobitolauncher.feature.drawer.SearchField
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

/** 開いた行のプレビューの最大の大きさ。 */
private val PREVIEW_MAX_WIDTH = 260.dp
private val PREVIEW_MAX_HEIGHT = 168.dp
/** 区切られた一覧の角丸（端の行・開いた行／間の行）。 */
private val SEGMENT_OUTER = 24.dp
private val SEGMENT_INNER = 6.dp
/** シートを引いて閉じる境（開いている割合）。 */
private const val DISMISS_THRESHOLD = 0.75f
/** この速さ（dp/秒）より速く下へ払えば閉じる。 */
private const val DISMISS_VELOCITY_DP = 600f
/** 予測型「戻る」で下がる量（開いている割合）。 */
private const val BACK_PEEK = 0.15f

/**
 * ウィジェットを選ぶシート（FR-020。マスター選択 2026-12-18 の案 A）。全画面のガラスのシートに、アプリごとの区切られた一覧。
 * 行を押すとその場で開き、置いたときの大きさで組み立てたプレビューが横に並ぶ。検索はアプリ名とウィジェット名。
 * 位置は Animatable で持ち、引く・払う・予測型「戻る」の途中でもつかめる（AGENTS.md 2.8）。
 */
@Composable
fun WidgetPickerSheet(
    cellWidthPx: Float,
    cellHeightPx: Float,
    cols: Int,
    rows: Int,
    iconSpec: IconSpec,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val spatial = LargeMotionScheme.defaultSpatialSpec<Float>()
    val progress = remember { Animatable(0f) }
    var heightPx by remember { mutableStateOf(1f) }
    var closing by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        focusManager.clearFocus()
        scope.launch {
            progress.animateTo(0f, spatial, initialVelocity = velocity)
            onDismiss()
        }
    }
    LaunchedEffect(Unit) { progress.animateTo(1f, spatial) }
    PredictiveBackHandler(enabled = !closing) { events ->
        try {
            events.collect { e -> progress.snapTo(1f - e.progress * BACK_PEEK) }
            close()
        } catch (e: CancellationException) {
            progress.animateTo(1f, spatial)
            throw e
        }
    }

    val groups by produceState<List<WidgetProviderGroup>?>(null) {
        value = withContext(Dispatchers.IO) { context.launcherApp.widgets.providerGroups() }
    }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val filtered = remember(groups, query) { groups?.let { filterGroups(context, it, query) } }

    val dragState = rememberDraggableState { delta ->
        scope.launch { progress.snapTo((progress.value - delta / heightPx).coerceIn(0f, 1f)) }
    }
    val dismissVelocity = with(density) { DISMISS_VELOCITY_DP.dp.toPx() }

    // 後ろの壁紙は開く割合で OS がぼかす（ページの中身は backdropBlur）
    ReportWindowDepth { progress.value }
    Box(Modifier.fillMaxSize()) {
        // 後ろのぼけ（開く割合に比例。押すと閉じる）
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .backdropBlur()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
        )
        val shape = RoundedCornerShape(topStart = SEGMENT_OUTER + 4.dp, topEnd = SEGMENT_OUTER + 4.dp)
        val sheetLayer = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = Spacing.s)
            .graphicsLayer {
                heightPx = size.height.coerceAtLeast(1f)
                translationY = (1f - progress.value) * size.height
            }
        // 面の透過効果は中身と別の層に置く（スクロールのたびに描き直さない）
        val sheetSpec = commonSpec(CommonOpacity.settingsSheet)
        val sheetFace = sheetSpec.effectiveColor()
        // 面に直接載る文字（見出し・持ち手・見つからない）の明暗は、後ろに実際に見える色で決める（マスター指摘 2026-12-19）
        val headBand = rememberGlassBand()
        Box(sheetLayer.glassSurface(sheetSpec, shape))
        Column(
            sheetLayer.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            // 持ち手と見出し: ここを引くと閉じる
            Column(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        dragState,
                        Orientation.Vertical,
                        onDragStarted = { progress.stop() },
                        onDragStopped = { v ->
                            val perSecond = -v / heightPx
                            if (v > dismissVelocity || (v >= 0f && progress.value < DISMISS_THRESHOLD)) close(perSecond)
                            else progress.animateTo(1f, spatial, initialVelocity = perSecond)
                        },
                    )
                    .glassBand(headBand),
            ) {
              GlassInk(sheetSpec, headBand) {
               Column {
                Box(
                    Modifier
                        .padding(top = Spacing.s)
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(2.dp)),
                )
                Text(
                    stringResource(R.string.widget_picker_title),
                    style = MaterialTheme.typography.headlineMedium.onGlass(),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.m, bottom = Spacing.m),
                )
               }
              }
            }
            SearchField(
                query = query,
                onQuery = { query = it },
                focus = focus,
                onSubmit = { focusManager.clearFocus() },
                hint = stringResource(R.string.widget_search_hint),
                modifier = Modifier.padding(horizontal = Spacing.l),
                under = sheetFace,
            )
            Spacer(Modifier.height(Spacing.m))
            val list = filtered
            when {
                list == null -> Unit
                list.isEmpty() -> GlassInk(sheetSpec, headBand) {
                  Column(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.widget_search_empty, query),
                        style = MaterialTheme.typography.bodyMedium.onGlass(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(Spacing.xl),
                    )
                  }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, bottom = Spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "insets") { Spacer(Modifier.height(0.dp)) }
                    list.forEachIndexed { index, (group, providers) ->
                        item(key = group.packageName) {
                            val expanded = query.isNotBlank() || open == group.packageName
                            AppRow(
                                group = group,
                                providers = providers,
                                totalCount = group.providers.size,
                                first = index == 0,
                                last = index == list.lastIndex,
                                expanded = expanded,
                                iconSpec = iconSpec,
                                cellWidthPx = cellWidthPx,
                                cellHeightPx = cellHeightPx,
                                cols = cols,
                                rows = rows,
                                onToggle = { open = if (open == group.packageName) null else group.packageName },
                                onPick = onPick,
                            )
                        }
                    }
                    item(key = "nav") { Spacer(Modifier.navigationBarsPadding()) }
                }
            }
        }
    }
}

/** 検索に合うものだけ残す（アプリ名が合えばそのアプリの全部、そうでなければ名前の合うウィジェットだけ）。 */
private fun filterGroups(context: Context, groups: List<WidgetProviderGroup>, query: String): List<Pair<WidgetProviderGroup, List<AppWidgetProviderInfo>>> {
    if (query.isBlank()) return groups.map { it to it.providers }
    val q = SearchMatcher.normalize(query)
    return groups.mapNotNull { g ->
        if (g.appKey.contains(q)) return@mapNotNull g to g.providers
        val hits = g.providers.filter { g.keys[it.provider.flattenToString()].orEmpty().contains(q) }
        if (hits.isEmpty()) null else g to hits
    }
}

@Composable
private fun AppRow(
    group: WidgetProviderGroup,
    providers: List<AppWidgetProviderInfo>,
    totalCount: Int,
    first: Boolean,
    last: Boolean,
    expanded: Boolean,
    iconSpec: IconSpec,
    cellWidthPx: Float,
    cellHeightPx: Float,
    cols: Int,
    rows: Int,
    onToggle: () -> Unit,
    onPick: (AppWidgetProviderInfo) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    // 開いた行は四隅とも丸く、前後と少し離す（Expressive の区切られた一覧）
    val top by animateDpAsState(if (first || expanded) SEGMENT_OUTER else SEGMENT_INNER, motion.defaultSpatialSpec(), label = "widgetRowTop")
    val bottom by animateDpAsState(if (last || expanded) SEGMENT_OUTER else SEGMENT_INNER, motion.defaultSpatialSpec(), label = "widgetRowBottom")
    val gap by animateDpAsState(if (expanded) Spacing.s else 0.dp, motion.defaultSpatialSpec(), label = "widgetRowGap")
    val container by animateColorAsState(if (expanded) colors.surfaceContainerHighest else colors.surfaceContainerHigh, motion.defaultEffectsSpec(), label = "widgetRowColor")
    val turn by animateFloatAsState(if (expanded) 90f else 0f, motion.defaultSpatialSpec(), label = "widgetRowChevron")
    val chevronCorner by animateDpAsState(if (expanded) Spacing.m else Dimens.chevronRadius, motion.defaultSpatialSpec(), label = "widgetRowChevronShape")
    val chevronColor by animateColorAsState(if (expanded) colors.primary else colors.surfaceContainerHighest, motion.defaultEffectsSpec(), label = "widgetRowChevronColor")
    val chevronContent by animateColorAsState(if (expanded) colors.onPrimary else colors.onSurfaceVariant, motion.defaultEffectsSpec(), label = "widgetRowChevronContent")
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    val expandDescription = stringResource(R.string.widget_app_expand, group.appLabel)
    Column(
        Modifier
            // ばねは 0 を越えて行き過ぎるので、余白は負にしない（負の余白で落ちていた。マスター指摘 2026-12-19）
            .padding(vertical = gap.coerceAtLeast(0.dp))
            .fillMaxWidth()
            .clip(shape)
            .background(container.copy(alpha = 0.85f)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clickable(onClick = onToggle)
                .semantics { contentDescription = expandDescription }
                .padding(start = Spacing.m, end = Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            AppIcon(group.packageName, iconSpec, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(group.appLabel, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val count = if (providers.size == totalCount) stringResource(R.string.widget_count, totalCount)
                else stringResource(R.string.widget_count_filtered, providers.size, totalCount)
                Text(count, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Box(
                Modifier
                    .size(40.dp)
                    .graphicsLayer { rotationZ = turn }
                    .background(chevronColor, RoundedCornerShape(chevronCorner)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_huge_chevron_right), contentDescription = null, tint = chevronContent, modifier = Modifier.size(20.dp))
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(LargeMotionScheme.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(LargeMotionScheme.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            label = "widgetRowBody",
        ) {
            LazyRow(
                contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, bottom = Spacing.l, top = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                items(providers, key = { it.provider.flattenToString() }) { info ->
                    PreviewCard(info, group.labels[info.provider.flattenToString()].orEmpty(), cellWidthPx, cellHeightPx, cols, rows) { onPick(info) }
                }
            }
        }
    }
}

/** アプリのアイコン（ホームと同じ形で切り抜く）。 */
@Composable
private fun AppIcon(packageName: String, spec: IconSpec, size: Dp) {
    val context = LocalContext.current
    val app = context.launcherApp
    val image by produceState<ImageBitmap?>(null, packageName, spec) {
        value = app.icons.get("widgetapp:$packageName", spec) {
            runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
        }
    }
    Box(Modifier.size(size)) { image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
}

/** プレビューの中身。 */
private sealed interface PreviewContent {
    data class Remote(val views: RemoteViews) : PreviewContent
    data class Picture(val image: ImageBitmap) : PreviewContent
    data class AppIconOnly(val image: ImageBitmap?) : PreviewContent
}

/**
 * プレビューを取る順（どれも無いときだけアイコン）:
 * 1. システムが持つ生成されたプレビュー（Android 15 以降。アプリが登録したもの）
 * 2. previewLayout（Android 12 以降の多く）
 * 3. previewImage（古い作り）
 */
private fun loadPreview(context: Context, info: AppWidgetProviderInfo): PreviewContent {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
        info.generatedPreviewCategories and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0
    ) {
        runCatching {
            AppWidgetManager.getInstance(context).getWidgetPreview(info.provider, info.profile, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        }.getOrNull()?.let { return PreviewContent.Remote(it) }
    }
    if (info.previewLayout != 0) return PreviewContent.Remote(RemoteViews(info.provider.packageName, info.previewLayout))
    val dpi = context.resources.displayMetrics.densityDpi
    runCatching { info.loadPreviewImage(context, dpi) }.getOrNull()?.let { d ->
        val max = 720
        val scale = min(1f, max.toFloat() / maxOf(d.intrinsicWidth, d.intrinsicHeight, 1))
        val w = (d.intrinsicWidth.coerceAtLeast(1) * scale).toInt().coerceAtLeast(1)
        val h = (d.intrinsicHeight.coerceAtLeast(1) * scale).toInt().coerceAtLeast(1)
        return PreviewContent.Picture(d.toBitmap(w, h).asImageBitmap())
    }
    return PreviewContent.AppIconOnly(runCatching { info.loadIcon(context, dpi)?.toBitmap(192, 192)?.asImageBitmap() }.getOrNull())
}

@Composable
private fun PreviewCard(info: AppWidgetProviderInfo, label: String, cellWidthPx: Float, cellHeightPx: Float, cols: Int, rows: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val (spanW, spanH) = remember(info, cellWidthPx, cellHeightPx) { spanFor(info, cellWidthPx, cellHeightPx, cols, rows) }
    val realW = (spanW * cellWidthPx).toInt().coerceAtLeast(1)
    val realH = (spanH * cellHeightPx).toInt().coerceAtLeast(1)
    val maxW = with(density) { PREVIEW_MAX_WIDTH.toPx() }
    val maxH = with(density) { PREVIEW_MAX_HEIGHT.toPx() }
    val scale = min(1f, min(maxW / realW, maxH / realH))
    val shownW = with(density) { (realW * scale).toDp() }
    val shownH = with(density) { (realH * scale).toDp() }
    val content by produceState<PreviewContent?>(null, info) {
        value = withContext(Dispatchers.IO) { runCatching { loadPreview(context, info) }.getOrNull() }
    }
    val sizeText = stringResource(R.string.widget_size, spanW, spanH)
    val itemDescription = stringResource(R.string.widget_item_cd, label, sizeText)
    Column(Modifier.width(shownW), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(
            Modifier
                .size(shownW, shownH)
                .clip(widgetShape()),
        ) {
            ScaledToFit(realW, realH, scale) {
                when (val c = content) {
                    is PreviewContent.Remote -> AndroidView(
                        factory = { ctx ->
                            AppWidgetHostView(ctx).apply {
                                setAppWidget(-1, info)
                                updateAppWidget(c.views)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    is PreviewContent.Picture -> Image(c.image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    is PreviewContent.AppIconOnly -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        c.image?.let { Image(it, contentDescription = null, modifier = Modifier.size(56.dp)) }
                    }
                    null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
                }
            }
            // 上に重ねて押すのを受ける（プレビューの中のボタンに渡さない）
            Box(
                Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = itemDescription }
                    .clickable(onClick = onClick),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text(
                sizeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                    .padding(horizontal = Spacing.s, vertical = 2.dp),
            )
        }
    }
}

/** 中身を置いたときの大きさ（px）で組み立て、[scale] で縮めて見せる（文字の大きさや並びが本物と同じになる）。 */
@Composable
private fun ScaledToFit(realW: Int, realH: Int, scale: Float, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize().clipToBounds()) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(Constraints.fixed(realW, realH))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable?.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

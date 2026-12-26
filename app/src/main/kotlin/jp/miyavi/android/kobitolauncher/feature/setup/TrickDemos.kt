package jp.miyavi.android.kobitolauncher.feature.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.CardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAG_LIFT_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_HOME_FADE
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_HOME_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_WALLPAPER
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_STIFFNESS
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.STACK_TARGET_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.WALLPAPER_DIM_DARK
import jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.cornerFraction
import jp.miyavi.android.kobitolauncher.core.designsystem.glassEnvironment
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperLook
import jp.miyavi.android.kobitolauncher.feature.home.DragOrigin
import jp.miyavi.android.kobitolauncher.feature.home.FolderSlide
import jp.miyavi.android.kobitolauncher.feature.home.FolderSlideLayer
import jp.miyavi.android.kobitolauncher.feature.home.HomeItemView
import jp.miyavi.android.kobitolauncher.feature.home.HomeUiState
import jp.miyavi.android.kobitolauncher.feature.home.LaunchFlight
import jp.miyavi.android.kobitolauncher.feature.home.LaunchFlightLayer
import jp.miyavi.android.kobitolauncher.feature.home.SLIDE_ICON
import jp.miyavi.android.kobitolauncher.feature.home.SlideRow
import jp.miyavi.android.kobitolauncher.feature.home.SpringLaw
import jp.miyavi.android.kobitolauncher.feature.home.WidgetStack
import jp.miyavi.android.kobitolauncher.feature.home.appIconKey
import jp.miyavi.android.kobitolauncher.feature.home.labelHeightFor
import jp.miyavi.android.kobitolauncher.feature.home.labelStyle
import jp.miyavi.android.kobitolauncher.feature.home.rememberAppIcon
import jp.miyavi.android.kobitolauncher.feature.home.rememberIconSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperRect
import jp.miyavi.android.kobitolauncher.feature.widgets.widgetShape
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 便利な機能（FR-020・030）: フォルダを開かずに選ぶ技と、ウィジェットを重ねる技。2 つの見本を同じ時計で動かす。
 * 準備の最後の画面と、設定の「できること」で使う。
 */
@Composable
internal fun Tricks(state: HomeUiState, modifier: Modifier = Modifier) {
    val clock = remember { DemoClock() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Trick(stringResource(R.string.trick_folder_title), stringResource(R.string.trick_folder_summary)) { FolderDemo(state, clock, it) }
        Trick(stringResource(R.string.trick_stack_title), stringResource(R.string.trick_stack_summary)) { StackDemo(state, clock, it) }
    }
}

@Composable
private fun Trick(title: String, summary: String, demo: @Composable (Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
    demo(Modifier.fillMaxWidth().height(CARD_HEIGHT).clip(RoundedCornerShape(CARD_CORNER)))
    Column(Modifier.padding(horizontal = Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 壁紙の色で描く、壁紙の代わり（端末で選んだ壁紙の絵は読めない。設定の見本と同じ考え方）。 */
@Composable
internal fun lookBrush(look: WallpaperLook?): Brush {
    val plain = MaterialTheme.colorScheme.surfaceContainerHighest
    return remember(look, plain) { if (look == null) Brush.linearGradient(listOf(plain, plain)) else Brush.linearGradient(listOf(Color(look.primary), Color(look.secondary), Color(look.tertiary))) }
}

/** 見本の中の、壁紙と透過効果の環境。高さ [tall] の画面を、カードの高さへ縮めて見せる。 */
@Composable
private fun DemoHome(state: HomeUiState, tall: Dp, content: @Composable BoxScope.() -> Unit) {
    val outer = LocalDensity.current
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val dim = if (dark) WALLPAPER_DIM_DARK else 0f
    val scrim = MaterialTheme.colorScheme.scrim
    val s = state.settings
    val haze = dev.chrisbanes.haze.rememberHazeState()
    val glass = glassEnvironment(haze, real = state.glassReal, kind = s.glassKind, strength = s.commonStrength, opacity = s.commonOpacity, wallpaper = state.wallpaperImage != null, plain = !s.translucency)
    val tone = remember(state.wallpaperBands, state.wallpaperLook, dim, scrim) {
        val flat = state.wallpaperBands?.average(0.3f, 0.7f) ?: state.wallpaperLook?.let { Color(it.primary) }
        flat?.let { c -> (if (dim > 0f) scrim.copy(alpha = dim).compositeOver(c) else c).let { shown -> WallpaperTone { _, _ -> shown } } }
    }
    val backdrop = remember(state.wallpaperDepth, dim) { state.wallpaperDepth?.let { CardBackdrop(it, dim) { 0.5f } } }
    val brush = lookBrush(state.wallpaperLook)
    CompositionLocalProvider(LocalDensity provides Density(outer.density * (CARD_HEIGHT / tall), 1f), LocalGlass provides glass, LocalWallpaperTone provides tone, LocalCardBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize()) {
            val image = state.wallpaperImage
            Box(
                Modifier.fillMaxSize().then(if (image != null) Modifier.glassSource(haze, HAZE_KEY_WALLPAPER, 0f) else Modifier).drawBehind {
                    if (image == null) drawRect(brush) else {
                        val r = wallpaperRect(image.width, image.height, size, 0.5f)
                        drawImage(image, dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()), dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()))
                    }
                    if (dim > 0f) drawRect(scrim.copy(alpha = dim))
                },
            )
            content()
        }
    }
}

/**
 * フォルダを開かずに選ぶ見本（FR-021a）。自分の端末のアプリ 4 つを入れた小のフォルダで、ホームと同じ [FolderSlide] を動かす:
 * 長押しで広がる → 指を小さく動かして選び替える → 離すとアプリが開く。
 */
@Composable
private fun FolderDemo(state: HomeUiState, clock: DemoClock, modifier: Modifier) {
    val density = LocalDensity.current.density * (CARD_HEIGHT / FOLDER_TALL)
    val stage = remember { FolderDemoState() }
    val removed = rememberAnimationsRemoved()
    DemoStage(
        clock, stringResource(R.string.trick_folder_cd), modifier, scrolls = true,
        still = { stage.ready(this); appear(stage.face.center); press(); rest(320); move(stage.face.center + Offset(PAD_X, -PAD_Y) * density, 200) },
        script = {
            stage.ready(this)
            val c = stage.face.center
            stage.reset()
            rest(450)
            appear(c)
            press()
            rest(800)
            move(c + Offset(-PAD_X, -PAD_Y) * density, 260); rest(460)
            move(c + Offset(PAD_X, -PAD_Y) * density, 230); rest(500)
            move(c + Offset(PAD_X, PAD_Y) * density, 250); rest(620)
            release()
            vanish()
            until(LOOP_MS - 700)
            stage.reset()
            until(LOOP_MS)
        },
    ) { DemoHome(state, FOLDER_TALL) { FolderDemoHome(state, stage, removed) } }
}

private class FolderDemoState {
    /** ホームに置いたフォルダの絵の場所。 */
    var face by mutableStateOf(Rect.Zero)
    /** 開いたアプリ。 */
    var opened by mutableStateOf<AppEntry?>(null)
    var clear: () -> Unit = {}
    suspend fun ready(hand: DemoHand) { while (face.isEmpty) hand.rest(16) }
    fun reset() { opened = null; clear() }
}

@Composable
private fun BoxScope.FolderDemoHome(state: HomeUiState, stage: FolderDemoState, removed: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val settings = state.settings
    val spec = rememberIconSpec(settings.iconShape, settings.effectiveIconStyle, state.wallpaperLook?.primary?.let { Color(it) })
    val colors = MaterialTheme.colorScheme
    // 自分のフォルダの中身があればそれ、無ければアプリ一覧の頭から
    val apps = remember(state.drawerApps, state.layout) {
        val own = state.layout.allItems().filterIsInstance<FolderItem>().firstOrNull { it.contents.size >= FOLDER_APPS }?.contents.orEmpty().filterIsInstance<AppItem>().mapNotNull { state.app(it.app) }
        (own.take(FOLDER_APPS) + state.drawerApps).distinctBy { it.component }.take(FOLDER_APPS + BESIDE)
    }
    val items = remember(apps) { apps.mapIndexed { i, a -> AppItem(FOLDER_ID - 1 - i, AppKey(a.component.packageName, a.component.className), Cell(0, 0)) } }
    val name = stringResource(R.string.sample_folder)
    val folder = remember(items, name) { FolderItem(FOLDER_ID, name, items.take(FOLDER_APPS), Cell(0, 0)) }
    val beside = items.drop(FOLDER_APPS)
    val flight = remember { LaunchFlight() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val fallback = colors.surfaceContainerHigh
    val launch = rememberUpdatedState<(jp.miyavi.android.kobitolauncher.core.model.LeafItem, Rect) -> Boolean> { leaf, at ->
        val entry = (leaf as? AppItem)?.let { state.app(it.app) }
        val icon = entry?.let { context.launcherApp.icons.peek(appIconKey(it, context.launcherApp.iconSource.state.value), spec) }
        if (icon != null) flight.start(scope, icon, at, spec.shape, null, spring(LAUNCH_FLIGHT_DAMPING, LAUNCH_FLIGHT_STIFFNESS), fallback)
        stage.opened = entry
        icon != null
    }
    // アプリの一覧は後から届くので、いつも今の中身を渡す
    val now = rememberUpdatedState(folder)
    val slide = remember {
        FolderSlide(
            scope, { LauncherHaptics.None }, { removed }, folderOf = { now.value }, canLift = { false }, onLaunch = { l, r -> launch.value(l, r) },
            onLift = { _, _ -> }, carried = { null }, onLanded = {},
        )
    }
    stage.clear = { slide.clear(); flight.clear(scope) }
    // 見本は縮めて組むので、動き始めたとみなす長さも同じだけ縮める
    val slop = LocalViewConfiguration.current.touchSlop * (CARD_HEIGHT / FOLDER_TALL)
    val labelH = labelHeightFor(labelStyle(settings.home, shadow = false))
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // 広がった後の指は、ホームと同じく一番外で受けて渡す
    Box(
        Modifier.fillMaxSize().onSizeChanged { size = it }.pointerInput(slide) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (!slide.held) continue
                    val c = event.changes.firstOrNull() ?: continue
                    if (c.pressed) slide.move(c.position, slop) else slide.release()
                    event.changes.forEach { it.consume() }
                }
            }
        },
    ) {
        val icon = @Composable { item: jp.miyavi.android.kobitolauncher.core.model.HomeItem, m: Modifier, onSlide: ((Rect, Rect, Offset) -> Unit)? ->
            Box(m.width(CELL_W).height(CELL_H)) {
                HomeItemView(
                    item, state, settings.home.copy(showLabel = true), shadowLabel = true, spec = spec, cellW = CELL_W, cellH = CELL_H, hidden = item is FolderItem && slide.folderId == item.id,
                    mergeTarget = false, onTap = {}, onLongPress = { _, _ -> }, onFolderSlide = onSlide,
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.m).graphicsLayer {
                alpha = 1f - FOLDER_SLIDE_HOME_FADE * slide.depth
                val k = 1f - (1f - FOLDER_SLIDE_HOME_SCALE) * slide.depth
                scaleX = k; scaleY = k
            },
        ) {
            beside.take(BESIDE / 2).forEach { icon(it, Modifier, null) }
            icon(folder, Modifier.onGloballyPositioned { c -> if (slide.session == null) c.boundsInRoot().let { b -> stage.face = with(density) { Rect(Offset(b.center.x - FACE.toPx() / 2f, b.top + (b.height - FACE.toPx() - labelH.toPx()) / 2f), Size(FACE.toPx(), FACE.toPx())) } } }) { b, face, p ->
                slide.start(folder.id, DragOrigin.Page(0, Cell(0, 0)), b, face, p) {
                    SlideRow(
                        SlideRow.Metrics(size.width.toFloat(), size.height.toFloat(), 0f, face, with(density) { SLIDE_ICON.toPx() }, with(density) { labelH.toPx() }, density.density, rtl, settings.iconShape.cornerFraction),
                        folder.contents.map { it.id }, SlideRow.Laws(SpringLaw.of(motion.fastSpatialSpec()), SpringLaw.of(motion.defaultSpatialSpec())),
                    )
                }
            }
            beside.drop(BESIDE / 2).forEach { icon(it, Modifier, null) }
        }
        slide.session?.let { s ->
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (slide.phase == FolderSlide.Phase.Launch) (1f - flight.progress.value * 2f).coerceIn(0f, 1f) else 1f }) {
                FolderSlideLayer(slide, folder, state, spec, LocalCardBackdrop.current) { labelAlpha ->
                    HomeItemView(
                        folder, state, settings.home.copy(showLabel = true), shadowLabel = true, spec = spec, cellW = with(density) { s.bounds.width.toDp() }, cellH = with(density) { s.bounds.height.toDp() },
                        hidden = false, mergeTarget = false, onTap = {}, onLongPress = { _, _ -> }, floating = true, emptyFolder = true, labelAlpha = labelAlpha,
                    )
                }
            }
        }
        // 開いたアプリの代わりの画面（アイコンが広がりきる頃に重なる）
        val shown = animateFloatAsState(if (stage.opened != null) 1f else 0f, motion.slowEffectsSpec(), label = "demoOpened")
        LaunchFlightLayer(flight)
        var last by remember { mutableStateOf<AppEntry?>(null) }
        stage.opened?.let { last = it }
        last?.let { app ->
            Column(
                Modifier.fillMaxSize().graphicsLayer { alpha = ((shown.value - 0.55f) / 0.45f).coerceIn(0f, 1f) }.background(colors.surfaceContainerHigh),
                verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                rememberAppIcon(app, spec)?.let { Image(it, contentDescription = null, modifier = Modifier.size(72.dp)) }
                Text(app.label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1)
            }
        }
    }
}

/**
 * ウィジェットを重ねる見本（FR-021a）: 長押しで持ち上げる → 同じ大きさのものに重ねる → 離すとスタックになる → 上へ払って切り替える。
 * 重ねた後はホームと同じ [WidgetStack]。持ち上げ・沈み・置いたときの動きは、ドラッグ（DragController）と同じ値とばね。
 */
@Composable
private fun StackDemo(state: HomeUiState, clock: DemoClock, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val k = LocalDensity.current.density * (CARD_HEIGHT / STACK_TALL)
    val stage = remember { StackDemoState() }
    DemoStage(
        clock, stringResource(R.string.trick_stack_cd), modifier, scrolls = true,
        still = { stage.merged = true },
        script = {
            stage.merged = false; stage.over = false; stage.round++
            stage.scale.snapTo(1f); stage.slide.snapTo(Offset.Zero)
            scope.launch { stage.shown.animateTo(1f, motion.defaultEffectsSpec()) }
            val left = width / 2f - (WIDGET_W + GAP / 2) .value * k
            val right = width / 2f + (GAP / 2).value * k
            val top = (height - WIDGET_H.value * k) / 2f
            val grip = Offset(right + WIDGET_W.value * k * 0.5f, top + WIDGET_H.value * k * 0.6f)
            rest(450)
            appear(grip)
            press(touch = false)
            rest(430)
            scope.launch { stage.scale.animateTo(DRAG_LIFT_SCALE, motion.fastSpatialSpec()) }
            rest(170)
            move(grip + Offset(left - right, -6f * k), 720) { p -> scope.launch { stage.slide.snapTo(p - grip) } }
            // 真ん中に重ねて少し待つと、下のウィジェットが沈む
            rest(160)
            stage.over = true
            rest(420)
            release()
            scope.launch { stage.slide.animateTo(Offset(left - right, 0f), motion.defaultSpatialSpec()) }
            scope.launch { stage.scale.animateTo(1f, motion.fastSpatialSpec()) }
            vanish()
            rest(420)
            stage.merged = true
            repeat(2) {
                rest(180)
                appear(Offset(left + WIDGET_W.value * k * 0.5f, top + WIDGET_H.value * k * 0.82f))
                press()
                move(at - Offset(0f, WIDGET_H.value * k * 0.7f), 320, flick = true)
                release()
                vanish()
                rest(340)
            }
            until(LOOP_MS - 260)
            scope.launch { stage.shown.animateTo(0f, motion.defaultEffectsSpec()) }
            until(LOOP_MS)
        },
    ) { DemoHome(state, STACK_TALL) { StackDemoHome(stage) } }
}

private class StackDemoState {
    val scale = Animatable(1f)
    /** 持ち上げたウィジェットの、元の場所からのずれ（px）。 */
    val slide = Animatable(Offset.Zero, Offset.VectorConverter)
    val shown = Animatable(1f)
    var over by mutableStateOf(false)
    var merged by mutableStateOf(false)
    var round by mutableIntStateOf(0)
}

@Composable
private fun BoxScope.StackDemoHome(stage: StackDemoState) {
    val colors = MaterialTheme.colorScheme
    val sink = animateFloatAsState(if (stage.over && !stage.merged) STACK_TARGET_SCALE else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "demoStackTarget")
    val shape = widgetShape()
    // 先頭が、重ねたばかりの時計（重ねたものが見える）
    val stack = remember { WidgetItem(CLOCK_ID, WidgetItem.UNBOUND, "", Cell(0, 0), Span(2, 2), stack = listOf(WidgetItem(WEATHER_ID, WidgetItem.UNBOUND, "", Cell(0, 0), Span(2, 2)))) }
    Row(Modifier.align(Alignment.Center).graphicsLayer { alpha = stage.shown.value }, horizontalArrangement = Arrangement.spacedBy(GAP)) {
        Box(Modifier.size(WIDGET_W, WIDGET_H)) {
            if (stage.merged) key(stage.round) {
                WidgetStack(stack, WIDGET_W, WIDGET_H, translucent = false, opacityPercent = 100, fontName = null, onLongPress = { _, _, _ -> }, onTap = {}) { m -> SampleWidget(m.id == CLOCK_ID, Modifier.padding(Spacing.xs)) }
            } else SampleWidget(false, Modifier.padding(Spacing.xs).graphicsLayer { scaleX = sink.value; scaleY = sink.value })
        }
        Box(Modifier.size(WIDGET_W, WIDGET_H)) {
            if (!stage.merged) {
                // 元の場所の枠（持ち上げている間）
                Box(Modifier.fillMaxSize().padding(Spacing.xs).graphicsLayer { alpha = ((stage.scale.value - 1f) / (DRAG_LIFT_SCALE - 1f)).coerceIn(0f, 1f) * 0.5f }.border(1.5.dp, colors.inverseOnSurface, shape))
                SampleWidget(
                    true,
                    Modifier.padding(Spacing.xs).graphicsLayer {
                        translationX = stage.slide.value.x; translationY = stage.slide.value.y
                        scaleX = stage.scale.value; scaleY = stage.scale.value
                        shadowElevation = ((stage.scale.value - 1f) / (DRAG_LIFT_SCALE - 1f)).coerceIn(0f, 1f) * 12.dp.toPx()
                        this.shape = shape
                    },
                )
            }
        }
    }
}

/** 見本のウィジェット（時計か天気）。中身は作り物。 */
@Composable
private fun SampleWidget(clock: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val ink = if (clock) colors.onTertiaryContainer else colors.onPrimaryContainer
    Column(
        modifier.fillMaxSize().clip(widgetShape()).background(if (clock) colors.tertiaryContainer else colors.primaryContainer).padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(if (clock) R.string.sample_widget_clock else R.string.sample_widget_weather), style = type.titleSmall, color = ink, maxLines = 1)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (clock) "9:41" else "12°", style = type.displayMedium.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1, modifier = Modifier.weight(1f))
            if (!clock) Box(Modifier.size(34.dp).background(colors.primary, CircleShape))
        }
        if (clock) Box(Modifier.fillMaxWidth().height(26.dp).background(ink.copy(alpha = 0.14f), CircleShape)) { Box(Modifier.fillMaxHeight().fillMaxWidth(0.42f).background(colors.tertiary, CircleShape)) }
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("12" to "13°", "15" to "12°", "18" to "9°").forEach { (h, t) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$h:00", style = type.labelSmall, color = ink.copy(alpha = 0.7f))
                    Text(t, style = type.labelLarge.copy(fontWeight = FontWeight.Bold), color = ink)
                }
            }
        }
    }
}

private val CARD_HEIGHT = 200.dp
private val CARD_CORNER = 26.dp
/** 見本の中の画面の高さ（この高さで組んで、カードの高さへ縮める）。 */
private val FOLDER_TALL = 344.dp
private val STACK_TALL = 218.dp
/** 1 周の長さ。2 つの見本でそろえる。 */
private const val LOOP_MS = 7000
private val CELL_W = 90.dp
private val CELL_H = 96.dp
private val FACE = 56.dp
/** 選び替えるのに動かす指の長さ（dp）。 */
private const val PAD_X = 14f
private const val PAD_Y = 15f
private const val FOLDER_APPS = 4
private const val BESIDE = 4
private const val FOLDER_ID = -100L
private const val CLOCK_ID = -201L
private const val WEATHER_ID = -202L
private val WIDGET_W = 170.dp
private val WIDGET_H = 164.dp
private val GAP = 12.dp

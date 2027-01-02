@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import jp.miyavi.android.kobitolauncher.core.designsystem.cornerFraction
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.conflate
import jp.miyavi.android.kobitolauncher.core.widgets.CellMetrics
import androidx.compose.runtime.key
import jp.miyavi.android.kobitolauncher.core.designsystem.SWIPE_BOUNCE_LEAD_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.SWIPE_BOUNCE_HEIGHT
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import jp.miyavi.android.kobitolauncher.core.wallpaper.styleIntent
import jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate
import android.app.WallpaperManager
import android.appwidget.AppWidgetProviderInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsEndWidth
import androidx.compose.foundation.layout.windowInsetsStartWidth
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import jp.miyavi.android.kobitolauncher.BuildConfig
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.focusProperties
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAWER_PREPARE_DELAY_MS
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.VectorConverter
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberBoundsRef
import jp.miyavi.android.kobitolauncher.core.designsystem.trackBounds
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.apps.DrawerPins
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperHeightAt
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperRect
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.zIndex
import jp.miyavi.android.kobitolauncher.core.designsystem.FlingSpeed
import jp.miyavi.android.kobitolauncher.core.designsystem.PANE_FLING_VELOCITY_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.PANE_PULL
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_HOME_FADE
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_HOME_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_LAND
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_STAY_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.glassEnvironment
import jp.miyavi.android.kobitolauncher.core.designsystem.withCommon
import jp.miyavi.android.kobitolauncher.core.designsystem.dockSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_PAGE
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.effectiveColor
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import androidx.compose.ui.graphics.compositeOver
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_LEAD_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_STIFFNESS
import androidx.compose.animation.core.spring
import jp.miyavi.android.kobitolauncher.core.designsystem.SurfaceSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.GoogleMark
import jp.miyavi.android.kobitolauncher.core.designsystem.SEARCH_MARK_SIZE
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_WALLPAPER
import jp.miyavi.android.kobitolauncher.feature.wallpaper.WallpaperPickerSheet
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.SWIPE_DOWN_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAWER_DIM_LIGHT
import jp.miyavi.android.kobitolauncher.core.designsystem.HOME_DEPTH_SCRIM
import jp.miyavi.android.kobitolauncher.core.designsystem.WALLPAPER_DIM_DARK
import jp.miyavi.android.kobitolauncher.core.designsystem.HOME_DEPTH_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.composeShape
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.toSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalWindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.WALLPAPER_BLUR_STEP
import jp.miyavi.android.kobitolauncher.core.designsystem.WindowBehindBlur
import jp.miyavi.android.kobitolauncher.core.designsystem.WindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.drawerBackdropRadius
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberCrossWindowBlurEnabled
import jp.miyavi.android.kobitolauncher.core.gestures.LauncherGestureService
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.ItemAppearance
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.SurfaceKind
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.feed.pullPanel
import jp.miyavi.android.kobitolauncher.feature.feed.ridesOut
import jp.miyavi.android.kobitolauncher.feature.feed.yieldsTo
import jp.miyavi.android.kobitolauncher.feature.drawer.AppDrawerSheet
import jp.miyavi.android.kobitolauncher.feature.drawer.DrawerController
import jp.miyavi.android.kobitolauncher.feature.folders.FolderSheet
import jp.miyavi.android.kobitolauncher.feature.widgets.WidgetFrame
import jp.miyavi.android.kobitolauncher.feature.widgets.WidgetPickerSheet
import jp.miyavi.android.kobitolauncher.feature.drawer.searchBarSurface
import jp.miyavi.android.kobitolauncher.feature.widgets.minSpanFor
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.core.Animatable
import jp.miyavi.android.kobitolauncher.core.designsystem.WIDGET_LAUNCH_WINDOW_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_SETTLE_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_WIDGET_PULL
import jp.miyavi.android.kobitolauncher.core.designsystem.STACK_TARGET_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_WIDGET_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_DEPTH_FADE
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_DEPTH_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_PAD_WAIT_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherSnackbarHost
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.DisposableEffect
import android.os.SystemClock
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** ホームから頼む、Activity でしかできない操作。 */
interface LauncherActions : jp.miyavi.android.kobitolauncher.feature.feed.FeedActions {
    /** [systemAnimation] が true なら、アイコンから広がる指定を OS に渡す（効くのは古い Android だけ）。飛び込む動きを使うときは false。 */
    fun launchApp(entry: AppEntry, bounds: Rect, icon: ImageBitmap? = null, systemAnimation: Boolean = true)
    fun startShortcut(packageName: String, id: String, bounds: Rect): Boolean
    fun openAppInfo(entry: AppEntry, bounds: Rect)
    fun uninstall(packageName: String)
    /** 画面分割で開く。もう半分で、並べるアプリを選ぶ（feature/split）。 */
    fun openSplit(entry: AppEntry)
    /** ウィジェット側の設定画面を開く（あとから設定し直せるウィジェット）。 */
    fun reconfigureWidget(appWidgetId: Int)
    fun openSettings()
    fun addWidget(info: AppWidgetProviderInfo, cellWidthPx: Float, cellHeightPx: Float, page: Int)
    /** Google アプリがあれば検索を渡す関数、無ければ null（FR-036）。 */
    val webSearch: ((String) -> Unit)?
    fun requestDefaultHome()
    /** ホームの 1 ページ目の左のフィード（設定でオンのときだけつながる）。 */
    val feed: jp.miyavi.android.kobitolauncher.core.feed.NeoFeed
    /** ランチャーが自分で作るフィード（specs/002-original-feed）。 */
    val originalFeed: jp.miyavi.android.kobitolauncher.feature.feed.OriginalFeed
    /** ホームの隣のカレンダー（specs/003-calendar-pane）。 */
    val calendarPane: jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
    fun openCalendarSettings()
}

/** 準備の見本の間だけ、カレンダー・フィードの代わりにホームの隣へ出す面。ホームの物は、本物と同じように場所を譲る。 */
class SideGuest(val panel: jp.miyavi.android.kobitolauncher.feature.feed.SidePanel, val content: @Composable () -> Unit)

/** 長押しのメニューの中身。 */
private sealed interface MenuRequest {
    val anchor: Rect
    data class Item(val item: HomeItem, val entry: AppEntry?, val origin: DragOrigin, override val anchor: Rect) : MenuRequest
    data class Home(override val anchor: Rect) : MenuRequest
    /** [member] はスタックの中で見えていたウィジェット（スタックでなければ [item]）。 */
    data class Widget(val item: WidgetItem, val origin: DragOrigin, override val anchor: Rect, val member: WidgetItem = item) : MenuRequest
}

private data class OpenFolder(val id: Long, val origin: Rect, val open: Boolean, val settings: Boolean = false)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel, actions: LauncherActions, homePressed: Flow<Unit>, isDefaultHome: Boolean,
    /** 準備の見本で、ホームの隣から出す面（specs/006-first-run）。ふだんは null。 */
    guest: SideGuest? = null,
    /** 準備の間、縮めた見本として見せている。既定のホームの案内は出さず、ステータスバーの印は白のまま。 */
    staged: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stateRef = rememberUpdatedState(state)
    /** フォルダ設定で選んだ大きさ（フォルダを閉じきってから変える）。 */
    var resizeAfterClose by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var optimistic by remember { mutableStateOf<HomeLayout?>(null) }
    LaunchedEffect(state.layout) { optimistic = null }
    val layout = optimistic ?: state.layout
    val layoutRef = rememberUpdatedState(layout)
    val settings = state.settings
    val haptics = LocalLauncherHaptics.current
    val hapticsRef = rememberUpdatedState(haptics)
    val scope = rememberCoroutineScope()
    val removed by rememberUpdatedState(rememberAnimationsRemoved())
    val motion = MaterialTheme.motionScheme
    val density = LocalDensity.current
    val context = LocalContext.current
    val view = LocalView.current
    val slop = LocalViewConfiguration.current.touchSlop

    val hazeState = rememberHazeState()
    val geometry = remember { HomeGeometry() }
    geometry.cols = settings.columns
    geometry.rows = settings.rows
    geometry.dockSize = settings.dockSize
    // 透過効果のアイコンの印の明暗は、ページ全体の壁紙の主な色で決める
    val iconWallpaper = (state.wallpaperLook?.primary ?: state.wallpaperBottom)?.let { androidx.compose.ui.graphics.Color(it) }
    val iconSpec = rememberIconSpec(settings.iconShape, settings.effectiveIconStyle, iconWallpaper)
    // 適用範囲が「ホームのみ」なら、アプリ一覧の見た目は通常（形は同じ。マスター指定 2026-12-24）
    val drawerIconSpec = rememberIconSpec(settings.iconShape, settings.drawerIconStyle, iconWallpaper)
    /** アプリ一覧の開閉と、ドック・検索欄からのページ送りが決まる払いの速さ（マスター指定 2026-12-27）。 */
    val paneFlingPx = with(density) { PANE_FLING_VELOCITY_DP.dp.toPx() }
    /** ページの止まり方（行き過ぎない標準のスキーム。AGENTS.md 2.8 の 5）。 */
    val pageSettleSpec = LargeMotionScheme.defaultSpatialSpec<Float>()

    // 広い画面（折りたたみの内側・タブレット）では、画面を半分ずつの 2 面にする（Faces。specs/005-foldable）
    val screen = LocalWindowInfo.current.containerSize
    val two = with(density) { Faces.two(screen.width.toDp(), screen.height.toDp()) }
    val twoRef = rememberUpdatedState(two)
    // 右から左へ書く言語では、左右が入れ替わる
    val feedSide = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
    val feedSideRef = rememberUpdatedState(feedSide)
    val paneW = if (two) screen.width / 2f else screen.width.toFloat()
    val paneRef = rememberUpdatedState(paneW)
    val paneDp = with(density) { paneW.toDp() }
    // 卓上の形（折り目が横で半開き）。[stand] は入れ替わった割合、[table] は消えていく間も形を覚えておく
    val fold = rememberTabletopFold(two)?.takeIf { it.top > screen.height * 0.25f && it.bottom < screen.height * 0.75f }
    val standing = rememberUpdatedState(fold != null)
    val stand = remember { Animatable(0f) }
    var table by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(fold) {
        if (fold != null) table = fold
        val to = if (fold != null) 1f else 0f
        if (removed) stand.snapTo(to) else stand.animateTo(to, LargeMotionScheme.defaultSpatialSpec())
        if (fold == null) table = null
    }

    val pageCount = remember { mutableIntStateOf(1) }
    val pager = rememberPagerState { pageCount.intValue }
    /** 実際にあるページの数（[pageCount] から、ドラッグの間だけ足す空のページを除いたもの）。壁紙の位置はこちらで決める。 */
    val realPages = remember { mutableIntStateOf(1) }
    val drawer = remember { DrawerController(scope, { hapticsRef.value }, { removed }) }
    var menu by remember { mutableStateOf<MenuRequest?>(null) }
    var bubble by remember { mutableStateOf<AppEntry?>(null) }
    // アプリ設定を開いているアプリ（シートはガラスの環境の中、ウィジェットの一覧の隣に置く）
    var appSettings by remember { mutableStateOf<AppEntry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    // 左端のフィード（ソースの設定で、オリジナルか Neo Feed のどちらか）
    val original = actions.originalFeed
    original.bind(scope, { hapticsRef.value }, { removed })
    val usesOriginal = settings.feedSource == jp.miyavi.android.kobitolauncher.core.model.FeedSource.Original
    val feed: jp.miyavi.android.kobitolauncher.core.feed.FeedSurface = if (usesOriginal) original else actions.feed
    val feedRef = rememberUpdatedState(feed)
    val feedDirection = feedSide
    // オリジナルのフィードを引き出す間、ホームの物が 1 つずつ場所を譲る（「フィード/カレンダーのアニメーション」。マスター選択 2026-12-24）
    val entrance = settings.feedEntrance
    original.stage.entrance = entrance
    original.stage.dp = androidx.compose.ui.platform.LocalDensity.current.density
    // カレンダーも同じ土台・同じアニメーションで引き出す
    val calendarPane = actions.calendarPane
    calendarPane.bind(scope, { hapticsRef.value }, { removed })
    calendarPane.stage.entrance = entrance
    calendarPane.stage.dp = original.stage.dp
    // 奥の面が覆いきったら、手前の面は仕事を休む
    original.over = calendarPane.takeIf { !settings.calendarBeforeFeed && !two }
    calendarPane.over = original.takeIf { settings.calendarBeforeFeed && !two }
    val calendarFirst = rememberUpdatedState(settings.calendarBeforeFeed)
    val guestRef = rememberUpdatedState(guest)
    guest?.panel?.let { it.stage.entrance = entrance; it.stage.dp = original.stage.dp }
    /** ホームで右へ引くと出る面と、その奥の面（使えるものだけ）。 */
    fun firstSide(): jp.miyavi.android.kobitolauncher.core.feed.FeedSurface? =
        guestRef.value?.panel ?: jp.miyavi.android.kobitolauncher.feature.feed.SideOrder.first(calendarPane.takeIf { it.ready }, feedRef.value.takeIf { it.ready }, calendarFirst.value)
    fun secondSide(): jp.miyavi.android.kobitolauncher.core.feed.FeedSurface? =
        if (guestRef.value != null) null else jp.miyavi.android.kobitolauncher.feature.feed.SideOrder.second(calendarPane.takeIf { it.ready }, feedRef.value.takeIf { it.ready }, calendarFirst.value)
    /** ホームを押しのけている面。奥の面が重なって開いても、ホームは手前の面に合わせて隠れたまま。 */
    fun leadSide(): jp.miyavi.android.kobitolauncher.core.feed.FeedSurface = firstSide() ?: feedRef.value
    // ---- 広い画面の 2 面
    fun near(): jp.miyavi.android.kobitolauncher.feature.feed.SidePanel? = firstSide() as? jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
    fun far(): jp.miyavi.android.kobitolauncher.feature.feed.SidePanel? = secondSide() as? jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
    fun sideCount(): Int = (if (near() != null) 1 else 0) + if (far() != null) 1 else 0
    /** 開いている隣の面の数。 */
    fun openSides(): Int = listOfNotNull(near(), far()).count { it.progress > 0.5f }
    /** アプリ一覧を終わりの側（右）に出すか。いつもはドックの無い側。 */
    var drawerAtEnd by remember { mutableStateOf(false) }
    // 広い画面で、卓上の形・アプリ一覧に覆いきられている間も休む
    for (pane in listOf(original, calendarPane)) pane.covered = { twoRef.value && (stand.value >= 1f || !drawerAtEnd && drawer.progress.value >= 1f && openSides() < 2) }
    /** 折り目から一度だけ広がる弾み。 */
    val crease = remember { CreaseWave() }
    /** 始まりの側から数えた横の位置（右から左へ書く言語では裏返す）。 */
    fun fromStart(x: Float): Float = if (feedDirection > 0f) x else paneRef.value * 2f - x
    /** 奥の面がホームを押す量。奥の面・手前の面・ホームは、つながった 1 枚として動く。 */
    fun farPush(): Float = (far()?.progress ?: 0f) * paneRef.value
    val moveHomeItem: androidx.compose.ui.graphics.GraphicsLayerScope.(Float, Float) -> Unit = remember(original, calendarPane, feedDirection) {
        { left, y ->
            if (!twoRef.value) (leadSide() as? jp.miyavi.android.kobitolauncher.feature.feed.SidePanel)?.stage?.moveHomeItem(this, left, y, feedDirection)
            else {
                val push = (near()?.stage?.push(y) ?: 0f) + farPush()
                val middle = fromStart(left + size.width / 2f) + push
                translationX = (push + crease.shift(middle - paneRef.value, y / screen.height.coerceAtLeast(1)) * density.density) * feedDirection
                // アプリ一覧の後ろになる面だけ、薄れて消える
                val p = drawer.progress.value
                if (p > 0f && (middle >= paneRef.value) == drawerAtEnd) alpha = 1f - p
                near()?.stage?.lean(this, middle - size.width / 2f, y, feedDirection)
            }
        }
    }
    // ドック・ページの点は、広い画面ではいつも終わりの側にいて、奥の面が出たときだけ譲る
    val moveDock: androidx.compose.ui.graphics.GraphicsLayerScope.(Float, Float) -> Unit = remember(original, calendarPane, feedDirection) {
        { left, y ->
            if (!twoRef.value) moveHomeItem(left, y)
            else {
                translationX = farPush() * feedDirection
                if (drawerAtEnd) alpha = 1f - drawer.progress.value
            }
        }
    }
    // 引き出した割合で、後ろの壁紙をぼかす。オリジナルは、透過効果を切っていればベタ塗りなので要らない
    fun feedDepth(): Float = if (two) 0f else if (!settings.translucency) (if (feedRef.value === original) 0f else feedRef.value.progress) else maxOf(feedRef.value.progress, calendarPane.progress, guestRef.value?.panel?.progress ?: 0f)
    // オリジナルは、接続を許可するまで出さない（マスター指定 2026-12-24）。読み終わるまで（null）は、場所だけ取っておく
    val feedConsent by androidx.compose.runtime.produceState<Boolean?>(null) { context.launcherApp.store.feedConsent.collect { value = it } }
    LaunchedEffect(usesOriginal, settings.feedEnabled, feedConsent) {
        original.enabled = usesOriginal && settings.feedEnabled && feedConsent == true
        if (!original.enabled) original.close(animate = false)
    }
    // カレンダーは、端末の許可があって、設定でオンのときだけ。許可は端末の設定で変わるので、戻るたびに見直す
    val calendarGranted by context.launcherApp.calendar.granted.collectAsStateWithLifecycle()
    val homeOwner = LocalLifecycleOwner.current
    LaunchedEffect(homeOwner) { homeOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { context.launcherApp.calendar.check() } }
    LaunchedEffect(settings.calendarEnabled, calendarGranted) {
        calendarPane.enabled = settings.calendarEnabled && calendarGranted
        if (!calendarPane.enabled) calendarPane.close(animate = false)
    }
    val resources = androidx.compose.ui.platform.LocalResources.current
    // 依頼ごとに分ける（結果を待つ間に別のアプリを頼むと、前の依頼の終わりで次の依頼が消えていた。コードレビュー 2026-12-18）
    bubble?.let { req ->
        key(req.component) {
            BubbleRequest(req, notify = { res -> scope.launch { snackbar.showSnackbar(resources.getString(res)) } }) {
                if (bubble?.component == req.component) bubble = null
            }
        }
    }
    var folder by remember { mutableStateOf<OpenFolder?>(null) }
    var resizing by remember { mutableStateOf<Long?>(null) }
    /** 編集しているスタックの中のウィジェットの ID と、広がり始める場所（並べ替えで先頭の ID が変わっても追えるように中の ID で持つ）。 */
    var stackEdit by remember { mutableStateOf<Pair<Set<Long>, Rect>?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    /** 壁紙を選ぶシート（後ろのホームの壁紙がその場で替わる。specs/006-first-run FR-006d）。 */
    var showWallpapers by remember { mutableStateOf(false) }
    // 設定の「壁紙」から来た: 前に出てから、開いている物を片付けて壁紙のシートを開く
    LaunchedEffect(homeOwner, staged) {
        if (staged) return@LaunchedEffect
        val request = context.launcherApp.wallpaperRequest
        homeOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            request.collect { if (it) { request.value = false; if (drawer.isOpenOrOpening) launch { drawer.close() }; showWallpapers = true } }
        }
    }
    // 編集しているスタック。スタックで無くなった（1 つになった）ら、その同じ回の組み立てから元の場所のウィジェットを見せる
    // （編集の状態が消えるのを待っていて、1 コマだけどちらも出ていなかった。レビュー 2026-12-22）
    // スタックの id は先頭のウィジェットのものなので、先頭を消す・並べ替えると変わる。編集の間は、開いたときの id で同じ要素として扱う
    // （別の要素とみなすと置いてあるウィジェットごと作り直され、借りて見せているカードが空になる）
    var stackEditKey by remember { mutableStateOf<Long?>(null) }
    val editedStack = stackEdit?.first?.let { ids ->
        layout.pages.asSequence().flatMap { it.items }.filterIsInstance<WidgetItem>()
            .firstOrNull { it.stack.isNotEmpty() && it.members.any { m -> m.id in ids } }
    }

    val menuVisible = rememberMenuVisibility(menu) { menu = null }
    // ドラッグを始めた時に作った「動かしたら閉じる」処理からも、今出ているメニューを閉じられるように最新の状態を読む
    // （持ち上げた時点の状態をつかんでいて、後から出たメニューが閉じなかった。マスター指摘 2026-12-18）
    val menuVisibleRef = rememberUpdatedState(menuVisible)
    fun dismissMenu() { menuVisibleRef.value.targetState = false }

    /** ピン留めを外して、一覧の元の場所に現れるところのアプリ。 */
    var arrivingKey by remember { mutableStateOf<String?>(null) }
    // フォルダの出入りの動き（ドラッグの処理と互いに使うので、後から入れる）
    val fxRef = remember { arrayOfNulls<FolderFx>(1) }

    /**
     * ホーム・ドック・フォルダから外し、「元に戻す」を出す（上端の置き場へ落とした・メニューの「削除」。マスター指定 2026-12-23）。
     * ウィジェットの番号とショートカットのピン留めは、戻せなくなってから手放す（先に手放すと、戻しても中身が無い）。
     */
    fun removeFromHome(item: HomeItem, origin: DragOrigin) {
        val before = layoutRef.value
        val after = GridPlacement.removeItem(before, item.id)
        if (!removed) fxRef[0]?.onCommit(before, after, item.id, origin, DropTarget.Action(DragAction.Remove))
        optimistic = GridPlacement.trimEmptyPages(after)
        viewModel.removeItem(item.id)
        // 続けて外したら、前のお知らせは閉じて新しい方をすぐ出す（前のものはそこで確定する）
        snackbar.currentSnackbarData?.dismiss()
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            var undone = false
            try {
                undone = snackbar.showSnackbar(
                    resources.getString(R.string.removed_from_home), resources.getString(R.string.undo), duration = SnackbarDuration.Short,
                ) == SnackbarResult.ActionPerformed
            } finally {
                // 画面が作り直されて待てなくなったときも、ここで手放す
                if (!undone) viewModel.releaseRemoved(item, layoutRef.value)
            }
            if (!undone) return@launch
            val s = stateRef.value.settings
            val restored = GridPlacement.restoreRemoved(layoutRef.value, before, item, s.columns, s.rows)
            optimistic = restored
            viewModel.restoreRemoved(before, item)
            // 別のページに戻ったら、そこを見せる
            val page = restored.pages.indexOfFirst { p -> p.items.any { it.id == item.id || it is FolderItem && it.contents.any { c -> c.id == item.id } } }
            if (page >= 0 && !(if (twoRef.value) geometry.slots?.invoke().orEmpty().any { it.page == page } else page == pager.currentPage)) {
                snapshotFlow { pager.pageCount }.first { it > page }
                if (twoRef.value && page > 0) near()?.close(animate = !removed)
                if (removed) pager.scrollToPage(page) else pager.animateScrollToPage(page, animationSpec = pageSettleSpec)
            }
        }
    }
    val drag = remember {
        DragController(
            scope = scope,
            geometry = geometry,
            pager = pager,
            haptics = { hapticsRef.value },
            layout = { layoutRef.value },
            locked = { stateRef.value.settings.layoutLocked },
            spatial = { motion.defaultSpatialSpec() },
            fastScale = { motion.fastSpatialSpec() },
            fadeOut = { motion.fastEffectsSpec() },
            animationsRemoved = { removed },
            commit = { item, origin, target ->
                if (target == DropTarget.Action(DragAction.Remove)) {
                    // × の置き場: ホームから外す
                    removeFromHome(item, origin)
                    true
                } else if (target == DropTarget.Action(DragAction.Cancel)) {
                    // キャンセル: 何もしない（アプリ一覧から持ち出したのをやめる。マスター指定 2026-12-20）
                    true
                } else if (target is DropTarget.PinSlot) {
                    // アプリ一覧のピン留めの並び替え（ホームの配置は変えない）
                    val pins = geometry.pins
                    val shown = stateRef.value.pinnedApps
                    if (pins == null || pins.key !in shown) false else {
                        val next = DrawerPins.moved(shown, pins.key, target.index)
                        if (next != shown) viewModel.reorderPins(next)
                        true
                    }
                } else if (target is DropTarget.Action) {
                    // 上端の置き場: 配置は変えずに、そのアプリへの操作だけ行う
                    val entry = (item as? AppItem)?.let { stateRef.value.app(it.app) }
                    if (entry == null) false else {
                        when (target.action) {
                            DragAction.Pin -> {
                                val key = AppKey(entry.component.packageName, entry.component.className)
                                if (stateRef.value.isPinned(entry)) {
                                    // 段から外したら、一覧の元の場所にばねで現れる
                                    if (geometry.pins != null && !removed) arrivingKey = entry.componentKey()
                                    viewModel.unpin(key)
                                } else viewModel.pin(key)
                            }
                            // 検索で出した非表示のアプリなら、表示に戻す（マスター指定 2026-12-22）
                            DragAction.Hide -> viewModel.setShown(entry.key, shown = entry.componentKey() in stateRef.value.hidden)
                            DragAction.Uninstall -> actions.uninstall(entry.component.packageName)
                            DragAction.Remove, DragAction.Cancel -> Unit
                        }
                        true
                    }
                } else {
                    val s = stateRef.value.settings
                    val next = DropRules.apply(layoutRef.value, item, origin, target, s.columns, s.rows)
                    if (next == null) false else {
                        if (!removed) fxRef[0]?.onCommit(layoutRef.value, next, item.id, origin, target)
                        optimistic = GridPlacement.trimEmptyPages(next)
                        viewModel.updateLayout { DropRules.apply(it, item, origin, target, s.columns, s.rows) ?: it }
                        viewModel.pinShortcutIfNeeded(item)
                        true
                    }
                }
            },
            onLeaveFolder = {
                geometry.folder = null
                folder = folder?.copy(open = false)
            },
            // ピン留めの段から下へ出た: アプリ一覧を閉じて、ふだんの持ち出しにする
            onLeavePins = { if (!twoRef.value) drawer.close() },
            onAbsorb = { item ->
                layoutRef.value.allItems().filterIsInstance<FolderItem>().firstOrNull { f -> f.contents.any { it.id == item.id } }
                    ?.let { fxRef[0]?.gulp(it.id, FolderFx.GULP_IN * if (it.large) FolderFx.LARGE_FACTOR else 1f) }
            },
            onTakeOut = { id ->
                val large = (GridPlacement.findItem(layoutRef.value, id) as? FolderItem)?.large == true
                fxRef[0]?.gulp(id, FolderFx.GULP_OUT * if (large) FolderFx.LARGE_FACTOR else 1f)
            },
            forward = { feedSideRef.value },
            // 広い画面の端: 次のページへ。隣の面が並んでいるときは、それが退いて次のページが出る
            turn = { direction ->
                val side = near()?.takeIf { it.progress > 0.5f }
                when {
                    direction > 0 && side != null -> { side.close(animate = !removed); snapshotFlow { side.progress }.first { it <= 0f }; true }
                    direction > 0 && pager.canScrollForward -> { pager.animateScrollToPage(pager.currentPage + 1, animationSpec = pageSettleSpec); true }
                    direction < 0 && side == null && pager.currentPage > 0 -> { pager.animateScrollToPage(pager.currentPage - 1, animationSpec = pageSettleSpec); true }
                    else -> false
                }
            },
        )
    }
    val folderFx = remember { FolderFx(scope, drag, { motion.defaultSpatialSpec() }, { motion.fastSpatialSpec() }).also { fxRef[0] = it } }
    // 小のフォルダを長押しして、中のアプリをなぞって選ぶ列（開く・持ち上げるは、あとで決まる今の処理を呼ぶ）
    val slideLaunch = remember { arrayOfNulls<(LeafItem, Rect) -> Boolean>(1) }
    val slideLift = remember { arrayOfNulls<(FolderSlide.Session, Offset) -> Unit>(1) }
    val stayMs = androidx.compose.ui.platform.LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(FOLDER_SLIDE_STAY_MS, containsIcons = true, containsText = true, containsControls = true) ?: FOLDER_SLIDE_STAY_MS
    val stayRef = rememberUpdatedState(stayMs)
    val slide = remember {
        FolderSlide(
            scope, { hapticsRef.value }, { removed },
            folderOf = { id -> GridPlacement.findItem(layoutRef.value, id) as? FolderItem },
            canLift = { LayoutLock.allows(stateRef.value.settings.layoutLocked, LayoutLock.Action.Move) },
            onLaunch = { leaf, icon -> slideLaunch[0]?.invoke(leaf, icon) == true },
            onLift = { s, at -> slideLift[0]?.invoke(s, at) },
            // 運んでいるフォルダの絵は、持ち上げた絵（DraggedItem）と同じ場所・大きさ
            carried = { s ->
                if (drag.item?.id != s.id) null else {
                    val k = drag.scale.value
                    val at = drag.offset.value + Offset(drag.visualSize.width / 2f, drag.visualSize.height / 2f - geometry.labelShift * k)
                    at to k * geometry.iconPx / s.face.width.coerceAtLeast(1f)
                }
            },
            onLanded = { id -> if (!removed) fxRef[0]?.gulp(id, FOLDER_SLIDE_LAND) },
            stayMs = { stayRef.value },
        )
    }
    // 持ち上げた絵・入る場所を、ホームのアイコンの実際の大きさから決める
    val homeStyle = labelStyle(settings.home, shadow = true)
    val homeLabelH = labelHeightFor(homeStyle)
    with(density) {
        val cell = geometry.cellSize
        geometry.dockIconPx = (Dimens.iconBase * (settings.home.iconScale / 100f)).toPx()
        if (cell.width > 0f) {
            geometry.iconPx = iconSizeFor(settings.home.copy(showLabel = true), cell.width.toDp(), cell.height.toDp(), homeLabelH).toPx()
            geometry.labelShift = (Dimens.iconLabelGap.toPx() + homeStyle.lineHeight.toPx()) / 2f
        }
    }
    // 広い画面では、1 ページだけでも隣に空きのページを並べる
    pageCount.intValue = (layout.pages.size + if (drag.extraPage) 1 else 0).coerceAtLeast(if (two) 2 else 1)
    realPages.intValue = layout.pages.size.coerceAtLeast(if (two) 2 else 1)
    geometry.screenWidth = screen.width.toFloat()
    geometry.slots = if (!two) null else {
        slots@{
            if (standing.value) return@slots emptyList<PageSlot>()
            val open = openSides()
            val base = geometry.base
            // 始まりの側から数えて、何番目の面にどのページがあるか。アプリ一覧が覆っている面は数えない
            val shown = when (open) { 0 -> listOf(pager.currentPage to 0, pager.currentPage + 1 to 1); 1 -> listOf(pager.currentPage to 1); else -> emptyList() }
            shown.filter { (page, at) -> page < pager.pageCount && !(drawer.progress.value > 0.5f && at == (if (drawerAtEnd) 1 else 0)) }.map { (page, at) ->
                val from = if (feedDirection > 0f) at * paneW else (1 - at) * paneW
                PageSlot(page, base.translate(Offset(at * paneW * feedDirection, 0f)), from, from + paneW)
            }
        }
    }
    /** そのページが今見えているか。 */
    fun sees(page: Int): Boolean = if (two) geometry.slots?.invoke().orEmpty().any { it.page == page } else page == pager.currentPage
    /** 今いるページ（メニューを出した・最後に触った面のページ）。 */
    fun pageHere(): Int = if (two) geometry.page.takeIf { sees(it) } ?: geometry.slots?.invoke()?.firstOrNull()?.page ?: pager.currentPage else pager.currentPage
    /** 横の位置 [x] が、終わりの側の面か。 */
    fun atEnd(x: Float): Boolean = two && fromStart(x) >= paneW

    // 壁紙の横の位置。ページの増減と、下の開閉で決まりが替わる
    val spanNow = wallpaperSpan(realPages.intValue, if (two) 2 else 1)
    val lastNow = (pageCount.intValue - if (two) 2 else 1).coerceAtLeast(0)
    val travel = remember(pager) { WallpaperTravel({ pager.currentPage + pager.currentPageOffsetFraction }, spanNow.toFloat(), lastNow.toFloat(), two) }
    // ページが詰まるのと同じ回に替える（描く前。後からだと 1 コマ飛ぶ）
    androidx.compose.runtime.SideEffect { travel.change(spanNow.toFloat(), lastNow.toFloat(), two) }
    LaunchedEffect(travel, spanNow, lastNow, travel.releases, removed) { travel.settle(animate = !removed) }

    // 開く・閉じる（1 面と 2 面の切り替え）。見ていた面が残り、開いただけで閉じたら、開く前の面へ戻る
    val reveal = remember { Animatable(1f) }
    original.stage.reveal = { reveal.value }
    calendarPane.stage.reveal = { reveal.value }
    val nearPane = near()
    val farPane = far()
    for (pane in listOfNotNull(original, calendarPane, guest?.panel)) { pane.stage.beside = two; pane.stage.meetsHome = pane === nearPane }
    /** 1 面で見ていた面・2 面で左にある面（[Faces] の番号）と、開いたときの両方。 */
    val seen = remember { arrayOfNulls<Int>(1) }
    val unfolded = remember { arrayOfNulls<Pair<Int, Int>>(1) }
    val wasTwo = remember { arrayOfNulls<Boolean>(1) }
    suspend fun show(first: Int, sides: Int) {
        val open = Faces.openSides(first, sides)
        near()?.put(if (open >= 1) 1f else 0f)
        far()?.put(if (open >= 2) 1f else 0f)
        pager.scrollToPage(Faces.page(first, sides))
    }
    LaunchedEffect(two, nearPane, farPane) {
        val sides = sideCount()
        val pages = layoutRef.value.pages.size
        val before = wasTwo[0]
        wasTwo[0] = two
        // 出てくる途中で閉じた・面が増減したときも、途中の形を残さない
        reveal.snapTo(1f)
        when {
            two && before == false -> {
                val face = seen[0] ?: sides
                val left = Faces.opened(face, sides, pages)
                unfolded[0] = face to left
                show(left, sides)
                // 隠れていた面が、折り目から出てくる。出きったら、弾みが両側へ一度だけ走る
                if (!removed) {
                    if (left < sides) reveal.snapTo(0f)
                    // 待たずに、下の見張りを始める
                    launch { reveal.animateTo(1f, LargeMotionScheme.slowSpatialSpec()); scope.launch { crease.run() } }
                }
            }
            !two && before == true -> {
                val left = seen[0] ?: Faces.home(sides)
                show(unfolded[0]?.takeIf { it.second == left }?.first?.coerceAtMost(sides + pages - 1) ?: Faces.closed(left, sides, pages), sides)
                unfolded[0] = null
            }
            // 起動したとき・隣の面がオンになった、オフになったとき
            two -> { unfolded[0] = sides to Faces.home(sides); show(Faces.home(sides), sides) }
        }
        travel.release()
        snapshotFlow { sides - openSides() + pager.currentPage }.collect { seen[0] = it }
    }

    // ホームボタン: 開いているものを閉じ、何も無ければ 1 ページ目へ
    LaunchedEffect(homePressed) {
        homePressed.collect {
            when {
                // 重なって開いていれば、両方いっぺんに閉じる
                !twoRef.value && listOf(feedRef.value, calendarPane).count { it.close(animate = !removed) } > 0 -> Unit
                slide.held || slide.staying -> slide.fold()
                // アプリ一覧の上に出したメニューなら、一覧もいっぺんに閉じる
                menu != null -> { dismissMenu(); if (drawer.isOpenOrOpening) drawer.close() }
                folder != null -> folder = folder?.copy(open = false)
                resizing != null -> resizing = null
                showWallpapers -> showWallpapers = false
                drawer.isOpenOrOpening -> drawer.close()
                // 別に動かす。ページ送りの途中だと、指の動きが優先されてこの動きは取り消される。同じ所で待っていると、その取り消しで
                // ホームを受ける処理ごと終わり、以後ホームでアプリ一覧が閉じなくなった（マスター指摘 2026-12-23。HomePressTest）
                else -> {
                    // 広い画面では、隣に並んだホームの物（一覧・メニューなど）を先に閉じてから、面を閉じる
                    if (twoRef.value) listOfNotNull(near(), far()).forEach { it.close(animate = !removed) }
                    scope.launch { if (removed) pager.scrollToPage(0) else pager.animateScrollToPage(0) }
                }
            }
        }
    }
    // ランチャーで選んだ壁紙でも、ふだん画面に見せるのは端末の壁紙そのもの（同じ絵）。自分の絵は、透過効果が映す元としてだけ描く。
    // アプリから戻る間、端末は壁紙を少しずつ広げ、どこまで広げるかは端末ごとに違って公開されていない。自分の絵に入れ替えると、どの時点でも
    // 大きさの差が見えた（1.0 倍でも 1.1 倍でもずれた。マスター指摘 2026-12-26）。
    // 端末の壁紙と絵が違うとき（試している・ぼかしている・準備の見本・広い画面）は自分の絵を見せ、見せたらホームを離れるまで戻さない
    val ownNow = rememberUpdatedState(staged || two || settings.wallpaperBlur > 0 || ((state.wallpaper as? jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState.Ready)?.id ?: 0) < 0)
    var ownKept by remember { mutableStateOf(false) }
    val ownShown = { ownNow.value || ownKept }
    LaunchedEffect(homeOwner) {
        homeOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { ownKept = ownNow.value; snapshotFlow { ownNow.value }.first { it }; ownKept = true }
    }
    // システムの壁紙の位置も同じ値で合わせる（research R2）
    val wallpaperScroll = settings.wallpaperScroll
    val wallpaperAt = remember(travel, wallpaperScroll) { { wallpaperFraction(travel, wallpaperScroll) } }
    LaunchedEffect(pager, view, wallpaperScroll) {
        val wm = WallpaperManager.getInstance(context)
        // 刻みはページの数が変わったときだけ、位置は最新の値だけを送る（同じ値は送らない。コードレビュー 2026-12-19）
        launch {
            snapshotFlow { wallpaperSpan(realPages.intValue, if (twoRef.value) 2 else 1) }.distinctUntilChanged().collect { steps ->
                wm.setWallpaperOffsetSteps(if (wallpaperScroll) 1f / steps else 1f, 1f)
            }
        }
        // 自分の絵を見せているときは、後ろのシステムの壁紙は見えない。ページ送りの間は送らず、止まったら 1 回だけ合わせる
        // （毎フレーム送ると、見えない壁紙のために OS とのやり取りが続いた。レビュー 2026-12-22）
        snapshotFlow { if (stateRef.value.wallpaperImage != null && ownShown() && pager.isScrollInProgress) null else wallpaperAt() }
            .filterNotNull().distinctUntilChanged().conflate().collect { fraction ->
            val token = view.windowToken ?: return@collect
            wm.setWallpaperOffsets(token, fraction, 0.5f)
        }
    }

    // ホームでは「戻る」を何もしない（予測型「戻る」のホームへ戻る動きも出さない。マスター指定 2026-12-18）。
    // 先に登録した受け手は後のものより後回しになるので、メニュー・フォルダ・アプリ一覧の「戻る」はそちらが受ける
    BackHandler(enabled = true) { }
    BackHandler(enabled = menu != null || folder != null || resizing != null || slide.staying) {
        when {
            slide.staying -> slide.fold()
            menu != null -> dismissMenu()
            folder != null -> folder = folder?.copy(open = false)
            else -> resizing = null
        }
    }
    // アプリ一覧は予測型「戻る」に合わせて少し下がり、離すと閉じる
    val drawerOpen by remember { derivedStateOf { drawer.progress.targetValue > 0f } }
    // 広い画面で、並んだホームの側に開いている物があれば、「戻る」は面より先にそちらを閉じる
    val besideOpen = two && (drawerOpen || menu != null || folder != null || resizing != null || slide.staying || standing.value)
    PredictiveBackHandler(enabled = drawerOpen && menu == null && folder == null) { events ->
        try {
            events.collect { e -> drawer.snapTo(1f - e.progress * 0.15f) }
            drawer.close()
        } catch (e: CancellationException) {
            drawer.open()
            throw e
        }
    }

    // ホームでは、壁紙の上の端の明るさでステータスバーの印の明暗を決める（明るい壁紙で白い印が見えなかった。マスター選択 2026-12-26）。
    // ランチャーで選んだ壁紙ならその絵の上の端、端末で選んだ壁紙なら端末の判断。アプリ一覧・カレンダー・フィードの後ろも、同じ壁紙がぼけるだけで
    // 明るさは変わらないので、同じに決める（暗くなる前提で白に固定していて、時計が見えなかった。マスター指摘 2026-12-26）。
    // 暗くなるのは、ぼかせなくて代わりに暗くするとき（[HOME_DEPTH_SCRIM]）だけ
    val barHeight = androidx.compose.foundation.layout.WindowInsets.statusBarsIgnoringVisibility.getTop(density).toFloat()
    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    val shade = MaterialTheme.colorScheme.scrim
    val windowBlur = rememberCrossWindowBlurEnabled()
    val dimsDepth = state.powerSave || !settings.translucency || settings.commonStrength == 0 || (state.wallpaperImage == null && !windowBlur)
    // カレンダーとフィードの後ろは、壁紙を強くぼかして、読むための色を薄く敷く（案 C。マスター選択 2026-12-26）。広い画面で端末の壁紙のままのときは、
    // 面の半分だけをぼかせないので、今までどおり暗くする
    val sideOn = !dimsDepth && !(two && state.wallpaperImage == null)
    val sideBare = rememberWallpaperTone(state, state.wallpaperSideBands, screen, if (darkTheme) WALLPAPER_DIM_DARK else 0f)
    val schemeNow = MaterialTheme.colorScheme
    val sideVeil = remember(sideOn, sideBare, schemeNow, settings.commonOpacity) {
        if (!sideOn || sideBare == null) androidx.compose.ui.graphics.Color.Transparent
        else jp.miyavi.android.kobitolauncher.core.designsystem.sideVeil(sideBare, schemeNow, settings.commonOpacity)
    }
    /** 隣の面の後ろに見える色（ぼかしと、敷いた色を含む）。使わないときは null。 */
    val sideTone = remember(sideOn, sideBare, sideVeil) {
        if (!sideOn || sideBare == null) null
        else object : jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone {
            override fun at(top: Float, bottom: Float) = sideVeil.compositeOver(sideBare.at(top, bottom))
            override fun across(top: Float, bottom: Float) = sideBare.across(top, bottom).map { sideVeil.compositeOver(it) }
        }
    }
    /** ライトのアプリ一覧で、後ろを暗くする濃さ。ぼかせずに暗くしているときは、もう暗いので重ねない。 */
    val drawerDim = if (!darkTheme && !dimsDepth) DRAWER_DIM_LIGHT else 0f
    /** 上の端が明るいか（ホーム・隣の面の後ろ・アプリ一覧の後ろ）。 */
    val topBright = rememberUpdatedState(
        remember(state.wallpaperBands, state.wallpaperImage != null, state.wallpaperLook, barHeight, screen, darkTheme, shade, staged, dimsDepth, drawerDim, sideTone) {
            val top = state.wallpaperBands?.average(wallpaperHeightAt(0f), wallpaperHeightAt(barHeight / screen.height.coerceAtLeast(1)))
                ?.let { if (darkTheme) shade.copy(alpha = WALLPAPER_DIM_DARK).compositeOver(it) else it }
            // 隣の面の後ろは、敷いた色も含めた見え方で決める（端末で選んだ壁紙でも同じ）
            val behind = sideTone?.at(0f, barHeight / screen.height.coerceAtLeast(1))?.let { it.luminance() > LIGHT_BACK }
            when {
                staged -> Triple(false, false, false)
                top != null -> {
                    fun bright(dim: Float) = shade.copy(alpha = dim).compositeOver(top).luminance() > LIGHT_BACK
                    val side = if (dimsDepth) HOME_DEPTH_SCRIM else 0f
                    Triple(bright(0f), behind ?: bright(side), bright(maxOf(side, drawerDim)))
                }
                else -> (state.wallpaperImage == null && state.wallpaperLook?.bright == true && !darkTheme).let { Triple(it, behind ?: (it && !dimsDepth), it && !dimsDepth) }
            }
        },
    )
    // 記事を開いている間は記事の上の端、透過効果を切っている間は面の色で決める
    val feedSurface = MaterialTheme.colorScheme.surface
    val feedPlain = !settings.translucency
    LaunchedEffect(original, calendarPane, feedSurface, feedPlain) {
        val window = (context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val bars = androidx.core.view.WindowCompat.getInsetsController(window, view)
        snapshotFlow {
            val covered = if (twoRef.value) openSides() == 2 else maxOf(original.progress, calendarPane.progress) > 0.5f
            val drawn = drawer.progress.value >= 0.5f
            (if (covered) (original.statusBack ?: feedSurface.takeIf { feedPlain })?.let { it to feedSurface } else null) to when {
                stand.value >= 0.5f -> false
                drawn && feedPlain -> feedSurface.luminance() > LIGHT_BACK
                drawn -> topBright.value.third
                covered -> topBright.value.second
                else -> topBright.value.first
            }
        }.distinctUntilChanged().collect { (back, wallpaper) ->
            bars.isAppearanceLightStatusBars = if (back != null) back.first.luminance() > LIGHT_BACK else wallpaper
            bars.isAppearanceLightNavigationBars = back != null && back.second.luminance() > LIGHT_BACK
        }
    }

    val wallpaperImage = state.wallpaperImage
    val glass = glassEnvironment(hazeState, real = state.glassReal, kind = settings.glassKind, strength = settings.commonStrength, opacity = settings.commonOpacity, wallpaper = wallpaperImage != null, plain = !settings.translucency)
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    // ダークのときだけ壁紙を暗くする（固定。設定は無い。マスター指定 2026-12-18）
    val dim = if (dark) WALLPAPER_DIM_DARK else 0f
    // ランチャーで選んだ壁紙を描けていないときは、壁紙のぼかしを OS に任せる（窓の後ろ全体。いつもは「壁紙をぼかす」の段、
    // アプリ一覧・フォルダを開くほど深く）。OS がぼかしを切っているとき（省電力モードなど）は、開く割合で暗くする
    val windowDepth = remember { WindowDepth() }
    val blurBase = WALLPAPER_BLUR_STEP * settings.wallpaperBlur
    // 透過効果を切っていたら、開いても深くしない（壁紙をぼかすの段だけ）
    val blurDeep = if (settings.translucency) maxOf(blurBase, drawerBackdropRadius(settings.commonStrength)) else blurBase
    val blurSide = if (settings.translucency) maxOf(blurDeep, minOf(jp.miyavi.android.kobitolauncher.core.designsystem.sideBackdropRadius(settings.commonStrength), jp.miyavi.android.kobitolauncher.core.designsystem.SIDE_WINDOW_BLUR_MAX)) else blurBase
    /** いちばん深い隣の面に対する、アプリ一覧などの深さ。 */
    val blurShare = if (blurSide > blurBase) (blurDeep - blurBase) / (blurSide - blurBase) else 1f
    WindowBehindBlur(
        base = blurBase,
        max = blurSide,
        enabled = windowBlur && !state.powerSave && wallpaperImage == null,
        // 広い画面では、面ごとの濃淡（PaneDepthLayer）で見せる。窓の後ろは丸ごとしかぼかせない
        depth = { if (two) windowDepth.value() * blurShare else maxOf(maxOf(drawer.progress.value, windowDepth.value()) * blurShare, feedDepth()) },
    )

    /**
     * スタックから [memberId] を外したときに置かれるページと、その場所（ルートの座標）。場所は [from]（置いてあるスタックの場所）と
     * 同じ測り方にそろえる（スタックのセルからのずれを、置かれるセルにも足す）。
     */
    fun unstackTarget(memberId: Long, from: Rect): Pair<Int, Rect>? {
        val s = stateRef.value.settings
        val before = layoutRef.value
        val stackItem = before.pages.asSequence().flatMap { it.items }.filterIsInstance<WidgetItem>()
            .firstOrNull { it.stack.isNotEmpty() && it.members.any { m -> m.id == memberId } } ?: return null
        val after = GridPlacement.unstack(before, memberId, s.columns, s.rows)
        val page = after.pages.indexOfFirst { p -> p.items.any { it.id == memberId && (it as? WidgetItem)?.stack?.isEmpty() == true } }
        val placed = after.pages.getOrNull(page)?.items?.firstOrNull { it.id == memberId } ?: return null
        geometry.focusOn(before.pages.indexOfFirst { p -> p.items.any { it.id == stackItem.id } })
        val shift = from.topLeft - geometry.cellTopLeft(stackItem.cell)
        geometry.focusOn(page)
        return page to Rect(geometry.cellTopLeft(placed.cell) + shift, from.size)
    }

    /** 持ち上げたときの置き場を、終わりの側の面に出すか（折り目の上に出さない）。 */
    var actionsAtEnd by remember { mutableStateOf(false) }
    fun startItemDrag(item: HomeItem, entry: AppEntry?, origin: DragOrigin, bounds: Rect, pointer: Offset, withMenu: Boolean = true) {
        haptics.grab()
        geometry.focusAt(bounds.center)
        actionsAtEnd = atEnd(bounds.center.x)
        // ドック・フォルダの中のアイコンは、その見えている大きさから、ホームの 1 マス分の絵へ変わりながら持ち上がる
        // （元の枠のまま描いていて、大のフォルダから出すと絵が急に小さくなり、置いた瞬間に場所も飛んだ）
        val ready = geometry.iconPx > 0f && item.span == Span()
        val inSheet = folder?.open == true
        val iconScale = when {
            origin is DragOrigin.Dock -> geometry.dockIconPx / geometry.iconPx
            origin is DragOrigin.Folder && !inSheet -> bounds.width / geometry.iconPx
            else -> 1f
        }
        val visual = when {
            !ready -> bounds
            origin is DragOrigin.Dock || origin is DragOrigin.Folder && !inSheet -> geometry.homeBox(bounds.center, iconScale)
            origin is DragOrigin.Folder -> geometry.homeBox(bounds.center - Offset(0f, geometry.labelShift), 1f)
            else -> bounds
        }
        val fromLabel = !(origin is DragOrigin.Dock || origin is DragOrigin.Folder && !inSheet)
        drag.start(item, origin, visual, pointer, fromScale = if (ready) iconScale else 1f, fromLabel = fromLabel) {
            dismissMenu()
            // ピン留めを並び替えるときは、段から出るまでアプリ一覧を開いたまま
            // 広い画面では、一覧を開いたまま隣のホームへ置ける
            if (origin == DragOrigin.Drawer && geometry.pins == null && !two) drawer.close()
        }
        if (withMenu) menu = MenuRequest.Item(item, entry, origin, bounds)
    }

    slideLift[0] = { s, at ->
        val item = GridPlacement.findItem(layoutRef.value, s.id)
        // 絵の真ん中が指に付くように持ち上げる
        if (item != null) startItemDrag(item, null, s.origin, s.bounds.translate(at - if (s.origin is DragOrigin.Dock) s.bounds.center else s.face.center), at, withMenu = false).also {
            // もう引き出した後なので、動かし始めるのを待たない（ここで離しても、この場所に置ける）
            drag.move(at, 0f)
        }
        else slide.clear()
    }
    val slideTop = androidx.compose.foundation.layout.WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val slideLabelH = labelHeightFor(labelStyle(settings.home, shadow = false))
    val slideRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    fun startSlide(item: FolderItem, origin: DragOrigin, bounds: Rect, face: Rect, at: Offset) {
        if (drag.isActive || face.isEmpty) return
        slide.start(item.id, origin, bounds, face, at) {
            with(density) {
                SlideRow(
                    SlideRow.Metrics(paneW, screen.height.toFloat(), slideTop.toPx(), face, (SLIDE_ICON * (settings.home.iconScale / 100f).coerceAtMost(1.1f)).toPx(), slideLabelH.toPx(), density.density, slideRtl, settings.iconShape.cornerFraction, left = if (two && face.center.x >= paneW) paneW else 0f),
                    item.contents.map { it.id }, SlideRow.Laws(SpringLaw.of(motion.fastSpatialSpec()), SpringLaw.of(motion.defaultSpatialSpec())),
                )
            }
        }
    }
    // 開く・閉じる・向きの変化で大きさが変わったら、前の画面の場所を持つ物は片付ける（見えないまま指を取る。フォルダは打った名前を残して、その場で閉じる）
    val sized = remember { arrayOf(screen) }
    LaunchedEffect(screen) {
        if (sized[0] == screen) return@LaunchedEffect
        sized[0] = screen
        if (drag.isActive) drag.cancel()
        slide.clear()
        if (menu != null) dismissMenu()
        folder?.let { f ->
            geometry.folder = null
            folder = f.copy(origin = Rect(Offset(paneW / 2f, screen.height / 2f), f.origin.width.coerceAtMost(paneW) / 2f), open = false)
        }
    }
    // 中のアプリが変わったら、列も合わせる
    slide.folderId?.let { id ->
        val live = GridPlacement.findItem(layout, id) as? FolderItem
        LaunchedEffect(id, live?.contents) { slide.sync(live) }
    }

    // アプリを開くときのホームの奥行き（0 = いつも、1 = 奥へ下がりきった）と、手前へ迫るウィジェット
    val launchDepth = remember { Animatable(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var launchingWidget by remember { mutableStateOf<Long?>(null) }
    // アイコンが画面の中央へ飛び込む動き（案 A）
    val flight = remember { LaunchFlight() }
    var widgetTapAt by remember { mutableLongStateOf(0L) }
    var widgetTapId by remember { mutableStateOf<Long?>(null) }
    fun recede() {
        if (removed) return
        scope.launch {
            launchDepth.animateTo(1f, LargeMotionScheme.defaultSpatialSpec())
        }
        // アプリが開かなかったとき（拒まれた・すでに前にある）はホームを戻す
        scope.launch {
            delay(LAUNCH_SETTLE_MS)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                launchingWidget = null
                flight.clear(scope)
                launchDepth.animateTo(0f, LargeMotionScheme.defaultSpatialSpec())
            }
        }
    }
    // 戻ってきたら、奥から元の大きさへ（Pixel と同じくホームが手前へ戻る）
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    slide.clear()
                    drag.cancel()
                    // ウィジェットを押した直後にホームが隠れた: ウィジェットからアプリが開いた
                    if (widgetTapId != null && SystemClock.uptimeMillis() - widgetTapAt < WIDGET_LAUNCH_WINDOW_MS && launchDepth.value == 0f) {
                        launchingWidget = widgetTapId
                        recede()
                    }
                    widgetTapId = null
                }
                Lifecycle.Event.ON_RESUME -> if (launchDepth.value > 0f || launchDepth.targetValue > 0f || flight.itemId != null) {
                    flight.clear(scope)
                    scope.launch {
                        if (removed) launchDepth.snapTo(0f) else launchDepth.animateTo(0f, LargeMotionScheme.defaultSpatialSpec())
                        launchingWidget = null
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ホームが出て落ち着いたら、アプリ一覧と隣のページを先に組んでおく。動かし始めた 1 コマ目に組み立てが重なって引っかかり、
    // ページ送りではウィジェットを毎回作り直して最大 150ms 止まっていた（実機の計測 2026-12-22）。最初の表示には重ねない
    var prepared by remember { mutableStateOf(false) }
    LaunchedEffect(state.appsLoaded) {
        if (!state.appsLoaded || prepared) return@LaunchedEffect
        delay(DRAWER_PREPARE_DELAY_MS)
        snapshotFlow { pager.isScrollInProgress || drag.isActive || slide.session != null || launchDepth.isRunning || flight.itemId != null || folder != null || menu != null }.first { !it }
        prepared = true
    }

    // 7 日を過ぎた記事と画像は、フィードを開かなくても（切っていても・圏外でも）片付ける。ホームが前に出たとき、1 日に 1 回だけ
    LaunchedEffect(prepared) {
        if (prepared) lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val any = withContext(Dispatchers.IO) { jp.miyavi.android.kobitolauncher.core.feed.FeedRepository.hasAny(context) }
            if (any) context.launcherApp.feed.tend()
        }
    }

    // 透過効果のアイコンは印だけなので、飛び込む動きの地の色はテーマの面の色にする
    val flightFallback = MaterialTheme.colorScheme.surfaceContainerHigh
    fun launchEntry(entry: AppEntry, bounds: Rect, itemId: Long? = null, spec: IconSpec = iconSpec) {
        // 透過効果のアイコンは、取ってあればアプリの元のアイコンで飛ぶ（アプリの起動画面の色へつながる）
        val iconKey = appIconKey(entry, context.launcherApp.iconSource.state.value)
        val icon = (if (spec.glass) context.launcherApp.icons.peek(iconKey, spec.copy(glass = false)) else null)
            ?: context.launcherApp.icons.peek(iconKey, spec)
        // アイコンがゆったり中央へ広がり、少し遅れて開いた OS の窓が、広がりきる頃に重なる（AGENTS.md 2.8 の例外。マスター承認）
        val flying = icon != null && !removed && !bounds.isEmpty
        recede()
        if (flying) {
            flight.start(scope, icon!!, bounds, spec.shape, itemId, spring(LAUNCH_FLIGHT_DAMPING, LAUNCH_FLIGHT_STIFFNESS), flightFallback)
            // 飛び込む動きのときは、OS にアイコンから広がる指定を渡さない（古い Android で動きが二重にならないように）
            scope.launch {
                delay(LAUNCH_FLIGHT_LEAD_MS)
                actions.launchApp(entry, bounds, icon, systemAnimation = false)
            }
        } else {
            actions.launchApp(entry, bounds, icon, systemAnimation = true)
        }
    }

    // スワイプで開くとき、元のアイコンが少しだけ上へ弾んで「スワイプで開いた」と分かるようにする（マスター指定 2026-12-18）
    val swipeBounce = remember { Animatable(0f) }
    var swipeBounceId by remember { mutableStateOf<Long?>(null) }
    val swipeLaunch = rememberUpdatedState<(AppEntry, Rect, Long) -> Unit> { e, b, id ->
        if (removed) launchEntry(e, b) else {
            swipeBounceId = id
            scope.launch {
                swipeBounce.snapTo(0f)
                swipeBounce.animateTo(1f, motion.fastSpatialSpec())
                swipeBounce.animateTo(0f, motion.defaultSpatialSpec())
                swipeBounceId = null
            }
            // 弾みが上がりきる頃に開く（飛び込む動きは弾んだアイコンの位置から）
            scope.launch { delay(SWIPE_BOUNCE_LEAD_MS); launchEntry(e, b) }
        }
    }
    fun liftOf(id: Long): Float = if (swipeBounceId == id) swipeBounce.value else 0f

    /**
     * 上へのスワイプで別のアプリを開くアイコン（スワイプ設定。マスター指定 2026-12-18）。[p] の下の今のページ・ドックの
     * アプリに割り当てがあれば、開くアプリとアイコンの位置。無ければ null（いつものようにアプリ一覧を開く）。
     */
    /**
     * ページの外（ドック・検索欄）からの横のスワイプでページを送る。指に付けて動かし（AGENTS.md 2.8 の 1）、離したら
     * 速さと位置で送り先を決めて、行き過ぎない標準のばねで止める。
     */
    suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.swipePagesOutside(id: androidx.compose.ui.input.pointer.PointerId, first: Float, start: androidx.compose.ui.input.pointer.PointerInputChange, bound: Int = pager.targetPage) {
        val speed = FlingSpeed()
        speed.add(start.uptimeMillis, start.position)
        var released = start.uptimeMillis
        // 右から左へ書く言語では、ページも逆に並ぶ
        val way = feedSideRef.value
        val from = pager.currentPage + pager.currentPageOffsetFraction
        // 動いているページは、中の部品も指をつかんでいる。こちらで動かす間は手を出させない
        val hold = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { pager.scroll(androidx.compose.foundation.MutatePriority.PreventUserInput) { kotlinx.coroutines.awaitCancellation() } }
        try {
            pager.dispatchRawDelta(-first * way)
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: break
                change.consume()
                released = change.uptimeMillis
                if (!change.pressed) break
                speed.add(change.uptimeMillis, change.position)
                pager.dispatchRawDelta(-change.positionChangeIgnoreConsumed().x * way)
            }
        } finally {
            val v = speed.releasedAt(released).x * way
            val moved = pager.currentPage + pager.currentPageOffsetFraction - from
            val step = if (v < -paneFlingPx) 1 else if (v > paneFlingPx) -1 else if (moved >= PANE_PULL) 1 else if (moved <= -PANE_PULL) -1 else 0
            // 向かっていたページ [bound] から 1 つ送る（途中の位置から数えると、続けて払った 1 回が無駄になる）。動かしたのと逆へ払ったら、やめる
            val target = (if (step * moved < 0f) bound else bound + step).coerceIn(0, (pager.pageCount - if (twoRef.value) 2 else 1).coerceAtLeast(0))
            scope.launch {
                hold.cancelAndJoin()
                if (removed) pager.scrollToPage(target) else pager.animateScrollToPage(target, animationSpec = pageSettleSpec)
            }
        }
    }

    /** ホームの 1 ページ目へ着く途中で、指を隣の面に渡した。ページは、指に取られずに着くまで進める。 */
    fun landOnFirstPage() {
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            pager.scroll(androidx.compose.foundation.MutatePriority.PreventUserInput) {
                with(pager) { updateTargetPage(0) }
                val left = -(pager.currentPage + pager.currentPageOffsetFraction) * pager.layoutInfo.pageSize
                var done = 0f
                if (removed) scrollBy(left) else androidx.compose.animation.core.animate(0f, left, animationSpec = pageSettleSpec) { value, _ -> done += scrollBy(value - done) }
            }
            pager.scrollToPage(0)
        }
    }

    /** 1 ページ目で止まっているか、そこへ着く途中（[landing] が 0）で、[dx] が隣の面（カレンダー・フィード）を引き出す向きなら、その面。 */
    fun pulls(dx: Float, landing: Int?): jp.miyavi.android.kobitolauncher.core.feed.FeedSurface? =
        if (twoRef.value && openSides() > 0) { if (dx * feedSideRef.value > 0f) secondSide() else firstSide() }
        else if (dx * feedSideRef.value > 0f && (landing == 0 || pager.currentPage == 0 && !pager.isScrollInProgress && abs(pager.currentPageOffsetFraction) < 0.001f)) firstSide() else null

    fun swipeTargetAt(p: Offset): Triple<AppEntry, Rect, Long>? {
        val st = stateRef.value
        if (st.settings.swipeApps.isEmpty()) return null
        val lay = layoutRef.value
        val slot = geometry.dockSlotAt(p)
        if (slot == null && !geometry.focusAt(p)) return null
        val (item, bounds) = if (slot != null) {
            (lay.dock.getOrNull(slot) ?: return null) to geometry.dockSlotRect(slot)
        } else {
            val cell = geometry.cellUnder(p) ?: return null
            val found = lay.pages.getOrNull(if (geometry.slots == null) pager.currentPage else geometry.page)?.items?.firstOrNull { it.cell == cell && it.span == Span() } ?: return null
            found to Rect(geometry.cellTopLeft(cell), geometry.cellSize)
        }
        val app = (item as? AppItem)?.app ?: return null
        val target = st.settings.swipeApps[componentKey(app.packageName, app.className)] ?: return null
        return Triple(st.app(target) ?: return null, bounds, item.id)
    }

    slideLaunch[0] = { leaf, icon ->
        val entry = (leaf as? AppItem)?.let { state.app(it.app) }
        if (entry != null) {
            launchEntry(entry, icon, leaf.id)
            // 奥へ下がりきる（アプリの窓に覆われる）か、開かなかったら、列を片付ける
            if (!removed) scope.launch {
                kotlinx.coroutines.withTimeoutOrNull(LAUNCH_SETTLE_MS) { snapshotFlow { launchDepth.value > 0.95f }.first { it } }
                slide.clear()
            }
            !removed
        } else {
            if (leaf is ShortcutItem && !actions.startShortcut(leaf.packageName, leaf.shortcutId, icon)) Toast.makeText(context, R.string.shortcut_disabled, Toast.LENGTH_SHORT).show()
            false
        }
    }
    fun launchLeaf(item: HomeItem, bounds: Rect) {
        when (item) {
            is AppItem -> state.app(item.app)?.let { launchEntry(it, bounds, item.id) }
            is ShortcutItem -> {
                if (!actions.startShortcut(item.packageName, item.shortcutId, bounds)) {
                    Toast.makeText(context, R.string.shortcut_disabled, Toast.LENGTH_SHORT).show()
                }
            }
            else -> Unit
        }
    }

    // G の後ろの壁紙の色: ランチャーで選んだ壁紙なら一番下あたりの色、無ければ壁紙の主な色。ダークの暗さも重ねる
    val scrimColor = MaterialTheme.colorScheme.scrim
    val wallpaperBackdrop = remember(state.wallpaperBottom, state.wallpaperLook, dim, scrimColor) {
        (state.wallpaperBottom ?: state.wallpaperLook?.primary)?.let { argb ->
            val c = androidx.compose.ui.graphics.Color(argb)
            if (dim > 0f) scrimColor.copy(alpha = dim).compositeOver(c) else c
        }
    }
    // 透過効果の面の上の文字の明暗を決める、その高さの壁紙の色（ランチャーで選んだ壁紙なら帯、無ければ主な色）
    val wallpaperTone = rememberWallpaperTone(state, state.wallpaperBands, screen, if (dark) WALLPAPER_DIM_DARK else 0f)
    // フィードは壁紙の上に載るので、文字の明暗を壁紙に合わせてもらう
    val feedNight = (sideTone ?: wallpaperTone)?.at(0f, 1f)?.let {
        jp.miyavi.android.kobitolauncher.core.designsystem.shouldInvertInk(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color.White, it)
    } ?: dark
    LaunchedEffect(feedNight) { actions.feed.setNight(feedNight) }
    CompositionLocalProvider(LocalCrease provides if (two) paneW else null, LocalFolderFx provides folderFx, LocalGlass provides glass, LocalWindowDepth provides windowDepth, LocalWallpaperBackdrop provides wallpaperBackdrop, jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone provides wallpaperTone) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .then(if (MEASURING) Modifier.semantics { testTagsAsResourceId = true } else Modifier)
                .onSizeChanged {
                    drawer.heightPx = it.height.toFloat().coerceAtLeast(1f)
                    original.stage.width = paneRef.value.coerceAtLeast(1f)
                    original.stage.height = drawer.heightPx
                    calendarPane.stage.width = original.stage.width
                    calendarPane.stage.height = drawer.heightPx
                    guestRef.value?.panel?.stage?.let { g -> g.width = original.stage.width; g.height = drawer.heightPx }
                }
                // ドラッグ中の指: 子より先に見て、ページをまたいでも追い続ける
                .pointerInput(drag) {
                    awaitPointerEventScope {
                        // ドラッグしている指。ほかの指が触れても離れても、この指だけを追う
                        var finger: androidx.compose.ui.input.pointer.PointerId? = null
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (!slide.held && !drag.isActive) finger = null
                            // 小のフォルダを広げた面: 長押しした指をそのまま追う。開いたままの間は、次に触った指も受ける（アプリの無い所なら閉じるだけ）
                            if (slide.held) {
                                val change = event.changes.firstOrNull() ?: continue
                                finger = change.id
                                when {
                                    event.changes.count { it.pressed } > 1 -> slide.fold()
                                    change.pressed -> slide.move(change.position, slop)
                                    // 端末に取り上げられた指（離したことにはしない）
                                    change.isConsumed -> slide.fold()
                                    else -> slide.release()
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            if (slide.staying) {
                                event.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { slide.touch(it.position) }
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            // 戻りかけの面も、見えている間は面が受ける
                            if (event.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { slide.catch(it.position) } == true) {
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            if (!drag.isActive || drag.settling) continue
                            val change = (if (finger == null) event.changes.firstOrNull() else event.changes.firstOrNull { it.id == finger })
                            if (change == null) { if (finger != null) drag.cancel(); continue }
                            finger = change.id
                            if (change.pressed) {
                                drag.move(change.position, slop)
                                // 持ち上げている間の指はドラッグのもの（アプリ一覧の開閉やページ送りに渡さない）
                                change.consume()
                            } else {
                                // 端末に取り上げられた指は、離したことにしない
                                if (change.isConsumed) drag.cancel() else drag.end()
                                change.consume()
                            }
                        }
                    }
                }
                // 上へのスワイプでアプリ一覧、下へのスワイプで通知（FR-004・FR-064）。指は子より先（Initial）に見る。
                // ウィジェットの中の一覧などが先に指を取ると、ここでは消費済みになってジェスチャーが効かなかった（マスター指摘 2026-12-19）。
                // 縦に動いたら、その下のウィジェットがその向きにまだスクロールできるときだけウィジェットに渡し、それ以外はこちらが取る
                // （取った後はウィジェットに取り消しが届く。Pixel と同じ）
                .pointerInput(drawer, paneFlingPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (drag.isActive || slide.held || slide.staying || drawer.progress.value > 0f && !drawer.isClosing || menu != null || folder != null || resizing != null || showPicker || showWallpapers || appSettings != null || stackEdit != null || standing.value) return@awaitEachGesture
                        // アプリ一覧が閉じきるのを待たずに、次のスワイプを受ける（閉じる途中は指を無視していて、隣の面へ行けなかった。マスター指摘 2026-12-27）
                        val leaving = drawer.isClosing
                        // まだ残っている一覧の上か（縦の動きは一覧がつかむ）
                        val onSheet = leaving && down.position.y >= (1f - drawer.progress.value) * drawer.heightPx
                        // 閉じる途中の面から返された動き
                        var given: Offset? = null
                        // 送っている途中のページの行き先（中の部品がつかむと変わるので、その前に見る）。止まっていれば null
                        val landing = if (pager.isScrollInProgress) pager.targetPage else null
                        if (feedRef.value.progress > 0f || calendarPane.progress > 0f) {
                            // 開く・閉じる途中の面は、どこを触ってもその場でつかめる（FR-030）。両方が動いていれば、手前に見えている奥の面から
                            val moving = listOfNotNull(secondSide(), firstSide()).firstOrNull { it is jp.miyavi.android.kobitolauncher.feature.feed.SidePanel && it.progress > 0f && it.progress < 1f }
                            if (moving != null) {
                                down.consume()
                                // 同じ向きへ続けて払ったら、動いている面を待たずに次の面へ（ホーム → カレンダー → フィードと、その逆）
                                // 手前の面が開いたまま残るなら、ホームには返さない（カレンダーの上にアプリ一覧が重なって開いた。コードレビュー 2026-12-27）
                                val stays = (firstSide() as? jp.miyavi.android.kobitolauncher.feature.feed.SidePanel)?.let { it !== moving && it.isOpenOrOpening } == true
                                given = pullPanel(moving, down.id, 0f, down.position.y, feedSideRef.value, yields = !twoRef.value && !stays) { opening ->
                                    if (opening) secondSide()?.takeIf { it !== moving } else firstSide()?.takeIf {
                                        // 手前の面ももう閉じる途中なら、その先（ホームのページ）へ
                                        it !== moving && it.progress > 0f && (it as? jp.miyavi.android.kobitolauncher.feature.feed.SidePanel)?.isOpenOrOpening != false
                                    }
                                }
                                val rest = given ?: return@awaitEachGesture
                                // カレンダー → ホーム 1 → ホーム 2 と、続けて払った
                                if (rest.x != 0f) { swipePagesOutside(down.id, rest.x, down, landing ?: pager.currentPage); return@awaitEachGesture }
                            }
                            // 広い画面で記事を開いている間は、一覧と記事で両方の面が埋まっている（記事のスクロールを、アプリ一覧や通知に取らない）
                            if (given == null && twoRef.value && original.reading) return@awaitEachGesture
                            // 広い画面では、隣の面の上はその面に任せ、ホームの上はホームで受ける
                            if (given == null && (!twoRef.value || (if (fromStart(down.position.x) < paneRef.value) 1 else 2) <= openSides())) return@awaitEachGesture
                        }
                        val speed = FlingSpeed()
                        speed.add(down.uptimeMillis, down.position)
                        var released = down.uptimeMillis
                        // 割り当てのあるアイコンから上へ: アプリ一覧ではなく、そのアプリを開く
                        val swipeTarget = if (onSheet || given != null) null else swipeTargetAt(down.position)
                        val slop = viewConfiguration.touchSlop
                        var total = Offset.Zero
                        var over = given?.y ?: 0f
                        // 縦の向きが決まるまで待つ（横が先ならページ送りに任せる）
                        while (given == null) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            if (!change.pressed) return@awaitEachGesture
                            // 長押しでドラッグが始まった・先に取った物がある（ドラッグの指）なら、こちらは手を引く
                            if (drag.isActive || change.isConsumed) return@awaitEachGesture
                            total += change.positionChangeIgnoreConsumed()
                            if (kotlin.math.abs(total.x) > slop && kotlin.math.abs(total.x) > kotlin.math.abs(total.y)) {
                                val side = pulls(total.x, landing)
                                if (side != null) {
                                    change.consume()
                                    if (landing != null) landOnFirstPage()
                                    pullPanel(side, down.id, total.x - slop * kotlin.math.sign(total.x), down.position.y, feedSideRef.value)
                                    return@awaitEachGesture
                                }
                                // 隣の面が並んでいる間は、ページは送らない（面が退いてから）
                                if (twoRef.value && openSides() > 0) return@awaitEachGesture
                                // ページの中はページ送りに任せる。ドック・検索欄など、ページの外からの横のスワイプは、こちらでページを送る
                                // （ページの外では横のスワイプが効かなかった。Pixel と同じくドックの上でも送れる。マスター指摘 2026-12-19）
                                val area = geometry.workspace
                                // 残っている一覧の上から払ったときも、指は一覧に載っていてページに届かないので、こちらで送る
                                // 送っている途中に続けて払ったときも、こちらで次のページへ送る（部品に任せると、途中のページに止まり直した）
                                if (landing == null && !onSheet && (area.isEmpty || down.position.y <= area.bottom)) return@awaitEachGesture
                                change.consume()
                                swipePagesOutside(down.id, total.x - slop * kotlin.math.sign(total.x), change, landing ?: pager.currentPage)
                                return@awaitEachGesture
                            }
                            if (kotlin.math.abs(total.y) > slop) {
                                if (onSheet || leaving && total.y > 0f) return@awaitEachGesture
                                val direction = if (total.y < 0f) 1 else -1
                                // スタックの上の縦のスワイプはスタックの切り替え（マスター指定 2026-12-20）
                                if (jp.miyavi.android.kobitolauncher.core.widgets.LauncherAppWidgetHostView.anyScrollsAt(down.position.x, down.position.y, direction) ||
                                    WidgetStacks.contains(down.position)
                                ) {
                                    return@awaitEachGesture
                                }
                                change.consume()
                                speed.add(change.uptimeMillis, change.position)
                                over = total.y - slop * kotlin.math.sign(total.y)
                                break
                            }
                        }
                        val opening = over < 0f
                        // ホームが 2 つ並んでいるときは、払った側の反対に出す（どちらのホームにも置けるように）
                        if (opening && twoRef.value && !leaving) drawerAtEnd = openSides() == 0 && fromStart(down.position.x) < paneRef.value
                        if (opening && swipeTarget != null) {
                            swipeLaunch.value(swipeTarget.first, swipeTarget.second, swipeTarget.third)
                            consumeUntilUp(down.id)
                            return@awaitEachGesture
                        }
                        var notified = false
                        var pulledDown = 0f
                        fun step(dy: Float) {
                            if (opening) drawer.dragBy(-dy) else {
                                pulledDown += dy
                                if (!notified && pulledDown > SWIPE_DOWN_DP.dp.toPx() && stateRef.value.settings.gestureNotifications) {
                                    notified = true
                                    if (LauncherGestureService.isEnabled) {
                                        hapticsRef.value.threshold()
                                        LauncherGestureService.openNotifications()
                                    }
                                }
                            }
                        }
                        step(over)
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            released = change.uptimeMillis
                            if (!change.pressed) { change.consume(); break }
                            speed.add(change.uptimeMillis, change.position)
                            step(change.positionChangeIgnoreConsumed().y)
                            change.consume()
                        }
                        if (opening) drawer.settle(-speed.releasedAt(released).y, paneFlingPx)
                    }
                },
        ) {
            // 1 層目: ランチャーで選んだ壁紙（描けるときだけ。透かす元）。描けなければシステムの壁紙が窓の後ろに透ける
            if (wallpaperImage != null) {
                // 端末の壁紙を見せている間も、暗さは同じにする（自分の絵を見せると、この下に隠れる）
                if (dim > 0f) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = dim)))
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (ownShown()) 1f else 0f }) {
                    WallpaperLayer(
                        wallpaperImage, wallpaperAt, dim,
                        modifier = Modifier.glassSource(hazeState, HAZE_KEY_WALLPAPER, 0f).glassSource(original.haze, HAZE_KEY_WALLPAPER, 0f),
                        revealKey = state.wallpaperImageId,
                    )
                }
                // アプリ一覧を開く割合で、ぼかし済みの壁紙を重ねる（毎フレームはぼかさない）
                if (!two) state.wallpaperDepth?.takeIf { !state.powerSave && settings.translucency && settings.commonStrength > 0 }?.let { depth ->
                    WallpaperDepthLayer(depth, wallpaperAt, dim, progress = { maxOf(drawer.progress.value, slide.depth) }, modifier = Modifier.glassSource(original.haze, HAZE_KEY_WALLPAPER, 0.5f))
                }
                // カレンダー・フィードを引き出す割合で、強くぼかした壁紙と読むための色を重ねる
                if (!two && sideOn) state.wallpaperSide?.let { side ->
                    WallpaperDepthLayer(side, wallpaperAt, dim, progress = { feedDepth() }, modifier = Modifier.glassSource(original.haze, HAZE_KEY_WALLPAPER, 0.6f), veil = sideVeil)
                }
            } else {
                if (dim > 0f) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = dim)))
                if (sideOn) Box(Modifier.fillMaxSize().drawBehind { feedDepth().let { if (it > 0f) drawRect(sideVeil, alpha = it.coerceIn(0f, 1f)) } })
            }

            // 広い画面では、隣の面・アプリ一覧・広げたフォルダのある面だけをぼかす（折り目へ向かって晴れる）
            if (two) {
                val depth = state.wallpaperDepth?.takeIf { wallpaperImage != null && !state.powerSave && settings.translucency && settings.commonStrength > 0 }
                PaneDepthLayer(if (sideOn) state.wallpaperSide else depth, wallpaperAt, dim, HOME_DEPTH_SCRIM, zones = {
                    val w = paneW
                    val flat = 1f - stand.value.coerceIn(0f, 1f)
                    fun zone(from: Float, to: Float, alpha: Float, soft: Int) = if (feedDirection > 0f) DepthZone(from, to, alpha, soft) else DepthZone(w * 2 - to, w * 2 - from, alpha, -soft)
                    buildList {
                        // 透過効果を切っていれば、隣の面は自分でベタ塗りする
                        val nearOpen = near()?.progress ?: 0f
                        // クッキー・流体では、形の後ろの壁紙がその場で深くなり、開ききったときに形から引き継ぐ
                        val masked = near()?.stage?.masked == true
                        val edge = if (settings.translucency && nearOpen > 0f) ((if (masked) 1f else nearOpen) + (far()?.progress ?: 0f)) * w else 0f
                        if (edge > 0f) add(zone(0f, edge.coerceAtMost(w * 2), (if (masked) nearOpen.coerceIn(0f, 1f) else 1f) * reveal.value.coerceIn(0f, 1f) * flat, if (edge < w * 2 - 1f) 1 else 0))
                    }
                }, modifier = Modifier.glassSource(original.haze, HAZE_KEY_WALLPAPER, 0.5f), veil = sideVeil)
                PaneDepthLayer(depth, wallpaperAt, dim, HOME_DEPTH_SCRIM, zones = {
                    val w = paneW
                    fun zone(from: Float, to: Float, alpha: Float, soft: Int) = if (feedDirection > 0f) DepthZone(from, to, alpha, soft) else DepthZone(w * 2 - to, w * 2 - from, alpha, -soft)
                    buildList {
                        drawer.progress.value.let { p -> if (p > 0f) add(if (standing.value) zone(0f, w * 2, p, 0) else if (drawerAtEnd) zone(w, w * 2, p, -1) else zone(0f, w, p, 1)) }
                        slide.session?.let { s -> add(if (atEnd(s.face.center.x)) zone(w, w * 2, slide.depth, -1) else zone(0f, w, slide.depth, 1)) }
                    }
                }, modifier = Modifier.glassSource(original.haze, HAZE_KEY_WALLPAPER, 0.6f))
            }

            // ホーム（アプリ一覧を開くほど、少し縮んで奥へ下がり、薄くなる。後ろの壁紙はぼけていく）
            Column(
                Modifier
                    .fillMaxSize()
                    // 卓上の形では、下に隠れている
                    .then(if (standing.value) Modifier.clearAndSetSemantics { } else Modifier)
                    .graphicsLayer {
                        // 広い画面では、一覧に覆われる面の物だけが消える（moveHomeItem）
                        val p = if (two) 0f else drawer.progress.value
                        // 一覧の面は色を塗らないので、ホームは消えきる（二重に見せない）
                        val l = launchDepth.value
                        // フォルダの列が広がっている間は、列を主役にして奥へ引く
                        val f = slide.depth
                        alpha = (1f - stand.value.coerceIn(0f, 1f)) * (1f - p) * (1f - LAUNCH_DEPTH_FADE * l) * (1f - FOLDER_SLIDE_HOME_FADE * f)
                        val scale = (1f - (1f - HOME_DEPTH_SCALE) * p) * (1f - (1f - LAUNCH_DEPTH_SCALE) * l) * (1f - (1f - FOLDER_SLIDE_HOME_SCALE) * f)
                        scaleX = scale
                        scaleY = scale
                        // 左からフィードが出るぶん、ホームは場所を譲って薄くなる。Neo Feed では 1 枚のまま右へ押し出される（ページ送りと同じ向き）
                        val lead = leadSide()
                        if (two) Unit
                        else if (lead is jp.miyavi.android.kobitolauncher.feature.feed.SidePanel) lead.stage.moveHome(this, feedSide)
                        else {
                            val f = lead.progress
                            translationX = size.width * f * feedSide
                            alpha *= 1f - f
                        }
                    }
                    // ドラッグ中にステータスバーを隠しても、ホームの位置は動かさない
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                    .navigationBarsPadding(),
            ) {
                val dockPane = if (two) Modifier.align(Alignment.End).width(paneDp) else Modifier.fillMaxWidth()
                if (!isDefaultHome && !staged) Box(dockPane.ridesOut(moveDock)) { DefaultHomeBanner(actions::requestDefaultHome) }
                /** 何も無い所の [root]（ルートの座標）なら、その面のページを今いるページにして true。 */
                fun emptyAt(root: Offset): Boolean {
                    if (!geometry.focusAt(root)) return false
                    val cell = geometry.cellUnder(root) ?: return true
                    val items = layoutRef.value.pages.getOrNull(geometry.page)?.items.orEmpty()
                    return items.none { !GridPlacement.canPlace(listOf(it), cell, Span(), geometry.cols, geometry.rows) }
                }
                val gridAt = rememberBoundsRef()
                // 広い画面では、隣の面に押されてページの見える場所が動くので、何も無い所の操作は見えている場所から決める
                val sidesOpen by remember { derivedStateOf { original.progress > 0f || calendarPane.progress > 0f } }
                Box(Modifier.fillMaxWidth().weight(1f).then(if (!two) Modifier else Modifier.trackBounds(gridAt).pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (drawer.isOpenOrOpening) drawer.close() },
                        onDoubleTap = { p ->
                            if (emptyAt(gridAt.value.topLeft + p) && stateRef.value.settings.gestureDoubleTapLock && LauncherGestureService.isEnabled) {
                                hapticsRef.value.threshold()
                                LauncherGestureService.lockScreen()
                            }
                        },
                        onLongPress = { p ->
                            val root = gridAt.value.topLeft + p
                            if (emptyAt(root)) { hapticsRef.value.grab(); menu = MenuRequest.Home(Rect(root, Size(1f, 1f))) }
                        },
                    )
                })) {
                    HorizontalPager(
                        state = pager,
                        // 卓上の形では隠れているので、透かす元にもしない
                        modifier = Modifier.fillMaxSize().then(if (standing.value) Modifier else Modifier.glassSource(hazeState, HAZE_KEY_PAGE, 1f)),
                        key = { index -> layout.pages.getOrNull(index)?.id ?: (-1L - index) },
                        pageSize = if (two) androidx.compose.foundation.pager.PageSize.Fixed(paneDp) else androidx.compose.foundation.pager.PageSize.Fill,
                        userScrollEnabled = (!drag.isActive || drag.pending) && !(two && sidesOpen),
                        // 隣のページを捨てない（戻るたびにウィジェットを作り直さない。Pixel と同じく全部のページを保つ）
                        beyondViewportPageCount = if (prepared) layout.pages.size else 0,
                        // 少し動かして離せば送る（既定の半分では重かった。マスター指定 2026-12-27）。この部品は、つかむまでの遊びも動いた量に
                        // 数えるので、その分を足して、ドックからのページ送りや隣の面と同じ重さにする
                        flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = (PANE_PULL + slop / paneW.toFloat().coerceAtLeast(1f)).coerceAtMost(0.5f)),
                    ) { index ->
                        val pageItems = layout.pages.getOrNull(index)?.items.orEmpty()
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = Dimens.screenHorizontal - Spacing.xs)
                                // 広い画面では、中の物だけが隣の面に押されて動き、ページの枠は元の所に残る。枠が指を受けると、その上に見えている
                                // 別のページの物が押せなくなるので、何も無い所の操作はページ全体の外側で受ける
                                .then(if (two) Modifier else Modifier.pointerInput(index, pageItems) {
                                    detectTapGestures(
                                        onDoubleTap = { p ->
                                            val root = geometry.workspace.topLeft + p
                                            val cell = geometry.cellUnder(root)
                                            val occupied = cell != null && pageItems.any { GridPlacement.canPlace(listOf(it), cell, Span(), geometry.cols, geometry.rows).not() }
                                            if (!occupied && stateRef.value.settings.gestureDoubleTapLock && LauncherGestureService.isEnabled) {
                                                // 画面が消えると振動も止まるので、先に鳴らす
                                                hapticsRef.value.threshold()
                                                LauncherGestureService.lockScreen()
                                            }
                                        },
                                        onLongPress = { p ->
                                            val root = geometry.workspace.topLeft + p
                                            val cell = geometry.cellUnder(root)
                                            val occupied = cell != null && pageItems.any { GridPlacement.canPlace(listOf(it), cell, Span(), geometry.cols, geometry.rows).not() }
                                            if (!occupied) {
                                                haptics.grab()
                                                menu = MenuRequest.Home(Rect(root, Size(1f, 1f)))
                                            }
                                        },
                                    )
                                }),
                        ) {
                            HomeGrid(
                                items = pageItems,
                                cols = settings.columns,
                                rows = settings.rows,
                                displaced = drag.displacedFor(index),
                                modifier = Modifier.fillMaxSize(),
                                // 隣のページは見えていないので、フィードを引き出しても動かさない
                                move = { left, y ->
                                    if (two) moveHomeItem(geometry.base.left + left + (index - pager.currentPage - pager.currentPageOffsetFraction) * paneW * feedDirection, geometry.base.top + y)
                                    else if (index == pager.currentPage) moveHomeItem(geometry.workspace.left + left, geometry.workspace.top + y)
                                },
                                meltedFrom = { item -> folderFx.meltOf(item.id)?.was?.takeIf { it.large } },
                                keyOf = { item ->
                                    val key = stackEditKey
                                    // 開いたときの先頭が外れて、別の要素として置かれたら、その id は使わない
                                    if (key != null && editedStack?.id == item.id && pageItems.none { it.id == key && it.id != item.id }) key else item.id
                                },
                            ) { item, cellW, cellH ->
                                HomeItemView(
                                    item = item,
                                    state = state,
                                    appearance = settings.home.copy(showLabel = true),
                                    shadowLabel = true,
                                    spec = iconSpec,
                                    cellW = cellW,
                                    cellH = cellH,
                                    // 運んでいる間と、離してセルへ吸い込まれる間は、置いた側を隠す（一覧・メニューから来たものも。二重に見えない）
                                    // 開いているフォルダは、開いた面がそのフォルダ自身なので元の場所には出さない（分身に見えていた。マスター指摘 2026-12-19）
                                    // ウィジェットは動かし始めるまで元の場所に見せたまま
                                    hidden = (drag.item?.id == item.id && !(item is WidgetItem && drag.pending)) || flight.itemId == item.id || folder?.id == item.id || slide.folderId == item.id ||
                                        (item is WidgetItem && editedStack?.id == item.id),
                                    editing = item is WidgetItem && editedStack?.id == item.id,
                                    mergeTarget = drag.mergeTargetId() == item.id,
                                    onTap = { bounds ->
                                        when (item) {
                                            is FolderItem -> folder = OpenFolder(item.id, bounds, open = true)
                                            else -> launchLeaf(item, bounds)
                                        }
                                    },
                                    onLongPress = { bounds, pointer ->
                                        val entry = (item as? AppItem)?.let { state.app(it.app) }
                                        startItemDrag(item, entry, DragOrigin.Page(index, item.cell), bounds, pointer)
                                    },
                                    // 小のフォルダは、メニューではなく中のアプリの列（大は今のまま。マスター指定 2026-12-24）
                                    onFolderSlide = (item as? FolderItem)?.let { f -> { b, face, p -> startSlide(f, DragOrigin.Page(index, f.cell), b, face, p) } },
                                    onFolderSettings = { face -> folder = OpenFolder(item.id, face, open = true, settings = true) },
                                    onLaunchLeaf = { leaf, b -> launchLeaf(leaf, b) },
                                    onLeafLongPress = { leaf, b, p ->
                                        startItemDrag(leaf, (leaf as? AppItem)?.let { state.app(it.app) }, DragOrigin.Folder(item.id), b, p)
                                    },
                                    hiddenLeafId = drag.item?.id?.takeIf { (drag.origin as? DragOrigin.Folder)?.folderId == item.id },
                                    dropIndex = (drag.target as? DropTarget.FolderSlot)?.takeIf { it.folderId == item.id }?.index,
                                    onLargeFolderSlots = { geometry.largeFolderSlots = it },
                                    lift = { liftOf(item.id) },
                                    onWidgetTap = { widgetTapId = item.id; widgetTapAt = SystemClock.uptimeMillis() },
                                    launching = { if (launchingWidget == item.id) launchDepth.value else 0f },
                                    onWidgetLongPress = { bounds, pointer, member ->
                                        haptics.grab()
                                        drag.start(item, DragOrigin.Page(index, item.cell), bounds, pointer) { dismissMenu() }
                                        menu = MenuRequest.Widget(item as WidgetItem, DragOrigin.Page(index, item.cell), bounds, member)
                                    },
                                )
                            }
                        }
                    }
                    // 格子の位置（ページ送りで動かない枠）
                    Spacer(
                        (if (two) Modifier.fillMaxHeight().width(paneDp) else Modifier.fillMaxSize())
                            .padding(horizontal = Dimens.screenHorizontal - Spacing.xs)
                            .onGloballyPositioned {
                                geometry.base = it.boundsInRoot()
                                if (!two || !geometry.focusOn(geometry.page)) geometry.workspace = geometry.base
                                // ウィジェットの大きさを決める所はどこもこの格子を使う（C1）
                                CellMetrics.update(geometry.cols, geometry.rows, geometry.cellSize.width, geometry.cellSize.height)
                            },
                    )
                }
                // 点は壁紙の上に直接載るので、その高さの壁紙に合わせた色（マスター指摘 2026-12-19）
                val dotsBand = jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand()
                Column(dockPane) {
                if (two) PaneIndicator(
                    pager, sides = listOfNotNull(farPane, nearPane).map { it === calendarPane },
                    first = { sideCount() - (near()?.progress ?: 0f) - (far()?.progress ?: 0f) },
                    modifier = Modifier.align(Alignment.CenterHorizontally).ridesOut(moveDock).padding(vertical = Spacing.s).glassBand(dotsBand),
                    color = jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperInk(dotsBand),
                ) else PageIndicator(
                    pager,
                    Modifier.align(Alignment.CenterHorizontally).ridesOut(moveHomeItem).padding(vertical = Spacing.s).glassBand(dotsBand),
                    color = jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperInk(dotsBand),
                    feedEnabled = settings.feedEnabled && (!usesOriginal || feedConsent != false) || settings.calendarEnabled && calendarGranted,
                    feedShown = feed.ready,
                    calendarShown = calendarPane.ready,
                    calendarFirst = settings.calendarBeforeFeed,
                )
                Box(Modifier.fillMaxWidth().ridesOut(moveDock)) { Dock(
                    state = state,
                    layout = layout,
                    spec = iconSpec,
                    drag = drag,
                    flight = flight,
                    onGeometry = { geometry.dock = it },
                    lift = ::liftOf,
                    openFolderId = folder?.id ?: slide.folderId,
                    onFolderSlide = { index, f, b, face, p -> startSlide(f, DragOrigin.Dock(index), b, face, p) },
                    onFolderSettings = { f, face -> folder = OpenFolder(f.id, face, open = true, settings = true) },
                    onTap = { item, bounds ->
                        if (item is FolderItem) folder = OpenFolder(item.id, bounds, open = true) else launchLeaf(item, bounds)
                    },
                    onLongPress = { index, item, bounds, pointer ->
                        val entry = (item as? AppItem)?.let { state.app(it.app) }
                        startItemDrag(item, entry, DragOrigin.Dock(index), bounds, pointer)
                    },
                ) }
                if (settings.showSearchPill) {
                    Spacer(Modifier.height(Dimens.searchPillToDock))
                    SearchPill(spec = settings.dockSurface.withCommon(settings.glassKind, settings.commonStrength).toSpec(), onClick = { drawerAtEnd = false; drawer.open(focus = true) }, modifier = Modifier.ridesOut(moveDock).padding(horizontal = Dimens.screenHorizontal))
                }
                Spacer(Modifier.height(Spacing.s))
                }
            }

            // アプリ一覧の後ろのぼけ（開く割合に比例。別の動きを持たない）
            val drawerVisible by remember { derivedStateOf { drawer.progress.value > 0f } }
            // ぼかせないとき（省電力モード、OS がぼかしを切っている）は、代わりに開く割合で暗くする
            val feedVisible by remember { derivedStateOf { feedRef.value.progress > 0f } }
            val calendarVisible by remember { derivedStateOf { calendarPane.progress > 0f || (guestRef.value?.panel?.progress ?: 0f) > 0f } }
            if (!two && (drawerVisible || feedVisible || calendarVisible || slide.session != null) && (state.powerSave || !settings.translucency || settings.commonStrength == 0 || (wallpaperImage == null && !windowBlur))) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = maxOf(drawer.progress.value, feedDepth(), slide.depth) * HOME_DEPTH_SCRIM }.background(MaterialTheme.colorScheme.scrim))
            }
            // カードの面と、形で切り抜く面が映す壁紙（アプリ一覧の後ろと同じ、ぼけた絵）。絵はまだでも壁紙は描いている間は、ベタ塗りで待つ
            val cardBackdrop = remember(state.wallpaperDepth, wallpaperImage != null, windowBlur, dim, settings.wallpaperScroll) {
                if (state.wallpaperDepth == null && (wallpaperImage != null || !windowBlur)) null
                else jp.miyavi.android.kobitolauncher.core.designsystem.CardBackdrop(state.wallpaperDepth, dim) { wallpaperAt() }
            }
            // カレンダーとフィードの面と、その中のカードが映すほう
            val sideBackdrop = if (!sideOn) cardBackdrop else remember(state.wallpaperSide, wallpaperImage != null, dim, sideVeil, settings.wallpaperScroll) {
                if (state.wallpaperSide == null && wallpaperImage != null) null
                else jp.miyavi.android.kobitolauncher.core.designsystem.CardBackdrop(state.wallpaperSide, dim, sideVeil) { wallpaperAt() }
            }
            val paneTone = sideTone ?: wallpaperTone
            /** 隣の面を置く所。広い画面では始まりの側の半分で、アプリ一覧が重なる間は薄れる。 */
            fun sidePane(modifier: Modifier): Modifier = if (!two) modifier else modifier.align(Alignment.TopStart).fillMaxHeight().width(paneDp).graphicsLayer {
                if (reveal.value < 1f) { clip = true; alpha = (reveal.value * 2f).coerceIn(0f, 1f) }
                if (!drawerAtEnd) alpha *= 1f - drawer.progress.value * (1f - openSides().minus(1).coerceIn(0, 1))
                alpha *= (1f - LAUNCH_DEPTH_FADE * launchDepth.value) * (1f - stand.value.coerceIn(0f, 1f))
                // 上に重なるシートの後ろへ、文字を透かさない
                if (showPicker || appSettings != null) alpha *= 1f - windowDepth.value()
            }
            val feedPane: @Composable () -> Unit = {
            // オリジナルのフィード。ホームが落ち着いたら左の外に先に組んでおく（引き出した瞬間から記事が見える。FR-012・050）
            if (original.enabled && (feedVisible || prepared)) Box(
                sidePane(Modifier.zIndex(if (two && original.reading) 1f else 0f)).then(if (feedVisible && !standing.value) Modifier else Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false }).yieldsTo(calendarPane.takeIf { !settings.calendarBeforeFeed }, feedSide, two),
            ) {
                // 端末の「戻る」で閉じる（記事を開いていれば、先に記事が閉じる）
                // 行き先は引いている間ずっと変わるので、開く・閉じるが替わったときだけ組み直す
                val backCloses by remember { derivedStateOf { original.isOpenOrOpening } }
                PredictiveBackHandler(enabled = backCloses && !besideOpen) { events ->
                    try {
                        events.collect { e -> original.peek(1f - e.progress * 0.15f) }
                        original.close(animate = !removed)
                    } catch (e: CancellationException) {
                        original.openFully()
                        throw e
                    }
                }
                CompositionLocalProvider(jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop provides sideBackdrop, jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone provides paneTone) {
                jp.miyavi.android.kobitolauncher.feature.feed.FeedPanel(
                    original, settings, actions, viewModel::updateSettings,
                    notify = { text, undo ->
                        snackbar.currentSnackbarData?.dismiss()
                        scope.launch {
                            if (snackbar.showSnackbar(text, if (undo != null) resources.getString(R.string.undo) else null, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) undo?.invoke()
                        }
                    },
                    pane = if (two) paneW else null,
                    outer = { (secondSide() as? jp.miyavi.android.kobitolauncher.feature.feed.SidePanel)?.takeIf { it === calendarPane } },
                )
                }
            }
            }
            // カレンダー。フィードと同じく、ホームが落ち着いたら先に組んでおく
            val calendarContent: @Composable () -> Unit = {
                if (calendarPane.enabled && (calendarVisible || prepared)) Box(
                    sidePane(Modifier).then(if (calendarVisible && !standing.value) Modifier else Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false }).yieldsTo(original.takeIf { settings.calendarBeforeFeed }, feedSide, two),
                ) {
                    val backCloses by remember { derivedStateOf { calendarPane.isOpenOrOpening } }
                    // 記事が隣に開いていれば、先に記事が閉じる
                    PredictiveBackHandler(enabled = backCloses && !besideOpen && !(two && original.reading)) { events ->
                        try {
                            events.collect { e -> calendarPane.peek(1f - e.progress * 0.15f) }
                            calendarPane.close(animate = !removed)
                        } catch (e: CancellationException) {
                            calendarPane.openFully()
                            throw e
                        }
                    }
                    if (calendarVisible || calendarPane.enabled) CompositionLocalProvider(jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop provides sideBackdrop, jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone provides paneTone) { jp.miyavi.android.kobitolauncher.feature.feed.FeedGlass(original) {
                        jp.miyavi.android.kobitolauncher.feature.calendar.CalendarPanel(calendarPane, settings, actions::openCalendarSettings, { secondSide()?.takeIf { it !== calendarPane } }, feedSide)
                    } }
                }
            }
            // 重なって入れ替わる間も、ベタ塗りの背景は途切れさせない（中身だけが横へ動く）
            if (!two && feedPlain && calendarVisible && feedVisible) {
                val ground = jp.miyavi.android.kobitolauncher.feature.feed.feedGround()
                Box(Modifier.fillMaxSize().drawBehind { if (leadSide().progress >= 1f) drawRect(ground) })
            }
            // 奥の面ほど上に重ねる（「戻る」も、上に開いている方が先に受ける）
            key(settings.calendarBeforeFeed) {
                if (settings.calendarBeforeFeed) { calendarContent(); feedPane() } else { feedPane(); calendarContent() }
            }

            // 準備の見本の面
            guest?.let { g -> Box(sidePane(Modifier)) { CompositionLocalProvider(jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop provides sideBackdrop, jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone provides paneTone) { g.content() } } }

            // 卓上の形: 折り目の上は時計と今の予定、下はさわる物だけ
            table?.let { t ->
                Tabletop(
                    t, layout, settings, calendar = calendarPane.enabled, shown = { stand.value.coerceIn(0f, 1f) * (1f - LAUNCH_DEPTH_FADE * launchDepth.value) },
                    covered = { maxOf(windowDepth.value(), drawer.progress.value) },
                    onSearch = { drawerAtEnd = false; drawer.open() },
                    item = { item, w, h ->
                        HomeItemView(
                            item = item, state = state, appearance = settings.home.copy(showLabel = true), shadowLabel = true, spec = iconSpec, cellW = w, cellH = h,
                            hidden = folder?.id == item.id || flight.itemId == item.id, mergeTarget = false,
                            onTap = { b -> if (item is FolderItem) folder = OpenFolder(item.id, b, open = true) else launchLeaf(item, b) }, onLongPress = { _, _ -> },
                        )
                    },
                    dock = {
                        Dock(
                            state = state, layout = layout, spec = iconSpec, drag = drag, flight = flight, onGeometry = {}, openFolderId = folder?.id,
                            onTap = { item, b -> if (item is FolderItem) folder = OpenFolder(item.id, b, open = true) else launchLeaf(item, b) }, onLongPress = { _, _, _, _ -> },
                        )
                    },
                )
            }

            // 広い画面で、面の中に出す物の置き場所。卓上の形では折り目の下
            val tableTop = with(density) { table?.takeIf { standing.value }?.bottom?.toDp() }
            fun paneAt(end: Boolean): Modifier = when {
                !two -> Modifier.fillMaxSize()
                tableTop != null -> Modifier.padding(top = tableTop).fillMaxSize()
                else -> Modifier.align(if (end) Alignment.TopEnd else Alignment.TopStart).fillMaxHeight().width(paneDp)
            }
            fun paneOrigin(x: Float): Offset = when {
                !two -> Offset.Zero
                table != null && standing.value -> Offset(0f, -table!!.bottom)
                x >= paneW -> Offset(-paneW, 0f)
                else -> Offset.Zero
            }

            // ホーム・カレンダー・フィードでは、左右どちらの端でも端末の「戻る」を出さず、面を行き来するスワイプに使う（マスター指定 2026-12-26。
            // 前は、始まりの側の端・奥に面がある間だけだった）。面を閉じるのは、逆向きのスワイプかホームボタン。ホームアプリには高さ 200dp の上限が無い。
            // 記事や、上に開いた物（アプリ一覧・フォルダ・メニューなど）は「戻る」で閉じるので返す
            val covered = drawerOpen || menu != null || folder != null || resizing != null || slide.staying || showPicker || showWallpapers || appSettings != null || stackEdit != null || original.reading
            // 準備の見本として縮めている間は、準備の画面の「戻る」に使う
            if (!covered && !staged) {
                Spacer(Modifier.align(Alignment.CenterStart).fillMaxHeight().windowInsetsStartWidth(WindowInsets.systemGestures).systemGestureExclusion())
                Spacer(Modifier.align(Alignment.CenterEnd).fillMaxHeight().windowInsetsEndWidth(WindowInsets.systemGestures).systemGestureExclusion())
            }

            val drawerMenu = (menu as? MenuRequest.Item)?.origin == DragOrigin.Drawer
            // アプリ一覧のシート（位置は layout の段で動かし、ガラスの下の絵と一致させる）
            // 開くたびに一から組み立てない。ホームが落ち着いたら画面の下に先に組んでおき、閉じている間は描かない（[prepared]）
            if (drawerVisible || drawerOpen || prepared) Box(
                Modifier
                    // 閉じている間は読み上げ・キーの移動の対象にしない
                    .then(if (drawerVisible || drawerOpen) Modifier else Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false })
                    .then(paneAt(drawerAtEnd))
                    .offset { IntOffset(0, ((1f - drawer.progress.value) * drawer.heightPx).roundToInt()) }
                    .drawWithContent { if (drawer.progress.value > 0f) drawContent() }
                    // 上に出したメニューが、一覧のアイコンをホームと同じようにぼかして映す（中の透過効果は壁紙だけを映すので、輪にならない）
                    .then(if (drawerMenu) Modifier.glassSource(hazeState, HAZE_KEY_PAGE, 2f) else Modifier),
            ) {
                AppDrawerSheet(
                    state = state,
                    drawer = drawer,
                    active = drawerVisible || drawerOpen,
                    dim = drawerDim,
                    crease = if (!two || tableTop != null) 0 else if (drawerAtEnd == (feedDirection > 0f)) -1 else 1,
                    // 折り目ではなく、外側の端でつかむ
                    scrollerAtStart = two && !drawerAtEnd && tableTop == null,
                    columns = if (tableTop != null) settings.columns * 2 else settings.columns,
                    restTop = tableTop ?: 0.dp,
                    iconSpec = drawerIconSpec,
                    flingPx = paneFlingPx,
                    onLaunch = { entry, bounds -> launchEntry(entry, bounds, spec = drawerIconSpec) },
                    onLongPress = { entry, bounds, pointer, pins ->
                        if (drag.settling) return@AppDrawerSheet
                        val item = viewModel.newLeafFromApp(entry, layoutRef.value.nextId)
                        // ピン留めのアプリは、段の中で動かすと並び替え（マスター指定 2026-12-22）
                        geometry.pins = pins
                        // ホームと同じメニューを出し、動かしたら閉じてドラッグになる（マスター指定 2027-01-02。前はドラッグだけ）
                        startItemDrag(item, entry, DragOrigin.Drawer, bounds, pointer)
                    },
                    onWebSearch = actions.webSearch,
                    liftedKey = geometry.pins?.key?.takeIf { drag.isActive && !drag.pending && drag.origin == DragOrigin.Drawer },
                    arrivingKey = arrivingKey,
                    onArrived = { arrivingKey = null },
                    pinMove = geometry.pins?.let { pins -> (drag.target as? DropTarget.PinSlot)?.let { pins.key to it.index } },
                )
            }

            // 小のフォルダを広げた面（長押し）
            slide.session?.let { s ->
                val f = GridPlacement.findItem(layout, s.id) as? FolderItem ?: return@let
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (slide.phase == FolderSlide.Phase.Launch) (1f - launchDepth.value * 2f).coerceIn(0f, 1f) else 1f }) {
                    FolderSlideLayer(slide, f, state, iconSpec, cardBackdrop) { labelAlpha ->
                        val inDock = s.origin is DragOrigin.Dock
                        HomeItemView(
                            item = f, state = state, appearance = settings.home.copy(showLabel = !inDock), shadowLabel = !inDock, spec = iconSpec,
                            cellW = with(density) { s.bounds.width.toDp() }, cellH = with(density) { s.bounds.height.toDp() },
                            hidden = false, mergeTarget = false, onTap = {}, onLongPress = { _, _ -> }, floating = true, emptyFolder = true, labelAlpha = labelAlpha,
                        )
                    }
                }
            }

            // フォルダ
            folder?.let { open ->
                val f = layout.allItems().firstOrNull { it.id == open.id } as? FolderItem
                if (f == null) {
                    LaunchedEffect(open.id) { folder = null; geometry.folder = null }
                } else {
                    // 広い画面では、折り目をまたがず、フォルダのある面の中で開く
                    val end = atEnd(open.origin.center.x)
                    Box(paneAt(end)) { FolderSheet(
                        folder = f,
                        origin = open.origin.translate(paneOrigin(open.origin.center.x)),
                        low = tableTop != null,
                        open = open.open,
                        state = state,
                        spec = iconSpec,
                        hiddenLeafId = drag.item?.id?.takeIf { drag.origin is DragOrigin.Folder },
                        dropIndex = (drag.target as? DropTarget.FolderSlot)?.takeIf { it.folderId == f.id }?.index,
                        onClosed = {
                            folder = null; geometry.folder = null
                            resizeAfterClose?.let { (id, large) -> viewModel.setFolderLarge(id, large) }
                            resizeAfterClose = null
                        },
                        onDismiss = { folder = open.copy(open = false); geometry.folder = null },
                        onRename = { viewModel.renameFolder(f.id, it) },
                        startInSettings = open.settings,
                        // 大きさはホームの上で変わるところを見せる: 閉じてから、いつもの動きで広がる・縮む
                        canResize = layout.dock.none { it?.id == f.id } && LayoutLock.allows(settings.layoutLocked, LayoutLock.Action.Resize),
                        onSize = { large ->
                            if (large && FolderRules.resize(layoutRef.value, f.id, true, settings.columns, settings.rows) == null) {
                                scope.launch { snackbar.showSnackbar(resources.getString(R.string.folder_no_space)) }
                                false
                            } else {
                                resizeAfterClose = f.id to large
                                true
                            }
                        },
                        onLaunch = { leaf, bounds -> launchLeaf(leaf, bounds) },
                        onLongPress = { leaf, bounds, pointer ->
                            val entry = (leaf as? AppItem)?.let { state.app(it.app) }
                            startItemDrag(leaf, entry, DragOrigin.Folder(f.id), bounds, pointer)
                        },
                        onGeometry = { geometry.folder = it },
                    ) }
                }
            }

            // ウィジェットの大きさを変える枠
            resizing?.let { id ->
                val index = if (two) layout.pages.indexOfFirst { p -> p.items.any { it.id == id } } else pager.currentPage
                val page = layout.pages.getOrNull(index)?.takeIf { !two || geometry.focusOn(index) }
                val item = page?.items?.firstOrNull { it.id == id } as? WidgetItem
                if (item == null) {
                    LaunchedEffect(id) { resizing = null }
                } else {
                    ResizeFrame(
                        item = item,
                        geometry = geometry,
                        pageItems = page.items,
                        minSpan = run {
                            val info = context.launcherApp.widgets.info(item.appWidgetId)
                            val (w, h) = minSpanFor(info, geometry.cellSize.width, geometry.cellSize.height)
                            Span(w, h)
                        },
                        onCommit = { cell, span -> viewModel.resizeWidget(item.id, cell, span) },
                        onExit = { resizing = null },
                    )
                }
            }

            // スタックを編集（その場で広がるカードの束）
            stackEdit?.let { (ids, from) ->
                val stack = editedStack
                if (stack == null) {
                    LaunchedEffect(ids) { stackEdit = null }
                } else {
                    val right = two && from.center.x >= paneW
                    val shiftBy = if (right) Offset(-paneW, 0f) else Offset.Zero
                    Box(if (two) Modifier.align(if (atEnd(from.center.x)) Alignment.TopEnd else Alignment.TopStart).fillMaxHeight().width(paneDp) else Modifier.fillMaxSize()) { StackEditor(
                        stack = stack,
                        from = from.translate(shiftBy),
                        onReorder = { viewModel.reorderStack(it) },
                        onDelete = { viewModel.deleteStackMember(it) },
                        onUnstack = { m ->
                            val page = unstackTarget(m.id, from)?.first
                            viewModel.unstackWidget(m.id)
                            if (page != null && !sees(page)) {
                                scope.launch { snackbar.showSnackbar(resources.getString(R.string.widget_unstack_other_page, page + 1)) }
                            }
                        },
                        onDismiss = { stackEdit = null },
                        landing = { m -> unstackTarget(m.id, from)?.takeIf { sees(it.first) }?.second?.translate(shiftBy) },
                    ) }
                }
            }

            // メニュー
            menu?.let { request ->
                // アプリ一覧の上のメニューから: 結果が見えるように、一覧を閉じる（広い画面では隣に並ぶので、そのまま）
                fun leaveDrawer() { if (!two && drawer.isOpenOrOpening) drawer.close() }
                MenuOverlay(
                    onBubble = { leaveDrawer(); bubble = it },
                    onSplit = { leaveDrawer(); actions.openSplit(it) },
                    request = request,
                    visible = menuVisible,
                    state = state,
                    iconSpec = iconSpec,
                    actions = actions,
                    onDismiss = ::dismissMenu,
                    // その場で切り替える（メニューは閉じない。ロック中はウィジェットのタイルが薄くなる）
                    onLockSet = { viewModel.setLocked(it) },
                    onWidgets = { dismissMenu(); showPicker = true },
                    onPickWallpaper = { dismissMenu(); showWallpapers = true },
                    onWidgetSettings = { item -> dismissMenu(); actions.reconfigureWidget(item.appWidgetId) },
                    onEditStack = { item, anchor ->
                        dismissMenu()
                        stackEditKey = item.id
                        stackEdit = item.members.map { it.id }.toSet() to (WidgetStacks.area(item.id) ?: anchor)
                    },
                    onResize = { item -> dismissMenu(); resizing = item.id },
                    onShortcutAdd = { info -> leaveDrawer(); viewModel.addShortcut(info.`package`, info.id, pageHere()) },
                    onFolderRename = { id, name -> viewModel.renameFolder(id, name) },
                    onAppSettings = { leaveDrawer(); appSettings = it },
                    onRemove = { item, origin -> removeFromHome(item, origin) },
                    onFolderSize = { id, large ->
                        // 大にする所が空いていなければ、何も動かさずに知らせる（マスター指定 2026-12-22）
                        val s = stateRef.value.settings
                        if (large && FolderRules.resize(layoutRef.value, id, true, s.columns, s.rows) == null) {
                            scope.launch { snackbar.showSnackbar(resources.getString(R.string.folder_no_space)) }
                        } else {
                            viewModel.setFolderLarge(id, large)
                        }
                    },
                    onShortcutDrag = { info, bounds, pointer ->
                        val item = ShortcutItem(layoutRef.value.nextId, info.`package`, info.id, 0L)
                        haptics.grab()
                        drag.start(item, DragOrigin.Menu, bounds, pointer) { dismissMenu(); if (!two) drawer.close() }
                    },
                )
            }

            // ウィジェットを選ぶシート（ガラスの環境の中に置く）
            // 広い画面では、今いるページの隣の面に出す（置く先が見えたまま選べる）
            // 出している間だけ決める（面の位置を読むので、いつも読むと、払うたびに画面全体を組み直す）
            fun sheetPane(): Modifier = if (!two) Modifier.fillMaxSize() else if (tableTop != null) paneAt(false) else Modifier.align(if (geometry.slots?.invoke().orEmpty().firstOrNull { it.page == geometry.page }?.let { atEnd(it.grid.center.x) } != false) Alignment.TopStart else Alignment.TopEnd).fillMaxHeight().width(paneDp)
            if (showPicker) Box(sheetPane()) {
                WidgetPickerSheet(
                    cellWidthPx = geometry.cellSize.width,
                    cellHeightPx = geometry.cellSize.height,
                    cols = settings.columns,
                    rows = settings.rows,
                    iconSpec = iconSpec,
                    onPick = { info ->
                        showPicker = false
                        actions.addWidget(info, geometry.cellSize.width, geometry.cellSize.height, pageHere())
                    },
                    onDismiss = { showPicker = false },
                )
            }

            // 壁紙を選ぶシート。後ろのホームを見せるので、暗くもぼかしもしない
            if (showWallpapers) WallpaperPickerSheet(
                settings = settings, wallpaper = state.wallpaper, powerSave = state.powerSave, windowBlur = windowBlur,
                onTry = viewModel::tryLook, onCommit = viewModel::commitLook,
                onDismiss = { showWallpapers = false },
                onFailed = { scope.launch { snackbar.showSnackbar(resources.getString(R.string.wallpaper_pick_failed)) } },
            )

            // アプリ設定のシート（マスター選択 2026-12-20、案 A）。名前を変えても隠しても同じアプリを指し続けるよう、毎回今の索引から引く
            appSettings?.let { opened ->
                val live = state.appsByComponent[opened.componentKey()] ?: opened
                key(opened.componentKey()) { Box(sheetPane()) {
                    AppSettingsSheet(
                        entry = live,
                        shown = live.componentKey() !in state.hidden,
                        swipeTarget = state.settings.swipeApps[live.componentKey()],
                        swipeApps = state.drawerApps,
                        spec = rememberIconSpec(settings.iconShape, IconStyle.Normal),
                        iconOverride = state.settings.iconOverrides[live.componentKey()],
                        globalPack = state.settings.iconPack,
                        onRename = { viewModel.renameApp(live, it) },
                        onIcon = { viewModel.setIconOverride(live, it) },
                        // 選んでも閉じない（図が変わるのを見せる。戻るのは「戻る」か左上の矢印）
                        onSwipe = { target -> viewModel.setSwipeApp(live.key, target) },
                        onShown = { viewModel.setShown(live.key, it) },
                        onAppInfo = { bounds -> actions.openAppInfo(live, bounds) },
                        onDismiss = { appSettings = null },
                    )
                } }
            }

            // 持ち上げたときの上端の置き場（ドラッグ中の項目の下の層）。アプリ一覧からはピン留め・隠す・アンインストール、
            // ホーム・ドック・フォルダからは「ホームから外す」の ×（マスター指定 2026-12-18）
            DragActionBar(
                drag = drag,
                entry = (drag.item as? AppItem)?.let { state.app(it.app) },
                removable = LayoutLock.allows(settings.layoutLocked, LayoutLock.Action.Remove),
                pinned = (drag.item as? AppItem)?.let { state.app(it.app) }?.let { state.isPinned(it) } == true,
                hidden = (drag.item as? AppItem)?.let { state.app(it.app) }?.let { it.componentKey() in state.hidden } == true,
                modifier = if (two) Modifier.align(if (actionsAtEnd) Alignment.TopEnd else Alignment.TopStart).width(paneDp) else Modifier.align(Alignment.TopCenter),
            )

            // お知らせ（ドックの上に出す）
            val windowHeight = LocalWindowInfo.current.containerSize.height
            // フィードの上に出すときは、フィードを透かす
            val notice = @Composable {
                LauncherSnackbarHost(
                    snackbar,
                    (if (two) Modifier.align(Alignment.BottomEnd).width(paneDp) else Modifier.align(Alignment.BottomCenter))
                        .padding(bottom = with(LocalDensity.current) {
                            (windowHeight - geometry.dock.top).coerceAtLeast(0f).takeIf { geometry.dock != Rect.Zero }?.toDp() ?: 0.dp
                        }),
                )
            }
            if (feedVisible && usesOriginal) jp.miyavi.android.kobitolauncher.feature.feed.FeedGlass(original, original.cardTone) { notice() } else notice()

            // アイコンが中央へ飛び込む動き
            LaunchFlightLayer(flight)
            // ドラッグ中の項目（いちばん上の層）
            // フォルダの列から持ち上げたときは、列がフォルダへ戻りきるまで列のほうが描く
            drag.item?.takeIf { slide.folderId != it.id }?.let { item ->
                // アプリ一覧から持ち出している間は、一覧で見えていた絵のまま（置くとホームの見た目になる）
                DraggedItem(item, state, if (drag.origin == DragOrigin.Drawer) drawerIconSpec else iconSpec, drag)
            }
        }
    }

}

/** 1 つの要素の描画（ホームとドックで共通）。 */
@Composable
internal fun HomeItemView(
    item: HomeItem,
    state: HomeUiState,
    appearance: ItemAppearance,
    shadowLabel: Boolean,
    spec: IconSpec,
    cellW: Dp,
    cellH: Dp,
    hidden: Boolean,
    mergeTarget: Boolean,
    onTap: (Rect) -> Unit,
    onLongPress: (Rect, Offset) -> Unit,
    onWidgetLongPress: (Rect, Offset, WidgetItem) -> Unit = { _, _, _ -> },
    onWidgetTap: () -> Unit = {},
    /** スタックを編集している（中のウィジェットを作り直さない）。 */
    editing: Boolean = false,
    /** アプリを開くとき、このウィジェットが手前へ迫る割合（0〜1）。毎フレームの値なのでラムダ。 */
    launching: () -> Float = { 0f },
    /** スワイプで開くときに上へ弾む割合（0〜1。毎フレームの値なのでラムダ）。 */
    lift: () -> Float = { 0f },
    /** 大のフォルダの中のアイコンを押した。 */
    onLaunchLeaf: (LeafItem, Rect) -> Unit = { _, _ -> },
    /** 大のフォルダの中のアイコンを長押しした（そのアプリを持ち上げる）。 */
    onLeafLongPress: ((LeafItem, Rect, Offset) -> Unit)? = null,
    /** 持ち上げている、大のフォルダの中のアイコン。 */
    hiddenLeafId: Long? = null,
    /** 大のフォルダの中で置こうとしている番号。 */
    dropIndex: Int? = null,
    /** 小のフォルダの長押し（セル・フォルダの絵・指）。null なら [onLongPress]。 */
    onFolderSlide: ((Rect, Rect, Offset) -> Unit)? = null,
    /** 小のフォルダの、フォルダ設定を開く（読み上げの操作。絵の場所を渡す）。 */
    onFolderSettings: ((Rect) -> Unit)? = null,
    /** フォルダの中の小さなアイコンを描かない（列が広がっている間の、元のフォルダ）。 */
    emptyFolder: Boolean = false,
    /** 指に付いて動いている（ドラッグ中の見た目）。大のフォルダは持ち上げたときの大きさのまま描き、外側の余白を取り直さない。 */
    floating: Boolean = false,
    /** 大のフォルダの前の板の区画の範囲（2×2 のセルの左上から。px）。 */
    onLargeFolderSlots: (Rect) -> Unit = {},
    /** 名前の濃さ（描く所で読む）。 */
    labelAlpha: (() -> Float)? = null,
) {
    val bounds = rememberBoundsRef()
    var pressed by remember { mutableStateOf(false) }
    if (item is FolderItem && item.large) {
        // 外側の余白はアイコンの格子にそろえる（左右はアイコンの縁、上下はアイコンの上と名前の下）。隣のフォルダ・アイコンとの
        // 間がアイコンどうしの間と同じになる（4dp だけで、並べると隙間がほぼ無かった。マスター指摘 2026-12-19）
        val inset = if (floating) PaddingValues(0.dp) else {
            val style = labelStyle(appearance, shadow = shadowLabel)
            val labelH = labelHeightFor(style)
            val iconSize = iconSizeFor(appearance, cellW, cellH, labelH)
            val block = if (appearance.showLabel) iconSize + Dimens.iconLabelGap + labelH else iconSize
            PaddingValues(
                horizontal = ((cellW - iconSize) / 2).coerceAtLeast(Spacing.xs),
                vertical = ((cellH - block) / 2).coerceAtLeast(Spacing.xs),
            )
        }
        Box(Modifier.fillMaxSize().benchmarkTag("largeFolder").graphicsLayer { alpha = if (hidden) 0f else 1f }) {
            LargeFolder(
                folder = item,
                state = state,
                spec = spec,
                inset = inset,
                iconLimit = Dimens.iconBase * (appearance.iconScale / 100f),
                mergeTarget = mergeTarget,
                onLaunch = onLaunchLeaf,
                onOpen = onTap,
                onLongPress = onLongPress,
                onLeafLongPress = onLeafLongPress ?: { _, b, p -> onLongPress(b, p) },
                hiddenLeafId = hiddenLeafId,
                dropIndex = dropIndex,
                onSlotArea = onLargeFolderSlots,
            )
        }
        return
    }
    if (item is WidgetItem) {
        val screen = LocalWindowInfo.current.containerSize
        val stackTarget = androidx.compose.animation.core.animateFloatAsState(
            if (mergeTarget) STACK_TARGET_SCALE else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackTarget",
        )
        val widgetBounds = rememberBoundsRef()
        Box(
            Modifier
                .fillMaxSize()
                .benchmarkTag(if (item.stack.isEmpty()) "widget" else "stack")
                .trackBounds(widgetBounds)
                .graphicsLayer {
                    alpha = if (hidden) 0f else 1f
                    // 同じ大きさのウィジェットを重ねて待ったら、スタックの台として少し沈む（置ける所を形で見せる）
                    val m = stackTarget.value
                    scaleX = m
                    scaleY = m
                    // 押したウィジェットは、ホームが奥へ下がる中で手前へ迫り、画面の真ん中へ寄る（アプリの画面へ変わっていく）
                    val l = launching()
                    if (l > 0f) {
                        val s = 1f + (LAUNCH_WIDGET_SCALE / LAUNCH_DEPTH_SCALE - 1f) * l
                        scaleX = s * m
                        scaleY = s * m
                        val at = widgetBounds.value.center
                        translationX = (screen.width / 2f - at.x) * LAUNCH_WIDGET_PULL * l
                        translationY = (screen.height / 2f - at.y) * LAUNCH_WIDGET_PULL * l
                    }
                },
        ) {
            WidgetStack(
                item, cellW * item.span.w, cellH * item.span.h,
                translucent = state.settings.widgetTranslucent && state.settings.translucency,
                opacityPercent = state.settings.widgetOpacity,
                fontName = state.settings.fontFamily?.takeIf { state.settings.widgetCustomFont },
                onLongPress = { member, b, p -> onWidgetLongPress(b, p, member) },
                onTap = onWidgetTap,
                editing = editing,
            )
        }
        return
    }
    val style = labelStyle(appearance, shadow = shadowLabel)
    val labelH = labelHeightFor(style)
    val iconSize = iconSizeFor(appearance, cellW, cellH, labelH)
    val labelColor = if (shadowLabel) jp.miyavi.android.kobitolauncher.core.designsystem.OnWallpaper else MaterialTheme.colorScheme.onSurface
    var image: androidx.compose.ui.graphics.ImageBitmap? = null
    var label = ""
    var badge = 0
    var dimmed = false
    var cover: (@Composable () -> Unit)? = null
    // フォルダになる・ほどける途中（アイコンとフォルダの間を行き来する）
    val fx = LocalFolderFx.current
    val birth = if (item is FolderItem) fx?.birthOf(item.id) else null
    val melt = if (item is LeafItem && !floating) fx?.meltOf(item.id)?.takeIf { !it.was.large } else null
    val gulp = if (item is FolderItem) fx?.gulpOf(item.id) else null
    when (item) {
        is LeafItem -> {
            val v = rememberLeafVisual(item, state, spec)
            image = v.image
            label = v.label
            badge = v.badge
            dimmed = v.disabled
            if (melt != null) cover = { FolderCover(melt.was, state, spec, iconSize, morph = { melt.progress.value }) }
        }
        is FolderItem -> {
            // 名前の無いフォルダも、大と同じく「名前なし」と出す（下が空に見えないように）
            label = item.name.ifEmpty { stringResource(R.string.folder_unnamed) }
            badge = FolderRules.badgeTotal(item) { state.badgeFor(it) }
            cover = { FolderCover(item, state, spec, iconSize, morph = birth?.let { b -> { b.value } }, contents = !emptyFolder) }
        }
        else -> Unit
    }
    // 小のフォルダは、セルではなくフォルダの絵の所から開き、そこへ戻る（開いた面がそのフォルダ自身に見えるように）
    val density = LocalDensity.current
    val slide = rememberUpdatedState(onFolderSlide)
    val settingsLabel = stringResource(R.string.folder_settings)
    val folderFace: (Rect) -> Rect = { cell ->
        with(density) {
            val icon = iconSize.toPx()
            val block = icon + if (appearance.showLabel) (Dimens.iconLabelGap + labelH).toPx() else 0f
            Rect(Offset(cell.left + (cell.width - icon) / 2f, cell.top + (cell.height - block) / 2f), Size(icon, icon))
        }
    }
    // 小のフォルダだけ、長押しと認めるまでを短くする（すぐ動かせばスワイプ、一瞬止めれば中のアプリが広がる）
    val config = LocalViewConfiguration.current
    val quick = remember(config) { object : androidx.compose.ui.platform.ViewConfiguration by config { override val longPressTimeoutMillis = FOLDER_PAD_WAIT_MS } }
    CompositionLocalProvider(LocalViewConfiguration provides if (item is FolderItem && onFolderSlide != null) quick else config) { ItemTile(
        image = image,
        label = label,
        iconSize = iconSize,
        style = style,
        showLabel = appearance.showLabel,
        labelColor = labelColor,
        shape = state.settings.iconShape,
        badge = badge,
        badgeStyle = state.settings.badgeStyle,
        dimmed = dimmed,
        mergeTarget = mergeTarget,
        pressed = pressed,
        cover = cover,
        labelAlpha = labelAlpha ?: birth?.let { b -> { b.value } } ?: melt?.let { m -> { 1f - m.progress.value } },
        bump = gulp?.let { g -> { g.value } },
        plate = if (spec.glass) IconPlate.Live else IconPlate.None,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = if (hidden) 0f else 1f
                translationY = -lift() * SWIPE_BOUNCE_HEIGHT.toPx()
            }
            .benchmarkTag(if (item is FolderItem) "folder" else "app")
            .trackBounds(bounds)
            .then(
                if (item is FolderItem && onFolderSettings != null) Modifier.semantics {
                    customActions = listOf(CustomAccessibilityAction(settingsLabel) { onFolderSettings(folderFace(bounds.value)); true })
                } else Modifier,
            )
            .pointerInput(item.id) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { bounds.value.let { b -> onTap(if (item is FolderItem) folderFace(b) else b) } },
                    onLongPress = { p ->
                        pressed = false
                        bounds.value.let { b -> if (item is FolderItem && slide.value != null) slide.value?.invoke(b, folderFace(b), b.topLeft + p) else onLongPress(b, b.topLeft + p) }
                    },
                )
            },
    ) }
}

/** ドック（FR-003・FR-038・FR-039）。背景のあり・なし、角丸・不透明度は個別の設定。種類と強さは共通の透過効果。 */
@Composable
private fun Dock(
    state: HomeUiState,
    layout: HomeLayout,
    spec: IconSpec,
    drag: DragController,
    flight: LaunchFlight,
    onGeometry: (Rect) -> Unit,
    onTap: (HomeItem, Rect) -> Unit,
    onLongPress: (Int, HomeItem, Rect, Offset) -> Unit,
    lift: (Long) -> Float = { 0f },
    /** 開いているフォルダ（元の場所には出さない）。 */
    openFolderId: Long? = null,
    onFolderSlide: (Int, FolderItem, Rect, Rect, Offset) -> Unit = { _, _, _, _, _ -> },
    onFolderSettings: (FolderItem, Rect) -> Unit = { _, _ -> },
) {
    val s = state.settings
    val shape = RoundedCornerShape(s.dockSurface.cornerDp.dp)
    // ドックの名前は出さない（固定。マスター指定 2026-12-18）
    // アイコンの大きさはホーム・ドック・アプリ一覧で共通。ドックの名前は出さない（マスター指定 2026-12-18）
    val appearance = s.home.copy(showLabel = false)
    val style = labelStyle(appearance, shadow = false)
    val labelH = labelHeightFor(style)
    val iconSize = Dimens.iconBase * (appearance.iconScale / 100f)
    val height = iconSize + Dimens.dockVerticalPadding * 2 + if (appearance.showLabel) labelH + Dimens.iconLabelGap else 0.dp
    // 背景のあり・なしを切り替えたら、ドックの土台を作り直す（透過効果の部品を外した後に、前の面が残って見えたことがある。
    // マスター指摘 2026-12-21。作り直せば前の部品の状態は残らない）
    androidx.compose.runtime.key(s.dockBackground) {
        Row(
            Modifier
                .padding(horizontal = Dimens.screenHorizontal)
                .fillMaxWidth()
                .height(height)
                .glassSurface(s.dockSpec(), shape)
                .onGloballyPositioned { onGeometry(it.boundsInRoot()) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val slotW = maxWidth / s.dockSize
                val slotPx = with(LocalDensity.current) { slotW.toPx() }
                val slotH = maxHeight
                val removed = rememberAnimationsRemoved()
                val motion = MaterialTheme.motionScheme
                val shift = drag.dockShift()
                layout.dock.take(s.dockSize).forEachIndexed { index, item ->
                    if (item != null) androidx.compose.runtime.key(item.id) {
                        // 入れ替わった相手は、新しい場所へばねで動く（ホームの格子と同じ。瞬間に入れ替わっていた。レビュー 2026-12-22）
                        // 運んでいる間も、入れ替わる相手は先にずれて見せる。持ち上げている本人は隠れているので、すぐ合わせる
                        val target = slotPx * (shift?.takeIf { it.first == item.id }?.second ?: index)
                        val x = remember { Animatable(target) }
                        LaunchedEffect(target) { if (removed || drag.item?.id == item.id) x.snapTo(target) else x.animateTo(target, motion.defaultSpatialSpec()) }
                        Box(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.size(slotW, slotH), contentAlignment = Alignment.Center) {
                            HomeItemView(
                                item = item,
                                state = state,
                                appearance = appearance,
                                shadowLabel = false,
                                spec = spec,
                                cellW = slotW,
                                cellH = slotH,
                                hidden = drag.item?.id == item.id || flight.itemId == item.id || openFolderId == item.id,
                                mergeTarget = drag.mergeTargetId() == item.id,
                                onTap = { onTap(item, it) },
                                onLongPress = { b, p -> onLongPress(index, item, b, p) },
                                onFolderSlide = (item as? FolderItem)?.let { f -> { b, face, p -> onFolderSlide(index, f, b, face, p) } },
                                onFolderSettings = (item as? FolderItem)?.let { f -> { face -> onFolderSettings(f, face) } },
                                lift = { lift(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 検索のピル（FR-035）。左にテーマの色の G（GoogleMark）。文字は置かない（マスター指定 2026-12-18）。
 * 面はドックと同じ（ドックの不透明度・共通の透過効果。見た目をそろえる。マスター指定 2026-12-18）。
 */
@Composable
private fun SearchPill(spec: SurfaceSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .fillMaxWidth()
            .height(Dimens.searchPillHeight)
            .glassSurface(spec, shape)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        // Pixel のホームと同じく、テーマの面の色に、テーマの色の G
        GoogleMark(SEARCH_MARK_SIZE, contentDescription = stringResource(R.string.search_cd), surface = spec.effectiveColor())
    }
}

@Composable
private fun DefaultHomeBanner(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val spec = menuSpec()
    val band = jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand()
    Row(
        Modifier
            .padding(horizontal = Dimens.screenHorizontal, vertical = Spacing.s)
            .fillMaxWidth()
            .glassPanel(spec, shape, band)
            .padding(start = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk(spec, band) {
            Text(stringResource(R.string.default_home_title), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            jp.miyavi.android.kobitolauncher.core.designsystem.GlassTextButton(stringResource(R.string.default_home_action), onClick)
        }
    }
}

/** ドラッグ中の項目。位置と大きさは graphicsLayer / offset のラムダで読む（AGENTS.md 2.8）。 */
@Composable
private fun DraggedItem(item: HomeItem, state: HomeUiState, spec: IconSpec, drag: DragController) {
    // ウィジェットの絵は長押しの間に作っておく（動かし始めた瞬間に運べるように。元のページが画面から外れても残る）
    val snapshot by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, item.id) {
        if (item is WidgetItem) value = WidgetSnapshots[item.id]?.let { runCatching { it.toImageBitmap() }.getOrNull() }
    }
    // ウィジェットは長押しの間（メニューが出ている間）は浮かせない
    if (item is WidgetItem && drag.pending) return
    val density = LocalDensity.current
    val w = with(density) { drag.visualSize.width.toDp() }
    val h = with(density) { drag.visualSize.height.toDp() }
    Box(
        Modifier
            .offset { IntOffset(drag.offset.value.x.roundToInt(), drag.offset.value.y.roundToInt()) }
            .size(w, h)
            .graphicsLayer { drag.scale.value.coerceAtLeast(0f).let { scaleX = it; scaleY = it }; alpha = drag.alpha.value },
        contentAlignment = Alignment.Center,
    ) {
        if (item is WidgetItem) {
            // 置いてあったときの描画をそのまま運ぶ（同じウィジェットのビューは 2 つ作れないので、最後に描いた絵）。絵が無ければ板
            val image = snapshot
            if (image != null) {
                Box(Modifier.fillMaxSize().drawBehind { val pad = Spacing.xs.toPx(); drawImage(image, topLeft = Offset(-pad, -pad)) })
            } else {
                Box(Modifier.fillMaxSize().padding(Spacing.xs).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), RoundedCornerShape(24.dp)))
            }
        } else {
            HomeItemView(
                item = item,
                state = state,
                appearance = state.settings.home.copy(showLabel = true),
                shadowLabel = true,
                spec = spec,
                cellW = w,
                cellH = h,
                hidden = false,
                mergeTarget = false,
                onTap = {},
                onLongPress = { _, _ -> },
                floating = true,
                labelAlpha = { drag.label.value },
            )
        }
    }
}

@Composable
private fun MenuOverlay(
    onBubble: (AppEntry) -> Unit,
    onSplit: (AppEntry) -> Unit,
    request: MenuRequest,
    visible: androidx.compose.animation.core.MutableTransitionState<Boolean>,
    state: HomeUiState,
    iconSpec: IconSpec,
    actions: LauncherActions,
    onDismiss: () -> Unit,
    onLockSet: (Boolean) -> Unit,
    onWidgets: () -> Unit,
    onPickWallpaper: () -> Unit,
    onWidgetSettings: (WidgetItem) -> Unit,
    onEditStack: (WidgetItem, Rect) -> Unit,
    onResize: (WidgetItem) -> Unit,
    onShortcutDrag: (android.content.pm.ShortcutInfo, Rect, Offset) -> Unit,
    onShortcutAdd: (android.content.pm.ShortcutInfo) -> Unit,
    onFolderRename: (Long, String) -> Unit,
    onAppSettings: (AppEntry) -> Unit,
    onRemove: (HomeItem, DragOrigin) -> Unit,
    onFolderSize: (Long, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val locked = state.settings.layoutLocked
    when (request) {
        is MenuRequest.Item if request.item is FolderItem -> {
            // フォルダの長押し: 名前の変更と大きさ（小・大）だけ。ランチャーの設定はホームの長押しの「ホーム設定」から（マスター指定 2026-12-19）
            val live = GridPlacement.findItem(state.layout, request.item.id) as? FolderItem ?: request.item
            val inDock = request.origin is DragOrigin.Dock
            val canGrow = remember(state.layout, state.settings.columns, state.settings.rows, live.id) {
                FolderRules.resize(state.layout, live.id, true, state.settings.columns, state.settings.rows) != null
            }
            GlassMenu(
                anchor = request.anchor,
                visible = visible,
                onDismiss = onDismiss,
                actions = emptyList(),
                header = {
                    FolderMenuCards(
                        name = live.name,
                        large = live.large,
                        showSize = !inDock && LayoutLock.allows(locked, LayoutLock.Action.Resize),
                        canGrow = canGrow,
                        onRename = { onFolderRename(live.id, it) },
                        onSize = { onFolderSize(live.id, it) },
                    )
                },
            )
        }
        is MenuRequest.Item -> {
            val entry = request.entry
            val shortcuts by produceState(emptyList<android.content.pm.ShortcutInfo>(), entry) {
                if (entry != null) value = withContext(Dispatchers.IO) { context.launcherApp.shortcuts.forActivity(entry.component) }
            }
            // アプリの長押し（案 B の上下を入れ替えた形。マスター指定 2026-12-23）: 上から、アプリの操作の「アプリ設定」と「削除」の
            // つながったボタン、ショートカット、開き方の「バブル」と「画面分割」のつながったボタン。スワイプ・名前・表示・アプリ情報はアプリ設定のシートにまとめる。
            // 「削除」はホームから外す（上端の × へのドラッグと同じ。ドラッグで外せることに気づきにくいので戻した）
            val list = emptyList<MenuAction>()
            // バブルと画面分割は「開き方」の 1 組（マスター指定 2027-01-02）。ホームでもアプリ一覧でも同じ
            val windows = buildList {
                if (entry != null && entry.opensInWindow(context.packageName)) {
                    add(MenuAction(R.drawable.ic_huge_layers, stringResource(R.string.menu_bubble)) { onDismiss(); onBubble(entry) })
                    add(MenuAction(R.drawable.ic_huge_layout_row, stringResource(R.string.menu_split)) { onDismiss(); onSplit(entry) })
                }
            }
            val appActions = buildList {
                if (entry != null) {
                    add(MenuAction(R.drawable.ic_huge_settings, stringResource(R.string.menu_app_settings)) { onDismiss(); onAppSettings(entry) })
                }
                val onHome = request.origin is DragOrigin.Page || request.origin is DragOrigin.Dock || request.origin is DragOrigin.Folder
                if (onHome && LayoutLock.allows(locked, LayoutLock.Action.Remove)) {
                    add(
                        MenuAction(R.drawable.ic_huge_close, stringResource(R.string.menu_remove), shortLabel = stringResource(R.string.menu_remove_short)) {
                            onDismiss(); onRemove(request.item, request.origin)
                        },
                    )
                }
            }
            GlassMenu(
                anchor = request.anchor,
                visible = visible,
                onDismiss = onDismiss,
                actions = list,
                appActions = appActions,
                windowActions = windows,
                shortcuts = shortcuts,
                shortcutSpec = iconSpec.copy(shape = jp.miyavi.android.kobitolauncher.core.model.IconShape.Circle, themed = false, glass = false, aiEra = false),
                onShortcut = { info, bounds -> onDismiss(); actions.startShortcut(info.`package`, info.id, bounds) },
                onShortcutLongPress = onShortcutDrag,
                onShortcutAdd = if (LayoutLock.allows(locked, LayoutLock.Action.Remove)) ({ info -> onDismiss(); onShortcutAdd(info) }) else null,
            )
        }
        is MenuRequest.Home -> {
            // タイルと帯（案 A。マスター選択 2026-12-19）。壁紙はランチャーで選ぶ（透過効果が壁紙まで届く）、端末のスタイルは色・ロック画面・時計
            GlassMenu(
                anchor = request.anchor, visible = visible, onDismiss = onDismiss, actions = emptyList(),
                header = {
                    HomeMenuCards(
                        locked = locked,
                        canAddWidgets = LayoutLock.allows(locked, LayoutLock.Action.Add),
                        onWidgets = onWidgets,
                        onWallpaper = onPickWallpaper,
                        onStyle = remember { context.styleIntent() }?.let { intent ->
                            {
                                onDismiss()
                                runCatching { context.startActivity(intent) }
                            }
                        },
                        onSettings = { onDismiss(); actions.openSettings() },
                        onLock = { onLockSet(it) },
                    )
                },
            )
        }
        is MenuRequest.Widget -> {
            // ウィジェット側の設定画面（configure を持つものだけ。Pixel のランチャーと同じくランチャーの長押しから開く）
            // 設定と「スタックから外す」は、スタックの中で見えていたウィジェットに
            val configurable = remember(request.member.appWidgetId) { context.launcherApp.widgets.info(request.member.appWidgetId)?.configure != null }
            val list = buildList {
                if (configurable) add(MenuAction(R.drawable.ic_huge_settings, stringResource(R.string.menu_widget_settings)) { onWidgetSettings(request.member) })
                if (LayoutLock.allows(locked, LayoutLock.Action.Resize)) add(MenuAction(R.drawable.ic_huge_resize, stringResource(R.string.menu_resize)) { onResize(request.item) })
                // 外す（上端の × へのドラッグと同じ。アイコンにそろえた。マスター指定 2026-12-23）。スタックは丸ごとなので、そう分かる名前にする
                if (LayoutLock.allows(locked, LayoutLock.Action.Remove)) {
                    add(MenuAction(R.drawable.ic_huge_close, stringResource(if (request.item.stack.isEmpty()) R.string.menu_remove_short else R.string.menu_remove_stack)) {
                        onDismiss(); onRemove(request.item, request.origin)
                    })
                }
            }
            // スタックだけ、一番上にバブルと同じピルで「スタックを編集」（マスター指定 2026-12-20）
            val quick = buildList {
                if (request.item.stack.isNotEmpty() && LayoutLock.allows(locked, LayoutLock.Action.Move)) {
                    add(MenuAction(R.drawable.ic_huge_layers, stringResource(R.string.menu_edit_stack)) { onEditStack(request.item, request.anchor) })
                }
            }
            GlassMenu(anchor = request.anchor, visible = visible, onDismiss = onDismiss, actions = list, quickActions = quick, quickActionsOnTop = true)
        }
    }
}

/**
 * ウィジェットの大きさを変える枠（FR-021）。取っ手を引くとセルの単位で変わり、変わるたびに目盛りの触感。
 * 離したときに 1 回だけ確定する。
 */
@Composable
private fun ResizeFrame(
    item: WidgetItem,
    geometry: HomeGeometry,
    pageItems: List<HomeItem>,
    minSpan: Span,
    onCommit: (Cell, Span) -> Unit,
    onExit: () -> Unit,
) {
    val haptics = LocalLauncherHaptics.current
    var cell by remember(item.id, item.cell) { mutableStateOf(item.cell) }
    var span by remember(item.id, item.span) { mutableStateOf(item.span) }
    val density = LocalDensity.current
    val cw = geometry.cellSize.width
    val ch = geometry.cellSize.height
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onExit() } }) {
        // 枠はセルからセルへばねで伸び縮みする（目盛りの触感と一緒に、セルの単位で吸い付いて見える。飛んで見えた。レビュー 2026-12-22）
        val goal = Rect(geometry.cellTopLeft(cell), Size(cw * span.w, ch * span.h))
        val removed = rememberAnimationsRemoved()
        val motion = MaterialTheme.motionScheme
        val frame = remember(item.id) { Animatable(goal, Rect.VectorConverter) }
        LaunchedEffect(goal) { if (removed) frame.snapTo(goal) else frame.animateTo(goal, motion.fastSpatialSpec()) }
        // つまみは枠の縁の上（半分外へ出る。縁を触るので。マスター指摘 2026-12-20）。指を拾えるよう、全体をつまみの半分だけ外へ広げる
        val reach = Dimens.minTouchTarget / 2 - Spacing.xxs
        Box(
            Modifier
                // 画面の幅いっぱいのウィジェットでは、広げた分が画面からはみ出す。縮めずに左上から置く（縮んで右と下の縁がずれた。マスター指摘 2026-12-20）
                .layout { measurable, constraints ->
                    val r = frame.value
                    val out = reach.toPx()
                    val placeable = measurable.measure(
                        androidx.compose.ui.unit.Constraints.fixed(
                            (r.width + out * 2).roundToInt().coerceAtLeast(1), (r.height + out * 2).roundToInt().coerceAtLeast(1),
                        ),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place((r.left - out).roundToInt(), (r.top - out).roundToInt()) }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(Dimens.minTouchTarget / 2)
                    .background(colors.primary.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                    // 縁を線で見せる（つまみが縁の上にあると分かる。マスター指摘 2026-12-20）
                    .border(Dimens.resizeFrameStroke, colors.primary, RoundedCornerShape(24.dp)),
            )
            listOf(Alignment.CenterStart, Alignment.CenterEnd, Alignment.TopCenter, Alignment.BottomCenter).forEach { edge ->
                Box(
                    Modifier
                        .align(edge)
                        .size(Dimens.minTouchTarget)
                        .pointerInput(edge, item.id) {
                            var acc = Offset.Zero
                            var startCell = cell
                            var startSpan = span
                            detectDragGestures(
                                onDragStart = { acc = Offset.Zero; startCell = cell; startSpan = span },
                                onDrag = { change, delta ->
                                    change.consume()
                                    acc += delta
                                    val dx = (acc.x / cw).roundToInt()
                                    val dy = (acc.y / ch).roundToInt()
                                    var nc = startCell
                                    var ns = startSpan
                                    when (edge) {
                                        // 下限が上限を超えるとき（格子を減らした・別の端末から戻した）は、その辺は動かさない
                                        // （coerceIn の範囲が逆転して落ちていた。コードレビュー 2026-12-19）
                                        Alignment.CenterEnd -> ns = ns.copy(w = (startSpan.w + dx).coerceWithin(minSpan.w, geometry.cols - startCell.x, startSpan.w))
                                        Alignment.CenterStart -> {
                                            val w = (startSpan.w - dx).coerceWithin(minSpan.w, startCell.x + startSpan.w, startSpan.w)
                                            nc = nc.copy(x = startCell.x + startSpan.w - w); ns = ns.copy(w = w)
                                        }
                                        Alignment.BottomCenter -> ns = ns.copy(h = (startSpan.h + dy).coerceWithin(minSpan.h, geometry.rows - startCell.y, startSpan.h))
                                        else -> {
                                            val h = (startSpan.h - dy).coerceWithin(minSpan.h, startCell.y + startSpan.h, startSpan.h)
                                            nc = nc.copy(y = startCell.y + startSpan.h - h); ns = ns.copy(h = h)
                                        }
                                    }
                                    if ((ns != span || nc != cell) && GridPlacement.canPlace(pageItems, nc, ns, geometry.cols, geometry.rows, ignoreId = item.id)) {
                                        cell = nc; span = ns
                                        haptics.detent()
                                    }
                                },
                                onDragEnd = { onCommit(cell, span) },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(Dimens.resizeHandle).background(colors.primary, CircleShape))
                }
            }
        }
    }
}

/** [min]〜[max] に収める。範囲が成り立たなければ（下限が上限より大きい）今の値 [current] のまま。 */
internal fun Int.coerceWithin(min: Int, max: Int, current: Int): Int = if (min > max) current else coerceIn(min, max)

/** 指を離すまで、この指の動きを全部こちらで取る（子に渡さない）。 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.consumeUntilUp(id: androidx.compose.ui.input.pointer.PointerId) {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: return
        change.consume()
        if (!change.pressed) return
    }
}


private fun Modifier.benchmarkTag(name: String): Modifier =
    if (MEASURING) semantics { testTag = name } else this

/** 計測・プロファイルの生成のためのビルドか（目印を付ける。通常のリリースでは付けない）。 */
private val MEASURING = BuildConfig.BUILD_TYPE == "benchmarkRelease" || BuildConfig.BUILD_TYPE == "nonMinifiedRelease"

/** これより明るい背景の上では、ステータスバーの印を濃くする。 */
private const val LIGHT_BACK = 0.4f

/** フォルダの列のアイコンの大きさ（設定のアイコンの大きさを掛ける）。 */
internal val SLIDE_ICON = 52.dp

/** その高さの後ろに見える壁紙の色（[dim] の暗さ込み）。[bands] があればその帯、無ければ壁紙の主な色。どちらも無ければ null。 */
@Composable
private fun rememberWallpaperTone(
    state: HomeUiState, bands: jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands?, screen: androidx.compose.ui.unit.IntSize, dim: Float,
): jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone? {
    val scrim = MaterialTheme.colorScheme.scrim
    val image = state.wallpaperImage
    return remember(bands, state.wallpaperLook, dim, scrim, screen, image?.width, image?.height) {
        val flat = state.wallpaperLook?.primary?.let { androidx.compose.ui.graphics.Color(it) }
        if (bands == null && flat == null) null
        else object : jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone {
            // 壁紙の上下が切れている分だけ、見えている高さを読み替える
            private val r = image?.let { wallpaperRect(it.width, it.height, Size(screen.width.toFloat(), screen.height.toFloat()), 0f) }
            private fun high(v: Float) = if (r == null || r.top >= -1f) v else ((v * screen.height - r.top) / r.height).coerceIn(0f, 1f)
            private fun dimmed(c: androidx.compose.ui.graphics.Color) = if (dim > 0f) scrim.copy(alpha = dim).compositeOver(c) else c
            override fun at(top: Float, bottom: Float) = dimmed(bands?.average(high(top), high(bottom)) ?: flat!!)
            override fun across(top: Float, bottom: Float) = bands?.across(high(top), high(bottom))?.map(::dimmed) ?: listOf(dimmed(flat!!))
        }
    }
}

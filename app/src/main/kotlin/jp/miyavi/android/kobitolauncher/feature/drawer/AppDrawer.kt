package jp.miyavi.android.kobitolauncher.feature.drawer

import jp.miyavi.android.kobitolauncher.core.designsystem.LabelShadow
import jp.miyavi.android.kobitolauncher.core.designsystem.glassLiftOnly
import jp.miyavi.android.kobitolauncher.core.designsystem.outerShadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.effectiveColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.searchBarColor
import jp.miyavi.android.kobitolauncher.core.designsystem.OnWallpaper
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import jp.miyavi.android.kobitolauncher.core.model.SurfaceKind
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAWER_CORNER
import jp.miyavi.android.kobitolauncher.core.designsystem.GoogleMark
import jp.miyavi.android.kobitolauncher.core.designsystem.SEARCH_MARK_SIZE
import jp.miyavi.android.kobitolauncher.core.designsystem.toDrawerSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.withCommon
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberBoundsRef
import jp.miyavi.android.kobitolauncher.core.designsystem.trackBounds
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAWER_LABEL_SHADOW_BELOW
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.SHEET_OPEN_THRESHOLD
import jp.miyavi.android.kobitolauncher.core.designsystem.beside
import jp.miyavi.android.kobitolauncher.core.designsystem.paneBorder
import jp.miyavi.android.kobitolauncher.core.designsystem.restingSheet
import jp.miyavi.android.kobitolauncher.core.designsystem.restsIn
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAWER_OPACITY
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import jp.miyavi.android.kobitolauncher.feature.home.HomeUiState
import jp.miyavi.android.kobitolauncher.feature.home.PinGeometry
import jp.miyavi.android.kobitolauncher.core.apps.DrawerPins
import jp.miyavi.android.kobitolauncher.feature.home.ItemTile
import jp.miyavi.android.kobitolauncher.feature.home.componentKey
import jp.miyavi.android.kobitolauncher.feature.home.iconSizeFor
import jp.miyavi.android.kobitolauncher.feature.home.labelHeightFor
import jp.miyavi.android.kobitolauncher.feature.home.labelStyle
import jp.miyavi.android.kobitolauncher.feature.home.rememberAppIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * アプリ一覧のシートの開き具合（0 = 閉、1 = 開。FR-042、AGENTS.md 2.8）。
 * 指で動かす間は snapTo で指に付け、離したら速さを引き継いだばねで止める。動いている途中でつかめる。
 */
@Stable
class DrawerController(
    private val scope: CoroutineScope,
    private val haptics: () -> LauncherHaptics,
    private val animationsRemoved: () -> Boolean,
) {
    val progress = Animatable(0f)
    var heightPx = 1f
    var focusSearch by mutableStateOf(false)
    private var dragging = false
    private var dragValue = 0f
    /** 開くか戻るかの境。つかんだときに決める。 */
    private var border = SHEET_OPEN_THRESHOLD
    private var openSide = false

    val isOpenOrOpening: Boolean get() = progress.targetValue > 0f || progress.value > 0f

    /** 離した後、閉じきるまでの途中か。この間も、ホームは次のスワイプを受ける。 */
    val isClosing: Boolean get() = !dragging && progress.value > 0f && progress.targetValue <= 0f

    /** [deltaPx] は開く向きが正。 */
    fun dragBy(deltaPx: Float) {
        if (!dragging) {
            dragging = true
            dragValue = progress.value
            border = paneBorder(dragValue, opened = progress.targetValue >= SHEET_OPEN_THRESHOLD)
            openSide = dragValue >= border
        }
        dragValue = (dragValue + deltaPx / heightPx).coerceIn(0f, 1f)
        val v = dragValue
        scope.launch { progress.snapTo(v) }
        val side = v >= border
        if (side != openSide) {
            openSide = side
            haptics().threshold()
        }
    }

    /** 離した。[velocityPx] は開く向きが正（px/秒）。 */
    fun settle(velocityPx: Float, flingPx: Float) {
        val current = if (dragging) dragValue else progress.value
        if (!dragging) border = paneBorder(current, opened = progress.targetValue >= SHEET_OPEN_THRESHOLD)
        dragging = false
        val open = when {
            velocityPx > flingPx -> true
            velocityPx < -flingPx -> false
            else -> current >= border
        }
        if (open != openSide) {
            // 素早く払ったときは離した瞬間に鳴らす（AGENTS.md 2.11）
            openSide = open
            haptics().threshold()
        }
        animate(if (open) 1f else 0f, velocityPx / heightPx)
    }

    /** 開ききったまま指が離れた（一覧の中で下げてから戻したとき）。次に引くときは、そこから測り直す。 */
    fun letGo() { dragging = false }

    fun open(focus: Boolean = false) {
        focusSearch = focus
        openSide = true
        dragging = false
        animate(1f, 0f)
    }

    fun close() {
        openSide = false
        dragging = false
        focusSearch = false
        animate(0f, 0f)
    }

    fun snapTo(value: Float) {
        scope.launch { progress.snapTo(value) }
    }

    private fun animate(target: Float, velocity: Float) {
        scope.launch {
            if (animationsRemoved()) progress.snapTo(target)
            else progress.animateTo(target, LargeMotionScheme.defaultSpatialSpec(), initialVelocity = velocity)
        }
    }
}

/**
 * アプリ一覧（US1）。持ち手・検索欄・50 音順の格子・スクロールバー。面はドックとは別の個別の設定（FR-039）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AppDrawerSheet(
    state: HomeUiState,
    drawer: DrawerController,
    iconSpec: IconSpec,
    flingPx: Float,
    onLaunch: (AppEntry, Rect) -> Unit,
    /** 長押し。ピン留めのアプリを検索していないときに持ち上げたら、並び替えに使うピン留めの段も渡す。 */
    onLongPress: (AppEntry, Rect, Offset, PinGeometry?) -> Unit,
    onWebSearch: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    /** 後ろを暗くする濃さ（開ききったとき）と、折り目のある側（-1 は左、1 は右、0 は無し）。 */
    dim: Float = 0f,
    crease: Int = 0,
    /** ピン留めを並び替えている間、持ち上げているアプリ（一覧では見せない）。 */
    liftedKey: String? = null,
    /** ピン留めを並び替えている間の置き先（持ち上げたアプリと段の中の位置）。ほかのピン留めが場所を空ける。 */
    pinMove: Pair<String, Int>? = null,
    /** ピン留めを外して、50 音順の場所に現れるところのアプリ（段で消えた後）。現れ終わったら [onArrived]。 */
    arrivingKey: String? = null,
    onArrived: () -> Unit = {},
    /** 見えている（開いている・開きかけ）か。閉じている間も組んだまま画面の下に置くので、透過効果の面はこの間だけ作る。 */
    active: Boolean = true,
    /** スクロールバーを始まりの側の端に出す（広い画面で、折り目の側に出さない）。 */
    scrollerAtStart: Boolean = false,
    /** 横に並べる数。 */
    columns: Int = state.settings.columns,
    /** 開ききったときの、シートの上端（広い画面の卓上の形では、画面の途中から始まる）。 */
    restTop: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val settings = state.settings
    var query by remember { mutableStateOf("") }
    val gridState = rememberLazyGridState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    // 検索中に長押ししたら、キーボードを先に閉じる（上に出すメニューが隠れないように。打った文字と結果は残す）
    val lift = { entry: AppEntry, bounds: Rect, pointer: Offset, pins: PinGeometry? ->
        focusManager.clearFocus()
        keyboard?.hide()
        onLongPress(entry, bounds, pointer, pins)
    }

    androidx.compose.runtime.DisposableEffect(drawer) {
        onDispose {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    LaunchedEffect(drawer) {
        snapshotFlow { drawer.focusSearch && drawer.progress.value > 0.6f }.collect { want ->
            if (want) {
                runCatching { focus.requestFocus() }
                keyboard?.show()
                drawer.focusSearch = false
            }
        }
    }

    // 閉じ始めたら（ホームのジェスチャー・「戻る」・下へ引く）、検索欄のフォーカスと入力を消す（Pixel と同じ。次に開いたときは空から）
    LaunchedEffect(drawer) {
        // 最初の値は飛ばす（閉じたまま先に組んだときに、ほかの入力欄のフォーカスを奪わない）
        snapshotFlow { drawer.progress.targetValue == 0f }.drop(1).collect { closing ->
            if (closing) {
                focusManager.clearFocus()
                keyboard?.hide()
                query = ""
            }
        }
    }
    // ピン留めを外したアプリは、段から外れた並びになってから、小さい所からばねで弾んで現れる（ワープ。マスター指定 2026-12-22）。
    // 画面の外の場所でも同じだけ進めて終える（後でスクロールしたときに急に現れないように）
    val arrival = remember(arrivingKey) { Animatable(0f) }
    val pinnedNow by rememberUpdatedState(state.pinnedApps)
    val arrivalSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(arrivingKey) {
        if (arrivingKey == null) return@LaunchedEffect
        withTimeoutOrNull(ARRIVAL_WAIT_MS) { snapshotFlow { pinnedNow }.first { arrivingKey !in it } }
        arrival.animateTo(1f, arrivalSpec)
        onArrived()
    }
    // 閉じきったら一番上へ戻す（次に開いたときは先頭から。組み直していたときと同じ）
    LaunchedEffect(drawer, active) {
        if (!active) gridState.scrollToItem(0)
    }
    // キーボードを閉じたら検索欄のフォーカスも外す（フォーカスが残ると入力欄が「戻る」を取り続け、
    // 入力中にホームへ戻れなかった。マスター指摘 2026-12-20）
    val imeVisible = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (!active) imeWasVisible = false
        else if (imeVisible) imeWasVisible = true
        else if (imeWasVisible) {
            imeWasVisible = false
            focusManager.clearFocus()
        }
    }

    val results = remember(query, state.allApps, state.hidden) {
        SearchMatcher.search(state.allApps, query, { it.searchKey }, { it.componentKey() in state.hidden })
    }
    val nested = remember(drawer, flingPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0 && drawer.progress.value < 1f) {
                    drawer.dragBy(-available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0) {
                    drawer.dragBy(-available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drawer.progress.value < 1f) {
                    drawer.settle(-available.y, flingPx)
                    return available
                }
                drawer.letGo()
                return Velocity.Zero
            }
        }
    }
    // 面に色味を塗らない（DRAWER_OPACITY）ので、名前は常に影で読ませる。透過効果を切っていれば面をベタ塗りするので影は要らない
    val plain = jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass.current.plain
    val shadowLabels = !plain && DRAWER_OPACITY < DRAWER_LABEL_SHADOW_BELOW
    val ink = drawerInk()

    // 面の透過効果は中身と別の層に置く（スクロールのたびに透過効果を描き直さない）。
    // ランチャーで選んだ壁紙を描けていないときは面を描かず、後ろの壁紙を開く割合で OS がぼかす（WindowBehindBlur）。
    // ぼかしのときは後ろの壁紙がもうぼけている（WallpaperDepthLayer）ので、面では何もしない
    val surface = settings.drawerSurface.withCommon(settings.glassKind, settings.commonStrength)
    if (!active) {
        // 閉じている間は面を作らない（透過効果に、見えない間の仕事をさせない）
    } else if (plain) {
        // 透過効果を切っているときは、Android 標準の透けない面（マスター指定 2026-12-21）
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = DRAWER_CORNER, topEnd = DRAWER_CORNER)))
    } else if (state.wallpaperImage != null && surface.kind != SurfaceKind.Blur) {
        Box(modifier.fillMaxSize().glassSurface(surface.toDrawerSpec(), RoundedCornerShape(topStart = DRAWER_CORNER, topEnd = DRAWER_CORNER)))
    }
    // 名前を読ませるための暗さ。ガラスの面は壁紙を描き直すので、その上に重ねる。シートと一緒に動かさず、面の高さいっぱいを開く割合で暗くする
    if (active && dim > 0f) {
        val scrim = MaterialTheme.colorScheme.scrim
        val fade = with(LocalDensity.current) { DIM_CREASE_FADE.toPx() }
        Box(
            modifier.fillMaxSize().drawBehind {
                val p = drawer.progress.value.coerceIn(0f, 1f)
                val above = (1f - p) * drawer.heightPx
                val c = scrim.copy(alpha = dim * p)
                val top = androidx.compose.ui.geometry.Offset(0f, -above)
                // 折り目の側は、まっすぐな線を出さずに晴らす
                if (crease == 0) drawRect(c, top, size)
                else drawRect(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        0f to Color.Transparent, 1f to c,
                        startX = if (crease < 0) 0f else size.width, endX = if (crease < 0) fade else size.width - fade,
                    ),
                    top, size,
                )
            },
        )
    }
    val spot = remember { jp.miyavi.android.kobitolauncher.core.designsystem.RestingSpot() }
    val restTopPx = with(androidx.compose.ui.platform.LocalDensity.current) { restTop.toPx() }
    Column(
        modifier
            .restingSheet(spot)
            .fillMaxSize()
            // ピン留めを並び替える間は置き場のためにステータスバーを隠すが、その間も高さは変えない（隠れた分だけ一覧がせり上がり、
            // 持ち上げた指とずれていた。ホームと同じ。マスター指摘 2026-12-22）
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBarsIgnoringVisibility),
    ) {
        // 面に色を塗らないので、中身は壁紙の上の文字（白＋影）として描く（マスター指摘 2026-12-18: 黒文字で見えない）
        CompositionLocalProvider(LocalContentColor provides ink) {
            // 持ち手と検索欄: ここを引いても開閉できる
            Column(
                Modifier.fillMaxWidth().pointerInput(drawer, flingPx) {
                    val speed = jp.miyavi.android.kobitolauncher.core.designsystem.FlingSpeed()
                    // 速さは動いた量の積み上げで測る。つかんだ持ち手そのものが動くので、その中の位置で測ると逆向きの速さになり、
                    // 素早く下へ払うと閉じずに開き直していた（2026-12-27）
                    var moved = 0f
                    detectVerticalDragGestures(
                        onDragStart = { speed.reset(); moved = 0f },
                        onVerticalDrag = { change, dy ->
                            moved += dy
                            speed.add(change.uptimeMillis, Offset(0f, moved))
                            drawer.dragBy(-dy)
                            change.consume()
                        },
                        onDragEnd = { drawer.settle(-speed.releasedAt(android.os.SystemClock.uptimeMillis()).y, flingPx) },
                        onDragCancel = { drawer.settle(0f, flingPx) },
                    )
                },
            ) {
                BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally), color = ink.copy(alpha = 0.7f))
                SearchField(
                    query = query,
                    onQuery = { query = it },
                    focus = focus,
                    onSubmit = {
                        results.firstOrNull()?.let { onLaunch(it, Rect.Zero) } ?: if (query.isNotBlank()) onWebSearch?.invoke(query) else Unit
                    },
                    modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.s).restsIn(spot, restTopPx),
                    googleMark = true,
                    // アプリ一覧は面に色を塗らない（壁紙の上に直接載る）。ライトの薄い暗さだけが重なる
                    under = MaterialTheme.colorScheme.scrim.copy(alpha = dim),
                    spot = spot,
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val cellW = maxWidth / columns
                val style = labelStyle(settings.home, shadow = shadowLabels)
                val labelH = labelHeightFor(style)
                val cellH = Dimens.iconBase * (settings.home.iconScale / 100f) + labelH + Dimens.drawerCellPadding
                val iconSize = iconSizeFor(settings.home, cellW, cellH, labelH)
                val browsing = query.isBlank()
                val pinnedCount = if (browsing) state.pinnedApps.size else 0
                val showing = if (!browsing) results else if (pinMove == null) state.drawerApps else remember(state.drawerApps, state.pinnedApps, pinMove) {
                    // 並び替え中: 持ち上げたアプリを置き先へ動かして見せる（ほかのピン留めがばねでずれる）
                    val order = DrawerPins.moved(state.pinnedApps, pinMove.first, pinMove.second)
                    val byKey = state.drawerApps.take(pinnedCount).associateBy { it.componentKey() }
                    order.mapNotNull { byKey[it] } + state.drawerApps.drop(pinnedCount)
                }
                // 並び替えの間は、スクロールの位置を先頭のアイテムの key ではなく位置で保つ。先頭のピン留めが動くと、一覧がそれを
                // 追いかけてスクロールし、持ち上げた指とずれていた（マスター指摘 2026-12-22）
                // （並びが変わった回の配置の前に走る SideEffect で、その時の位置を頼む）
                // ピン留めを外した・足したときも同じ（先頭のアプリが後ろへ移ると、それを追って一覧が飛ぶ）
                val lastMove = remember { arrayOf<Any?>(pinMove, state.pinnedApps) }
                androidx.compose.runtime.SideEffect {
                    if (pinMove != lastMove[0] || state.pinnedApps != lastMove[1]) {
                        gridState.requestScrollToItem(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
                        lastMove[0] = pinMove
                        lastMove[1] = state.pinnedApps
                    }
                }
                val tray = rememberTrayForm(pinnedCount, columns)
                val placement = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                val pinnedRows = (pinnedCount + columns - 1) / columns
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(nested)
                        .imePadding()
                        // 上端を検索欄の下で柔らかく消す（一直線に切ると、スクロールしたアイコンの頭が途切れて見えた。Pixel と同じ。マスター指摘 2026-12-20）
                        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val mask = androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black), endY = DRAWER_TOP_FADE.toPx(),
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                            }
                        }
                        // ピン留めの棚（上端の消え方の中に描く）
                        .pinnedTray(gridState, pinnedCount, columns, tray, start = if (scrollerAtStart) Dimens.fastScrollerWidth else Spacing.s, top = DRAWER_TOP_FADE),
                    // 止まっているときは 1 行目が薄くならないよう、消える幅だけ上を空ける
                    contentPadding = PaddingValues(start = if (scrollerAtStart) Dimens.fastScrollerWidth else Spacing.s, top = DRAWER_TOP_FADE, end = if (scrollerAtStart) Spacing.s else Dimens.fastScrollerWidth, bottom = Spacing.xxl),
                ) {
                    if (pinnedCount > 0) {
                        // ピン留めの段（並び替えるとばねでずれる）。段の下で改行して、50 音順と分ける
                        items(showing.subList(0, pinnedCount), key = { it.componentKey() }) { entry ->
                            val key = entry.componentKey()
                            DrawerTile(
                                entry, state, iconSpec, iconSize, style, cellH, onLaunch,
                                onLongPress = { e, bounds, pointer ->
                                    val from = state.pinnedApps.indexOf(key)
                                    lift(e, bounds, pointer, if (from < 0) null else PinGeometry(key, from, pinnedCount, columns, bounds))
                                },
                                pinned = true,
                                lifted = key == liftedKey || key == arrivingKey,
                                modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = placement, fadeOutSpec = null),
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = PINNED_GAP_KEY) { Spacer(Modifier.height(Dimens.drawerPinnedGap)) }
                    }
                    items(if (pinnedCount > 0) showing.subList(pinnedCount, showing.size) else showing, key = { it.componentKey() }) { entry ->
                        DrawerTile(
                            entry, state, iconSpec, iconSize, style, cellH, onLaunch,
                            onLongPress = { e, bounds, pointer -> lift(e, bounds, pointer, null) },
                            // 検索の結果は棚に入れないので、ピン留めでも印は出さない（読み上げにだけ足す）
                            pinned = !browsing && state.isPinned(entry),
                            // ピン留めを外して置き場へ吸い込まれている間は、一覧の側では見せない（二重に見えないように）
                            lifted = entry.componentKey() == liftedKey,
                            appear = if (entry.componentKey() == arrivingKey) ({ arrival.value }) else null,
                            // ピン留めを外した・足したとき、並びがばねで詰まる（検索の結果は入れ替わりが多いので動かさない）
                            modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = if (browsing && entry.componentKey().let { it != liftedKey && it != arrivingKey }) placement else null, fadeOutSpec = null),
                        )
                    }
                    if (query.isNotBlank()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "web") {
                            if (onWebSearch != null) {
                                WebSearchRow(query) { onWebSearch(query) }
                            } else if (results.isEmpty()) {
                                Text(stringResource(R.string.search_none), modifier = Modifier.padding(Spacing.l), style = labelStyle(settings.home, shadow = shadowLabels).copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize, textAlign = androidx.compose.ui.text.style.TextAlign.Start), color = ink)
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "nav") { Spacer(Modifier.navigationBarsPadding()) }
                }
                if (query.isBlank()) {
                    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { Dimens.drawerPinnedGap.toPx() }
                    FastScroller(state.drawerApps, pinnedCount, gapPx, columns, gridState, Modifier.align(if (scrollerAtStart) Alignment.CenterStart else Alignment.CenterEnd), atStart = scrollerAtStart)
                }
            }
        }
    }
}

@Composable
private fun DrawerTile(
    entry: AppEntry,
    state: HomeUiState,
    spec: IconSpec,
    iconSize: androidx.compose.ui.unit.Dp,
    style: androidx.compose.ui.text.TextStyle,
    cellH: androidx.compose.ui.unit.Dp,
    onLaunch: (AppEntry, Rect) -> Unit,
    onLongPress: (AppEntry, Rect, Offset) -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    /** ピン留めを並び替えている間、持ち上げているタイル（絵は指に付いているので、ここは空ける）。 */
    lifted: Boolean = false,
    /** 現れる途中の大きさ（0 → 1。描く所で読む）。null ならそのまま。 */
    appear: (() -> Float)? = null,
) {
    val bounds = rememberBoundsRef()
    var pressed by remember { mutableStateOf(false) }
    val image = rememberAppIcon(entry, spec)
    ItemTile(
        image = image,
        label = entry.label,
        iconSize = iconSize,
        style = style,
        showLabel = true,
        labelColor = drawerInk(),
        shape = state.settings.iconShape,
        badge = state.badgeFor(entry.component.packageName),
        badgeStyle = state.settings.badgeStyle,
        pressed = pressed,
        // 後ろの面がもう透過効果なので、台は色味だけ（スクロールでも描き直さない）
        plate = if (spec.glass) jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate.Frosted else jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate.None,
        pinned = pinned,
        modifier = modifier
            .height(cellH)
            .graphicsLayer {
                alpha = if (lifted) 0f else 1f
                appear?.invoke()?.coerceAtLeast(0f)?.let { scaleX = it; scaleY = it }
            }
            .trackBounds(bounds)
            .pointerInput(entry) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { onLaunch(entry, bounds.value) },
                    onLongPress = { p -> pressed = false; bounds.value.let { b -> onLongPress(entry, b, b.topLeft + p) } },
                )
            },
    )
}

/** 検索欄。入力中は縁を同系色の色相を回すグラデーションにする（AGENTS.md 2.2）。 */
@Composable
internal fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    focus: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    /** 中身が空のときの文字。アプリ一覧では出さない（マスター指定 2026-12-18）。 */
    hint: String? = null,
    /** 左の印を G（GoogleMark）にするか。アプリ一覧の検索だけ。ウィジェットの検索は検索の印のまま。 */
    googleMark: Boolean = false,
    /**
     * 壁紙の上に透けて載るとき、検索欄の下にある面の色味（無ければ透明）。文字と印の明暗を、後ろに実際に見える色で決める
     * （マスター指摘 2026-12-19）。不透明な面の上（設定・ダイアログ）では null。
     */
    under: Color? = null,
    /** 動くシートの中で、止まったときの所。渡すと、明暗・G・ダークの面の濃さを、そこの壁紙の色で決める（アプリ一覧だけ）。 */
    spot: jp.miyavi.android.kobitolauncher.core.designsystem.RestingSpot? = null,
) {
    val moving = rememberGlassBand()
    val band = spot?.band ?: moving
    var focused by remember { mutableStateOf(false) }
    // 入力中は面が濃くなるので、その色まで重ねて明暗を決める（反転した字の後ろに反転していない面が来ないように。コードレビュー 2026-12-19）
    val focusFill = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = SEARCH_FOCUS_FILL)
    val tone = jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val plain = jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass.current.plain
    val base = searchBarColor()
    // 下のガラスの色味は、文字の明暗を入れ替える前のテーマで決めて渡す（中で決めると入れ替わった側の色になり、判定した濃さと実際の濃さがずれた）
    val glassSpec = commonSpec(CommonOpacity.searchPill, source = GlassSource.WallpaperOnly).let { if (spot != null && !plain) it.copy(tint = jp.miyavi.android.kobitolauncher.core.designsystem.glassTint()) else it }
    val glass = glassSpec.effectiveColor()
    // ダークでは、面が薄いと後ろの壁紙と混ざって、周りと同じ灰色になった（マスター指摘 2026-12-27）
    val bar = if (spot == null || tone == null || !dark || plain) base else {
        // 左右で明るさが違う壁紙では、いちばん明るい所でも窓の形が見えるように
        val wall = tone.across(band.top, band.bottom).maxBy { it.luminance() }
        remember(base, glass, wall) { jp.miyavi.android.kobitolauncher.core.designsystem.standOut(base, glass, wall) }
    }
    val face = under?.let {
        val idle = bar.compositeOver(glass).compositeOver(it)
        if (focused) focusFill.compositeOver(idle) else idle
    }
    // G の後ろに見える色。壁紙は左右でも明るさが違うので、G のある側で見る
    val behind = if (spot == null || tone == null || face == null) null else {
        val side = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) spot.right - MARK_SIDE else spot.left + MARK_SIDE
        face.compositeOver(tone.beside(band, side))
    }
    val rim = if (spot != null && dark && !plain) jp.miyavi.android.kobitolauncher.core.designsystem.OnWallpaper.copy(alpha = PIN_TRAY_RIM_ALPHA) else Color.Transparent
    val body: @Composable () -> Unit = {
        SearchFieldBody(query, onQuery, focus, onSubmit, if (face != null && spot == null) modifier.glassBand(moving) else modifier, hint, googleMark, focused, bar, glassSpec, behind, rim) { focused = it }
    }
    // 包み方は入力中も変えない（変えると欄が作り直されてフォーカスを失う）
    if (face != null) GlassInk(face, band, body) else body()
}

@Composable
private fun SearchFieldBody(
    query: String,
    onQuery: (String) -> Unit,
    focus: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier,
    hint: String?,
    googleMark: Boolean,
    focused: Boolean,
    /** 面の色と、その下のガラス。 */
    bar: Color,
    glass: jp.miyavi.android.kobitolauncher.core.designsystem.SurfaceSpec,
    /** G の後ろに見える色（分からなければ null）。 */
    behind: Color?,
    /** 面の縁の細い線（出さなければ透明）。 */
    rim: Color,
    onFocused: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val lifted = remember(colors.primary) { hueShift(colors.primary, 40f) }
    val shape = CircleShape
    // 入力中は、面が濃くなり（M3 のフォーカス）、同系色の色相を回す細い縁と、その色の柔らかい光が外へにじむ（AGENTS.md 2.2。
    // 太い濃い線は安っぽかった。マスター指摘 2026-12-19）。出し入れは弾まない色の動きで、値は描く所で読む
    val glow by animateFloatAsState(if (focused) 1f else 0f, if (focused) MaterialTheme.motionScheme.defaultEffectsSpec() else MaterialTheme.motionScheme.fastEffectsSpec(), label = "searchGlow")
    val energy = remember(colors.primary, colors.tertiary, lifted) { listOf(colors.primary, lifted, colors.tertiary, colors.primary) }
    val rimBrush = remember(energy) { Brush.sweepGradient(energy) }
    val glowShadow = remember(energy) {
        androidx.compose.ui.graphics.shadow.Shadow(radius = SEARCH_GLOW_RADIUS, brush = Brush.horizontalGradient(energy), alpha = SEARCH_GLOW_ALPHA)
    }
    val focusFill = colors.surfaceContainerHighest
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.onGlass().copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.searchPillHeight)
            .focusRequester(focus)
            .onFocusChanged { if (it.isFocused != focused) onFocused(it.isFocused) },
        decorationBox = { inner ->
          Box(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxSize()
                    // 面の厚みの影と入力中の光は、同じ所で形の外にだけ描き、入力すると影が光に入れ替わる。光を別の層に入れていたので
                    // 層の大きさで切れ、下へずらした暗い影が光を横切って、途切れて見えていた（マスター指摘 2026-12-19）
                    .glassLiftOnly(shape) { 1f - glow }
                    .outerShadow(shape, glowShadow) { glow }
                    .searchBarSurface(shape, depth = false, bar = bar, glass = glass)
                    .drawBehind {
                        if (glow > 0f) drawRoundRect(focusFill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2), alpha = glow * SEARCH_FOCUS_FILL)
                    }
                    .drawWithContent {
                        drawContent()
                        if (glow < 1f && rim.alpha > 0f) {
                            val hair = PIN_TRAY_RIM.toPx()
                            drawRoundRect(rim, topLeft = androidx.compose.ui.geometry.Offset(hair / 2, hair / 2), size = androidx.compose.ui.geometry.Size(size.width - hair, size.height - hair), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2), alpha = 1f - glow, style = androidx.compose.ui.graphics.drawscope.Stroke(hair))
                        }
                        if (glow > 0f) {
                            val stroke = SEARCH_RIM.toPx()
                            drawRoundRect(rimBrush, topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2), size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2), alpha = glow * SEARCH_RIM_ALPHA, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                        }
                    }
                    .padding(start = Spacing.l, end = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                if (googleMark) GoogleMark(SEARCH_MARK_SIZE, contentDescription = null, surface = bar, behind = behind)
                else Icon(painterResource(R.drawable.ic_huge_search), contentDescription = null, tint = colors.primary)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty() && hint != null) Text(hint, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge.onGlass(), maxLines = 1)
                    inner()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(painterResource(R.drawable.ic_huge_close), contentDescription = stringResource(R.string.search_clear), tint = colors.onSurfaceVariant)
                    }
                } else {
                    Spacer(Modifier.width(Spacing.m))
                }
            }
          }
        },
    )
}

/** 入力中の光の半径・濃さ、縁の太さ・濃さ、面を濃くする割合。 */
private val SEARCH_GLOW_RADIUS = 14.dp
private const val SEARCH_GLOW_ALPHA = 0.45f
private val SEARCH_RIM = 1.5.dp
private const val SEARCH_RIM_ALPHA = 0.9f
private const val SEARCH_FOCUS_FILL = 0.85f
/** 検索欄の端から、G の真ん中までのおよその幅（画面の幅に対する割合）。 */
private const val MARK_SIDE = 0.07f

/** 検索欄の面（テーマの面の色。下にぼかし）。ホームのピル・アプリ一覧・ウィジェットの検索で共通。 */
@Composable
fun Modifier.searchBarSurface(shape: androidx.compose.ui.graphics.Shape = CircleShape, depth: Boolean = true, bar: Color = searchBarColor(), glass: jp.miyavi.android.kobitolauncher.core.designsystem.SurfaceSpec = commonSpec(CommonOpacity.searchPill, source = GlassSource.WallpaperOnly)): Modifier =
    this
        // 検索欄は壁紙だけを映す（ページのアイコンが透けて文字とぶつからないように。マスター指摘 2026-12-18）
        .glassSurface(glass, CircleShape, depth)
        .background(bar, shape)

/** 色相を [degrees] だけ回して少し明るくした相方（Zen の EnergyShift.lift と同じ考え方）。 */
private fun hueShift(color: Color, degrees: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[0] = (hsl[0] + degrees) % 360f
    hsl[2] = (hsl[2] + 0.08f).coerceAtMost(0.9f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * 位置どおりに動くスクロールバー（案 A。マスター選択 2026-12-21。モック kobitolauncher-fast-scroller）。
 * スクロール中だけ細いピルのつまみが出て、止まって [FAST_SCROLLER_HIDE_MS] で消える。つかむとつまみがテーマの色で太くなり、
 * 左に頭文字の入ったクッキー形がばねで飛び出す。頭文字が変わるたびにクッキーが少し回り、細かい目盛りの触感。
 * つまみの位置・太さはスクロールのたびに変わるので、描くときに読む（再構成を起こさない。AGENTS.md 1）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FastScroller(apps: List<AppEntry>, pinned: Int, gapPx: Float, columns: Int, grid: LazyGridState, modifier: Modifier = Modifier, atStart: Boolean = false) {
    // 頭文字と、その先頭の格子の番号。ピン留めの段は先頭のピンの印（段の下の改行の分、後ろの番号が 1 つずれる）
    val letters = remember(apps, pinned) {
        val firsts = LinkedHashMap<String, Int>()
        if (pinned > 0) firsts[PINNED_LETTER] = 0
        for (i in pinned until apps.size) firsts.putIfAbsent(apps[i].indexLetter, i + if (pinned > 0) 1 else 0)
        firsts.entries.map { it.key to it.value }
    }
    if (letters.size < 2) return
    val haptics = LocalLauncherHaptics.current
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    var grabbing by remember { mutableStateOf(false) }
    var active by remember { mutableIntStateOf(-1) }
    var turns by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableStateOf(1f) }
    var visible by remember { mutableStateOf(false) }
    val scrolling = grid.isScrollInProgress
    LaunchedEffect(scrolling, grabbing) {
        if (scrolling || grabbing) {
            visible = true
        } else {
            kotlinx.coroutines.delay(FAST_SCROLLER_HIDE_MS)
            visible = false
        }
    }
    val appear by androidx.compose.animation.core.animateFloatAsState(if (visible) 1f else 0f, motion.defaultEffectsSpec(), label = "fastScrollerAppear")
    // 弾むばね（太くなる・飛び出す）。色と不透明度には 0〜1 に丸めて使う
    val grab by androidx.compose.animation.core.animateFloatAsState(if (grabbing) 1f else 0f, motion.fastSpatialSpec(), label = "fastScrollerGrab")
    val turn by androidx.compose.animation.core.animateFloatAsState(turns * FAST_SCROLLER_TURN, motion.defaultSpatialSpec(), label = "fastScrollerTurn")
    val idleInk = drawerInk().copy(alpha = FAST_SCROLLER_IDLE_ALPHA)
    val cookie = androidx.compose.material3.MaterialShapes.Cookie9Sided.toShape()

    // 今のスクロールの位置（0〜1）。行の高さはそろっているので、見えている先頭の行から計算する
    fun fraction(): Float {
        if (!grid.canScrollBackward) return 0f
        if (!grid.canScrollForward) return 1f
        val info = grid.layoutInfo
        val rowH = info.visibleItemsInfo.firstOrNull { it.key != PINNED_GAP_KEY }?.size?.height?.takeIf { it > 0 } ?: return 0f
        val pinnedRows = (pinned + columns - 1) / columns
        val gap = if (pinned > 0) gapPx else 0f
        val rows = pinnedRows + (apps.size - pinned + columns - 1) / columns
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        val range = rows * rowH + gap + info.beforeContentPadding + info.afterContentPadding - viewport
        if (range <= 0) return 0f
        val index = grid.firstVisibleItemIndex
        val above = when {
            pinned == 0 || index < pinned -> (index / columns) * rowH.toFloat()
            index == pinned -> pinnedRows * rowH.toFloat()
            else -> pinnedRows * rowH + gap + ((index - pinned - 1) / columns) * rowH
        }
        val scrolled = above + grid.firstVisibleItemScrollOffset
        return (scrolled / range).coerceIn(0f, 1f)
    }
    fun thumbLength(density: androidx.compose.ui.unit.Density): Float = with(density) {
        androidx.compose.ui.util.lerp(Dimens.fastScrollerThumbLength.toPx(), Dimens.fastScrollerThumbLengthGrabbed.toPx(), grab)
    }
    fun pick(y: Float) {
        val index = ((y / heightPx) * letters.size).toInt().coerceIn(0, letters.lastIndex)
        if (index != active) {
            active = index
            turns++
            haptics.frequentDetent()
            scope.launch { grid.scrollToItem(letters[index].second) }
        }
    }
    Box(
        modifier
            .fillMaxHeight()
            .width(Dimens.fastScrollerWidth)
            .onGloballyPositioned { heightPx = it.size.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    active = -1
                    grabbing = true
                    try {
                        pick(down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            pick(change.position.y)
                            change.consume()
                        }
                    } finally {
                        grabbing = false
                    }
                }
            }
            .drawBehind {
                val shown = maxOf(appear, grab.coerceIn(0f, 1f))
                if (shown <= 0f) return@drawBehind
                val g = grab.coerceIn(0f, 1f)
                val w = androidx.compose.ui.util.lerp(Dimens.fastScrollerThumb.toPx(), Dimens.fastScrollerThumbGrabbed.toPx(), grab).coerceAtLeast(1f)
                val h = thumbLength(this)
                val y = fraction() * (size.height - h)
                drawRoundRect(
                    color = androidx.compose.ui.graphics.lerp(idleInk, colors.primary, g).let { it.copy(alpha = it.alpha * shown) },
                    topLeft = Offset(if (atStart == (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl)) size.width - Spacing.xs.toPx() - w else Spacing.xs.toPx(), y),
                    size = androidx.compose.ui.geometry.Size(w, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2f),
                )
            },
    ) {
        // 頭文字のクッキー（つかんでいる間だけ。つまみの左、つまみの真ん中の高さ）
        Box(
            Modifier
                .offset {
                    val h = thumbLength(this)
                    val y = fraction() * (heightPx - h) + h / 2f - Dimens.fastScrollerBubble.toPx() / 2f
                    IntOffset(if (atStart) (Dimens.fastScrollerWidth + Spacing.xs).roundToPx() else -(Dimens.fastScrollerBubble + Spacing.xs).roundToPx(), y.toInt())
                }
                // 列（幅 24dp）の外へはみ出して描く。列の幅に詰められると、幅だけ縮んで縦長に潰れた（マスター指摘 2026-12-21）
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(Dimens.fastScrollerBubble)
                .graphicsLayer {
                    alpha = grab.coerceIn(0f, 1f)
                    val scale = androidx.compose.ui.util.lerp(FAST_SCROLLER_BUBBLE_FROM, 1f, grab)
                    scaleX = scale
                    scaleY = scale
                    rotationZ = (1f - grab) * -FAST_SCROLLER_TURN
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (atStart) 0f else 1f, 0.5f)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = turn }.background(colors.primary, cookie))
            if (active >= 0) {
                val letter = letters[active.coerceAtMost(letters.lastIndex)].first
                if (letter == PINNED_LETTER) {
                    Icon(painterResource(R.drawable.ic_huge_pin), contentDescription = stringResource(R.string.menu_pin), tint = colors.onPrimary)
                } else {
                    Text(letter, style = MaterialTheme.typography.titleLarge, color = colors.onPrimary)
                }
            }
        }
    }
}

/**
 * ピン留めの棚（案 C・印は棚の左上の角に 1 つ。マスター選択 2026-12-22。モック kobitolauncher-drawer-pins）。
 * ピン留めの並びに沿う形で、最後の段が途中で終わると右下が段差になる。面は塗らずに文字の色をうっすら重ねるだけ（透過効果を切っていれば
 * M3 の面の色）。位置は格子の配置（並び替えのばねで動く途中ではなく行き先）から作るので、並び替えの間も棚は揺れない。
 * スクロールのたびに描く所で読み、再構成を起こさない（AGENTS.md 1）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Modifier.pinnedTray(grid: LazyGridState, count: Int, columns: Int, form: Animatable<Rect, *>, start: androidx.compose.ui.unit.Dp, top: androidx.compose.ui.unit.Dp): Modifier {
    if (count <= 0) return this
    val plain = jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass.current.plain
    val ink = drawerInk()
    val colors = MaterialTheme.colorScheme
    val fill = when {
        plain -> colors.surfaceContainerHigh
        // ダークでも白を重ねていて、白っぽく浮いていた（マスター指摘・選択 2026-12-27）
        colors.surface.luminance() < 0.5f -> colors.scrim.copy(alpha = PIN_TRAY_FILL_DARK_ALPHA)
        else -> ink.copy(alpha = PIN_TRAY_FILL_ALPHA)
    }
    val rim = ink.copy(alpha = PIN_TRAY_RIM_ALPHA)
    val badgeFill = colors.secondaryContainer
    val badgeRim = colors.onSecondaryContainer.copy(alpha = PIN_BADGE_RIM_ALPHA)
    val glyphFilter = remember(colors.onSecondaryContainer) { androidx.compose.ui.graphics.ColorFilter.tint(colors.onSecondaryContainer) }
    val cookie = androidx.compose.material3.MaterialShapes.Cookie6Sided.toShape()
    val pin = painterResource(R.drawable.ic_huge_pin)
    return drawWithCache {
        // 形の決まった部品（印のクッキー）は 1 回だけ作り、スクロールのたびに作り直さない
        val bs = Dimens.pinTrayBadge.toPx()
        val badge = cookie.createOutline(androidx.compose.ui.geometry.Size(bs, bs), layoutDirection, this)
        val hair = androidx.compose.ui.graphics.drawscope.Stroke(PIN_TRAY_RIM.toPx())
        val g = Dimens.pinTrayBadgeGlyph.toPx()
        val insetX = Dimens.pinTrayInsetX.toPx()
        val insetY = Dimens.pinTrayInsetY.toPx()
        val corner = Dimens.pinTrayCorner.toPx()
        val step = Dimens.pinTrayStepCorner.toPx()
        val path = androidx.compose.ui.graphics.Path()
        onDrawWithContent {
            val anchor = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.index < count && it.key != PINNED_GAP_KEY }
            // 検索から戻った最初の 1 コマは、まだ形が決まっていない
            if (anchor == null || form.value.bottom <= 0f) { drawContent(); return@onDrawWithContent }
            // 格子の配置は中身の余白の内側から数えるので、左と上の余白を足す
            val cw = anchor.size.width.toFloat()
            val ch = anchor.size.height.toFloat()
            val left = anchor.offset.x + start.toPx() - (anchor.index % columns) * cw + insetX
            val topY = anchor.offset.y + top.toPx() - (anchor.index / columns) * ch + insetY
            path.trayOutline(form.value, columns, left, topY, cw, ch, insetX, insetY, corner, step)
            drawPath(path, fill)
            drawPath(path, rim, style = hair)
            drawContent()
            // 印は棚の左上の角の丸みに半分かけて載せる（アイコンより手前）
            translate(left + corner * CORNER_MID - bs / 2 + Dimens.pinTrayBadgeInset.toPx(), topY + corner * CORNER_MID - bs / 2) {
                drawOutline(badge, badgeFill)
                drawOutline(badge, badgeRim, style = hair)
                translate((bs - g) / 2, (bs - g) / 2) { with(pin) { draw(androidx.compose.ui.geometry.Size(g, g), colorFilter = glyphFilter) } }
            }
        }
    }
}

/**
 * 棚の形（セルの数で表す）。上の段までの行（top）・一番下の行（bottom）・一番下の段の列（right）を Rect に入れて、ばねでまとめて動かす。
 * 足す・外すと、段差が横へ伸びる・新しい段が下へ生える・最後の段が引っ込む（一瞬で変わっていた。レビュー 2026-12-22）。
 */
@Composable
private fun rememberTrayForm(count: Int, columns: Int): Animatable<Rect, androidx.compose.animation.core.AnimationVector4D> {
    val removed = jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    val goal = trayForm(count, columns)
    val form = remember { Animatable(goal, Rect.VectorConverter) }
    val shown = remember { intArrayOf(count, columns) }
    LaunchedEffect(count, columns) {
        val fromCount = shown[0]
        val sameGrid = shown[1] == columns
        shown[0] = count
        shown[1] = columns
        if (removed || !sameGrid || fromCount <= 0 || count <= 0) {
            form.snapTo(goal)
            return@LaunchedEffect
        }
        val (start, end) = trayMorph(form.value, goal, columns)
        form.snapTo(start)
        form.animateTo(end, spec)
        form.snapTo(goal)
    }
    return form
}

/** ピン留め [count] 個の棚の形。left は使わない。 */
internal fun trayForm(count: Int, columns: Int): Rect {
    if (count <= 0) return Rect.Zero
    val rows = (count + columns - 1) / columns
    return Rect(left = 0f, top = rows - 1f, right = (count - (rows - 1) * columns).toFloat(), bottom = rows.toFloat())
}

/**
 * [from] から [to] へなめらかにつながる始まりと終わり。段が満ちている形は 2 通りに書ける（最後の段が全部の列 ＝ 上の段までで終わり）ので、
 * 段が増える・減るときに、段差が横へ走らず下へ生える・引っ込む方の書き方を選ぶ。
 */
internal fun trayMorph(from: Rect, to: Rect, columns: Int): Pair<Rect, Rect> = when {
    to.bottom > from.bottom && from.right >= columns -> Rect(0f, from.bottom, to.right, from.bottom) to to
    to.bottom < from.bottom && to.right >= columns -> from to Rect(0f, to.bottom, from.right, to.bottom)
    else -> from to to
}

/** 棚の形 [form]（セルの数）から輪郭を作る。最後の段が途中なら右下が段差（内側の角も丸める）。 */
private fun androidx.compose.ui.graphics.Path.trayOutline(form: Rect, columns: Int, left: Float, top: Float, cellW: Float, cellH: Float, insetX: Float, insetY: Float, corner: Float, step: Float) {
    reset()
    val full = form.top.coerceAtLeast(0f)
    val rows = form.bottom.coerceAtLeast(full)
    val lastRight = left + form.right.coerceAtLeast(0.5f) * cellW - insetX * 2
    val right = if (full < TRAY_EPSILON) lastRight else maxOf(left + columns * cellW - insetX * 2, lastRight)
    val bottom = top + rows * cellH - insetY * 2
    val stepY = top + full * cellH - insetY * 2
    val notch = full >= TRAY_EPSILON && bottom - stepY > 1f && right - lastRight > 1f
    val r = minOf(corner, (right - left) / 2, (bottom - top) / 2)
    fun arc(cx: Float, cy: Float, radius: Float, from: Float, sweep: Float) =
        arcTo(Rect(cx - radius, cy - radius, cx + radius, cy + radius), from, sweep, false)
    moveTo(left + r, top)
    lineTo(right - r, top)
    arc(right - r, top + r, r, -90f, 90f)
    if (notch) {
        val r1 = minOf(step, (stepY - top) / 2, (right - lastRight) / 2)
        val r2 = minOf(step, (bottom - stepY) / 2, (right - lastRight) / 2)
        val rb = minOf(r, (lastRight - left) / 2, (bottom - stepY) / 2)
        lineTo(right, stepY - r1)
        arc(right - r1, stepY - r1, r1, 0f, 90f)
        lineTo(lastRight + r2, stepY)
        // 内側の角（へこんだ角）は逆向きに回る
        arc(lastRight + r2, stepY + r2, r2, -90f, -90f)
        lineTo(lastRight, bottom - rb)
        arc(lastRight - rb, bottom - rb, rb, 0f, 90f)
    } else {
        lineTo(right, bottom - r)
        arc(right - r, bottom - r, r, 0f, 90f)
    }
    lineTo(left + r, bottom)
    arc(left + r, bottom - r, r, 90f, 90f)
    lineTo(left, top + r)
    arc(left + r, top + r, r, 180f, 90f)
    close()
}

/** 上の段が無いとみなす行の数。 */
private const val TRAY_EPSILON = 0.02f

/** 棚の面（ライトは文字の色、ダークは黒を重ねる割合）と縁の濃さ、縁の太さ、印の縁の濃さ。 */
private const val PIN_TRAY_FILL_ALPHA = 0.09f
private const val PIN_TRAY_FILL_DARK_ALPHA = 0.2f
private const val PIN_TRAY_RIM_ALPHA = 0.14f
private val PIN_TRAY_RIM = 1.dp
private const val PIN_BADGE_RIM_ALPHA = 0.2f
/** 角丸の 45° の所（1 - cos45°）。 */
private const val CORNER_MID = 0.2929f

/** ピン留めの段の下の改行のキー。 */
private const val PINNED_GAP_KEY = "pinnedGap"
/** スクロールバーでピン留めの段を指す印（頭文字には空の文字が無いので、空をピンの印にする）。 */
private const val PINNED_LETTER = ""

/** 止まってからスクロールバーが消えるまで。 */
private const val FAST_SCROLLER_HIDE_MS = 1000L
/** 止まっているときのつまみの不透明度（壁紙の上の白）。 */
private const val FAST_SCROLLER_IDLE_ALPHA = 0.7f
/** 頭文字が変わるたびにクッキーが回る角度。 */
private const val FAST_SCROLLER_TURN = 40f
/** クッキーが飛び出す前の大きさ。 */
private const val FAST_SCROLLER_BUBBLE_FROM = 0.4f

/** 「ブラウザで検索」の行（検索欄と同じ面の色のピル）。 */
@Composable
private fun WebSearchRow(query: String, onClick: () -> Unit) {
    // アプリ一覧は面を塗らず壁紙の上に直接載るので、アプリの名前と同じく白に弱い影で描く（テーマの濃い文字や、壁紙から推した
    // 明暗では、ぼけた壁紙の上で沈んだ。一覧の中で 1 行だけ暗い文字になっていた。マスター指摘 2026-12-19）
    val shadow = androidx.compose.ui.graphics.Shadow(MaterialTheme.colorScheme.scrim.copy(alpha = LabelShadow.ALPHA), LabelShadow.offset, LabelShadow.BLUR)
    Row(
        Modifier
            .padding(horizontal = Spacing.m, vertical = Spacing.m)
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .clip(CircleShape)
            .searchBarSurface()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        val plain = jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass.current.plain
        val ink = drawerInk()
        Icon(painterResource(R.drawable.ic_huge_globe), contentDescription = null, tint = ink)
        Text(stringResource(R.string.search_google, query), style = MaterialTheme.typography.bodyLarge.copy(shadow = if (plain) null else shadow), color = ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * アプリ一覧の文字と印の色。いつもは面を塗らず壁紙の上に載るので白、透過効果を切っていれば面をベタ塗りするのでテーマの文字の色。
 */
@Composable
private fun drawerInk(): Color =
    if (jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass.current.plain) MaterialTheme.colorScheme.onSurface else OnWallpaper

/** ピン留めを外した並びが届くのを待つ上限（届かなくても、隠したままにしない）。 */
private const val ARRIVAL_WAIT_MS = 1000L

/** 広い画面で、暗さが折り目へ向かって晴れる幅（後ろのぼけと同じ）。 */
private val DIM_CREASE_FADE = 72.dp

/** アプリ一覧の上端を消す幅。 */
private val DRAWER_TOP_FADE = Spacing.l

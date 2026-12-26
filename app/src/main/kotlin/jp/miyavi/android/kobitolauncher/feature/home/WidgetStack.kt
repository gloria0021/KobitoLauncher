package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FLING_VELOCITY_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.widgets.LauncherAppWidgetHostView
import jp.miyavi.android.kobitolauncher.feature.widgets.WidgetFrame
import jp.miyavi.android.kobitolauncher.feature.widgets.widgetShape
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/** 置いたスタックの場所（ホームの上下のスワイプを、スタックの上ではスタックに渡す）。メインスレッドだけで触る。 */
object WidgetStacks {
    // 座標系を持ち、使うときに測る（ホームの拡大率が変わっても古い矩形を返さない）
    private val areas = mutableMapOf<Long, LayoutCoordinates>()
    fun contains(p: Offset): Boolean = areas.keys.any { area(it)?.contains(p) == true }
    fun area(id: Long): Rect? = areas[id]?.takeIf { it.isAttached }?.boundsInRoot()
    internal fun put(id: Long, c: LayoutCoordinates) { areas[id] = c }
    internal fun remove(id: Long) { areas.remove(id) }

    /**
     * 前に見せているウィジェットの ID。ページの部品に持たせると、別の画面へ移したときに作り直されて最初の 1 枚に戻った
     * （マスター指摘 2026-12-26）。スタックの ID は先頭のウィジェットのものなので、並べ替えても追えるように中の ID で持つ。
     */
    private val fronts = mutableSetOf<Long>()
    /** [members] の中で前に見せていた番号。覚えていなければ null。 */
    internal fun frontOf(members: List<Long>): Int? = members.indexOfFirst { it in fronts }.takeIf { it >= 0 }
    /** 1 枚だけのウィジェットは覚えない。 */
    internal fun show(members: List<Long>, index: Int) { fronts -= members.toSet(); if (members.size > 1) members.getOrNull(index)?.let { fronts += it } }
    /** 配置を丸ごと置き換えた（バックアップを戻した）。ID は別のウィジェットのことになるので忘れる。 */
    fun forget() = fronts.clear()
}

/** 置いたウィジェットの描画を写す層（ドラッグ中にそのままの見た目で運ぶ）。メインスレッドだけで触る。 */
object WidgetSnapshots {
    private val layers = mutableMapOf<Long, GraphicsLayer>()
    operator fun get(id: Long): GraphicsLayer? = layers[id]
    internal fun put(id: Long, layer: GraphicsLayer) { layers[id] = layer }
    internal fun remove(id: Long, layer: GraphicsLayer) { if (layers[id] === layer) layers.remove(id) }
}

/**
 * スタックの中のウィジェットを作り直す時を決める。重ねて増えただけなら作り直さない（落とした瞬間に組み立てると、吸い込まれる動きが
 * 引っかかる）。編集の間は待つ: 編集のカードは置いてあるウィジェットの描画を借りていて、作り直すと借り元が消え、残りのカードが
 * 空になっていた（マスター指摘 2026-12-22）。待った分は、編集が終わった回にまとめて 1 回だけ作り直す。
 */
internal class StackRebuild(private var shown: List<Long>) {
    private var pending = false
    private var epoch = 0

    fun epoch(ids: List<Long>, editing: Boolean): Int {
        if (ids != shown) {
            if (ids.take(shown.size) != shown) pending = true
            shown = ids
        }
        if (pending && !editing) {
            pending = false
            epoch++
        }
        return epoch
    }
}

/** スタックの中での、[i] 番の位置（0 が見えている所、+1 が下、-1 が上。最後の次は最初に戻る）。 */
internal fun stackOffset(i: Int, pos: Float, n: Int): Float {
    val d = i - pos
    return d - n * (d / n).roundToInt()
}

/**
 * ウィジェットのスタック（マスター指定 2026-12-20）。上下のスワイプで切り替え、最後の次は最初に戻る。
 * 面の形の窓は動かさず、その中で中身がスクロールする。スクロールの間は入れ物の台が淡く浮かび、中身は少し縮んだカードになって
 * 隙間をあけて並ぶ（スタックという入れ物の中で動いていると分かるように。マスター指摘 2026-12-20）。指に吸い付き、離した速さを引き継いで標準のスキームのばねで止まる（大きいので弾ませない）。
 * 後ろのウィジェットも画面から外さない（更新が届き続ける）。位置は描く所で読み、再構成しない。
 */
@Composable
fun WidgetStack(
    item: WidgetItem,
    widthDp: Dp,
    heightDp: Dp,
    translucent: Boolean,
    opacityPercent: Int,
    fontName: String?,
    onLongPress: (member: WidgetItem, Rect, Offset) -> Unit,
    onTap: () -> Unit,
    /** このスタックを編集している（カードがここの描画を借りているので、終わるまで中のウィジェットを作り直さない）。 */
    editing: Boolean = false,
    /** 中のウィジェットの描き方。準備の見本では、置いていないウィジェットの代わりの絵（specs/006-first-run）。 */
    face: (@Composable (WidgetItem) -> Unit)? = null,
) {
    val members = item.members
    val n = members.size
    val ids = members.map { it.id }
    var saved by rememberSaveable(item.id) { mutableIntStateOf(0) }
    // 見本（[face]）は、いつも最初の 1 枚から
    val pos = remember(item.id) {
        if (face == null) WidgetStacks.frontOf(ids)?.let { saved = it }
        Animatable(saved.toFloat())
    }
    fun keep(index: Int) { saved = index; if (face == null) WidgetStacks.show(ids, index) }
    val indicator = remember { Animatable(0f) }
    /** 入れ物の中でカードとして浮いている割合（0: ふだんの見た目、1: 縮んだカードが台の上で並ぶ）。 */
    val lift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalLauncherHaptics.current
    val removed = rememberAnimationsRemoved()
    val motion = MaterialTheme.motionScheme
    val coordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var onScreen by remember { mutableStateOf(true) }

    var lastDetent by remember(item.id) { mutableIntStateOf(saved) }

    // 新しく重ねたウィジェットを見せる
    var known by remember(item.id) { mutableStateOf(ids) }
    LaunchedEffect(ids) {
        val added = ids.indexOfFirst { it !in known }
        known = ids
        if (added >= 0) pos.snapTo(added.toFloat())
        keep(Math.floorMod(pos.value.roundToInt(), n))
        lastDetent = saved
    }
    DisposableEffect(item.id) { onDispose { WidgetStacks.remove(item.id) } }
    val snapshot = rememberGraphicsLayer()
    DisposableEffect(item.id, snapshot) {
        WidgetSnapshots.put(item.id, snapshot)
        onDispose { WidgetSnapshots.remove(item.id, snapshot) }
    }

    val front by remember(pos, n) { derivedStateOf { Math.floorMod(pos.value.roundToInt(), n) } }


    fun goTo(target: Float, velocity: Float) {
        scope.launch {
            val index = Math.floorMod(target.roundToInt(), n)
            if (index != lastDetent) {
                haptics.detent()
                lastDetent = index
            }
            // 着地しながら元の大きさへ戻り、台が消える（少し弾む。Expressive）
            launch { if (removed) lift.snapTo(0f) else lift.animateTo(0f, motion.defaultSpatialSpec()) }
            if (removed) pos.snapTo(target) else pos.animateTo(target, LargeMotionScheme.defaultSpatialSpec(), initialVelocity = velocity)
            pos.snapTo(index.toFloat())
            keep(index)
            indicator.animateTo(0f, motion.fastEffectsSpec())
        }
    }

    val nextLabel = stringResource(R.string.widget_stack_next)
    val previousLabel = stringResource(R.string.widget_stack_previous)
    val faceShape = widgetShape()
    val stackClip = remember(faceShape) { InsetShape(Spacing.xs, faceShape) }
    // スクロールの間だけ台を置く（止まっているときは透過効果を計算しない）
    val lifted by remember { derivedStateOf { lift.value > 0f } }
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { STACK_CARD_GAP.toPx() }
    /** カード 1 枚分の送り（縮んだ高さ＋隙間）。 */
    fun pitch(h: Float) = h * (1f - STACK_LIFT_SHRINK * lift.value) + gapPx * lift.value
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                coordsRef[0] = it
                onScreen = !it.boundsInRoot().isEmpty
                if (n > 1) WidgetStacks.put(item.id, it) else WidgetStacks.remove(item.id)
            }
            .semantics {
                if (n > 1) customActions = listOf(
                    CustomAccessibilityAction(nextLabel) { goTo(pos.value.roundToInt() + 1f, 0f); true },
                    CustomAccessibilityAction(previousLabel) { goTo(pos.value.roundToInt() - 1f, 0f); true },
                )
            }
            // スクロールの間は面の形の窓で切り抜き、窓は動かさずに中身だけをスクロールする（マスター指摘 2026-12-20: 押し出されて見えた）。
            // 止まっているときは切り抜かない（面の外の影と縁の光が切れて、一回り縮んで見えた。マスター指摘 2026-12-20）
            .graphicsLayer {
                this.clip = n > 1 && (lift.value > 0f || abs(pos.value - pos.value.roundToInt()) > SETTLED_EPSILON)
                shape = stackClip
            }
            // 描いたものを層に写してから出す（同じ層をドラッグの絵に使う）
            .drawWithContent {
                snapshot.record { this@drawWithContent.drawContent() }
                drawLayer(snapshot)
            }
            .pointerInput(item.id, ids, removed) {
                if (n < 2) return@pointerInput
                val slop = viewConfiguration.touchSlop
                val flingPx = FLING_VELOCITY_DP.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // 動いている途中でつかんだら、その位置から指に付く
                    val caught = pos.isRunning
                    if (caught) scope.launch { pos.stop() }
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var total = Offset.Zero
                    // 縦の向きが決まるまで待つ（横はページ送り、ウィジェットの中の一覧がその向きにまだ動くなら一覧に任せる）
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || change.isConsumed) {
                            if (caught) goTo(pos.value.roundToInt().toFloat(), 0f)
                            return@awaitEachGesture
                        }
                        total += change.positionChangeIgnoreConsumed()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (abs(total.x) > slop && abs(total.x) > abs(total.y)) {
                            if (caught) goTo(pos.value.roundToInt().toFloat(), 0f)
                            return@awaitEachGesture
                        }
                        if (abs(total.y) > slop) {
                            val root = coordsRef[0]?.takeIf { it.isAttached }?.localToRoot(down.position) ?: down.position
                            if (!caught && LauncherAppWidgetHostView.anyScrollsAt(root.x, root.y, if (total.y < 0f) 1 else -1)) return@awaitEachGesture
                            change.consume()
                            break
                        }
                    }
                    scope.launch { indicator.animateTo(1f, motion.defaultEffectsSpec()) }
                    // 縮んでカードになり、台から浮き上がる（持ち上げは少し弾ませる）
                    scope.launch { if (removed) lift.snapTo(1f) else lift.animateTo(1f, motion.fastSpatialSpec()) }
                    // 指の動きはカード 1 枚分の送りで割る（縮んでも指の下からずれない）
                    var cur = pos.value - (total.y - slop * sign(total.y)) / pitch(h)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { pos.snapTo(cur) }
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!change.pressed) { change.consume(); break }
                        cur -= change.positionChangeIgnoreConsumed().y / pitch(h)
                        change.consume()
                        val p = cur
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { pos.snapTo(p) }
                    }
                    // 開くか戻るかは位置と速さの両方で（素早く払えば短くても切り替わる）
                    val vy = tracker.calculateVelocity().y
                    val p = pos.value
                    val target = when {
                        vy < -flingPx -> floor(p) + 1f
                        vy > flingPx -> ceil(p) - 1f
                        else -> p.roundToInt().toFloat()
                    }
                    goTo(target, -vy / pitch(h))
                }
            },
    ) {
        // 入れ物の台: ウィジェットの背景と同じ透過効果（壁紙だけを映す）。浮いている割合で現れる（マスター指摘 2026-12-20: ただの白い半透明だった）。
        // 窓の縁で影が切れるので、面の厚みは付けない
        if (lifted) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(Spacing.xs)
                    .graphicsLayer { alpha = lift.value.coerceIn(0f, 1f) }
                    .glassSurface(commonSpec(CommonOpacity.menu, GlassSource.WallpaperOnly), faceShape, depth = false),
            )
        }
        // 並びが変わったら、中のウィジェットを部品ごと作り直す（[StackRebuild]）。外した後に残ったウィジェットの透過効果が、隠していた間の
        // 位置のずれを持ち越して 1 段上（壁紙の無い所）を映し、白くなっていた。面だけを作り直しても直らなかった（実機で確認 2026-12-22）
        val rebuild = remember { StackRebuild(ids) }
        key(rebuild.epoch(ids, editing)) {
        members.forEachIndexed { i, m ->
            key(m.id) {
                val visible by remember(i, n, pos) {
                    derivedStateOf { abs(stackOffset(i, pos.value, n)) < 1f }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        // 前のウィジェットが指を受ける（後ろのものは隠していても、上に重なると指を取ってしまう）
                        .zIndex(if (i == front) 1f else 0f)
                        .graphicsLayer {
                            val r = stackOffset(i, pos.value, n)
                            val a = abs(r)
                            if (a >= 1f) {
                                alpha = 0f
                            } else {
                                val e = lift.value
                                val sc = 1f - STACK_LIFT_SHRINK * e
                                scaleX = sc
                                scaleY = sc
                                translationY = r * (size.height * sc + gapPx * e)
                                // 浮いている間は 1 枚ずつ角の丸いカードに切り抜く
                                clip = e > 0f
                                shape = stackClip
                            }
                        },
                ) {
                    if (face != null) face(m) else WidgetFrame(
                        m, widthDp, heightDp,
                        translucent = translucent,
                        opacityPercent = opacityPercent,
                        onLongPress = { b, p -> onLongPress(m, b, p) },
                        onTap = onTap,
                        fontName = fontName,
                        visible = onScreen && visible,
                    )
                }
            }
        }
        }
        if (n > 1) StackIndicator(n, { pos.value }, { indicator.value }, Modifier.align(Alignment.CenterEnd).zIndex(2f))
    }
}

/**
 * どれを見ているかの縦の点（触っている間だけ）。今のものは縦に長い形で、ページの点と同じく前の端を先に伸ばしてから後ろを引き寄せる。
 * 点はウィジェットの上に載るので、反転の面の小さな台に載せる。
 */
@Composable
internal fun StackIndicator(count: Int, pos: () -> Float, visibility: () -> Float, modifier: Modifier) {
    val bg = MaterialTheme.colorScheme.inverseSurface.copy(alpha = INDICATOR_BG_ALPHA)
    val dot = MaterialTheme.colorScheme.inverseOnSurface
    val d = Dimens.pageIndicatorDot
    Box(
        modifier
            .padding(end = Spacing.s)
            .fillMaxHeight(INDICATOR_MAX_HEIGHT)
            .width(d + Spacing.xs * 2)
            .graphicsLayer { alpha = visibility() }
            .drawBehind {
                val v = visibility()
                if (v <= 0f) return@drawBehind
                val pad = Spacing.xs.toPx()
                val dotPx = d.toPx()
                val half = dotPx * INDICATOR_PILL / 2f
                // 高さに入るように間を詰める（多く重ねても台からはみ出さない）
                val step = minOf(dotPx * INDICATOR_STEP, (size.height - pad * 2 - half * 2) / (count - 1))
                val column = step * (count - 1) + half * 2
                val top = (size.height - column) / 2f
                val x = size.width / 2f
                drawRoundRect(bg, Offset(0f, top - pad), Size(size.width, column + pad * 2), CornerRadius(size.width / 2f))
                fun c(i: Float) = top + half + i * step
                val p = pos()
                val from = floor(p)
                val f = p - from
                val a = c(Math.floorMod(from.toInt(), count).toFloat())
                val b = c(Math.floorMod(from.toInt() + 1, count).toFloat())
                val head = a + (b - a) * (f * 2f).coerceAtMost(1f)
                val tail = a + (b - a) * (f * 2f - 1f).coerceAtLeast(0f)
                val lo = minOf(head, tail) - half
                val hi = maxOf(head, tail) + half
                for (i in 0 until count) {
                    val y = c(i.toFloat())
                    if (y < lo || y > hi) drawCircle(dot.copy(alpha = INDICATOR_IDLE_ALPHA), dotPx / 2f, Offset(x, y))
                }
                drawRoundRect(dot, Offset(x - dotPx / 2f, lo), Size(dotPx, hi - lo), CornerRadius(dotPx / 2f))
            },
    )
}

/** [base] を周りから [inset] だけ縮めた形（ウィジェットの面の形。WidgetFrame の余白の内側）。 */
private class InsetShape(private val inset: Dp, private val base: Shape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val i = with(density) { inset.toPx() }
        val inner = base.createOutline(Size((size.width - i * 2).coerceAtLeast(0f), (size.height - i * 2).coerceAtLeast(0f)), layoutDirection, density)
        return when (inner) {
            is Outline.Rounded -> Outline.Rounded(inner.roundRect.translate(Offset(i, i)))
            is Outline.Rectangle -> Outline.Rectangle(inner.rect.translate(i, i))
            is Outline.Generic -> Outline.Generic(Path().apply { addPath(inner.path, Offset(i, i)) })
        }
    }
}

/** 止まっているとみなす位置のずれ。 */
internal const val SETTLED_EPSILON = 0.001f
/** スクロールの間、カードが縮む割合・カードの間の隙間・入れ物の台の濃さ。 */
internal const val STACK_LIFT_SHRINK = 0.08f
internal val STACK_CARD_GAP = 12.dp
/** 点の台の高さの上限（ウィジェットの高さに対する割合）。 */
private const val INDICATOR_MAX_HEIGHT = 0.8f
private const val INDICATOR_BG_ALPHA = 0.5f
private const val INDICATOR_IDLE_ALPHA = 0.45f
private const val INDICATOR_PILL = 3f
private const val INDICATOR_STEP = 2.6f

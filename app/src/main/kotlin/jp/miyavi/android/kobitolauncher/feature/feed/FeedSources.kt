package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** 切り替えの 1 つ。[icon] はサイトのアイコン（手元のファイル）で、無ければ [glyph] の印。 */
internal class FeedSource(val name: String, val icon: String?, val glyph: Int)

/**
 * 記事のサイトを切り替えるピル（案 C。マスター選択 2026-12-24。モック kobitolauncher-feed-source-tabs）。
 * ふだんは今のサイトだけの小さなピル。触ると全部のサイトが並んで広がり、指の近くほど大きくなる。指を置いたまま横へなぞると次々に切り替わる。
 * 押しただけなら少しの間開いたままなので、次に押して選べる。幅・アイコンの位置と大きさは、置く所・描く所で読む（再構成しない）。
 *
 * [selected] は [sources] の番号。保存した記事に絞っている間は -1。[onTouch] は、指を置いている間 true。
 */
@Composable
internal fun FeedSourcePill(
    sources: List<FeedSource>, selected: Int, scrolling: Boolean,
    onSelect: (Int) -> Unit, onTouch: (Boolean) -> Unit, modifier: Modifier = Modifier,
) {
    val haptics = LocalLauncherHaptics.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val removed = rememberAnimationsRemoved()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val spec = motion.defaultSpatialSpec<Float>()
    val open = remember { Animatable(0f) }
    var touching by remember { mutableStateOf(false) }
    var sliding by remember { mutableStateOf(false) }
    // 開ききったときの幅・今の幅・名前の幅と、指の位置（開ききったピルの左端から。px）、送った量
    var full by remember { mutableFloatStateOf(1f) }
    val now = remember { floatArrayOf(1f) }
    var nameWidth by remember { mutableFloatStateOf(0f) }
    var finger by remember { mutableFloatStateOf(0f) }
    var scroll by remember { mutableFloatStateOf(0f) }
    val inset = with(density) { INSET.toPx() }
    val lens = remember(sources.size, density) { SourceLens(sources.size, with(density) { ICON.toPx() }, with(density) { REACH.toPx() }, with(density) { STEP_MIN.toPx() }) }
    val room = { full - inset * 2f }
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val touch by rememberUpdatedState(onTouch)
    val spread by remember { derivedStateOf { open.value > 0.001f } }
    var closing by remember { mutableStateOf<Job?>(null) }

    fun move(to: Float) { scope.launch { if (removed) open.snapTo(to) else open.animateTo(to, spec) } }
    // 一覧を送り始めたら、開いたままのピルは閉じる
    LaunchedEffect(scrolling) { if (scrolling && !touching) { closing?.cancel(); move(0f) } }

    val name = sources.getOrNull(selected)?.name ?: stringResource(R.string.feed_saved_cd)
    val spoken = stringResource(R.string.feed_source_cd, name)
    val next = stringResource(R.string.feed_source_next)
    val previous = stringResource(R.string.feed_source_previous)

    Box(modifier.fillMaxWidth().height(HEIGHT + BUBBLE_GAP + BUBBLE_HEIGHT), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            sliding, Modifier.align(Alignment.TopStart).layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minWidth = 0))
                layout(constraints.maxWidth, p.height) {
                    val x = (constraints.maxWidth - full) / 2f + finger - p.width / 2f
                    val edge = Spacing.s.toPx()
                    p.place(x.coerceIn(edge, max(edge, constraints.maxWidth - p.width - edge)).roundToInt(), 0)
                }
            },
            enter = scaleIn(motion.fastSpatialSpec(), 0.6f, TransformOrigin(0.5f, 1f)) + fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec(), 0.6f, TransformOrigin(0.5f, 1f)) + fadeOut(motion.fastEffectsSpec()),
            label = "feedSourceName",
        ) {
            Box(Modifier.height(BUBBLE_HEIGHT).background(colors.primary, CircleShape).padding(horizontal = Spacing.l), contentAlignment = Alignment.Center) {
                Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
            }
        }
        // 記事の上に浮くので、メニューと同じく記事も透かす。流れていく記事の上でも名前が読める濃さより薄くしない
        val glass = menuSpec().let { it.copy(opacity = max(it.opacity, OPACITY_LEAST)) }
        val band = rememberGlassBand()
        Box(
            Modifier
                .layout { measurable, constraints ->
                    full = minOf(constraints.maxWidth.toFloat(), WIDTH.toPx())
                    val small = (NAME_START.toPx() + nameWidth + Spacing.l.toPx()).coerceAtMost(full)
                    val w = lerp(small, full, open.value).coerceIn(HEIGHT.toPx(), full)
                    now[0] = w
                    val p = measurable.measure(Constraints.fixed(w.roundToInt(), HEIGHT.roundToPx()))
                    layout(p.width, p.height) { p.place(0, 0) }
                }
                .glassPanel(glass, CircleShape, band)
                .clip(CircleShape)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    customActions = listOf(
                        CustomAccessibilityAction(next) { onSelect((selected + 1).mod(sources.size)); true },
                        CustomAccessibilityAction(previous) { onSelect((selected - 1).mod(sources.size)); true },
                    )
                }
                .pointerInput(lens, inset) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        closing?.cancel()
                        // ピルは真ん中に置いたまま幅が変わるので、開ききったときの場所に直す
                        fun place(x: Float) = x + (full - now[0]) / 2f
                        val wasOpen = open.value > 0.6f
                        val limit = (lens.length(room()) - room()).coerceAtLeast(0f)
                        if (!wasOpen) scroll = (lens.length(room()) * (current.coerceAtLeast(0) + 0.5f) / sources.size - room() / 2f).coerceIn(0f, limit)
                        val start = place(down.position.x)
                        var at = current
                        var moved = wasOpen
                        fun pick(tap: Boolean) {
                            val i = lens.at(finger - inset + scroll, room(), open.value)
                            if (i == at) return
                            at = i
                            if (tap) haptics.toggle(true) else haptics.detent()
                            select(i)
                        }
                        finger = start
                        touching = true
                        touch(true)
                        move(1f)
                        if (wasOpen) { sliding = true; pick(tap = true) }
                        // 並びきらないときは、端まで来たら送る
                        val edge = if (limit <= 0f) null else scope.launch {
                            var last = withFrameNanos { it }
                            while (true) withFrameNanos { t ->
                                val dt = (t - last) / 1e9f
                                last = t
                                val zone = ICON.toPx()
                                val way = if (!moved) 0 else if (finger < zone) -1 else if (finger > full - zone) 1 else 0
                                if (way != 0) { scroll = (scroll + way * SCROLL_PER_SECOND.toPx() * dt).coerceIn(0f, limit); pick(tap = false) }
                            }
                        }
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                val x = place(change.position.x)
                                if (!moved && abs(x - start) < viewConfiguration.touchSlop) continue
                                moved = true
                                sliding = true
                                finger = x.coerceIn(0f, full)
                                pick(tap = false)
                            }
                        } finally {
                            edge?.cancel()
                            touching = false
                            sliding = false
                            touch(false)
                            closing = scope.launch { if (!moved) delay(STAY_MS); move(0f) }
                        }
                    }
                },
        ) {
            GlassInk(glass, band) {
                Text(
                    name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).onGlass(), color = LocalContentColor.current, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = NAME_START).wrapContentWidth(Alignment.Start, unbounded = true).widthIn(max = NAME_MAX)
                        .onSizeChanged { nameWidth = it.width.toFloat() }.graphicsLayer { alpha = (1f - open.value * 2.4f).coerceIn(0f, 1f) },
                )
            }
            if (selected < 0) SourceIcon(FeedSource("", null, R.drawable.ic_huge_bookmark), true, Modifier.align(Alignment.CenterStart).graphicsLayer {
                translationX = (CLOSED_CENTER - ICON / 2).toPx()
                scaleX = CLOSED_SCALE; scaleY = CLOSED_SCALE
                alpha = (1f - open.value).coerceIn(0f, 1f)
            })
            sources.forEachIndexed { i, source ->
                val chosen = i == selected
                // 閉じている間は、今のサイトだけを組む
                if (chosen || spread || touching) key(i) {
                    SourceIcon(source, chosen, Modifier.align(Alignment.CenterStart).zIndex(if (chosen) 1f else 0f).graphicsLayer {
                        val o = open.value.coerceIn(0f, 1f)
                        val (left, right) = lens.slot(i, finger - inset + scroll, room(), o)
                        val center = (left + right) / 2f - scroll + inset
                        val rest = CLOSED_CENTER.toPx() + if (chosen) 0f else if (i < selected) -SPREAD_FROM.toPx() else SPREAD_FROM.toPx()
                        translationX = lerp(rest, center, o) - size.width / 2f
                        val s = lerp(if (chosen) CLOSED_SCALE else 0f, ((right - left) * SLOT_FILL / size.width).coerceAtMost(1f), o)
                        scaleX = s; scaleY = s
                        alpha = if (chosen) 1f else o
                    })
                }
            }
        }
    }
}

/** 丸いアイコン。選んでいるものは、縁がクッキー形に変わる（絵は傾けない）。 */
@Composable
private fun SourceIcon(source: FeedSource, chosen: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val form by animateFloatAsState(if (chosen) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "feedSourceShape")
    Box(modifier.size(ICON).graphicsLayer { shape = CookieEdge(form); clip = true }, contentAlignment = Alignment.Center) {
        if (source.icon != null) FeedSiteIcon(source.icon, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(if (chosen) colors.primary else colors.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(source.glyph), contentDescription = null, tint = if (chosen) colors.onPrimary else colors.onSecondaryContainer, modifier = Modifier.size(Dimens.actionIcon + Spacing.xs))
        }
    }
}

/** 丸（0）からクッキー（1）まで。ばねの行き過ぎもそのまま形に出る。 */
private class CookieEdge(private val form: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = size.minDimension / 2f
        val depth = COOKIE_DEPTH * form
        return Outline.Generic(Path().apply {
            for (i in 0 until COOKIE_POINTS) {
                val t = i / COOKIE_POINTS.toFloat() * 2f * PI.toFloat()
                val k = r * (1f - abs(depth) + depth * cos(COOKIE_PETALS * t + form * 0.6f))
                val x = size.width / 2f + cos(t) * k
                val y = size.height / 2f + sin(t) * k
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        })
    }
}

/**
 * 指の近くほど広く取る並べ方（px）。全部の長さは指の位置で変わらない。数が多くて [stepMin] より詰まるときだけ、幅より長くなる（端で送る）。
 * [icon] はいちばん大きいときの大きさ、[reach] は大きくなる範囲。
 */
internal class SourceLens(val count: Int, private val icon: Float, private val reach: Float, private val stepMin: Float) {
    private val edges = FloatArray(count + 1)
    private var madeFor = Triple(Float.NaN, Float.NaN, Float.NaN)

    fun length(width: Float): Float = max(width, count * stepMin)

    /** [i] 番目の左と右の端。[finger] は並びの左端からの指の位置、[near] は大きくする度合い（0〜1）。 */
    fun slot(i: Int, finger: Float, width: Float, near: Float): Pair<Float, Float> {
        make(finger, width, near)
        return edges[i] to edges[i + 1]
    }

    /** [finger] の下にある番号。 */
    fun at(finger: Float, width: Float, near: Float): Int {
        make(finger, width, near)
        for (i in 0 until count) if (finger < edges[i + 1]) return i
        return count - 1
    }

    private fun make(finger: Float, width: Float, near: Float) {
        val key = Triple(finger, width, near)
        if (key == madeFor) return
        madeFor = key
        val length = length(width)
        val step = length / count
        // 詰まっているほど、指の所を強く広げる
        val gain = (icon / step * 1.5f - 1f).coerceIn(0.6f, 3f) * near.coerceIn(0f, 1f)
        var sum = 0f
        for (i in 0 until count) {
            edges[i] = sum
            val d = (finger - step * (i + 0.5f)) / reach
            sum += 1f + gain * exp(-d * d)
        }
        edges[count] = sum
        for (i in 0..count) edges[i] *= length / sum
    }
}

/** ピルの大きさ。一覧の終わりは、この分だけ下を空ける。 */
internal val FEED_PILL_ROOM = 58.dp + 16.dp

private val HEIGHT = 58.dp
private val WIDTH = 352.dp
private val INSET = 8.dp
private val ICON = 46.dp
private val REACH = 52.dp
/** サイトが多いときの、1 つの幅の下限（指で選び分けられる幅）。 */
private val STEP_MIN = 18.dp
private const val SLOT_FILL = 0.94f
private val SCROLL_PER_SECOND = 280.dp
/** 閉じているときの、アイコンの真ん中と大きさ・名前の始まり。 */
private val CLOSED_CENTER = 33.dp
private const val CLOSED_SCALE = 40f / 46f
private val SPREAD_FROM = 10.dp
private val NAME_START = 62.dp
private val NAME_MAX = 200.dp
private val BUBBLE_HEIGHT = 44.dp
private val BUBBLE_GAP = 12.dp
private const val OPACITY_LEAST = 0.82f
/** 押しただけのとき、開いたままにしておく時間。 */
private const val STAY_MS = 2600L
private const val COOKIE_DEPTH = 0.07f
private const val COOKIE_PETALS = 9
private const val COOKIE_POINTS = 90

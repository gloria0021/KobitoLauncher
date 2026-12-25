package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.cookie
import kotlin.math.abs
import kotlin.math.sign

/**
 * 記事を長押しで浮かせて、そのまま左へ払って非表示・右へ払って保存（案 A。マスター選択 2026-12-25。モック kobitolauncher-feed-hide）。
 * 長押しが決まるまでの横の動きは、今までどおり面の出し入れに渡すので、カレンダー・ホームへの動きとぶつからない。
 * 値は px で、画面の右が正。[side] は書く向き（右から左なら -1）で、左右の意味も入れ替わる。
 */
@Stable
internal class FeedSwipe(private val go: Float, private val still: Float, private val side: Float) {
    enum class Verdict { Save, Hide, Nothing }

    /** 指で浮かせている。 */
    var lifted by mutableStateOf(false)
        private set
    /** 払い出している・もう出た（触れない）。 */
    var leaving by mutableStateOf(false)
        private set
    /** 離すと何が起きるか（-1 は非表示、1 は保存、0 は無し）。 */
    var zone by mutableIntStateOf(0)
        private set
    private var drag by mutableFloatStateOf(0f)
    private val settle = Animatable(0f)
    private var moved = false

    /** カードのずれ（描く所で読む）。 */
    val x: Float get() = if (lifted) drag else settle.value
    /** 浮かせてから、指がはっきり動いた。 */
    val hasMoved: Boolean get() = moved

    fun grab() { drag = 0f; zone = 0; moved = false; lifted = true }

    /** 指が浮かせた所から [dx]・[dy] 動いた。離したときの結果が変わったら true。 */
    fun move(dx: Float, dy: Float): Boolean {
        if (abs(dx) > still || abs(dy) > still) moved = true
        // 境を越えた後は、少し重くなる
        drag = if (abs(dx) <= go) dx else sign(dx) * (go + (abs(dx) - go) * PAST)
        val d = dx * side
        // 境目で震えないように、入ったら少し戻るまで保つ
        val next = when { d <= -go -> -1; d >= go -> 1; abs(d) < go * KEEP -> 0; else -> if (zone.toFloat().sign == d.sign) zone else 0 }
        return (next != zone).also { zone = next }
    }

    /** 離した。動かさずに離したら保存、動かして戻したら何もしない。 */
    fun verdict(): Verdict = when { zone < 0 -> Verdict.Hide; zone > 0 || !moved -> Verdict.Save; else -> Verdict.Nothing }

    suspend fun back(spec: FiniteAnimationSpec<Float>, instant: Boolean) {
        settle.snapTo(drag); lifted = false; zone = 0
        if (instant) settle.snapTo(0f) else settle.animateTo(0f, spec)
    }

    /** 左（右から左へ書く言語では右）へ抜けていく。 */
    suspend fun leave(width: Float, instant: Boolean) {
        leaving = true
        settle.snapTo(drag); lifted = false
        val out = -side * width * 1.05f
        if (instant) settle.snapTo(out) else settle.animateTo(out, spring(1f, 620f, 4f))
    }

    companion object {
        /** 決まるまでの長さと、動いたとみなすまでの長さ。 */
        val GO: Dp = 84.dp
        val STILL: Dp = 12.dp
        private const val PAST = 0.55f
        private const val KEEP = 0.84f
    }
}

/** カードがずれた所に見える下地。保存は始まりの側、非表示は終わりの側に印が育ち、境を越えると色が付く。 */
@Composable
internal fun BoxScope.FeedSwipeUnder(swipe: FeedSwipe, side: Float, width: () -> Float) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val save by animateFloatAsState(if (swipe.zone > 0) 1f else 0f, motion.fastSpatialSpec(), label = "feedSwipeSave")
    val hide by animateFloatAsState(if (swipe.zone < 0) 1f else 0f, motion.fastSpatialSpec(), label = "feedSwipeHide")
    // 抜けていく間に下地も消える（空になった場所を、下の記事が詰める）
    fun shown() = 1f - ((abs(swipe.x) / width().coerceAtLeast(1f) - 0.4f) / 0.5f).coerceIn(0f, 1f)
    Box(Modifier.matchParentSize().drawBehind {
        val x = swipe.x * side
        if (x == 0f) return@drawBehind
        val on = if (x > 0f) save else hide
        drawRect(lerp(colors.surfaceContainer, if (x > 0f) colors.primaryContainer else colors.secondaryContainer, on.coerceIn(0f, 1f)), alpha = shown())
    })
    @Composable
    fun mark(icon: Int, start: Boolean, on: () -> Float, active: Boolean) {
        val path = remember { Path() }
        val tint by animateColorAsState(if (active) colors.onPrimary else colors.onSurface, motion.fastEffectsSpec(), label = "feedSwipeTint")
        Box(
            Modifier.align(if (start) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = MARK_EDGE).size(MARK)
                .graphicsLayer {
                    val d = swipe.x * side * if (start) 1f else -1f
                    val t = ((d - 14.dp.toPx()) / (FeedSwipe.GO - 14.dp).toPx()).coerceIn(0f, 1f)
                    val s = (t * t * (3f - 2f * t) * 0.72f + 0.28f * on()).coerceAtLeast(0f)
                    scaleX = s; scaleY = s
                    rotationZ = (1f - s.coerceAtMost(1f)) * if (start) -90f else 90f
                    alpha = if (d > 0f) shown() else 0f
                }
                .drawBehind { val k = on().coerceIn(0f, 1f); if (k > 0f) cookie(path, center, size.minDimension / 2f, 40f * k, colors.primary.copy(alpha = k)) },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp)) }
    }
    mark(R.drawable.ic_huge_bookmark, start = true, { save }, swipe.zone > 0)
    mark(R.drawable.ic_huge_view_off, start = false, { hide }, swipe.zone < 0)
}

private val MARK = 52.dp
private val MARK_EDGE = 20.dp

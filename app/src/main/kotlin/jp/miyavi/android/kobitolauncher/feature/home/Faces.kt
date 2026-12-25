package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.CREASE_WAVE_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.CREASE_WAVE_STIFFNESS
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin

/**
 * 広い画面（折りたたみの内側・タブレット）の 2 面（specs/005-foldable。マスター選択 2026-12-25。モック kobitolauncher-foldable）。
 * 横に並ぶ面（奥の面・手前の面・ホームの 1 ページ目・2 ページ目…）を 1 本の帯とみなし、閉じた画面では 1 面、広い画面では隣り合う 2 面を見せる。
 * 面は引き伸ばさない。番号は帯の先頭（右へ引いて最後に出る面）から数える。
 */
internal object Faces {
    /** 2 面にする広さ。端末の種類ではなく、使える広さで決める（分割表示で狭くなれば 1 面に戻る）。 */
    fun two(width: Dp, height: Dp): Boolean = width >= MIN_WIDTH && height >= MIN_HEIGHT

    /** 2 面のときの、始まりの側（左）に来られる最後の番号。ページが 1 つでも、隣に空きのページを並べる。 */
    fun last(sides: Int, pages: Int): Int = sides + maxOf(pages, 2) - 2

    /** [face] を見ていて開いたとき、左に来る番号。ホーム 1 ならホーム 1・2。ほかは見ていた面が右に残る（先頭の面だけは左へ寄る）。 */
    fun opened(face: Int, sides: Int, pages: Int): Int = if (face == sides) home(sides) else (face - 1).coerceIn(0, last(sides, pages))

    /** [left] が左にある 2 面から閉じたとき、残る番号。ホーム 1・2 ならホーム 1、ほかは右の面が残る。 */
    fun closed(left: Int, sides: Int, pages: Int): Int = if (left == home(sides)) sides else (left + 1).coerceIn(0, sides + pages.coerceAtLeast(1) - 1)

    /** ふだんの並び・ホームボタンで戻る所。ホームの 1・2 ページ目（隣の面は、右へ引いて出す。マスター指定 2026-12-25）。 */
    fun home(sides: Int): Int = sides

    /** [first] が一番左に見えているとき、開いている隣の面の数と、ホームの最初のページ。 */
    fun openSides(first: Int, sides: Int): Int = (sides - first).coerceIn(0, sides)
    fun page(first: Int, sides: Int): Int = (first - sides).coerceAtLeast(0)

    private val MIN_WIDTH = 600.dp
    private val MIN_HEIGHT = 480.dp
}

/** 見えているホームのページ 1 つ。[grid] は格子、[from]〜[to] は面の横の範囲（ルートの座標）。 */
class PageSlot(val page: Int, val grid: Rect, val from: Float, val to: Float)

/** 広い画面の折り目の横の位置（px）。1 面なら null。メニューなどを、折り目をまたがずに置く。 */
val LocalCrease = staticCompositionLocalOf<Float?> { null }

/** 開ききったとき、折り目から両側へ一度だけ走る弾み。値は描く所で読む。 */
@Stable
class CreaseWave {
    private val at = Animatable(1f)

    suspend fun run() {
        at.snapTo(0f)
        at.animateTo(1f, androidx.compose.animation.core.spring(1f, CREASE_WAVE_STIFFNESS))
    }

    /** 折り目から [x]（px。右が正）、高さ [y]（割合）にある物の横のずれ（dp）。 */
    fun shift(x: Float, y: Float): Float {
        val t = at.value
        if (t >= 1f) return 0f
        val far = abs(x) / REACH
        val u = (t * (1f + WIDTH) - far - abs(y - 0.5f) * LATE) / WIDTH
        return if (u <= 0f || u >= 1f) 0f else sign(x) * CREASE_WAVE_DP * sin(u * PI.toFloat()) * exp(-far)
    }

    private companion object {
        /** 弾みが届く長さ（px）・一度に膨らむ幅（届く長さに対する割合）・上下の端の遅れ。 */
        const val REACH = 1300f
        const val WIDTH = 0.6f
        const val LATE = 0.3f
    }
}

/**
 * 広い画面のページの点。隣の面の印とページの点を 1 列に並べ、見えている 2 つを長い印で囲む（窓の広さをそのまま見せる）。
 * [sides] は奥から順の隣の面（カレンダーなら true）、[first] は一番左に見えているものの番号（途中の値も。描く所で読む）。
 */
@Composable
internal fun PaneIndicator(pager: PagerState, sides: List<Boolean>, first: () -> Float, modifier: Modifier = Modifier, color: Color) {
    val count = sides.size + pager.pageCount
    val d = Dimens.pageIndicatorDot
    val step = d * STEP
    val description = stringResource(R.string.page_indicator_cd, pager.currentPage + 1, pager.pageCount)
    Spacer(
        modifier.size(step * (count - 1) + d * 2, d).clearAndSetSemantics { contentDescription = description }.drawBehind {
            val unit = d.toPx()
            fun x(i: Float) = (unit + i * step.toPx()).let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
            val left = (first() + pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, (count - 2).coerceAtLeast(0).toFloat())
            val idle = color.copy(alpha = IDLE)
            for (i in 0 until count) {
                if (i > left - 0.6f && i < left + 1.6f) continue
                val c = Offset(x(i.toFloat()), size.height / 2f)
                when (sides.getOrNull(i)) {
                    null -> drawCircle(idle, unit / 2f, c)
                    true -> { val w = unit * 0.27f; drawRoundRect(idle, c - Offset(unit / 2f - w / 2f, unit / 2f - w / 2f), Size(unit - w, unit - w), CornerRadius(unit * 0.28f), Stroke(w)) }
                    false -> {
                        val h = unit * 0.38f
                        drawRoundRect(idle, c - Offset(unit * 0.66f, unit / 2f), Size(unit * 1.33f, h), CornerRadius(h / 2f))
                        drawRoundRect(idle, c - Offset(unit * 0.66f, h - unit / 2f), Size(unit * 0.83f, h), CornerRadius(h / 2f))
                    }
                }
            }
            val a = minOf(x(left), x(left + 1f)) - unit
            drawRoundRect(color.copy(alpha = ACTIVE), Offset(a, 0f), Size(step.toPx() + unit * 2f, size.height), CornerRadius(unit / 2f))
        },
    )
}

private const val STEP = 2.6f
private const val ACTIVE = 0.9f
private const val IDLE = 0.35f

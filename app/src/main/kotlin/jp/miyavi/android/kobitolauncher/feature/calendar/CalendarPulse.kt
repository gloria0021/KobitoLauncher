package jp.miyavi.android.kobitolauncher.feature.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarSky
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 「今」の印が応える動き。面が開ききった・ビューが替わった・予定が始まった、の 1 回ごとに [kick] で起き、ばねで収まったら止まる
 * （動かし続けない。憲章 V）。値は描く所で読む。
 */
@Stable
class CalendarPulse {
    /** 印の光と大きさ。 */
    val glow = Animatable(0f)
    /** 印の回り（度）。9 枚の花びらなので、40 度で元と同じ形。 */
    val spin = Animatable(0f)
    /** 日ビューの今の線のしなり（弦の 1 次と 2 次の揺れ。dp）。 */
    val bend = Animatable(0f)
    val ripple = Animatable(0f)
    /** 予定が無い日のめくりの子の揺れ（度。EmptyDay.kt）。 */
    val sway = Animatable(0f)
    /** その帽子の先の揺れ（-1〜1）。体より少し遅れて付いてくる。 */
    val tail = Animatable(0f)

    suspend fun kick(strength: Float = 1f) = coroutineScope {
        launch { glow.animateTo(0f, spring(0.5f, 90f), initialVelocity = 7f * strength) }
        launch { spin.snapTo(spin.value % PETAL_TURN); spin.animateTo(PETAL_TURN * 2, spring(0.5f, 120f)) }
        launch { bend.animateTo(0f, spring(0.13f, 900f), initialVelocity = 380f * strength) }
        launch { sway.animateTo(0f, spring(0.16f, 42f), initialVelocity = 95f * strength) }
        launch { kotlinx.coroutines.delay(TAIL_LATE_MS); tail.animateTo(0f, spring(0.12f, 42f), initialVelocity = 6.5f * strength) }
        launch { ripple.animateTo(0f, spring(0.11f, 2300f), initialVelocity = -230f * strength) }
    }

    private companion object {
        const val PETAL_TURN = 40f
        const val TAIL_LATE_MS = 220L
    }
}

/** 「今」のカードの水面の、[x]（カードの左の端から）での上下（px）。線の印につながる左端は揺らさない。 */
internal fun DrawScope.wave(x: Float, pulse: CalendarPulse): Float {
    val high = 3.5.dp.toPx() * (1f + 1.2f * pulse.glow.value.coerceIn(-1f, 1.5f))
    val turn = pulse.spin.value / 40f * 2f * Math.PI.toFloat()
    return kotlin.math.sin(x / 132.dp.toPx() * 2f * Math.PI.toFloat() + turn) * high * (x / 64.dp.toPx()).coerceAtMost(1f)
}

/** 線が今に着くときの、進んだ割合（タイムラインと日ビューで共通）。 */
internal const val LINE_ARRIVES = 0.92f

/** 線の先を下りていく光。[from]（始まりの時刻）から [y] へ、後ろに [trail] の色の尾を引く。明るい画面で白い光は見えないので、[glow] は後ろに合わせて選ぶ。[part] は進んだ割合で、出始めと着く手前で消える。 */
internal fun DrawScope.comet(x: Float, from: Float, y: Float, width: Float, part: Float, trail: Color, glow: Color) {
    val a = kotlin.math.sin((part / LINE_ARRIVES).coerceIn(0f, 1f) * Math.PI.toFloat())
    if (a <= 0.01f) return
    val tail = maxOf(from, y - 110.dp.toPx())
    if (y > tail + 1f) drawLine(Brush.verticalGradient(listOf(trail.copy(alpha = 0f), trail), tail, y), Offset(x, tail), Offset(x, y), width, StrokeCap.Round, alpha = a)
    halo(Offset(x, y), 30.dp.toPx(), glow, a * 0.7f)
}

/**
 * 縦の線を、高さごとの横のずれ [shift]（この絵の中の高さ → px）を付けて引く。面を出し入れする間、線も同じ高さの予定と一緒に動く。
 */
internal fun DrawScope.rail(path: Path, brush: Brush, x: Float, from: Float, to: Float, width: Float, alpha: Float = 1f, shift: (Float) -> Float) {
    if (shift(from) == 0f && shift(to) == 0f && shift((from + to) / 2f) == 0f) {
        drawLine(brush, Offset(x, from), Offset(x, to), width, StrokeCap.Round, alpha = alpha)
        return
    }
    path.rewind()
    for (i in 0..RAIL_STEPS) {
        val y = from + (to - from) * i / RAIL_STEPS
        if (i == 0) path.moveTo(x + shift(y), y) else path.lineTo(x + shift(y), y)
    }
    drawPath(path, brush, alpha, Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private const val RAIL_STEPS = 40

internal fun smooth(from: Float, to: Float, v: Float): Float {
    val t = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 輪郭の無い、柔らかい光。 */
internal fun DrawScope.halo(center: Offset, radius: Float, color: Color, alpha: Float) {
    if (alpha <= 0.01f || radius <= 0f) return
    drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center, alpha = alpha.coerceAtMost(1f))
}

/** 日の出。[rise]（0〜1）で下から昇り、後光が開く。[center] は線の上の点で、半円はその少し上に載る。 */
internal fun DrawScope.sun(center: Offset, size: Float, rise: Float, warm: Boolean) {
    if (rise <= 0f) return
    val k = size / VIEW
    if (warm) halo(center - Offset(0f, size * 0.12f), size * 0.8f, CalendarSky.sun, 0.35f * rise)
    translate(center.x - size / 2f, center.y - size * 0.62f + size * 0.5f * (1f - rise)) {
        scale(k, k, Offset.Zero) {
            clipRect(-VIEW, -VIEW, VIEW * 2, 33f) {
                rotate(-60f * (1f - rise), Offset(24f, 27f)) {
                    scale(0.4f + 0.6f * rise, 0.4f + 0.6f * rise, Offset(24f, 27f)) { drawPath(SunRays, CalendarSky.sun, alpha = rise, style = RayStroke) }
                }
                drawCircle(Brush.verticalGradient(0f to CalendarSky.sunTop, 0.45f to CalendarSky.sun, 1f to CalendarSky.sun.copy(alpha = 0f), startY = 15f, endY = 33f), 12f, Offset(24f, 27f), alpha = rise)
                halo(Offset(24f, 23.5f), 10f, CalendarSky.sunCore, 0.9f * rise)
            }
        }
    }
}

/** 三日月。[rise] で傾きながら現れる。 */
internal fun DrawScope.moon(center: Offset, size: Float, rise: Float, bright: Boolean) {
    if (rise <= 0f) return
    if (bright) halo(center, size * 1.1f, CalendarSky.moon, 0.5f * rise)
    val k = size / VIEW * rise.coerceAtLeast(0f)
    rotate(50f * (1f - rise), center) {
        translate(center.x - 23.3f * k, center.y - 24f * k) {
            scale(k, k, Offset.Zero) { drawPath(Moon, Brush.linearGradient(listOf(CalendarSky.moon, CalendarSky.moonLight), Offset(8f, 42f), Offset(42f, 8f)), alpha = rise.coerceIn(0f, 1f)) }
        }
    }
}

private const val VIEW = 48f
private val RayStroke = Stroke(2.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
private val SunRays = PathParser().parsePathString("M8.59,21.99L3.27,20.26M14.48,13.89L11.19,9.36M24,10.8L24,5.2M33.52,13.89L36.81,9.36M39.41,21.99L44.73,20.26").toPath()
private val Moon = PathParser().parsePathString("M17.13,7.11A19,19 0,1 0,42.10,23.72A15,15 0,0 1,17.13,7.11Z").toPath()

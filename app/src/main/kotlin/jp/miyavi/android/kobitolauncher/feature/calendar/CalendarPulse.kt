package jp.miyavi.android.kobitolauncher.feature.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarSky
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 「今」の印が応える動き。面が開ききった・ビューが替わった・予定が始まった、の 1 回ごとに [kick] で起き、ばねで収まったら止まる
 * （動かし続けない。憲章 V）。値は描く所で読む。
 */
@Stable
class CalendarPulse {
    /** 線を走る光の進み（0〜1。1 は出ていない）。 */
    val light = Animatable(1f)
    /** 印の光と大きさ。 */
    val glow = Animatable(0f)
    /** 印の回り（度）。9 枚の花びらなので、40 度で元と同じ形。 */
    val spin = Animatable(0f)
    /** 日ビューの今の線のしなり（弦の 1 次と 2 次の揺れ。dp）。 */
    val bend = Animatable(0f)
    val ripple = Animatable(0f)

    suspend fun kick(strength: Float = 1f) = coroutineScope {
        launch { light.snapTo(0f); light.animateTo(1f, spring(1f, LIGHT_STIFFNESS)) }
        launch { glow.animateTo(0f, spring(0.5f, 90f), initialVelocity = 7f * strength) }
        launch { spin.snapTo(spin.value % PETAL_TURN); spin.animateTo(PETAL_TURN * 2, spring(0.5f, 120f)) }
        launch { bend.animateTo(0f, spring(0.13f, 900f), initialVelocity = 380f * strength) }
        launch { ripple.animateTo(0f, spring(0.11f, 2300f), initialVelocity = -230f * strength) }
    }

    private companion object {
        const val LIGHT_STIFFNESS = 34f
        const val PETAL_TURN = 40f
    }
}

/** 線が今に着くときの、引き出した割合（タイムラインと日ビューで共通）。 */
internal const val LINE_ARRIVES = 0.92f

internal fun smooth(from: Float, to: Float, v: Float): Float {
    val t = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 9 枚のクッキー形（今いる所の印）。 */
internal fun DrawScope.cookie(path: Path, center: Offset, radius: Float, turn: Float, color: Color) {
    if (radius <= 0f) return
    path.rewind()
    for (i in 0 until COOKIE_POINTS) {
        val a = i / COOKIE_POINTS.toFloat() * 2f * PI.toFloat()
        val r = radius * (1f + 0.1f * cos(9f * a))
        val b = a + turn * PI.toFloat() / 180f
        val x = center.x + cos(b) * r
        val y = center.y + sin(b) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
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

private const val COOKIE_POINTS = 72
private const val VIEW = 48f
private val RayStroke = Stroke(2.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
private val SunRays = PathParser().parsePathString("M8.59,21.99L3.27,20.26M14.48,13.89L11.19,9.36M24,10.8L24,5.2M33.52,13.89L36.81,9.36M39.41,21.99L44.73,20.26").toPath()
private val Moon = PathParser().parsePathString("M17.13,7.11A19,19 0,1 0,42.10,23.72A15,15 0,0 1,17.13,7.11Z").toPath()

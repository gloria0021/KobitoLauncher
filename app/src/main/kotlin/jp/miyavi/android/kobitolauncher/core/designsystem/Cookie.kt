package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 9 枚のクッキー形（カレンダーの今の印・記事を保存したときの印）。 */
internal fun DrawScope.cookie(path: Path, center: Offset, radius: Float, turn: Float, color: Color, depth: Float = 0.1f) {
    if (radius <= 0f) return
    path.rewind()
    for (i in 0 until COOKIE_POINTS) {
        val a = i / COOKIE_POINTS.toFloat() * 2f * PI.toFloat()
        val r = radius * (1f + depth * cos(9f * a))
        val b = a + turn * PI.toFloat() / 180f
        val x = center.x + cos(b) * r
        val y = center.y + sin(b) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

private const val COOKIE_POINTS = 72

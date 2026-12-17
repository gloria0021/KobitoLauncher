package jp.miyavi.android.genericlauncher.core.designsystem

import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import jp.miyavi.android.genericlauncher.core.model.IconShape

/**
 * アプリのアイコンの形（AGENTS.md 2.5）。サークルとスクエアの 2 つだけ。
 * スクエアの角の丸みは一辺の 28%（Pixel の「シェイプ」の 2 番目と実機で見比べて決める初期値）。
 */
const val SQUARE_CORNER_FRACTION = 0.28f

/** 形を持たない古いアイコンを白い台に載せるときの大きさ。 */
const val LEGACY_ICON_SCALE = 0.7f

fun IconShape.composeShape(): RoundedCornerShape = when (this) {
    IconShape.Circle -> CircleShape
    IconShape.Square -> RoundedCornerShape(percent = (SQUARE_CORNER_FRACTION * 100).toInt())
}

/** 絵を切り抜く Path（アイコンを描くとき。一辺 [size] px）。 */
fun IconShape.path(size: Float): Path = Path().apply {
    when (this@path) {
        IconShape.Circle -> addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW)
        IconShape.Square -> {
            val r = size * SQUARE_CORNER_FRACTION
            addRoundRect(RectF(0f, 0f, size, size), r, r, Path.Direction.CW)
        }
    }
}

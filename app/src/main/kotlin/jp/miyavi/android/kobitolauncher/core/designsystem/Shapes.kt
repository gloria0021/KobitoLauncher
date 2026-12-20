package jp.miyavi.android.kobitolauncher.core.designsystem

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import jp.miyavi.android.kobitolauncher.core.model.IconShape

/**
 * アプリのアイコンの形（AGENTS.md 2.5）。通常・サークル・スクエアの 3 つ。
 * スクエアの角の丸みは一辺の 28%（Pixel の「シェイプ」の 2 番目と実機で見比べて決める初期値）。
 */
const val SQUARE_CORNER_FRACTION = 0.28f

/** くすみのアイコンの彩度（元の 50% を残す。マスター指定 2026-12-20。70% から変更。モック kobitolauncher-muted-icons）。 */
const val MUTED_ICON_SATURATION = 0.5f

/** 形を持たない古いアイコンを白い台に載せるときの大きさ。 */
const val LEGACY_ICON_SCALE = 0.7f

/**
 * 端末のアイコンの形（通常のときにアダプティブアイコンを切り抜く形。公開の API の AdaptiveIconDrawable.getIconMask）。
 * 押した反応・件数の位置・透過効果の台は、この形に近い角丸の四角で描く（[cornerFraction]）。
 */
object SystemIconMask {
    /** 一辺 100 の形。取れなければ円。 */
    val path: Path by lazy {
        runCatching { AdaptiveIconDrawable(null, null).iconMask }.getOrNull()?.takeUnless { it.isEmpty }
            ?: Path().apply { addCircle(MASK_SIZE / 2f, MASK_SIZE / 2f, MASK_SIZE / 2f, Path.Direction.CW) }
    }

    /**
     * 形に近い角丸の四角の、角の丸みの割合（0〜0.5）。左上の角から中心へ向かう対角線で、初めて形の中に入る点から求める。
     * 角の丸み r の角丸の四角なら、その点は角から r(1 - 1/√2) の所。
     */
    val cornerFraction: Float by lazy {
        runCatching {
            val bounds = RectF().also { path.computeBounds(it, true) }
            val region = Region().apply {
                setPath(path, Region(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt() + 1, bounds.bottom.toInt() + 1))
            }
            val side = bounds.width()
            var d = 0f
            while (d < side / 2f && !region.contains((bounds.left + d).toInt(), (bounds.top + d).toInt())) d += 0.5f
            (d / (1f - SQRT_HALF) / side).coerceIn(0f, 0.5f)
        }.getOrDefault(0.5f)
    }

    private const val MASK_SIZE = 100f
    private const val SQRT_HALF = 0.70710677f
}

/** 形の角の丸みの割合（一辺に対して。円は 0.5）。 */
val IconShape.cornerFraction: Float
    get() = when (this) {
        IconShape.Normal -> SystemIconMask.cornerFraction
        IconShape.Circle -> 0.5f
        IconShape.Square -> SQUARE_CORNER_FRACTION
    }

fun IconShape.composeShape(): RoundedCornerShape = when (this) {
    IconShape.Circle -> CircleShape
    else -> RoundedCornerShape(percent = (cornerFraction * 100).toInt())
}

/** 絵を切り抜く Path（アイコンを描くとき。一辺 [size] px）。 */
fun IconShape.path(size: Float): Path = when (this) {
    IconShape.Normal -> Path(SystemIconMask.path).apply {
        val bounds = RectF().also { SystemIconMask.path.computeBounds(it, true) }
        // 形は一辺 100 の枠で決まる（形の外枠ではなく枠で拡大する）
        val scale = size / maxOf(100f, bounds.right, bounds.bottom)
        transform(Matrix().apply { setScale(scale, scale) })
    }
    IconShape.Circle -> Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) }
    IconShape.Square -> Path().apply {
        val r = size * SQUARE_CORNER_FRACTION
        addRoundRect(RectF(0f, 0f, size, size), r, r, Path.Direction.CW)
    }
}

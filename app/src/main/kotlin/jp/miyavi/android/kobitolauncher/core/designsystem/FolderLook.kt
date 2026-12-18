package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * フォルダの見た目（マスター選択 2026-12-18。モック kobitolauncher-folder-sizes）。紙のフォルダの形で、
 * 後ろの板（左上にタブ）と、少し下げて重ねた前の板（中身）の 2 枚。小（1×1）は案 A、大（2×2）はタブに名前と件数。
 */
data class FolderColors(
    /** 後ろの板とタブ（テーマの色をうっすら混ぜる）。 */
    val back: Color,
    /** 前の板。 */
    val flap: Color,
    /** 前の板の上の縁の光。 */
    val rim: Color,
    /** タブの文字。 */
    val onBack: Color,
)

@Composable
fun folderColors(): FolderColors {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    return if (dark) {
        FolderColors(
            back = c.primary.copy(alpha = FOLDER_BACK_ALPHA_DARK),
            flap = glassTint().copy(alpha = FOLDER_FLAP_ALPHA_DARK),
            rim = c.onSurface.copy(alpha = FOLDER_RIM_ALPHA_DARK),
            onBack = c.onSurface,
        )
    } else {
        FolderColors(
            back = c.primaryContainer.copy(alpha = FOLDER_BACK_ALPHA_LIGHT),
            flap = c.surfaceContainerLowest.copy(alpha = FOLDER_FLAP_ALPHA_LIGHT),
            rim = c.surfaceContainerLowest.copy(alpha = FOLDER_RIM_ALPHA_LIGHT),
            onBack = c.onPrimaryContainer,
        )
    }
}

/**
 * 後ろの板の形: 左上のタブ（幅 [tabWidth]、高さ [tabHeight]）と本体を 1 つの形にする。タブの右下は内側へ丸めて本体へつなぐ。
 * 本体の角は [corner]、タブの角は [tabCorner]。
 */
class FolderBackShape(
    private val tabWidth: Dp,
    private val tabHeight: Dp,
    private val corner: Dp,
    private val tabCorner: Dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val w = size.width
        val h = size.height
        val th = tabHeight.toPx().coerceAtMost(h / 2)
        val tw = tabWidth.toPx().coerceIn(th, w * MAX_TAB_FRACTION)
        val r = corner.toPx().coerceAtMost(minOf(w, h - th) / 2)
        val rt = tabCorner.toPx().coerceAtMost(minOf(tw, th) / 2)
        // つなぎ目の内側の丸み（タブの高さを超えない）
        val rj = (th * JOIN_FRACTION).coerceAtMost(rt * 2)
        val p = Path().apply {
            moveTo(0f, rt)
            arcTo(Rect(0f, 0f, rt * 2, rt * 2), 180f, 90f, false)
            lineTo(tw - rt, 0f)
            arcTo(Rect(tw - rt * 2, 0f, tw, rt * 2), 270f, 90f, false)
            lineTo(tw, th - rj)
            // 内側へ丸めて本体の上の辺へ
            arcTo(Rect(tw, th - rj * 2, tw + rj * 2, th), 180f, -90f, false)
            lineTo(w - r, th)
            arcTo(Rect(w - r * 2, th, w, th + r * 2), 270f, 90f, false)
            lineTo(w, h - r)
            arcTo(Rect(w - r * 2, h - r * 2, w, h), 0f, 90f, false)
            lineTo(r, h)
            arcTo(Rect(0f, h - r * 2, r * 2, h), 90f, 90f, false)
            close()
        }
        Outline.Generic(p)
    }

    private companion object {
        const val MAX_TAB_FRACTION = 0.74f
        const val JOIN_FRACTION = 0.5f
    }
}

/** 後ろの板・前の板の不透明度（テーマの役割の色に掛ける）。 */
private const val FOLDER_BACK_ALPHA_DARK = 0.30f
private const val FOLDER_FLAP_ALPHA_DARK = 0.55f
private const val FOLDER_RIM_ALPHA_DARK = 0.14f
private const val FOLDER_BACK_ALPHA_LIGHT = 0.62f
private const val FOLDER_FLAP_ALPHA_LIGHT = 0.62f
private const val FOLDER_RIM_ALPHA_LIGHT = 0.7f

/** 大のフォルダの寸法。 */
object FolderDimens {
    val tabHeight = 24.dp
    val tabCorner = 12.dp
    val corner = 24.dp
    /** 前の板を後ろの板の上の辺から下げる量。 */
    val flapDrop = 7.dp
    val flapCorner = 22.dp
    val rimWidth = 1.dp
    val tabPadding = 12.dp
    val tabGap = 2.dp
    val flapPadding = 6.dp
    /** 件数の文字の濃さ。 */
    const val COUNT_ALPHA = 0.65f
    /** 前の板の 1 区画に対するアイコンの大きさ。 */
    const val ICON_FILL = 0.86f
}

/** 小のフォルダ（アイコンの大きさに対する割合）。 */
object SmallFolderRatio {
    /** 高さ（幅はアイコンの大きさ）。 */
    const val HEIGHT = 0.9f
    const val TAB_WIDTH = 0.38f
    const val TAB_HEIGHT = 0.16f
    const val CORNER = 0.26f
    const val TAB_CORNER = 0.1f
    /** 前の板の上の辺（後ろの板の上の辺から、高さに対する割合）。 */
    const val FLAP_TOP = 0.24f
    const val FLAP_CORNER = 0.24f
    /** 前の板に並べる 4 つの小さなアイコン（前の板の高さに対する割合）。 */
    const val TILE = 0.34f
    /** 小さなアイコンの間（小さなアイコンに対する割合）。 */
    const val TILE_GAP = 0.18f
}

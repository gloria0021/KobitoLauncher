package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.materialkolor.hct.Hct

/**
 * フォルダの見た目（マスター選択 2026-12-18。モック kobitolauncher-folder-sizes）。紙のフォルダの形で、
 * 後ろの板（左上にタブ）と、少し下げて重ねた前の板（中身）の 2 枚。小（1×1）は案 A、大（2×2）はタブに名前と件数。
 */
data class FolderColors(
    /** 後ろの板（肩）と「+n」の面。前の板より一段濃い。 */
    val back: Color,
    /** 前の板。指定が無ければ、ほかの面と同じ色味。 */
    val flap: Color,
    /** 後ろの板の色の上の文字。 */
    val onBack: Color,
)

/**
 * 透過効果がオフなら、テーマの色の明度を下げたベタ塗り（マスター指定 2026-12-24）: ライトは補助色を明度 [FOLDER_TONE_LIGHT] まで下げた色
 * （Pixel Launcher と同じ 80 では明るかった。マスター指摘 2026-12-24）、ダークは暗い面の色。オンのときは、ほかの面と同じガラスのまま変えない。
 */
@Composable
fun folderColors(): FolderColors {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    return when {
        LocalGlass.current.plain && dark -> FolderColors(back = c.surfaceContainerHighest, flap = c.surfaceContainer, onBack = c.onSurface)
        LocalGlass.current.plain -> {
            val flap = remember(c.secondaryFixedDim) { c.secondaryFixedDim.atTone(FOLDER_TONE_LIGHT) }
            FolderColors(back = lerp(flap, c.onSecondaryFixedVariant, FOLDER_BACK_SHADE), flap = flap, onBack = c.onSecondaryFixed)
        }
        dark -> FolderColors(back = c.primary.copy(alpha = FOLDER_BACK_ALPHA_DARK), flap = Color.Unspecified, onBack = c.onSurface)
        else -> FolderColors(back = c.primaryContainer.copy(alpha = FOLDER_BACK_ALPHA_LIGHT), flap = Color.Unspecified, onBack = c.onPrimaryContainer)
    }
}

/** 色味はそのままで、明度（HCT の tone。0〜100）だけを変えた色。 */
internal fun Color.atTone(tone: Double): Color = Hct.fromInt(toArgb()).let { Color(Hct.from(it.hue, it.chroma, tone).toInt()) }

/** 前の板の面。 */
@Composable
fun folderSpec(): SurfaceSpec = commonSpec(CommonOpacity.folder, GlassSource.WallpaperOnly).copy(tint = folderColors().flap)

/**
 * 後ろの板の、見えている所だけの形（案 B「肩の段差」。マスター選択 2026-12-18）。取っ手は作らず、上の辺の左側（幅 [shoulderWidth]）だけを
 * [stepHeight] 持ち上げ、なめらかな S 字（幅 [rampWidth]）で前の板の上の辺へつなぐ。下の縁は、前の板の左上の丸い角（[corner]）に沿って
 * 左の辺まで下ろす。前の板の下へは [TUCK] だけ入れる（継ぎ目を出さず、ガラスの下からも覗かせない）。
 * 前は大きさいっぱいの板を途中で薄れさせていて、角の丸みが終わる前に左の縁が途切れて見えた（マスター指摘 2026-12-26）。
 */
class FolderBackShape(
    private val shoulderWidth: Dp,
    private val rampWidth: Dp,
    private val stepHeight: Dp,
    private val corner: Dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val w = size.width
        val h = size.height
        // どの大きさでも範囲が逆転しないようにそろえる（狭く描くと肩が入らず、coerceIn で落ちていた。2026-12-18）
        val step = stepHeight.toPx().coerceIn(0f, h / 4)
        val r = corner.toPx().coerceIn(0f, (minOf(w, h - step) / 2).coerceAtLeast(0f))
        val sw = shoulderWidth.toPx().coerceIn(r, (w - r * 2).coerceAtLeast(r))
        val k = rampWidth.toPx().coerceIn(0f, (w - sw - r).coerceAtLeast(0f))
        val t = TUCK.toPx().coerceAtMost(r / 2)
        val p = Path().apply {
            moveTo(0f, r)
            arcTo(Rect(0f, 0f, r * 2, r * 2), 180f, 90f, false)
            lineTo(sw, 0f)
            // 肩から前の板の上の辺へ、なめらかに下りる
            cubicTo(sw + k * RAMP_CONTROL, 0f, sw + k * (1f - RAMP_CONTROL), step, sw + k, step)
            // 前の板の縁の少し内側を、上の辺から左の辺へ戻る
            lineTo(sw + k, step + t)
            lineTo(r, step + t)
            arcTo(Rect(t, step + t, r * 2 - t, step + r * 2 - t), 270f, -90f, false)
            lineTo(0f, step + r)
            close()
        }
        Outline.Generic(p)
    }

    private companion object {
        const val RAMP_CONTROL = 0.5f
        val TUCK = 0.5.dp
    }
}

/** 透過効果がオフでライトのときの、前の板の明度。 */
internal const val FOLDER_TONE_LIGHT = 72.0
/** 後ろの板を、前の板よりどれだけ濃くするか。 */
private const val FOLDER_BACK_SHADE = 0.28f
/** 透過効果がオンのときの、後ろの板の不透明度（テーマの役割の色に掛ける）。 */
private const val FOLDER_BACK_ALPHA_DARK = 0.30f
private const val FOLDER_BACK_ALPHA_LIGHT = 0.62f

/** 大のフォルダの寸法（案 B）。 */
object FolderDimens {
    /** 肩（持ち上げた左側）の幅・つなぎの幅・高さ。 */
    val shoulderWidth = 40.dp
    /** つなぎは広く取り、なだらかに下ろす（急に盛り上がって見えた。マスター指摘 2026-12-18）。 */
    val rampWidth = 34.dp
    /** 段差は前の板の上の辺と同じ高さ、角も前の板と同じ丸み（右側は前の板と縁がそろい、肩だけが見える）。 */
    val stepHeight = 13.dp
    val corner = 22.dp
    /** 前の板の上の辺（後ろの板の上の辺から）。肩の段差より少し下げて、肩を覗かせる。 */
    val flapTop = 13.dp
    val flapCorner = 22.dp
    val rimWidth = 1.dp
    val flapPadding = 6.dp
    /** 前の板の左上の名前の行。 */
    val nameHeight = 20.dp
    val namePadding = 8.dp
    val nameGap = 4.dp
    /** 名前と件数の濃さ。 */
    const val NAME_ALPHA = 0.9f
    const val COUNT_ALPHA = 0.55f
    /**
     * 前の板の 1 区画に対するアイコンの大きさ。外側の余白をアイコンの格子にそろえたので、中は少し小さくして、
     * 中のアイコンの間（約 15dp）が外の間（アイコンどうしの間）より狭くなるようにする（まとまりに見える。マスター指摘 2026-12-19）。
     */
    const val ICON_FILL = 0.8f
}

/** 小のフォルダ（アイコンの大きさに対する割合。案 B）。 */
object SmallFolderRatio {
    /** 高さ（幅はアイコンの大きさ）。 */
    const val HEIGHT = 0.9f
    const val SHOULDER_WIDTH = 0.32f
    const val RAMP_WIDTH = 0.3f
    /** 段差の高さ（高さに対する割合。前の板の上の辺と同じ）。 */
    const val STEP = 0.13f
    /** 角の丸み（前の板と同じ）。 */
    const val CORNER = 0.25f
    /** 前の板の上の辺（高さに対する割合）。 */
    const val FLAP_TOP = 0.13f
    const val FLAP_CORNER = 0.25f
    /** 前の板に並べる 4 つの小さなアイコン（前の板の高さに対する割合）。 */
    const val TILE = 0.32f
    /** 小さなアイコンの間（小さなアイコンに対する割合）。 */
    const val TILE_GAP = 0.28f
}

/** 小のフォルダの前の板に並ぶ小さなアイコンの場所（表紙の真ん中から。アイコンの大きさに対する割合）。飛び込む先と描く所で同じものを使う。 */
object FolderSlots {
    const val SHOWN = 4
    const val TILE = SmallFolderRatio.HEIGHT * (1f - SmallFolderRatio.FLAP_TOP) * SmallFolderRatio.TILE
    private const val STEP = TILE * (1f + SmallFolderRatio.TILE_GAP) / 2f
    /** 前の板の真ん中（表紙の真ん中より少し下）。 */
    private const val MIDDLE = SmallFolderRatio.HEIGHT * SmallFolderRatio.FLAP_TOP / 2f

    /** [count] 個を見せているときの [index] 番目。1 つだけなら真ん中、見せない番号（5 つ目から）も真ん中。 */
    fun offset(index: Int, count: Int): androidx.compose.ui.geometry.Offset {
        val shown = count.coerceAtMost(SHOWN)
        if (shown <= 1 || index >= SHOWN) return androidx.compose.ui.geometry.Offset(0f, MIDDLE)
        val y = if (shown <= 2) MIDDLE else MIDDLE + if (index < 2) -STEP else STEP
        return androidx.compose.ui.geometry.Offset(if (index % 2 == 0) -STEP else STEP, y)
    }
}

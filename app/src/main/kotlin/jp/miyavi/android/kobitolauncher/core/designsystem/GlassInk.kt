package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.compositionLocalOf
import android.graphics.Bitmap
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.TextStyle
import androidx.core.graphics.ColorUtils

/**
 * 透過効果の面の上の文字と印の色（マスター指摘 2026-12-19: ライトで暗い壁紙の上のメニュー・バブル・フォルダの名前が沈んだ）。
 * 面は薄いので、後ろに実際に見える色（面の色味を、その高さの壁紙の色に重ねた色）で、テーマの文字の色とその反転の
 * 読める方を選ぶ。テーマの明暗では決めない（検索欄の G と同じ考え方）。
 */

/** 壁紙の上から下への色の帯。[colors] は各帯の横いっぱいの平均、[cells] は各帯を左右 [CELLS] つに分けた平均。壁紙から 1 回だけ作る。 */
@Immutable
class WallpaperBands(private val colors: IntArray, private val cells: IntArray = IntArray(0)) {
    /** 画面の高さに対する割合 [top]〜[bottom] の平均の色（壁紙は画面の高さいっぱいに描く）。 */
    fun average(top: Float, bottom: Float): Color = mean(colors, 1, 0, top, bottom)

    /** 同じ高さの、左右に分けたそれぞれの色。左右で明暗が大きく違う壁紙では、平均だけを見ると文字の沈む所を見落とす。 */
    fun across(top: Float, bottom: Float): List<Color> = if (cells.isEmpty()) listOf(average(top, bottom)) else List(CELLS) { mean(cells, CELLS, it, top, bottom) }

    private fun mean(from: IntArray, step: Int, offset: Int, top: Float, bottom: Float): Color {
        val n = from.size / step
        val first = (top.coerceIn(0f, 1f) * n).toInt().coerceIn(0, n - 1)
        val last = (bottom.coerceIn(0f, 1f) * n).toInt().coerceIn(first, n - 1)
        var r = 0f
        var g = 0f
        var b = 0f
        for (i in first..last) {
            val c = from[i * step + offset]
            r += android.graphics.Color.red(c)
            g += android.graphics.Color.green(c)
            b += android.graphics.Color.blue(c)
        }
        val k = (last - first + 1) * 255f
        return Color(r / k, g / k, b / k)
    }

    companion object {
        const val COUNT = 24
        /** 帯を左右に分ける数。 */
        private const val CELLS = 4
        private const val SAMPLE_WIDTH = 16

        /** 小さく縮めてから帯ごとに平均する（一気に 1 画素へ縮めると、数か所しか拾わない）。 */
        fun of(bitmap: Bitmap): WallpaperBands {
            val rowsPerBand = 4
            val small = Bitmap.createScaledBitmap(bitmap, SAMPLE_WIDTH, COUNT * rowsPerBand, true)
            val px = IntArray(SAMPLE_WIDTH * COUNT * rowsPerBand)
            small.getPixels(px, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, COUNT * rowsPerBand)
            if (small !== bitmap) small.recycle()
            /** [band] 番目の帯の、横 [from] から [width] 画素の平均。 */
            fun mean(band: Int, from: Int, width: Int): Int {
                var r = 0
                var g = 0
                var b = 0
                for (y in band * rowsPerBand until (band + 1) * rowsPerBand) for (x in from until from + width) {
                    val c = px[y * SAMPLE_WIDTH + x]
                    r += android.graphics.Color.red(c)
                    g += android.graphics.Color.green(c)
                    b += android.graphics.Color.blue(c)
                }
                val count = rowsPerBand * width
                return android.graphics.Color.rgb(r / count, g / count, b / count)
            }
            val wide = SAMPLE_WIDTH / CELLS
            return WallpaperBands(IntArray(COUNT) { mean(it, 0, SAMPLE_WIDTH) }, IntArray(COUNT * CELLS) { mean(it / CELLS, it % CELLS * wide, wide) })
        }
    }
}

/** 画面の高さの割合 top〜bottom の後ろに見える壁紙の色（ダークの暗さ込み）。ホームが与える。null なら決めない（テーマのまま）。 */
fun interface WallpaperTone {
    fun at(top: Float, bottom: Float): Color

    /** 同じ高さの、左右に分けたそれぞれの色（分からなければ [at] だけ）。 */
    fun across(top: Float, bottom: Float): List<Color> = listOf(at(top, bottom))
}

val LocalWallpaperTone = staticCompositionLocalOf<WallpaperTone?> { null }

/**
 * カレンダーとフィードで、壁紙と文字の間に敷く色（濃さ込み）。ダークではいつも暗い色を敷いて文字を白くする（壁紙の明るさだけで決めていて、
 * 明るい壁紙ではダークでもライトと同じ見え方だった。マスター指摘 2026-12-26）。ライトでは壁紙全体の明るさで決める（明るい壁紙には明るい色、暗い壁紙には暗い色）。
 * 濃さは透過効果の不透明度に付いて変わり、文字が沈む薄さまでは下げない（案 C。マスター選択 2026-12-26）。
 * 上と下・左と右で明るさが大きく違う壁紙では、どこでも文字が読める所まで濃くする（コードレビュー 2026-12-26）。
 */
fun sideVeil(back: WallpaperTone, colors: ColorScheme, opacity: Int): Color {
    val (dark, light) = listOf(colors.surface, colors.inverseSurface).sortedBy { it.luminance() }
    val whole = back.at(0f, 1f)
    val whiteInk = colors.surface.luminance() < 0.5f || contrast(OnWallpaper, whole) >= contrast(dark, whole)
    val veil = if (whiteInk) dark else light
    val ink = if (whiteInk) OnWallpaper else listOf(colors.onSurface, colors.inverseOnSurface).minBy { it.luminance() }
    val backs = List(SIDE_VEIL_SAMPLES) { back.across(it / SIDE_VEIL_SAMPLES.toFloat(), (it + 1) / SIDE_VEIL_SAMPLES.toFloat()) }.flatten()
    var a = maxOf(SIDE_VEIL_LEAST, opacity / 100f)
    while (a < 1f && backs.any { contrast(ink, veil.copy(alpha = a).compositeOver(it)) < SIDE_VEIL_CONTRAST }) a += 0.02f
    return veil.copy(alpha = a.coerceAtMost(1f))
}
private const val SIDE_VEIL_SAMPLES = 12
/** 控えめな文字の下限（[QUIET_CONTRAST]）に、帯の間の細かい明暗の分だけ余裕を持つ。 */
private const val SIDE_VEIL_CONTRAST = 5.0
private const val SIDE_VEIL_LEAST = 0.35f

/** 面が画面のどの高さにあるか（割合）。測るまでは画面全体。 */
@Stable
class GlassBand {
    var top by mutableFloatStateOf(0f)
    var bottom by mutableFloatStateOf(1f)
}

@Composable
fun rememberGlassBand(): GlassBand = remember { GlassBand() }

/**
 * 動くシートの中の要素が、シートが止まったときにいる所（窓に対する割合）。開く途中の位置で決めると、色が毎フレーム変わる。
 * シートに [restingSheet]、要素に [restsIn] を付ける。
 */
@Stable
class RestingSpot {
    val band = GlassBand()
    /** 要素の左端と右端。 */
    var left by mutableFloatStateOf(0f)
    var right by mutableFloatStateOf(1f)
    internal var sheet: androidx.compose.ui.layout.LayoutCoordinates? = null
}

fun Modifier.restingSheet(spot: RestingSpot): Modifier = onPlaced { spot.sheet = it }

/** [top] は、止まったシートの上端（px）。 */
fun Modifier.restsIn(spot: RestingSpot, top: Float): Modifier = onGloballyPositioned { c ->
    val sheet = spot.sheet?.takeIf { it.isAttached } ?: return@onGloballyPositioned
    val root = generateSequence(c) { it.parentLayoutCoordinates }.last()
    val h = root.size.height.toFloat()
    val w = root.size.width.toFloat()
    if (h <= 0f || w <= 0f) return@onGloballyPositioned
    val y = sheet.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero).y + top
    val x = root.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero).x
    spot.band.top = y / h
    spot.band.bottom = (y + c.size.height) / h
    spot.left = x / w
    spot.right = (x + c.size.width) / w
}

/** 同じ高さの、横の位置 [x]（0〜1）に見える壁紙の色。 */
internal fun WallpaperTone.beside(band: GlassBand, x: Float): Color =
    across(band.top, band.bottom).let { it[(x * it.size).toInt().coerceIn(0, it.lastIndex)] }

/** 壁紙 [wall] の上で、面の形が周りから見分けられる（明るさの比が [goal]）まで、[bar] を濃くする。[max] より濃くはしない。[under] は [bar] の下の面。 */
internal fun standOut(bar: Color, under: Color, wall: Color, goal: Double = STAND_OUT, max: Float = STAND_OUT_MAX): Color {
    var a = bar.alpha
    while (a < max && contrast(bar.copy(alpha = a).compositeOver(under).compositeOver(wall), wall) < goal) a = (a + 0.02f).coerceAtMost(max)
    return bar.copy(alpha = a)
}
/** 棚（黒 20%）よりはっきり見え、上に明るい G が載る差。 */
private const val STAND_OUT = 2.3
private const val STAND_OUT_MAX = 0.7f

/** この要素の高さを [band] に知らせる（窓の高さに対する割合）。 */
fun Modifier.glassBand(band: GlassBand): Modifier = onGloballyPositioned { c ->
    val root = generateSequence(c) { it.parentLayoutCoordinates }.last()
    val h = root.size.height.toFloat()
    if (h > 0f) {
        val r = c.boundsInRoot()
        band.top = r.top / h
        band.bottom = r.bottom / h
    }
}

/** 薄い面の文字に付ける、反対の明るさのにじみ（混じった後ろでも字の形を保つ）。null なら付けない。 */
val LocalGlassTextShadow = staticCompositionLocalOf<Shadow?> { null }

/** 透過効果の面の上の、文字だけのボタンの色（[GlassInk] が後ろの色に合わせて決める）。面の外では null。 */
private val LocalGlassAccent = compositionLocalOf<Color?> { null }

/** 透過効果の面の上の、選んでいる印の色。テーマの差し色の明るい方と濃い方から、後ろの色に対してはっきり見える方（文字ではないので、文字の色には替えない）。 */
private val LocalGlassMark = compositionLocalOf<Color?> { null }

@Composable
fun glassMark(): Color = LocalGlassMark.current ?: MaterialTheme.colorScheme.primary

/** 透過効果の面の上の、文字だけのボタン（お知らせの「元に戻す」など）。色は後ろの色に対して読めるものを選ぶ。 */
@Composable
fun GlassTextButton(label: String, onClick: () -> Unit) {
    val color = LocalGlassAccent.current ?: MaterialTheme.colorScheme.primary
    TextButton(onClick = onClick, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
        Text(label, style = MaterialTheme.typography.labelLarge.onGlass())
    }
}

/** 透過効果の面の上の文字の形（にじみを足す）。 */
@Composable
fun TextStyle.onGlass(): TextStyle = LocalGlassTextShadow.current?.let { copy(shadow = it) } ?: this

/**
 * [spec] の面の上の中身。後ろに見える色に対して、テーマの文字の色よりその反転の方が読めるなら、面の上だけ
 * 明暗の役割（surface / onSurface / onSurfaceVariant）を反転する。面そのもの（glassSurface）はこの外で描く。
 */
@Composable
fun GlassInk(spec: SurfaceSpec, band: GlassBand, content: @Composable () -> Unit) = GlassInk(spec.effectiveColor(), band, content)

/**
 * 面の色味が重なっている（検索欄が面の上に載るなど）ときは、重ねた色 [face] で決める。
 * 明暗が反転してもしなくても、壁紙の色がまだ無くても、同じ形で組む（提供する値だけを変える）。形が変わると中身が
 * 作り直され、入力中の欄がフォーカスを失い、開いた項目が閉じていた（コードレビュー 2026-12-19）。
 */
@Composable
fun GlassInk(face: Color, band: GlassBand, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tone = LocalWallpaperTone.current
    // 面の位置は開く動きの間は毎フレーム変わる。明暗が切り替わったときだけ組み直す（AGENTS.md 2.8）
    val inverted by remember(face, tone, colors) {
        derivedStateOf { tone != null && shouldInvertInk(colors.onSurface, colors.flippedInk, face.compositeOver(tone.at(band.top, band.bottom))) }
    }
    // 文字だけのボタンの色。明暗を反転した面の上では、テーマの primary も沈むので反転側の色にする（マスター指摘 2026-12-23）
    val accent by remember(face, tone, colors) {
        derivedStateOf {
            if (tone == null) colors.primary else {
                val back = face.compositeOver(tone.at(band.top, band.bottom))
                if (inverted) readableAccent(colors.inversePrimary, colors.flippedInk, back) else readableAccent(colors.primary, colors.onSurface, back)
            }
        }
    }
    val mark by remember(face, tone, colors) {
        derivedStateOf {
            if (tone == null) colors.primary
            else face.compositeOver(tone.at(band.top, band.bottom)).let { back -> listOf(colors.primary, colors.inversePrimary).maxBy { contrast(it, back) } }
        }
    }
    val flipped = remember(colors) { colors.invertedNeutrals() }
    val scheme = if (inverted) flipped else colors
    val shadow = if (tone != null && face.alpha < THIN_FACE) {
        val halo = if (scheme.onSurface.luminance() > 0.5f) colors.scrim.copy(alpha = HALO_DARK_ALPHA) else Color.White.copy(alpha = HALO_LIGHT_ALPHA)
        Shadow(halo, androidx.compose.ui.geometry.Offset.Zero, HALO_BLUR)
    } else null
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, LocalGlassTextShadow provides shadow, LocalGlassAccent provides accent, LocalGlassMark provides mark, content = content)
    }
}

/** 透過効果の面を描き、その高さを [band] に知らせる（GlassInk と組で使う）。 */
fun Modifier.glassPanel(spec: SurfaceSpec, shape: androidx.compose.foundation.shape.RoundedCornerShape, band: GlassBand): Modifier =
    glassSurface(spec, shape).glassBand(band)

/**
 * 壁紙の上に直接載せる印（ホームのページの点など）の色。その高さの壁紙に対して、壁紙の上の白と、テーマの濃い文字の色の
 * 読める方を取る（テーマの文字の色のままだと、ライトで暗い壁紙の上で沈んだ。マスター指摘 2026-12-19）。
 */
@Composable
fun wallpaperInk(band: GlassBand): Color {
    val tone = LocalWallpaperTone.current ?: return OnWallpaper
    val colors = MaterialTheme.colorScheme
    val darkInk = if (colors.onSurface.luminance() < colors.inverseOnSurface.luminance()) colors.onSurface else colors.inverseOnSurface
    val ink by remember(tone, darkInk) {
        derivedStateOf {
            val backdrop = tone.at(band.top, band.bottom)
            if (contrast(OnWallpaper, backdrop) >= contrast(darkInk, backdrop)) OnWallpaper else darkInk
        }
    }
    return ink
}

/** テーマの文字の色 [ink] より、その反転 [inverse] の方が [backdrop] の上で読めるか（少しの差では反転しない）。 */
internal fun shouldInvertInk(ink: Color, inverse: Color, backdrop: Color): Boolean =
    contrast(inverse, backdrop) > contrast(ink, backdrop) * INK_FLIP_MARGIN

/** 差し色 [accent] が [backdrop] の上で WCAG AA を割るなら、面の文字の色 [ink] にする。 */
internal fun readableAccent(accent: Color, ink: Color, backdrop: Color): Color = if (contrast(accent, backdrop) >= ACCENT_CONTRAST) accent else ink

/**
 * 画面の高さの割合 [top]〜[bottom] のどこに置いても、上の文字がはっきり読める濃さまで、面の不透明度を上げる。
 * 中くらいの明るさの壁紙では、薄い面の上だと白でも黒でも沈むため（マスター指摘 2026-12-23）。もう読める壁紙なら変えない。
 */
@Composable
fun SurfaceSpec.readable(top: Float, bottom: Float): SurfaceSpec {
    val tone = LocalWallpaperTone.current
    val colors = MaterialTheme.colorScheme
    val tint = this.tint.takeOrElse { glassTint() }
    val least = opacity
    if (tone == null || LocalGlass.current.plain) return this
    val need = remember(tone, colors, tint, least, top, bottom) {
        val backs = List(READ_SAMPLES) { tone.at(top + (bottom - top) * it / READ_SAMPLES, top + (bottom - top) * (it + 1) / READ_SAMPLES) }
        readableOpacity(least, tint, colors.onSurface, colors.flippedInk, backs)
    }
    return copy(opacity = need)
}

/** [backs] のどの色の上でも、[tint] の面に載る文字（[GlassInk] と同じ選び方）が [READ_CONTRAST] 以上で読める、いちばん薄い不透明度。 */
internal fun readableOpacity(least: Float, tint: Color, ink: Color, inverse: Color, backs: List<Color>, goal: Double = READ_CONTRAST): Float {
    var a = least
    while (a < READ_OPACITY_MAX) {
        val ok = backs.all { b -> tint.copy(alpha = a).compositeOver(b).let { face -> contrast(if (shouldInvertInk(ink, inverse, face)) inverse else ink, face) >= goal } }
        if (ok) return a
        a += 0.02f
    }
    return maxOf(least, READ_OPACITY_MAX)
}

/**
 * スクロールで動くカードの、透過効果の面の色（濃さ込み）。文字の明暗がカードごとに変わらないよう、文字は [ink] のままで、画面のどの高さでも
 * 読める濃さに 1 つで決める。透過効果を使えないとき（オフ・省電力モード・強さ 0・壁紙の色が分からない）は null（ベタ塗りにする）。
 */
@Composable
fun cardGlassFace(tint: Color, ink: Color): Color? {
    val env = LocalGlass.current
    val tone = LocalWallpaperTone.current
    // 暗い壁紙でもカードの形が背景に溶けない濃さを残す
    val least = maxOf(menuSpec().opacity, CARD_OPACITY_MIN)
    if (tone == null || env.plain || !env.real || env.commonStrength <= 0) return null
    return remember(tone, tint, ink, least) {
        val backs = List(CARD_SAMPLES) { tone.at(it / CARD_SAMPLES.toFloat(), (it + 1) / CARD_SAMPLES.toFloat()) }
        // 差し色の面は、面と文字の差がもともと小さいことがある。その 8 割を上限の目標にする
        tint.copy(alpha = readableOpacity(least, tint, ink, ink, backs, minOf(CARD_CONTRAST, contrast(ink, tint) * 0.8)))
    }
}

/** 壁紙の上に直接載る文字の、反対の明るさのにじみ。中くらいの明るさの壁紙でも、字の形が沈まない。 */
@Composable
fun wallpaperHalo(ink: Color): Shadow =
    Shadow(if (ink.luminance() > 0.5f) MaterialTheme.colorScheme.scrim.copy(alpha = HALO_DARK_ALPHA) else Color.White.copy(alpha = HALO_LIGHT_ALPHA), androidx.compose.ui.geometry.Offset.Zero, HALO_BLUR)

internal fun contrast(a: Color, b: Color): Double =
    ColorUtils.calculateContrast(a.copy(alpha = 1f).toArgb(), b.copy(alpha = 1f).toArgb())

/**
 * 反転した面の文字の色。`inverseOnSurface` は、標準・カスタムのテーマ（MaterialKolor）では中くらいの灰色で、暗い壁紙の上で沈んだ
 * （2026-12-23）。どのテーマでも文字の色と反対の端にある `surface` を使う。
 */
private val ColorScheme.flippedInk: Color get() = surface

/** 明暗の役割だけを反転した色（M3 の inverse の役割を使う。塗りのボタンの primary などはそのまま）。 */
private fun ColorScheme.invertedNeutrals(): ColorScheme = copy(
    surface = inverseSurface,
    onSurface = flippedInk,
    onSurfaceVariant = flippedInk.copy(alpha = INVERSE_VARIANT_ALPHA).compositeOver(inverseSurface),
    inverseSurface = surface,
    inverseOnSurface = onSurface,
)

/** 反転するのは、反転の方がこの倍以上読めるとき（境目で行ったり来たりしない）。 */
private const val INK_FLIP_MARGIN = 1.15
private const val ACCENT_CONTRAST = 4.5
/** 壁紙の上の面の文字の、目標の明暗の差（にじみや縁の光で目減りするので、AA の 4.5 より余裕を持つ）。 */
private const val READ_CONTRAST = 6.0
/** 壁紙に直接載る、控えめな文字の明暗の差の下限（WCAG AA）。 */
internal const val QUIET_CONTRAST = 4.5
private const val READ_OPACITY_MAX = 0.8f
private const val READ_SAMPLES = 6
/** カードには薄めの文字（サイトの名前・読んだ記事）も載るので、もう少し余裕を持つ。 */
private const val CARD_CONTRAST = 7.0
private const val CARD_SAMPLES = 12
private const val CARD_OPACITY_MIN = 0.5f
/** 面の色味の不透明度がこれより薄いと、文字ににじみを付ける。 */
private const val THIN_FACE = 0.5f
private const val HALO_DARK_ALPHA = 0.45f
private const val HALO_LIGHT_ALPHA = 0.6f
private const val HALO_BLUR = 8f
private const val INVERSE_VARIANT_ALPHA = 0.78f

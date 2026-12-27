package jp.miyavi.android.kobitolauncher.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.compositeOver
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 検索欄の G（マスター指定 2026-12-18。Pixel のホームと同じく、テーマの色で塗った G）。
// G の形は端末の Google アプリのテーマアイコン（アダプティブアイコンの単色の層）から取る。ランチャーがアプリのアイコンを
// 出すのと同じ扱いで、ロゴの画像を APK に入れない。Google アプリが無い・単色の層が無いときは検索の印にする。

/** 検索欄の G の大きさ。 */
val SEARCH_MARK_SIZE = 24.dp

private const val GOOGLE_PACKAGE = "com.google.android.googlequicksearchbox"

/** 単色の層を描く大きさ（px）。検索欄の印は 24dp 前後なので、これで足りる。 */
private const val MARK_RENDER_PX = 192

/** 一度作った G の形（アプリの中で 1 つ）。Google アプリが更新されても形はほぼ変わらないので、作り直さない。 */
@Volatile private var cachedMark: ImageBitmap? = null
@Volatile private var markMissing = false

/**
 * G の形の切り抜き（透明度だけ意味を持つ）。単色の層は 108dp の中の真ん中に小さく描かれているので、
 * 描いた所の外枠で切り詰める。
 */
private fun loadMark(context: Context): ImageBitmap? {
    cachedMark?.let { return it }
    if (markMissing) return null
    val mark = runCatching {
        val icon = context.packageManager.getApplicationIcon(GOOGLE_PACKAGE) as? AdaptiveIconDrawable ?: return@runCatching null
        val mono = icon.monochrome ?: return@runCatching null
        val full = Bitmap.createBitmap(MARK_RENDER_PX, MARK_RENDER_PX, Bitmap.Config.ARGB_8888)
        mono.setBounds(0, 0, MARK_RENDER_PX, MARK_RENDER_PX)
        mono.draw(Canvas(full))
        val pixels = IntArray(MARK_RENDER_PX * MARK_RENDER_PX).also { full.getPixels(it, 0, MARK_RENDER_PX, 0, 0, MARK_RENDER_PX, MARK_RENDER_PX) }
        var left = MARK_RENDER_PX; var top = MARK_RENDER_PX; var right = -1; var bottom = -1
        for (y in 0 until MARK_RENDER_PX) for (x in 0 until MARK_RENDER_PX) {
            if (pixels[y * MARK_RENDER_PX + x] ushr 24 > 16) {
                if (x < left) left = x; if (x > right) right = x
                if (y < top) top = y; if (y > bottom) bottom = y
            }
        }
        if (right < left) return@runCatching null
        // 正方形に切る（縦横の長い方に合わせ、真ん中に置く）
        val side = maxOf(right - left, bottom - top) + 1
        val cx = (left + right) / 2; val cy = (top + bottom) / 2
        val sx = (cx - side / 2).coerceIn(0, MARK_RENDER_PX - side)
        val sy = (cy - side / 2).coerceIn(0, MARK_RENDER_PX - side)
        Bitmap.createBitmap(full, sx, sy, side, side).also { if (it !== full) full.recycle() }.asImageBitmap()
    }.getOrNull()
    if (mark == null) markMissing = true else cachedMark = mark
    return mark
}

/**
 * 検索欄の G。Pixel のホームと同じく、公式の 4 色の G（上: 赤・左: 黄・下: 緑・右と横棒: 青）を、テーマの色の 4 つの役に
 * 置き換え、中心から回るグラデーションで境目を溶かして塗る（単色・2 色の斜めでは安っぽかった。マスター指摘 2026-12-18）。
 * 動かさない（AGENTS.md 2.8）。G が取れないときは検索の印（primary）。
 */
@Composable
fun GoogleMark(
    size: Dp,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    /** G のすぐ後ろの面の色（不透明度込み）。null なら透過効果の色味。 */
    surface: Color? = null,
    /** G の後ろに実際に見える色（壁紙まで重ねた色）が分かっていれば、それ。null なら [surface] をホームの一番下の壁紙の色に重ねる。 */
    behind: Color? = null,
) {
    val context = LocalContext.current
    val mark by produceState(cachedMark, context) { if (value == null) value = withContext(Dispatchers.Default) { loadMark(context.applicationContext) } }
    val colors = MaterialTheme.colorScheme
    val image = mark
    if (image == null) {
        Icon(painterResource(R.drawable.ic_huge_search), contentDescription = contentDescription, tint = colors.primary, modifier = modifier.size(size))
        return
    }
    // G の後ろに実際に見えている色（ピルの面の色を、後ろの壁紙の色の上に重ねた色）で、明るい G か濃い G かを決める。
    // テーマの明暗では決めない（ライトでピルが薄いと後ろは暗い壁紙になり、濃い G が沈んだ。マスター指摘 2026-12-18）
    val wall = LocalWallpaperBackdrop.current
    val face = surface ?: glassTint()
    val backdrop = behind ?: if (wall == null) face.copy(alpha = 1f) else face.compositeOver(wall)
    val stops = remember(backdrop, colors) { googleMarkStops(MarkRoles.of(colors), backdrop) }
    Image(
        image,
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val brush = Brush.sweepGradient(*stops, center = this.size.center)
                val bar = stops.first().second
                val barTop = this.size.height * (0.5f - MARK_BAR_HALF)
                val barSize = androidx.compose.ui.geometry.Size(this.size.width / 2f, this.size.height * MARK_BAR_HALF * 2f)
                onDrawWithContent {
                    drawContent()
                    // G の形の中だけを回るグラデーションで塗る
                    drawRect(brush, blendMode = BlendMode.SrcIn)
                    // 横棒は 1 色（中心のそばは回る色が乱れるため。Pixel も横棒は 1 色）。中心より右の帯にあるのは横棒と右の弧だけ
                    drawRect(bar, topLeft = androidx.compose.ui.geometry.Offset(this.size.width / 2f, barTop), size = barSize, blendMode = BlendMode.SrcAtop)
                }
            },
    )
}

/**
 * G を塗るテーマの色。深い側（明るい後ろの上で使う tone 30〜40）と明るい側（暗い後ろの上で使う tone 80〜90）を、
 * テーマの明暗に関係なく取り出す（ライトの primary とダークの primary は明暗が逆なので）。
 */
internal data class MarkRoles(
    val deepPrimary: Color, val deepSecondary: Color, val deepTertiary: Color, val darkInk: Color,
    val lightPrimary: Color, val lightSecondary: Color, val lightTertiary: Color, val lightInk: Color,
) {
    companion object {
        fun of(c: androidx.compose.material3.ColorScheme): MarkRoles {
            // 面（surface）の明るさでは見分けない。透過効果の面の上では文字のために面と文字の明暗だけが入れ替わり（GlassInk）、
            // 深い側と明るい側を取り違えて灰色になった（2026-12-27）
            val themeDark = c.primary.luminance() > c.inversePrimary.luminance()
            val (deepInk, lightInk) = listOf(c.surface, c.onSurface).sortedBy { it.luminance() }
            return if (themeDark) MarkRoles(
                c.primaryContainer, c.secondaryContainer, c.tertiaryContainer, deepInk,
                c.primary, c.secondary, c.tertiary, lightInk,
            ) else MarkRoles(
                c.primary, c.secondary, c.tertiary, deepInk,
                c.inversePrimary, c.secondaryContainer, c.tertiaryContainer, lightInk,
            )
        }
    }
}

/**
 * G の 4 つの部分の色と、回るグラデーションの止め位置（3 時の向きから時計回り、1 周 = 1）。
 * Pixel のホーム（ライト）から拾った並び: 上 = primary、下 = primary を少し後ろへ溶かした色、
 * 左 = secondary を後ろへ半分溶かした淡い色、右下と横棒 = primary の色相を HCT で 20° 回した色（以前は tertiary。壁紙によっては
 * tertiary の色相が primary から大きく離れ、紫の G の右だけ黄土色に浮いた。マスター指摘・指定 2026-12-22）。境目は 25〜35° かけて溶かす。
 * 上と下は後ろに対して 4:1、右は 3:1、左は 2:1 を下回らない（左は Pixel でも淡い差し色）。
 */
internal fun googleMarkStops(r: MarkRoles, backdrop: Color): Array<Pair<Float, Color>> {
    val bg = backdrop.copy(alpha = 1f)
    val lightBehind = bg.luminance() > BACKDROP_LIGHT
    val ink = if (lightBehind) r.darkInk else r.lightInk
    val primary = if (lightBehind) r.deepPrimary else r.lightPrimary
    val secondary = if (lightBehind) r.deepSecondary else r.lightSecondary
    // 右は primary の色相を回し、明るさと彩度は primary のまま（同系色の差し色。tertiary の明るさの段と同じ側を使う）
    val tertiary = hueTurned(primary, MARK_RIGHT_HUE_TURN)
    val top = contrastAtLeast(primary, bg, ink, MARK_MAIN_CONTRAST)
    val bottom = contrastAtLeast(lerp(primary, bg, MARK_BOTTOM_SOFTEN), bg, ink, MARK_MAIN_CONTRAST)
    val left = contrastAtLeast(lerp(secondary, bg, MARK_LEFT_SOFTEN), bg, ink, MARK_LEFT_CONTRAST)
    val right = contrastAtLeast(lerp(tertiary, bg, MARK_RIGHT_SOFTEN), bg, ink, MARK_RIGHT_CONTRAST)
    return arrayOf(
        0f to right,        // 横棒（3 時）
        0.13f to right,     // 右下の弧
        0.21f to bottom,
        0.36f to bottom,    // 下の弧
        0.44f to left,
        0.53f to left,      // 左の弧
        0.63f to top,
        0.88f to top,       // 上の弧（右上の切れ目まで）
        0.93f to right,     // 切れ目（G の無い所）で横棒の色へ戻す
        1f to right,
    )
}

/** 横棒を 1 色で塗り直す帯の半分の高さ（G の高さに対する割合。Pixel の G の横棒は中心の上下 0.09〜0.1）。 */
private const val MARK_BAR_HALF = 0.11f
/** 後ろの色がこれより明るければ深い色の G にする（相対輝度）。 */
private const val BACKDROP_LIGHT = 0.4f
/** 下の弧を後ろへ溶かす割合（上の弧より一段明るく見せる）。 */
private const val MARK_BOTTOM_SOFTEN = 0.15f
/** 左の弧を後ろへ溶かす割合（淡い差し色）。 */
private const val MARK_LEFT_SOFTEN = 0.5f
/**
 * 右の弧と横棒の色を、primary から回す色相（度。見た目の色相 HCT で）。HSL で 40° 回すと、オレンジの primary が黄色へ飛んで
 * 浮いた（マスター指摘 2026-12-22）。HCT は見た目の色相の差がそろうので、小さく回せば同系色のまま差が見える。
 */
private const val MARK_RIGHT_HUE_TURN = -20.0

/**
 * [c] の色相を [degrees] だけ回した色（HCT。明るさ（トーン）と鮮やかさはそのまま）。回した先が黄色なら逆へ回す
 * （黄色は暗い所では濁り、明るい所では白に溶けて浮く）。
 */
private fun hueTurned(c: Color, degrees: Double): Color {
    val hct = com.materialkolor.hct.Hct.fromInt(c.toArgb())
    fun turn(d: Double) = hct.withHue((hct.hue + d + 360.0) % 360.0)
    val turned = turn(degrees).let { if (com.materialkolor.hct.Hct.isYellow(it.hue)) turn(-degrees) else it }
    return Color(turned.toInt())
}

/** 右の弧と横棒を後ろへ溶かす割合。 */
private const val MARK_RIGHT_SOFTEN = 0.2f
/** G と後ろの明るさの比の下限。上と下の弧で G の形を保ち、左右は差し色として少し淡くてよい。 */
private const val MARK_MAIN_CONTRAST = 4.0
private const val MARK_RIGHT_CONTRAST = 3.0
private const val MARK_LEFT_CONTRAST = 2.0

/** G の後ろの壁紙の色（ホームの一番下あたり。ホームが与える）。null なら面の色だけで決める。 */
val LocalWallpaperBackdrop = androidx.compose.runtime.staticCompositionLocalOf<Color?> { null }
/** [color] が [background] に対して比 [min] に届くまで、[toward] へ寄せる。 */
private fun contrastAtLeast(color: Color, background: Color, toward: Color, min: Double): Color {
    var c = color
    var t = 0f
    val bg = background.copy(alpha = 1f).toArgb()
    while (ColorUtils.calculateContrast(c.copy(alpha = 1f).toArgb(), bg) < min && t < 1f) {
        t += 0.1f
        c = lerp(color, toward, t)
    }
    return c
}

package jp.miyavi.android.genericlauncher.core.designsystem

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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jp.miyavi.android.genericlauncher.R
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
 * 検索欄の G。Pixel のホームと同じく、テーマの色の濃淡だけで斜めに塗る（左上が明るく、右下が primary）。
 * 色相は回さない（Pixel の画面と見比べて合わせた。マスター 2026-12-18）。動かさない（AGENTS.md 2.8）。
 * G が取れないときは検索の印（primary）。
 */
@Composable
fun GoogleMark(size: Dp, contentDescription: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mark by produceState(cachedMark, context) { if (value == null) value = withContext(Dispatchers.Default) { loadMark(context.applicationContext) } }
    val colors = MaterialTheme.colorScheme
    val image = mark
    if (image == null) {
        Icon(painterResource(R.drawable.ic_huge_search), contentDescription = contentDescription, tint = colors.primary, modifier = modifier.size(size))
        return
    }
    // ダークは明るいクリーム色 → primary、ライトは濃い色 → primary（onSurface へ寄せた色から始める）
    // 検索のピルの面（色味）。ダークは暗い面、ライトは白に近い面で、透けるほど後ろの壁紙に寄る
    val dark = colors.surface.luminance() < 0.5f
    val pill = glassTint()
    val stops = remember(colors.primary, colors.onSurface, pill, dark) {
        if (dark) {
            // ダーク: 明るい側から primary（見えていた。変えない）
            listOf(lerp(colors.primary, colors.onSurface, MARK_HIGHLIGHT), colors.primary)
        } else {
            // ライト: 濃い側（onSurface）から、少し濃くした primary へ。面に対して 3:1 以上（WCAG の図形の基準）を必ず取る。
            // 前は明るい側から始めていたので、白に近い面と明るい壁紙の上で沈んだ（マスター指摘 2026-12-18）
            listOf(colors.onSurface, contrastAtLeast(lerp(colors.primary, colors.onSurface, MARK_LIGHT_DEEPEN), pill, colors.onSurface))
        }
    }
    Image(
        image,
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val brush = Brush.linearGradient(stops, start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(this.size.width, this.size.height))
                onDrawWithContent {
                    drawContent()
                    // G の形の中だけをグラデーションで塗る
                    drawRect(brush, blendMode = BlendMode.SrcIn)
                }
            },
    )
}

/** G の明るい側を onSurface へ寄せる割合（ダーク）。 */
private const val MARK_HIGHLIGHT = 0.55f
/** ライトで primary を onSurface へ寄せて濃くする割合。 */
private const val MARK_LIGHT_DEEPEN = 0.3f
/** G と面の明るさの比の下限（WCAG の図形の基準）。後ろの壁紙が透けるぶんの余裕を足す。 */
private const val MARK_MIN_CONTRAST = 4.0

/** [color] が [background] に対して比 [MARK_MIN_CONTRAST] に届くまで、[toward] へ寄せる。 */
private fun contrastAtLeast(color: Color, background: Color, toward: Color): Color {
    var c = color
    var t = 0f
    val bg = background.copy(alpha = 1f).toArgb()
    while (ColorUtils.calculateContrast(c.copy(alpha = 1f).toArgb(), bg) < MARK_MIN_CONTRAST && t < 1f) {
        t += 0.1f
        c = lerp(color, toward, t)
    }
    return c
}

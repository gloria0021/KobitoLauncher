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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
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
 * 検索欄の G。テーマの色を回す掃引のグラデーション（primary → 色相を回した相方 → tertiary → primary）で塗る。
 * 動かさない（ループする動きは禁止。AGENTS.md 2.8）。G が取れないときは検索の印（primary）。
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
    val stops = remember(colors.primary, colors.tertiary, colors.secondary) {
        val lifted = hueRotate(colors.primary, 40f)
        listOf(colors.primary, lifted, colors.tertiary, lerp(colors.tertiary, colors.secondary, 0.5f), colors.primary)
    }
    Image(
        image,
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val brush = Brush.sweepGradient(stops)
                onDrawWithContent {
                    drawContent()
                    // G の形の中だけをグラデーションで塗る
                    drawRect(brush, blendMode = BlendMode.SrcIn)
                }
            },
    )
}

private fun hueRotate(color: Color, degrees: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[0] = (hsl[0] + degrees) % 360f
    return Color(ColorUtils.HSLToColor(hsl))
}

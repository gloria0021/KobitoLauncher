package jp.miyavi.android.kobitolauncher.core.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorMatrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.BitmapShader
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import jp.miyavi.android.kobitolauncher.core.designsystem.LEGACY_ICON_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.path
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** アイコンを描く条件。色はテーマアイコンのときだけ使う（primaryContainer の台に onPrimaryContainer の線）。 */
data class IconSpec(
    val shape: IconShape,
    val themed: Boolean,
    val sizePx: Int,
    val themedBackground: Int,
    val themedForeground: Int,
    /**
     * 透過効果のアイコン（マスター指定 2026-12-18）。絵は印だけ（背景は透明）を [themedForeground] で描き、ガラスの台は画面の側で敷く。
     * 印は単色の層があればそれ、無ければアイコンの明るさの差から取り出す。
     */
    val glass: Boolean = false,
)

/** 古いアイコンの形の見分け（端末に触れない。単体テストの対象）。 */
internal object LegacyShape {
    /** 不透明とみなす透明度。 */
    private const val OPAQUE = 128

    /**
     * 描いた所が丸（円の面積 π/4 ≒ 0.785 の割合で、縦横がほぼ同じ）か、四角いっぱい（ほぼ全部）なら、その外枠を返す。
     * どちらでもなければ null（白い台に載せる）。
     */
    fun fillBounds(bitmap: Bitmap): Rect? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        var left = w; var top = h; var right = -1; var bottom = -1
        var count = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (pixels[y * w + x] ushr 24 >= OPAQUE) {
                count++
                if (x < left) left = x; if (x > right) right = x
                if (y < top) top = y; if (y > bottom) bottom = y
            }
        }
        if (right < left) return null
        val bw = right - left + 1
        val bh = bottom - top + 1
        // 小さすぎる絵（周りに余白を持つアイコン）は広げると粗くなるので、そのまま台に載せる
        if (bw < w * 0.6f || bh < h * 0.6f) return null
        if (kotlin.math.abs(bw - bh) > maxOf(bw, bh) * 0.04f) return null
        val fill = count.toFloat() / (bw * bh)
        // 丸: 円の面積の割合に近く、外枠の角が透明
        val corner = pixels[top * w + left] ushr 24 < OPAQUE && pixels[bottom * w + right] ushr 24 < OPAQUE
        val round = fill in 0.75f..0.82f && corner
        val full = fill >= 0.97f
        return if (round || full) Rect(left, top, right, bottom) else null
    }
}

/**
 * アイコンの絵（research R5）。形で切り抜き、形を持たない古いアイコンは白い台に 70% で載せる。
 * 描いた絵はメモリ（LRU）とキャッシュのフォルダ（PNG）に置き、動きの間には作らない（AGENTS.md 2.8）。
 */
class IconCache(context: Context) {
    private val dir = File(context.cacheDir, "icons").apply { mkdirs() }
    private val memory = object : LruCache<String, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun peek(key: String, spec: IconSpec): ImageBitmap? = memory.get(cacheKey(key, spec))

    /** [key] はアプリ・ショートカットごとに一意で、版が変われば変わる文字列。 */
    suspend fun get(key: String, spec: IconSpec, drawable: suspend () -> Drawable?): ImageBitmap? {
        val ck = cacheKey(key, spec)
        memory.get(ck)?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(dir, ck.hashCode().toUInt().toString(16) + ".png")
            val fromDisk = if (file.exists()) runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() else null
            val bitmap = fromDisk ?: drawable()?.let { d ->
                withContext(Dispatchers.Default) { render(d, spec) }.also { bmp ->
                    runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
            }
            bitmap?.asImageBitmap()?.also { memory.put(ck, it) }
        }
    }

    /** 形・テーマが変わったら古い絵を捨てる。 */
    fun clear() {
        memory.evictAll()
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun cacheKey(key: String, spec: IconSpec) =
        "v$RENDER_VERSION|$key|${spec.shape}|${spec.themed}|${spec.glass}|${spec.sizePx}|${if (spec.themed || spec.glass) "${spec.themedBackground}/${spec.themedForeground}" else ""}"

    companion object {
        private const val MEMORY_BYTES = 24 * 1024 * 1024
        /** 描き方を変えたら上げて、キャッシュのフォルダの古い絵を使わないようにする。 */
        private const val RENDER_VERSION = 5
        /** 形を持たない古いアイコンの台。アプリのアイコンの見た目の一部なので、テーマの色ではなく白（今の Pixel Launcher と同じ）。 */
        private const val LEGACY_PLATE = 0xFFFFFFFF.toInt()

        fun render(drawable: Drawable, spec: IconSpec): Bitmap {
            val s = spec.sizePx
            val content = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(content)
            if (spec.glass) {
                drawGlyph(canvas, drawable, spec)
            } else if (drawable is AdaptiveIconDrawable) {
                val mono = drawable.monochrome
                if (spec.themed && mono != null) {
                    canvas.drawColor(spec.themedBackground)
                    mono.setTint(spec.themedForeground)
                    drawLayer(canvas, mono, s)
                } else {
                    drawable.background?.let { drawLayer(canvas, it, s) }
                    drawable.foreground?.let { drawLayer(canvas, it, s) }
                    if (spec.themed) toDuotone(content, spec)
                }
            } else {
                drawLegacy(canvas, drawable, s)
                if (spec.themed) toDuotone(content, spec)
            }
            // 縁をなめらかにするため、切り抜きは clipPath ではなく、絵をシェーダーにして形を塗る。
            // （ALPHA_8 のマスクを DST_IN で重ねるやり方は切り抜かれなかった。IconRenderTest）
            val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            Canvas(out).drawPath(spec.shape.path(s.toFloat()), paint)
            content.recycle()
            return out
        }

        /**
         * 形を持たない古いアイコン。もともと丸い・四角いっぱいのアイコン（Notta など）は、白い台に縮めて載せると白い縁が出る
         * （マスター指摘 2026-12-18）。描いた所の形を見て、丸か四角いっぱいなら台を敷かずに形いっぱいへ広げる
         * （Launcher3 の IconNormalizer と同じ考え方）。それ以外は白い台に 70% で載せる。
         */
        private fun drawLegacy(canvas: Canvas, drawable: Drawable, s: Int) {
            val probe = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, s, s)
            drawable.draw(Canvas(probe))
            val bounds = LegacyShape.fillBounds(probe)
            if (bounds != null) {
                // 縁のなめらかな所まで外へ押し出し、形の縁に台の色がにじまないようにする
                val grow = s * LEGACY_FILL_BLEED
                val src = Rect(bounds.left, bounds.top, bounds.right + 1, bounds.bottom + 1)
                canvas.drawBitmap(probe, src, RectF(-grow, -grow, s + grow, s + grow), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            } else {
                canvas.drawColor(LEGACY_PLATE)
                val inset = (s * (1f - LEGACY_ICON_SCALE) / 2f).toInt()
                drawable.setBounds(inset, inset, s - inset, s - inset)
                drawable.draw(canvas)
            }
            probe.recycle()
        }

        /**
         * 透過効果のアイコンの印。単色の層があればそれを [IconSpec.themedForeground] で塗る。無ければアイコンを描いて、
         * 背景の明るさとの差が大きい所ほど濃い印にする（色の多いロゴも中の形が残る）。
         */
        private fun drawGlyph(canvas: Canvas, drawable: Drawable, spec: IconSpec) {
            val s = spec.sizePx
            val color = spec.themedForeground
            if (drawable is AdaptiveIconDrawable) {
                drawable.monochrome?.let { mono ->
                    mono.setTint(color)
                    drawLayer(canvas, mono, s)
                    return
                }
            }
            val full = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val fc = Canvas(full)
            val backLuma: Float
            if (drawable is AdaptiveIconDrawable) {
                val bg = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
                drawable.background?.let { drawLayer(Canvas(bg), it, s) }
                backLuma = GlyphExtractor.averageLuma(bg, ringOnly = false)
                bg.recycle()
                drawable.background?.let { drawLayer(fc, it, s) }
                drawable.foreground?.let { drawLayer(fc, it, s) }
            } else {
                drawLegacy(fc, drawable, s)
                backLuma = GlyphExtractor.averageLuma(full, ringOnly = true)
            }
            GlyphExtractor.toGlyph(full, backLuma, color)
            canvas.drawBitmap(full, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            full.recycle()
        }

        /** 形いっぱいに広げるとき、外へ押し出す割合（縁のなめらかな半透明の所を形の外へ出す）。 */
        private const val LEGACY_FILL_BLEED = 0.03f

        /**
         * 単色のアイコンを持たないアプリもテーマの色にそろえる（Pixel と同じく全部のアイコンをミニマルに。マスター指定 2026-12-18）。
         * 明るさだけを取り出し、暗い所を線の色、明るい所を面の色にした 2 色（デュオトーン）で描き直す。
         */
        internal fun toDuotone(bitmap: Bitmap, spec: IconSpec) {
            val fg = spec.themedForeground
            val bg = spec.themedBackground
            fun row(shift: Int): FloatArray {
                val f = ((fg shr shift) and 0xFF).toFloat()
                val d = (((bg shr shift) and 0xFF) - f) / 255f
                return floatArrayOf(d * LUMA_R, d * LUMA_G, d * LUMA_B, 0f, f)
            }
            val matrix = ColorMatrix(row(16) + row(8) + row(0) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0, PorterDuff.Mode.CLEAR)
            canvas.drawBitmap(copy, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) })
            copy.recycle()
        }

        private const val LUMA_R = 0.2126f
        private const val LUMA_G = 0.7152f
        private const val LUMA_B = 0.0722f

        /** アダプティブアイコンの層は、見える範囲の 1.5 倍で描く（各辺 25% はみ出す）。 */
        private fun drawLayer(canvas: Canvas, layer: Drawable, s: Int) {
            val extra = s / 4
            layer.setBounds(-extra, -extra, s + extra, s + extra)
            layer.draw(canvas)
        }
    }
}

/** 透過効果のアイコンの印の取り出し（端末に触れない。単体テストの対象）。 */
internal object GlyphExtractor {
    /** 背景との明るさの差を、印の濃さへ広げる倍率と、無視する小さな差。 */
    private const val GAIN = 2.6f
    private const val FLOOR = 0.06f
    /** 縁の明るさを測る輪（一辺に対する半径の割合）。 */
    private const val RING_INNER = 0.40f
    private const val RING_OUTER = 0.47f

    private fun luma(c: Int): Float =
        (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f

    /** 不透明な所の平均の明るさ。[ringOnly] なら縁の輪だけ（古いアイコンの台の色）。何も無ければ 1（白とみなす）。 */
    fun averageLuma(bitmap: Bitmap, ringOnly: Boolean): Float {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val cx = w / 2f
        val cy = h / 2f
        val inner = w * RING_INNER
        val outer = w * RING_OUTER
        var sum = 0f
        var weight = 0f
        for (y in 0 until h) for (x in 0 until w) {
            if (ringOnly) {
                val d = kotlin.math.hypot(x - cx, y - cy)
                if (d < inner || d > outer) continue
            }
            val c = px[y * w + x]
            val a = (c ushr 24) / 255f
            if (a <= 0f) continue
            sum += luma(c) * a
            weight += a
        }
        return if (weight > 0f) sum / weight else 1f
    }

    /** [bitmap] を、背景の明るさ [backLuma] との差を濃さにした [color] の印へ描き直す。 */
    fun toGlyph(bitmap: Bitmap, backLuma: Float, color: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val rgb = color and 0xFFFFFF
        val colorAlpha = (color ushr 24) / 255f
        for (i in px.indices) {
            val c = px[i]
            val a = (c ushr 24) / 255f
            val strength = ((kotlin.math.abs(luma(c) - backLuma) - FLOOR) * GAIN).coerceIn(0f, 1f)
            val out = (strength * a * colorAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)
            px[i] = (out shl 24) or rgb
        }
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
    }
}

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
import jp.miyavi.android.kobitolauncher.core.designsystem.MUTED_ICON_SATURATION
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
    /** くすみのアイコン（マスター指定 2026-12-20）。アプリの絵のまま、彩度だけを [MUTED_ICON_SATURATION] に落とす。 */
    val muted: Boolean = false,
)

/** 古いアイコン・アイコンパックの絵の形の見分け（端末に触れない。単体テストの対象）。 */
internal object LegacyShape {
    /** 不透明とみなす透明度。 */
    private const val OPAQUE = 128
    /** 台の中の色を取るときの、確実に不透明とみなす透明度。 */
    private const val SOLID = 250
    /** 台とみなす塗りの割合の下限（円 0.785・角丸の四角・スクワークルが入る）。 */
    private const val MIN_PLATE_FILL = 0.72f
    /** 台の行・列は外枠のこの割合以上を 1 続きで塗る（円でも帯の端の弦は 0.71）。調べるのは真ん中のこの帯（端の丸みを除く）。 */
    private const val MIN_RUN = 0.65f
    private const val BAND = 0.15f

    /**
     * 描いた所が「台」（丸・角丸の四角・スクワークル・四角いっぱいなど、外枠をほぼ満たす 1 つの塊）なら、その外枠を返す。
     * 台の形は問わない（マスター指定 2026-12-20: アイコンパックの絵の縁を、絵のまま選んだ形に描き直す）。
     * 台を持たないロゴ（形がばらばら・小さい）は null（白い台に載せる）。
     */
    fun fillBounds(bitmap: Bitmap): Rect? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        fun opaque(x: Int, y: Int) = pixels[y * w + x] ushr 24 >= OPAQUE
        var left = w; var top = h; var right = -1; var bottom = -1
        var count = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (opaque(x, y)) {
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
        if (fill < MIN_PLATE_FILL) return null
        // 真ん中の帯の行と列が、それぞれ 1 続きで外枠のほとんどを塗っていること（中に穴や切れ目のあるロゴを除く）
        fun runOk(len: Int, at: (Int) -> Boolean): Boolean {
            var first = -1; var last = -1
            for (i in 0 until len) if (at(i)) { if (first < 0) first = i; last = i }
            if (first < 0 || last - first + 1 < len * MIN_RUN) return false
            for (i in first..last) if (!at(i)) return false
            return true
        }
        val y0 = top + (bh * BAND).toInt(); val y1 = bottom - (bh * BAND).toInt()
        for (y in y0..y1) if (!runOk(bw) { opaque(left + it, y) }) return null
        val x0 = left + (bw * BAND).toInt(); val x1 = right - (bw * BAND).toInt()
        for (x in x0..x1) if (!runOk(bh) { opaque(x, top + it) }) return null
        return Rect(left, top, right, bottom)
    }

    /**
     * 台の四隅の色（左上・右上・左下・右下）。各隅から対角線に沿って中へ進み、確実に不透明になった所から [inset] だけ奥の色。
     * 形を描き直すとき、元の台の丸みと新しい形の角の間を、その隅の台の色で埋める（グラデーションの台も隅ごとに合う）。
     */
    fun cornerColors(bitmap: Bitmap, bounds: Rect, inset: Int): IntArray {
        val corners = arrayOf(
            intArrayOf(bounds.left, bounds.top, 1, 1),
            intArrayOf(bounds.right, bounds.top, -1, 1),
            intArrayOf(bounds.left, bounds.bottom, 1, -1),
            intArrayOf(bounds.right, bounds.bottom, -1, -1),
        )
        val half = minOf(bounds.width(), bounds.height()) / 2
        return IntArray(4) { i ->
            val (x0, y0, dx, dy) = corners[i].let { listOf(it[0], it[1], it[2], it[3]) }
            var d = 0
            while (d < half && bitmap.getPixel(x0 + dx * d, y0 + dy * d) ushr 24 < SOLID) d++
            val e = (d + inset).coerceAtMost(half)
            bitmap.getPixel(x0 + dx * e, y0 + dy * e) or (0xFF shl 24)
        }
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

    fun trimMemory() = memory.evictAll()

    /** 形・テーマが変わったら古い絵を捨てる。 */
    fun clear() {
        memory.evictAll()
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun cacheKey(key: String, spec: IconSpec) =
        "v$RENDER_VERSION|$key|${spec.shape}|${spec.themed}|${spec.glass}|${spec.muted}|${spec.sizePx}|${if (spec.themed || spec.glass) "${spec.themedBackground}/${spec.themedForeground}" else ""}"

    companion object {
        private const val MEMORY_BYTES = 24 * 1024 * 1024
        /** 描き方を変えたら上げて、キャッシュのフォルダの古い絵を使わないようにする。 */
        private const val RENDER_VERSION = 7
        /** 形を持たない古いアイコンの台。アプリのアイコンの見た目の一部なので、テーマの色ではなく白（今の Pixel Launcher と同じ）。 */
        private const val LEGACY_PLATE = 0xFFFFFFFF.toInt()

        fun render(drawable: Drawable, spec: IconSpec): Bitmap {
            val s = spec.sizePx
            val content = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(content)
            // 通常の形で、形を持たない絵（アイコンパックの絵など）は、切り抜かず台も敷かずにそのまま描く（マスター指定 2026-12-20）。
            // ミニマル・透過効果はその絵にもかける
            val asIs = spec.shape == IconShape.Normal && drawable !is AdaptiveIconDrawable
            if (spec.glass) {
                drawGlyph(canvas, drawable, spec, asIs)
                // 印そのものをガラスのレンズに（案 C。マスター選択 2026-12-18）
                GlyphExtractor.toLens(content, spec.themedForeground)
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
                if (asIs) drawAsIs(canvas, drawable, s) else drawLegacy(canvas, drawable, s)
                if (spec.themed) toDuotone(content, spec)
            }
            // くすみ: 描いた絵の彩度だけを落とす（明るさは保つ。Android の setSaturation と同じ係数）
            if (spec.muted && !spec.glass && !spec.themed) toMuted(content)
            if (asIs) return content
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
         * （Launcher3 の IconNormalizer と同じ考え方）。角丸の四角・スクワークルの台を持つ絵（アイコンパックに多い）も同じく、
         * 台の色で隅を埋めて選んだ形に描き直す（2026-12-20）。台を持たない絵は白い台に 70% で載せる。
         */
        private fun drawLegacy(canvas: Canvas, drawable: Drawable, s: Int) {
            val probe = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, s, s)
            drawable.draw(Canvas(probe))
            val bounds = LegacyShape.fillBounds(probe)
            if (bounds != null) {
                // 台の形を選んだ形に描き直す: 元の台の丸みと新しい形の角の間を、その隅の台の色で先に埋めてから、
                // 台を形いっぱいに広げて重ねる（絵はそのまま、縁だけが選んだ形になる。マスター指定 2026-12-20）
                val colors = LegacyShape.cornerColors(probe, bounds, (s * LEGACY_CORNER_INSET).toInt().coerceAtLeast(1))
                val fill = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
                    setPixel(0, 0, colors[0]); setPixel(1, 0, colors[1]); setPixel(0, 1, colors[2]); setPixel(1, 1, colors[3])
                }
                canvas.drawBitmap(fill, null, RectF(0f, 0f, s.toFloat(), s.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                fill.recycle()
                // 縁のなめらかな所まで外へ押し出し、形の縁に元の台の縁がにじまないようにする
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
        /** 絵をそのまま枠いっぱいに描く（通常の形の、形を持たない絵）。 */
        private fun drawAsIs(canvas: Canvas, drawable: Drawable, s: Int) {
            drawable.setBounds(0, 0, s, s)
            drawable.draw(canvas)
        }

        private fun drawGlyph(canvas: Canvas, drawable: Drawable, spec: IconSpec, asIs: Boolean) {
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
                if (asIs) drawAsIs(fc, drawable, s) else drawLegacy(fc, drawable, s)
                backLuma = GlyphExtractor.averageLuma(full, ringOnly = true)
            }
            GlyphExtractor.toGlyph(full, backLuma, color)
            canvas.drawBitmap(full, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            full.recycle()
        }

        /** 形いっぱいに広げるとき、外へ押し出す割合（縁のなめらかな半透明の所を形の外へ出す）。 */
        private const val LEGACY_FILL_BLEED = 0.03f
        /** 台の隅の色を取るとき、縁（光・影の線）を避けて奥へ入る割合。 */
        private const val LEGACY_CORNER_INSET = 0.04f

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

        /** 絵の彩度を [MUTED_ICON_SATURATION] にする（色の行列。透明度はそのまま）。 */
        internal fun toMuted(bitmap: Bitmap) {
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0, PorterDuff.Mode.CLEAR)
            val matrix = ColorMatrix().apply { setSaturation(MUTED_ICON_SATURATION) }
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

    /** レンズの縁の幅・影のずれ（一辺に対する割合）と、各層の濃さ。 */
    private const val LENS_EDGE = 0.012f
    private const val LENS_SHADOW_OFFSET = 0.016f
    private const val LENS_SHADOW_BLUR = 0.02f
    private const val LENS_FILL_TOP = 0.78f
    private const val LENS_FILL_BOTTOM = 0.38f
    private const val LENS_LIGHT = 0.95f
    private const val LENS_SHADE = 0.35f
    private const val LENS_DROP = 0.3f

    /**
     * 印（[bitmap] の不透明な所）を、半透明のガラスのレンズに描き直す（案 C）。
     * 面は [color] を上から下へ薄く、左上の縁に白い光、右下の縁に影、下へ柔らかい影を落とす。絵を作るときに 1 回だけ。
     */
    fun toLens(bitmap: Bitmap, color: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val a = FloatArray(w * h) { (px[it] ushr 24) / 255f }
        val edge = maxOf(1, (w * LENS_EDGE).toInt())
        val soft = boxBlur(a, w, h, edge)
        val drop = boxBlur(a, w, h, maxOf(1, (w * LENS_SHADOW_BLUR).toInt()))
        val off = maxOf(1, (w * LENS_SHADOW_OFFSET).toInt())
        fun at(arr: FloatArray, x: Int, y: Int): Float = if (x in 0 until w && y in 0 until h) arr[y * w + x] else 0f
        val cr = ((color shr 16) and 0xFF) / 255f
        val cg = ((color shr 8) and 0xFF) / 255f
        val cb = (color and 0xFF) / 255f
        for (y in 0 until h) {
            val fillAlpha = LENS_FILL_TOP + (LENS_FILL_BOTTOM - LENS_FILL_TOP) * (y / (h - 1f))
            for (x in 0 until w) {
                val i = y * w + x
                val ai = a[i]
                // 下へ落ちる影（印の外側だけ）
                var outA = LENS_DROP * at(drop, x, y - off) * (1f - ai)
                var r = 0f; var g = 0f; var b = 0f
                // 面
                val fa = ai * fillAlpha
                r = r * (1 - fa) + cr * fa; g = g * (1 - fa) + cg * fa; b = b * (1 - fa) + cb * fa
                outA = fa + outA * (1 - fa)
                // 右下の縁の影・左上の縁の光（内側から見て、その向きの隣が外なら縁）
                val shade = ai * (1f - at(soft, x + edge, y + edge)) * LENS_SHADE
                r *= (1 - shade); g *= (1 - shade); b *= (1 - shade)
                outA = shade + outA * (1 - shade)
                val light = ai * (1f - at(soft, x - edge, y - edge)) * LENS_LIGHT
                r = r * (1 - light) + light; g = g * (1 - light) + light; b = b * (1 - light) + light
                outA = light + outA * (1 - light)
                // r,g,b は前乗せ済み。ARGB へ戻す
                val oa = outA.coerceIn(0f, 1f)
                px[i] = if (oa <= 0f) 0 else {
                    fun ch(v: Float) = (v / oa * 255f + 0.5f).toInt().coerceIn(0, 255)
                    ((oa * 255f + 0.5f).toInt() shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
                }
            }
        }
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
    }

    /** 箱型のぼかし（縦横の 2 回）。 */
    private fun boxBlur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        val n = (2 * r + 1).toFloat()
        for (y in 0 until h) {
            var sum = 0f
            for (x in -r..r) sum += src[y * w + x.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[y * w + x] = sum / n
                sum += src[y * w + (x + r + 1).coerceAtMost(w - 1)] - src[y * w + (x - r).coerceAtLeast(0)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (y in -r..r) sum += tmp[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / n
                sum += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x]
            }
        }
        return out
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

package jp.miyavi.android.kobitolauncher.core.icons

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * アイコンの見た目「AI Era」（マスター指定 2026-12-20。モック kobitolauncher-ai-era-icons の試作 5）。
 * Google の AI 時代のビジュアル言語（スキル google-ai-era-design-language）の色の作り方を、アプリの絵のままかける。
 *
 * 1. 絵を「隣の画素と色がはっきり変わる所」で部分に分ける（なめらかなグラデーションは 1 つの部分のまま）。
 * 2. 部分ごとに上から下へ、記事のピルと同じ向きのグラデーション: 上は芯の色（いちばん上はわずかに濃く）、
 *    下へ行くほど明るくなり、隣の色相へ回る（青→紫寄り、赤→ピンク、黄→淡いピンク、緑→水色）。
 *    白は上が淡い灰色で下へ白に、黒・濃い灰は下へ明るく。元からグラデーションの部分（色相が広がっている）は色相を回さない。
 * 3. アイコンに 1 つ、上寄りに柔らかい明かり（その色を少し回して白に近づけた色）。
 *
 * 絵を作るときに 1 回だけ（キャッシュに置く）。端末に触れない計算は [applyPixels]（単体テストの対象）。
 */
internal object AiEraTone {
    /** 芯の色相 → 明るい側の色相（記事のアイコン用の色の組の色相。Calendar・Photos・Keep・Chat・Slides）。 */
    private val ANCHORS = arrayOf(
        0.613f to 0.651f,
        0.002f to 0.956f,
        0.137f to 0.928f,
        0.413f to 0.524f,
        0.667f to 0.598f,
    )
    /** 下の端で近づける明るさと、その割合。色相を回す量（下の端で）。 */
    private const val LIGHT_TO = 0.80f
    private const val LIGHT = 0.55f
    private const val TURN = 0.85f
    /** いちばん上をわずかに濃くする量と、白の上の端の暗さ。 */
    private const val TOP_DENSE = 0.10f
    private const val WHITE_TOP = 0.16f
    /** 部分の境目とみなす隣の画素との色の差（0〜255 の 3 色の平均）と、元からグラデーションとみなす色相の広がり。 */
    private const val EDGE = 22
    private const val SPREAD = 0.05f
    /** この割合より小さい部分（縁の 1〜2 画素など）は、アイコン全体の位置に従う。 */
    private const val MIN_PART = 0.004f
    /** 明かりの位置（一辺に対する割合）・広がり・明るさ・強さ。 */
    private const val SPOT_X = 0.46f
    private const val SPOT_Y = 0.26f
    private const val SPOT_SIGMA = 0.17f
    private const val SPOT_Y_SQUASH = 1.25f
    private const val SPOT_L = 0.90f
    private const val SPOT_STRENGTH = 0.50f
    /** 色の付いた画素とみなす彩度と明るさの範囲。 */
    private const val COLOR_S = 0.28f
    private const val COLOR_L_MIN = 0.12f
    private const val COLOR_L_MAX = 0.92f
    /** 位置と色相の回し方の境目をならす半径（176px のときの 1.4px に合わせる）。 */
    private const val SMOOTH_AT_176 = 1.4f

    fun apply(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        applyPixels(px, w, h)
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
    }

    fun applyPixels(px: IntArray, w: Int, h: Int) {
        val n = w * h
        val hue = FloatArray(n)
        val lum = FloatArray(n)
        val sat = FloatArray(n)
        val hls = FloatArray(3)
        for (i in 0 until n) {
            rgbToHls(px[i], hls)
            hue[i] = hls[0]; lum[i] = hls[1]; sat[i] = hls[2]
        }
        fun colored(i: Int) = sat[i] > COLOR_S && lum[i] > COLOR_L_MIN && lum[i] < COLOR_L_MAX
        fun valid(i: Int) = px[i] ushr 24 >= 128

        // 1. 色の段差で部分に分ける
        val label = IntArray(n) { -1 }
        val queue = IntArray(n)
        var parts = 0
        for (start in 0 until n) {
            if (!valid(start) || label[start] >= 0) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            label[start] = parts
            while (head < tail) {
                val p = queue[head++]
                val x = p % w
                val y = p / w
                for (d in 0 until 4) {
                    val nx = x + DX[d]
                    val ny = y + DY[d]
                    if (nx !in 0 until w || ny !in 0 until h) continue
                    val q = ny * w + nx
                    if (label[q] >= 0 || !valid(q) || colorStep(px[p], px[q]) >= EDGE) continue
                    label[q] = parts
                    queue[tail++] = q
                }
            }
            parts++
        }
        val count = IntArray(parts)
        val minY = IntArray(parts) { Int.MAX_VALUE }
        val maxY = IntArray(parts) { -1 }
        val cosSum = FloatArray(parts)
        val sinSum = FloatArray(parts)
        val colorCount = IntArray(parts)
        for (i in 0 until n) {
            val k = label[i]
            if (k < 0) continue
            val y = i / w
            count[k]++
            if (y < minY[k]) minY[k] = y
            if (y > maxY[k]) maxY[k] = y
            if (colored(i)) {
                val a = hue[i] * TAU
                cosSum[k] += cos(a); sinSum[k] += sin(a); colorCount[k]++
            }
        }
        // 元からグラデーションの部分（色相が広がっている）は色相を回さない
        val partTurn = FloatArray(parts) { k ->
            if (colorCount[k] <= 20) TURN else {
                val r = hypot(cosSum[k] / colorCount[k], sinSum[k] / colorCount[k]).coerceAtLeast(1e-6f)
                val spread = sqrt(max(0f, -2f * ln(r))) / TAU
                if (spread > SPREAD) 0f else TURN
            }
        }

        // 2. 部分の中での縦の位置（小さな部分はアイコン全体の位置）
        val minPart = (n * MIN_PART).toInt()
        val t = FloatArray(n)
        val turn = FloatArray(n)
        for (i in 0 until n) {
            val y = i / w
            val k = label[i]
            if (k >= 0 && count[k] >= minPart) {
                t[i] = (y - minY[k]).toFloat() / max(1, maxY[k] - minY[k])
                turn[i] = partTurn[k]
            } else {
                t[i] = y.toFloat() / max(1, h - 1)
                turn[i] = TURN
            }
        }
        val r = max(1, (SMOOTH_AT_176 * w / 176f).roundToInt())
        boxBlur(t, w, h, r)
        boxBlur(turn, w, h, r)

        // 3. 色を塗り直す
        val sigma = SPOT_SIGMA * w
        for (i in 0 until n) {
            if (px[i] ushr 24 == 0) continue
            val x = i % w
            val y = i / w
            val dx = x - w * SPOT_X
            val dy = (y - h * SPOT_Y) * SPOT_Y_SQUASH
            val g = exp(-(dx * dx + dy * dy) / (2f * sigma * sigma)) * SPOT_STRENGTH
            val lo = smoothstep(0.35f, 1f, t[i])
            val hi = ((0.25f - t[i]) / 0.25f).coerceIn(0f, 1f)
            var hh = hue[i]
            var l = lum[i]
            var s = sat[i]
            if (colored(i)) {
                hh = wrap(hh + shiftFor(hh) * turn[i] * lo)
                l = l + (LIGHT_TO - l) * LIGHT * lo - l * TOP_DENSE * hi * (1f - g)
                s = min(1f, s * (1f + 0.08f * hi))
                // 明かり: その色を少し回して白に近づける
                hh = wrap(hh + shiftFor(hh) * turn[i] * 0.5f * g)
                l += (SPOT_L - l) * g
                s *= 1f - 0.2f * g
            } else if (l > 0.6f) {
                l -= WHITE_TOP * (1f - smoothstep(0f, 0.75f, t[i]))
                l += (1f - l) * g
            } else {
                l = l + (0.55f - l) * 0.35f * lo - l * 0.2f * hi
                l += (0.40f - l) * g * 0.6f
            }
            px[i] = (px[i] and 0xFF000000.toInt()) or hlsToRgb(hh, l.coerceIn(0f, 1f), s.coerceIn(0f, 1f))
        }
    }

    /** 明るい側で回す色相の向きと量（いちばん近い芯の色の組に合わせる）。 */
    internal fun shiftFor(h: Float): Float {
        var best = ANCHORS[0]
        var bestD = Float.MAX_VALUE
        for (a in ANCHORS) {
            val d = abs(circularDiff(h, a.first))
            if (d < bestD) { bestD = d; best = a }
        }
        return circularDiff(best.first, best.second)
    }

    private fun circularDiff(from: Float, to: Float): Float = wrap(to - from + 0.5f) - 0.5f
    private fun wrap(v: Float): Float = ((v % 1f) + 1f) % 1f

    private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val u = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }

    private fun colorStep(a: Int, b: Int): Int =
        (abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) + abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))) / 3

    /** 箱型のぼかし（縦横の 2 回、その場で）。 */
    private fun boxBlur(a: FloatArray, w: Int, h: Int, r: Int) {
        val tmp = FloatArray(a.size)
        val n = (2 * r + 1).toFloat()
        for (y in 0 until h) {
            var sum = 0f
            for (x in -r..r) sum += a[y * w + x.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[y * w + x] = sum / n
                sum += a[y * w + (x + r + 1).coerceAtMost(w - 1)] - a[y * w + (x - r).coerceAtLeast(0)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (y in -r..r) sum += tmp[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                a[y * w + x] = sum / n
                sum += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x]
            }
        }
    }

    /** RGB → 色相・明るさ・彩度（0〜1。colorsys.rgb_to_hls と同じ）。 */
    internal fun rgbToHls(c: Int, out: FloatArray) {
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2f
        if (mx == mn) { out[0] = 0f; out[1] = l; out[2] = 0f; return }
        val d = mx - mn
        val s = if (l <= 0.5f) d / (mx + mn) else d / (2f - mx - mn)
        val rc = (mx - r) / d
        val gc = (mx - g) / d
        val bc = (mx - b) / d
        val hRaw = when (mx) {
            r -> bc - gc
            g -> 2f + rc - bc
            else -> 4f + gc - rc
        }
        out[0] = wrap(hRaw / 6f); out[1] = l; out[2] = s
    }

    internal fun hlsToRgb(h: Float, l: Float, s: Float): Int {
        if (s == 0f) {
            val v = (l * 255f + 0.5f).toInt().coerceIn(0, 255)
            return (v shl 16) or (v shl 8) or v
        }
        val m2 = if (l <= 0.5f) l * (1f + s) else l + s - l * s
        val m1 = 2f * l - m2
        fun ch(hh: Float): Int {
            val x = wrap(hh)
            val v = when {
                x < 1f / 6f -> m1 + (m2 - m1) * x * 6f
                x < 0.5f -> m2
                x < 2f / 3f -> m1 + (m2 - m1) * (2f / 3f - x) * 6f
                else -> m1
            }
            return (v * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
        return (ch(h + 1f / 3f) shl 16) or (ch(h) shl 8) or ch(h - 1f / 3f)
    }

    private const val TAU = (2.0 * Math.PI).toFloat()
    private val DX = intArrayOf(1, -1, 0, 0)
    private val DY = intArrayOf(0, 0, 1, -1)
}

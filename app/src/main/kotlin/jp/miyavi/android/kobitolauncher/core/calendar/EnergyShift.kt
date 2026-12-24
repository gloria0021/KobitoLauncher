package jp.miyavi.android.kobitolauncher.core.calendar

import com.materialkolor.hct.Hct
import kotlin.math.abs

/**
 * 1 色から、同系色のグラデーションの相方（明るい側の色）を作る（マスター指定 2026-12-15）。
 *
 * Google「Designing Google for the AI Era」の hue-shifting にならう: 明るくなるほど隣の色相へ回す
 * （赤は暖かいピンクへ、青はペリウィンクルへ、緑は空色へ）。白を混ぜて薄めるのではなく、色相を回して明るくする。
 * 回す向きと量は、記事の手選びの組（[ANCHORS]）から決め、その間の色相は近い 2 組の間をなめらかにつなぐ。
 * 黄色は記事ではピンクまで回るが、手前の桃色までにする。
 * 細い線でも移り方が見えるよう、明るい側は記事の組に近い明るさ・鮮やかさまで上げる（マスター指摘 2026-12-15「ほぼ分からん」）。
 * 彩度の低い色（グラファイトなど）は色相を回さず、明るくするだけ。
 */
object EnergyShift {

    /** 核の色 → 明るい側の色（Google Design の公開画像からのサンプリング値）。 */
    private val ANCHORS = listOf(
        0xFFFC423F to 0xFFFF63A1, // 赤 → 暖かいピンク
        0xFFFEC802 to 0xFFFFBAA8, // 黄 → 桃色（ピンクの手前）
        0xFF0EBD5F to 0xFF62C7DD, // 緑 → 空色
        0xFF3186FF to 0xFF9AA3FE, // 青 → ペリウィンクル
        0xFF7573FF to 0xFF76ACFE, // 紫 → 青
    )

    /** 色相の位置と、そこで回す量（度）。色相の順に並べる。 */
    private val shifts: List<Pair<Double, Double>> = ANCHORS.map { (core, lift) ->
        val c = Hct.fromInt(core.toInt())
        val l = Hct.fromInt(lift.toInt())
        c.hue to wrap(l.hue - c.hue).coerceIn(-MAX_SHIFT, MAX_SHIFT)
    }.sortedBy { it.first }

    /** 回す量の上限（度）。記事の組（緑→空色が約 60 度）までは回す。 */
    const val MAX_SHIFT = 60.0

    /** これより彩度が低い色は、回す量を彩度に比例して減らす。 */
    private const val FULL_SHIFT_CHROMA = 24.0

    /**
     * ライトテーマ: 明るくする量と上限。明るい側は線の下端だけで、上端（点の色）が背景との差を保つので、
     * 記事の明るい側（青→ペリウィンクルでトーン 70 ほど）まで上げる。
     */
    private const val LIGHT_LIFT = 26.0
    const val LIGHT_MAX_TONE = 72.0

    /** ダークテーマ: 明るくする量と上限。 */
    private const val DARK_LIFT = 16.0
    const val DARK_MAX_TONE = 90.0

    /** 明るい側の鮮やかさ（彩度を上げて、白っぽく粉っぽくしない）。 */
    const val CHROMA_BOOST = 1.2

    /**
     * 回す量の下限（度）。前後の組で向きが逆になる所（青と紫の間のラベンダー、黄と緑の間の黄緑）は、
     * そのままだと 0 近くまで打ち消し合って変化が見えないため、向きを保って下限まで回す（マスター指摘 2026-12-15）。
     */
    const val MIN_SHIFT = 20.0

    /** 色相 [hue] で回す量（度。正は色相が増える向き）。前後の組の値をつなぎ、大きさは [MIN_SHIFT]〜[MAX_SHIFT]。 */
    fun hueShift(hue: Double): Double {
        val s = interpolatedShift(hue)
        return if (abs(s) >= MIN_SHIFT) s else if (s >= 0) MIN_SHIFT else -MIN_SHIFT
    }

    private fun interpolatedShift(hue: Double): Double {
        val h = ((hue % 360) + 360) % 360
        for (i in shifts.indices) {
            val (h0, s0) = shifts[i]
            val (h1, s1) = shifts[(i + 1) % shifts.size]
            val span = ((h1 - h0) % 360 + 360) % 360
            val offset = ((h - h0) % 360 + 360) % 360
            if (offset <= span) return s0 + (s1 - s0) * (offset / span)
        }
        return 0.0
    }

    /** 彩度 [chroma] の色の色相 [hue] を回した色相（灰色に近いほど回さない）。 */
    fun shiftedHue(hue: Double, chroma: Double): Double {
        val weight = (chroma / FULL_SHIFT_CHROMA).coerceIn(0.0, 1.0)
        return (hue + hueShift(hue) * weight + 360) % 360
    }

    /**
     * [argb]（線や点の色）の、明るい側の相方。[dark] はダークテーマ（暗い背景）か。
     * ライトでは背景との差を残すため明るさに上限を置き、元から明るい色は色相だけ回す。
     */
    fun lift(argb: Int, dark: Boolean): Int {
        val hct = Hct.fromInt(argb or (0xFF shl 24))
        val weight = (hct.chroma / FULL_SHIFT_CHROMA).coerceIn(0.0, 1.0)
        val hue = (hct.hue + hueShift(hct.hue) * weight + 360) % 360
        val tone = if (dark) {
            maxOf(hct.tone, minOf(hct.tone + DARK_LIFT, DARK_MAX_TONE))
        } else {
            maxOf(hct.tone, minOf(hct.tone + LIGHT_LIFT, LIGHT_MAX_TONE))
        }
        // 灰色は彩度を上げない（色を付けない）
        val chroma = if (weight < 1.0) hct.chroma else hct.chroma * CHROMA_BOOST
        return Hct.from(hue, chroma, tone).toInt()
    }

    /** 上端 [top] から下端 [bottom] へ混ぜたどの色の上でも、[text] が AA を満たすか。 */
    fun readableThroughout(top: Int, bottom: Int, text: Int): Boolean =
        (0..10).all { BackgroundOpacity.ratio(text, BackgroundOpacity.blend(bottom, top, it / 10f)) >= BackgroundOpacity.AA }

    /** 2 つの色相の差を -180〜180 度にする。 */
    internal fun wrap(d: Double): Double {
        var x = d % 360
        if (x > 180) x -= 360
        if (x < -180) x += 360
        return x
    }

    /** 2 つの色相の差の大きさ（0〜180 度）。 */
    fun hueDistance(a: Double, b: Double): Double = abs(wrap(a - b))
}

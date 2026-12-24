package jp.miyavi.android.kobitolauncher.core.calendar

import com.materialkolor.hct.Hct

/**
 * 予定 1 件の色の組（ARGB）。
 * [container] は面（上端の色）、[containerDeep] はグラデーションの下端（同じ色相で少し深い）、
 * [onContainer] は文字、[accent] は点や縁の色。[label] は面の上の補足（カレンダーの持ち主の名前）の、面と同系色の文字。
 */
data class EventTone(val container: Int, val containerDeep: Int, val onContainer: Int, val accent: Int, val label: Int = onContainer)

/**
 * Google カレンダーの色をそのまま面に使う（マスター指定 2026-12-14「Google カレンダーを踏襲」）。research R6。
 *
 * - 明るい色（バナナ・シトロンなど）は、Google と同じく元の色のまま、同じ色相の暗い文字にする。
 * - それ以外は白い文字にする。白い文字が AA（4.5:1）を割る中間の明るさの色だけ、色相と彩度を保ったまま
 *   必要なぶんだけ暗くする（Google のアプリは約 3:1 で、憲章 I の AA に届かないため）。
 * - 面は、上から下へ同じ色相で少し深くなるグラデーションにする（[DEEPEN] だけ黒を重ねた色まで）。
 *   下端でも文字が AA を保つ（単体テストで確かめる）。
 */
object EventTones {
    /** これ以上明るい色は、元の色のまま暗い文字にする。 */
    const val LIGHT_TONE = 66.0

    /** 白い文字が下端まで AA を保つ、面の明るさの上限。 */
    const val WHITE_TEXT_MAX_TONE = 48.0

    /** 暗い文字のトーン。 */
    private const val DARK_TEXT_TONE = 12.0

    /** 暗い文字の彩度の上限（同じ色相の、黒に近い色にする）。 */
    private const val DARK_TEXT_CHROMA = 16.0

    /** グラデーションの下端で重ねる黒の割合。 */
    const val DEEPEN = 0.14f

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()

    /** ダークテーマの面の明るさの上限と、彩度を抑える割合。 */
    const val DARK_SURFACE_TONE = 36.0
    private const val DARK_CHROMA_SCALE = 0.8

    /** ダークテーマの文字（同じ色相のごく淡い色）と、点・線・縁の色（暗い背景で見える明るさ）。 */
    private const val DARK_ON_TONE = 94.0
    private const val DARK_ON_CHROMA = 10.0
    private const val DARK_ACCENT_TONE = 72.0

    /** ライトテーマの色（Google カレンダーの色のまま）。 */
    fun of(seed: Int): EventTone {
        val opaque = seed or (0xFF shl 24)
        val hct = Hct.fromInt(opaque)
        return if (hct.tone >= LIGHT_TONE) {
            val text = hct.withChroma(minOf(hct.chroma, DARK_TEXT_CHROMA)).withTone(DARK_TEXT_TONE).toInt()
            val deep = BackgroundOpacity.blend(BLACK, opaque, DEEPEN)
            EventTone(opaque, deep, text, opaque, label(hct, text, opaque, deep))
        } else {
            val surface = if (hct.tone > WHITE_TEXT_MAX_TONE) hct.withTone(WHITE_TEXT_MAX_TONE).toInt() else opaque
            val deep = BackgroundOpacity.blend(BLACK, surface, DEEPEN)
            EventTone(surface, deep, WHITE, surface, label(hct, WHITE, surface, deep))
        }
    }

    /**
     * ダークテーマの色（マスター指定 2026-12-14: 暗い色調に合わせる）。同じ色相のまま、面は暗く彩度を少し抑え、
     * 文字は同じ色相のごく淡い色、点・線・縁は暗い背景でも見える明るさにする。下端まで AA（単体テストで確かめる）。
     */
    fun ofDark(seed: Int): EventTone {
        val hct = Hct.fromInt(seed or (0xFF shl 24))
        val chroma = hct.chroma * DARK_CHROMA_SCALE
        val surface = Hct.from(hct.hue, chroma, minOf(hct.tone, DARK_SURFACE_TONE)).toInt()
        val text = Hct.from(hct.hue, minOf(chroma, DARK_ON_CHROMA), DARK_ON_TONE).toInt()
        val accent = Hct.from(hct.hue, hct.chroma, maxOf(hct.tone, DARK_ACCENT_TONE)).toInt()
        val deep = BackgroundOpacity.blend(BLACK, surface, DEEPEN)
        return EventTone(surface, deep, text, accent, label(hct, text, surface, deep))
    }

    /**
     * 「今」の大きなカードの色。暗い後ろでは帯と同じ、明るい後ろでは淡い面に濃い文字（面が大きいので、元の色のままだと強すぎる）。
     * 上に [EventTone.accent] を [CARD_FILL] だけ重ねても、文字は AA を保つ（単体テストで確かめる）。
     */
    fun card(seed: Int, dark: Boolean): EventTone {
        val hct = Hct.fromInt(seed or (0xFF shl 24))
        // とても明るい色（白・黄）が満ちると文字が沈むので、満ちる色の明るさに上限を置く
        if (dark) return ofDark(seed).let { it.copy(accent = Hct.fromInt(it.accent).let { a -> a.withTone(minOf(a.tone, CARD_ACCENT_TONE)).toInt() }) }
        val surface = Hct.from(hct.hue, minOf(hct.chroma, 30.0), 90.0).toInt()
        val text = Hct.from(hct.hue, minOf(hct.chroma, 24.0), 14.0).toInt()
        return EventTone(surface, surface, text, Hct.from(hct.hue, hct.chroma, minOf(hct.tone, 50.0)).toInt())
    }

    /**
     * 「今」のカードをガラスにするときの色。面と文字は [theme]（テーマの主役の色。マスター指定 2026-12-24）、波と満ちる色だけ [line]（予定の色）。[dark]（後ろが暗い）なら暗い面に明るい文字、明るい後ろなら淡い面に濃い文字にして、壁紙と面の明るさの向きを
     * そろえる。向きが逆だと、文字を読ませるために面が濃くなりきって、透けなくなる（マスター指摘 2026-12-24）。
     */
    fun glass(theme: Int, line: Int, dark: Boolean): EventTone {
        val hct = Hct.fromInt(theme or (0xFF shl 24))
        val wave = Hct.fromInt(line or (0xFF shl 24))
        val surface = Hct.from(hct.hue, minOf(hct.chroma, if (dark) 24.0 else 20.0), if (dark) 22.0 else 95.0).toInt()
        val text = Hct.from(hct.hue, minOf(hct.chroma, 8.0), if (dark) 97.0 else 10.0).toInt()
        return EventTone(surface, surface, text, Hct.from(wave.hue, wave.chroma, if (dark) 72.0 else 50.0).toInt())
    }

    /**
     * 「今」のカードをガラスにするときの、面の色の濃さ。[least] から始め、後ろの壁紙の色 [backs] のどれが透けても、色が満ちた所でも
     * 満ちていない所でも、文字 [on] が AA で読める濃さまで上げる。
     */
    fun glassOpacity(least: Float, face: Int, accent: Int, on: Int, backs: List<Int>): Float {
        var a = least
        while (a < 1f) {
            val ok = backs.all { b ->
                val seen = BackgroundOpacity.blend(face, b, a)
                BackgroundOpacity.ratio(on, seen) >= BackgroundOpacity.AA && BackgroundOpacity.ratio(on, BackgroundOpacity.blend(accent, seen, GLASS_FILL)) >= BackgroundOpacity.AA
            }
            if (ok) return a
            a += 0.02f
        }
        return 1f
    }

    /** 「今」のカードで、過ぎた分に満ちる色の濃さ。 */
    const val CARD_FILL = 0.24f
    /** ガラスのときの、満ちる色の濃さ。面の色と重なって色の板に見えないよう、薄くする。 */
    const val GLASS_FILL = 0.16f
    private const val CARD_ACCENT_TONE = 72.0

    /**
     * 面の上の補足（カレンダーの持ち主の名前）の色。目立たせない（マスター指摘 2026-12-15「名前が目立ちすぎ」）。
     * 文字の色を面の色へ溶かした、半透明の文字と同じ見え方の色にする。濃さは [LABEL_ALPHA] から始め、
     * 面の上端・下端で [LABEL_MIN_CONTRAST] を割るときだけ濃くする。名前は補足なので、憲章 I の AA（タイトル・時刻・色）の対象外。
     */
    private fun label(@Suppress("UNUSED_PARAMETER") src: Hct, text: Int, top: Int, bottom: Int): Int {
        var alpha = LABEL_ALPHA
        while (alpha < 1f) {
            val c = BackgroundOpacity.blend(text, top, alpha)
            if (BackgroundOpacity.ratio(c, top) >= LABEL_MIN_CONTRAST && BackgroundOpacity.ratio(c, bottom) >= LABEL_MIN_CONTRAST) return c
            alpha += 0.05f
        }
        return text
    }

    /** 名前の文字の濃さ（文字の色の割合）と、面との最低のコントラスト。 */
    const val LABEL_ALPHA = 0.6f
    const val LABEL_MIN_CONTRAST = 3.0

}

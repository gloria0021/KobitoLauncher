package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.materialkolor.hct.Hct
import jp.miyavi.android.kobitolauncher.core.calendar.EnergyShift
import jp.miyavi.android.kobitolauncher.core.calendar.EventTone
import jp.miyavi.android.kobitolauncher.core.calendar.EventTones

/** カレンダーの面の寸法（specs/003-calendar-pane。形の元は Zen カレンダー）。 */
object CalendarDimens {
    /** 時刻の列と線、線と文字の間。 */
    val railGap = 20.dp
    val textGap = 24.dp
    /** 通った線・これからの線・今の線の太さ。 */
    val railDone = 6.dp
    val railAhead = 2.dp
    val nowLine = 3.dp
    /** 「今」の大きなカード。 */
    val nowCorner = 26.dp
    val nowPad = 16.dp
    /**
     * 下の操作。高さ・幅・中の部品の大きさは、フィードのサイトの切り替えのピル（FeedSources.kt）とそろえる（マスター指定 2026-12-24）。
     * 名前の所の幅は、名前の長さで変えない。[dialStep] はダイヤルの 1 日の幅、[dialMark] は選んだ日の印の半径。
     */
    val dialHeight = 58.dp
    val dialWidth = 352.dp
    val dialChip = 46.dp
    val dialName = 108.dp
    val dialStep = 46.dp
    val dialMark = 25.dp
    val dot = 6.dp
    val cookie = 12.dp
    val sun = 38.dp
    val moon = 26.dp
    /** 日ビューの帯: 罫線の始まりからのすき間、横の内側の余白、並べた帯の間。 */
    val blockInset = 6.dp
    val blockPad = 8.dp
    val blockGap = 2.dp
    /** 同じ予定をまとめたときに、後ろの面をずらす幅。 */
    val mergeStep = 4.dp
}

/** 太陽と月の色。絵文字と同じく固有の色で、テーマの色にはしない（Zen カレンダーと同じ値）。 */
object CalendarSky {
    val sun = Color(0xFFFF8F26)
    val sunTop = Color(0xFFF2601B)
    val sunCore = Color(0xFFFFC24D)
    val moon = Color(0xFF8B78E0)
    val moonLight = Color(0xFFA9C2FF)
    /** 朝・一日の終わりのピル（上に白い文字を載せる）。 */
    val morning = listOf(Color(0xFFA8401C), Color(0xFF8F5A12))
    val evening = listOf(Color(0xFF5A48A8), Color(0xFF3F5AA8))
    val onSky = Color.White
}

/** 後ろに見える色に合わせた、面の上の色。[night] は後ろが暗いか（テーマの明暗ではなく、読める文字の明るさで決める）。 */
@Immutable
class CalendarInk(val text: Color, val sub: Color, val now: Color, val nowLift: Color, val free: Color, val night: Boolean, val halo: Shadow?) {
    private val tones = HashMap<Int, EventTone>()
    private val lifts = HashMap<Int, Color>()
    private val cards = HashMap<Int, EventTone>()
    private val glasses = HashMap<Pair<Int, Int>, EventTone>()
    fun tone(color: Int): EventTone = tones.getOrPut(color) { if (night) EventTones.ofDark(color) else EventTones.of(color) }
    fun glass(theme: Int, line: Int): EventTone = glasses.getOrPut(theme to line) { EventTones.glass(theme, line, night) }
    fun card(color: Int): EventTone = cards.getOrPut(color) { EventTones.card(color, night) }
    /** 線の上の、予定の色とその明るい側（同系色の隣の色相）。 */
    fun accent(color: Int): Color = Color(tone(color).accent)
    fun lift(color: Int): Color = lifts.getOrPut(color) { Color(EnergyShift.lift(tone(color).accent, night)) }
}

@Composable
fun rememberCalendarInk(band: GlassBand): CalendarInk {
    val colors = MaterialTheme.colorScheme
    val text = wallpaperInk(band)
    val halo = if (LocalGlass.current.plain) null else wallpaperHalo(text)
    // 控えめな文字は、その高さのどこに載っても読める濃さまで、文字の色へ寄せる（青い壁紙の上で沈んだ。マスター指摘 2026-12-26）
    val tone = LocalWallpaperTone.current
    val quiet by remember(tone, text, colors) {
        androidx.compose.runtime.derivedStateOf {
            val night = text.luminance() > 0.5f
            val backs = if (tone == null) emptyList() else List(QUIET_SAMPLES) { i -> tone.across(band.top + (band.bottom - band.top) * i / QUIET_SAMPLES, band.top + (band.bottom - band.top) * (i + 1) / QUIET_SAMPLES) }.flatten()
            fun reads(c: (Color) -> Color) = backs.all { contrast(c(it), it) >= QUIET_CONTRAST }
            val hue = Hct.fromInt(colors.tertiary.toArgb())
            val sub = SUB_ALPHAS.firstOrNull { a -> reads { text.copy(alpha = a).compositeOver(it) } } ?: 1f
            val free = (if (night) FREE_TONES_NIGHT else FREE_TONES_DAY).let { tones -> tones.firstOrNull { t -> hue.withTone(t).toInt().let { c -> reads { Color(c) } } } ?: tones.last() }
            sub to free
        }
    }
    return remember(colors, text, halo, quiet) {
        val night = text.luminance() > 0.5f
        // 暗い後ろには明るい方、明るい後ろには濃い方のテーマの色
        val now = if (night == (colors.primary.luminance() > colors.inversePrimary.luminance())) colors.primary else colors.inversePrimary
        // 空き時間は壁紙に直接載るので、テーマの 3 番目の色を後ろに合わせた明るさにする
        val free = Hct.fromInt(colors.tertiary.toArgb()).withTone(quiet.second).toInt()
        CalendarInk(text, text.copy(alpha = quiet.first), now, Color(EnergyShift.lift(now.toArgb(), night)), Color(free), night, halo)
    }
}

/** 控えめな文字の濃さと、空き時間の色の明るさ（いつもの値から順に、読めるまで文字の色へ寄せる）。 */
private val SUB_ALPHAS = listOf(0.8f, 0.88f, 0.94f)
private val FREE_TONES_DAY = listOf(32.0, 26.0, 20.0, 14.0, 10.0)
private val FREE_TONES_NIGHT = listOf(84.0, 90.0, 95.0, 98.0)
private const val QUIET_SAMPLES = 8

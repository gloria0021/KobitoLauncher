package jp.miyavi.android.kobitolauncher.feature.calendar

import jp.miyavi.android.kobitolauncher.core.calendar.EmptyMood
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import java.time.Instant
import java.time.LocalDate
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarDay
import jp.miyavi.android.kobitolauncher.core.calendar.EventTones
import jp.miyavi.android.kobitolauncher.core.calendar.Response
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineBuilder
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineDial
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineRow
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineStretch
import jp.miyavi.android.kobitolauncher.core.calendar.day
import jp.miyavi.android.kobitolauncher.core.calendar.sameStartAsPrevious
import jp.miyavi.android.kobitolauncher.core.calendar.slice
import jp.miyavi.android.kobitolauncher.core.calendar.start
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarInk
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarSky
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.cookie
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
import jp.miyavi.android.kobitolauncher.feature.feed.ridesIn
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * タイムライン。1 日を 1 本の線で結び、通った所は予定の色、今いる所はクッキー形の印（形は Zen カレンダー）。
 * 面を出し入れする間は、時刻・予定・線が、フィードの記事と同じように高さごとに横から入る（[pane]。[ridesIn]）。
 * [line] は今までの線の伸び具合（面が開いた後と、上下のスワイプで入ってくるとき）。[reveal] は日を送ったときに、上から並び直す割合。
 * [now] は今の分（ばねで動く。[minuteOf]）。
 *
 * 配置は「今が主役」（案 C。マスター選択 2026-12-24。モック kobitolauncher-timeline-layout・kobitolauncher-timeline-hero）: 今いる予定か空きだけが
 * 大きなカードになり、ほかは左に時刻、右端に長さをそろえて静かに並ぶ。
 */
@Composable
internal fun TimelineView(
    day: CalendarDay, view: CalendarView, at: Instant, today: LocalDate, now: Animatable<Float, *>,
    reveal: () -> Float, line: () -> Float, pane: SidePanel, side: Float, pulse: CalendarPulse, ink: CalendarInk, textScale: Float, scroll: ScrollState, modifier: Modifier = Modifier,
) {
    val agenda = day.agenda
    val zone = agenda.zone
    val model = remember(day, view.startHour, view.endHour, at) { TimelineBuilder.build(agenda, at, view.startHour..view.endHour).copy(nextCount = day.nextCount) }
    val rows = remember(model) { model.day() }
    val hidden = remember(rows) { sameStartAsPrevious(rows) }
    val mood = EmptyMood.of(agenda, at, today, view.endHour)
    val type = MaterialTheme.typography
    val title = type.titleMedium.sized(textScale * 1.125f).copy(fontWeight = FontWeight.Medium, shadow = ink.halo)
    val sub = type.bodyMedium.sized(textScale).copy(shadow = ink.halo)
    val span = type.bodyLarge.sized(textScale * 0.94f).copy(shadow = ink.halo)
    val label = type.labelLarge.sized(textScale * 1.07f)
    val clockStyle = type.titleMedium.sized(textScale * 1.06f).copy(shadow = ink.halo)
    val nowName = type.titleLarge.sized(textScale * NOW_SIZE).copy(fontWeight = FontWeight.Bold)
    val nowLeft = type.displayLarge.sized(textScale * 1.05f * NOW_SIZE).copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.03).em)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val timeW = remember(clockStyle, density) { measurer.measure("00:00", clockStyle.copy(fontWeight = FontWeight.Bold)).size.width.toFloat() }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val whole = maxHeight
        val wide = constraints.maxWidth
        val lay = remember(rows, constraints.maxHeight, title, sub, span, label, nowName, nowLeft, density) {
            with(density) {
                RowPlan(
                    rows, model.let { m -> TimelineStretch.minutes(m, rows) }, rows.map { minuteOf(it.start, agenda.date, zone) },
                    height = constraints.maxHeight - (CalendarDimens.sun + CalendarDimens.moon).toPx(),
                    top = CalendarDimens.sun.toPx() * 0.92f,
                    titleH = lineOf(title), subH = lineOf(sub), pillH = lineOf(label) + 10.dp.toPx(), gap = Spacing.m.toPx(), freeH = lineOf(sub) + Spacing.s.toPx(),
                    titleAt = { lineOf(title.sized(it)) }, subAt = { lineOf(sub.sized(it)) }, freeAt = { lineOf(sub.sized(it)) + Spacing.s.toPx() * it }, air = 2.dp.toPx(),
                    nowH = lineOf(nowName) + maxOf(lineOf(nowLeft), lineOf(sub.sized(NOW_SMALL)) + lineOf(span.sized(NOW_SMALL)) + Spacing.xxs.toPx()) + CalendarDimens.nowPad.toPx() * 1.5f + Spacing.s.toPx(),
                )
            }
        }
        val railX = with(density) { Spacing.l.toPx() + timeW + CalendarDimens.railGap.toPx() }
        val textX = with(density) { (railX + CalendarDimens.textGap.toPx()).toDp() }
        val timeAt = with(density) { Spacing.l.toPx() }
        val past = today.isAfter(agenda.date)
        val live = today == agenda.date
        // 今が次の行へ移ると、並びはばねで詰め直される（描く所・置く所で読む）
        val ys = rows.mapIndexed { i, row -> key(idOf(row)) { animateFloatAsState(lay.y[i], MaterialTheme.motionScheme.defaultSpatialSpec(), label = "timelineY") } }
        val spot: (Int) -> Float = { ys[it].value }
        val first = lay.y.first()
        val last = lay.y.last()
        // 今の位置（別の日は、過ぎた日なら下の端、先の日なら上の端）
        fun nowY(): Float = if (live) lay.yOf(now.value, spot) else if (past) last else first
        fun reach(part: Float): Float = lerp(first, nowY(), smooth(0f, LINE_ARRIVES, part))
        fun tip(): Float = reach(line())
        val inDay = live && now.value > lay.minutes.first() && now.value < lay.minutes.last()
        val total = with(density) { (lay.total + (CalendarDimens.sun + CalendarDimens.moon).toPx()).toDp() }
        val root = remember { FloatArray(1) }
        var rest by remember { mutableFloatStateOf(0f) }
        val shift: (Float) -> Float = { y -> pane.stage.feedShift(root[0] + y) * side }
        Box(Modifier.fillMaxSize().verticalScroll(scroll, overscrollEffect = null)) {
            Box(
                Modifier.fillMaxWidth().height(if (lay.scrolls) total else whole).onPlaced { root[0] = it.positionInRoot().y; if (rest == 0f) rest = root[0] }.drawWithCache {
                    val from = first + CalendarDimens.sun.toPx() * 0.42f
                    val end = last - CalendarDimens.moon.toPx() * 0.8f
                    val span = (end - from).coerceAtLeast(1f)
                    val ahead = ink.text.copy(alpha = 0.36f)
                    val aheadBrush = Brush.verticalGradient(0f to ahead.copy(alpha = 0f), 0.05f to ahead, 0.94f to ahead, 1f to ahead.copy(alpha = 0f), startY = from, endY = end)
                    val stops = buildList {
                        add(0f to CalendarSky.sun.copy(alpha = 0f))
                        add(0.04f to CalendarSky.sun)
                        rows.forEachIndexed { i, r ->
                            val e = r.slice?.instance ?: return@forEachIndexed
                            val a = ((spot(i) - from) / span).coerceIn(0.05f, 1f)
                            add(a to ink.accent(e.color))
                            add(((lerp(spot(i), if (i < rows.lastIndex) spot(i + 1) else end, 0.9f) - from) / span).coerceIn(a, 1f) to ink.lift(e.color))
                        }
                        add(1f to CalendarSky.moonLight)
                    }.sortedBy { it.first }
                    val doneBrush = Brush.verticalGradient(*stops.toTypedArray(), startY = from, endY = end)
                    val path = Path()
                    onDrawBehind {
                        val r = reveal()
                        if (r <= 0f) return@onDrawBehind
                        val l = line()
                        val cut = tip().coerceIn(from, end.coerceAtLeast(from))
                        val wide = CalendarDimens.railDone.toPx()
                        rail(path, aheadBrush, railX, from, end, CalendarDimens.railAhead.toPx(), smooth(0.35f, 0.9f, r), shift)
                        if (cut > from + 1f) rail(path, doneBrush, railX, from, cut, wide, shift = shift)
                        comet(railX, from, cut, wide, l, trail = Color.White, glow = if (ink.night) Color.White else ink.now)
                        sun(Offset(railX + shift(first), first), CalendarDimens.sun.toPx(), smooth(0f, 0.5f, r), warm = (rows.firstOrNull() as? TimelineRow.Bound)?.morning == true)
                        // 印から、カードの水面へまっすぐつなぐ
                        if (inDay && lay.now >= 0) drawLine(ink.now, Offset(railX + shift(cut), cut), Offset(lerp(railX, textX.toPx() + 1f, smooth(0.7f, 1f, l)) + shift(cut), cut), CalendarDimens.nowLine.toPx(), alpha = smooth(0.7f, 1f, l))
                        if (inDay) {
                            val s = smooth(0.5f, 0.95f, l)
                            val g = pulse.glow.value
                            val p = Offset(railX + shift(cut), cut)
                            halo(p, (26f + 20f * g.coerceIn(0f, 1.5f)).dp.toPx(), ink.now, (0.25f + 0.6f * g.coerceIn(0f, 1f)) * s)
                            cookie(path, p, CalendarDimens.cookie.toPx() * s * (1f + 0.22f * g), pulse.spin.value, ink.now)
                            drawCircle(if (ink.night) Color.Black.copy(alpha = 0.75f) else Color.White, 3.5.dp.toPx() * s, p)
                        }
                    }
                },
            ) {
                rows.forEachIndexed { i, row ->
                    key(idOf(row)) {
                        val y = lay.y[i]
                        val far = (y - first) / (last - first).coerceAtLeast(1f)
                        val passed by rememberUpdatedState(!live && past || live && now.targetValue >= lay.minutes[i])
                        // 線が通り過ぎたら現れる。これからの予定は、線が今に着くころ上から順に
                        val shown by remember(y, far) { derivedStateOf { reveal().let { r -> if (passed && i < rows.lastIndex) r > 0.04f && reach(r) >= minOf(y, nowY()) - 2f else r > 0.4f + 0.5f * far } } }
                        val rise by animateFloatAsState(if (shown) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "timelineRow")
                        val scale = lay.scale[i]
                        val f = lay.font(scale)
                        if (i !in hidden && row !is TimelineRow.Free) Text(
                            clock(row.start, zone), style = clockStyle.sized(f), color = if (row is TimelineRow.Bound || i == lay.now) ink.sub else ink.text, maxLines = 1, textAlign = TextAlign.End,
                            modifier = Modifier.width(timeW.toDp(density)).offset { IntOffset(timeAt.roundToInt(), (spot(i) - lineOf(clockStyle) * f / 2f).roundToInt()) }.ridesIn(pane, side).graphicsLayer {
                                // 今の時刻と並ぶ間は、今に場所を譲る
                                alpha = rise.coerceIn(0f, 1f) * if (inDay) lerp(1f, smooth(0.85f, 1.3f, abs(nowY() - spot(i)) / lineOf(clockStyle)), smooth(0.5f, 0.95f, line())) else 1f
                            }.clearAndSetSemantics { },
                        )
                        val enter = Modifier.graphicsLayer { alpha = rise.coerceIn(0f, 1f); translationX = (1f - rise) * -34.dp.toPx() * side }
                        val place = Modifier.padding(start = textX, end = Spacing.l)
                        if (row.slice != null) EventDot(row, ink, live, passed, railX, { spot(i) }, Modifier.ridesIn(pane, side)) { rise }
                        when {
                            i == lay.now -> NowCard(
                                row, at, zone, nowName, nowLeft, sub.sized(NOW_SMALL), span.sized(NOW_SMALL), ink, pulse, { rise }, water = { tip() - lay.cardTop(spot) },
                                spread = ((rest + lay.cardTop()) / pane.stage.height - NEAR_CARD).coerceIn(0f, 1f) to ((rest + lay.cardBottom()) / pane.stage.height + NEAR_CARD).coerceIn(0f, 1f),
                                place.layout { m, c ->
                                    val top = lay.cardTop(spot)
                                    val h = (lay.cardBottom(spot) - top).roundToInt().coerceAtLeast(0)
                                    m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, h)).let { p -> layout(p.width, h) { p.place(0, top.roundToInt()) } }
                                }.ridesIn(pane, side),
                                mood, crowded = mood != null && lay.yOf(now.targetValue) - lay.cardTop() < with(density) { lineOf(nowName) + 92.dp.toPx() },
                            )
                            row is TimelineRow.Bound -> BoundPill(row, live, label, place.offset { IntOffset(0, (spot(i) - lay.pillH / 2f).roundToInt()) }.ridesIn(pane, side).then(enter), ink, end = i == rows.lastIndex, railX = railX - with(density) { textX.toPx() }, rise = { rise })
                            row is TimelineRow.Free -> FreeRow(row, at, zone, sub.sized(f), f, ink, Modifier.padding(start = textX - Spacing.s, end = Spacing.l - Spacing.s).offset { IntOffset(0, (lay.freeCenter(i, spot) - lay.freeAt(f) / 2f).roundToInt()) }.ridesIn(pane, side).then(enter))
                            else -> EventRow(row, at, zone, title.sized(f), sub.sized(f), span.sized(f), lay.showsSub(scale), ink, live, Modifier.padding(start = textX - Spacing.s, end = Spacing.l - Spacing.s).offset { IntOffset(0, (spot(i) - lay.titleAt(f) / 2f).roundToInt()) }.ridesIn(pane, side).then(enter))
                        }
                    }
                }
                if (mood != null) {
                    if (inDay && lay.now >= 0) EmptyAfloat(
                        mood, agenda.date.dayOfMonth, { tip() }, { lay.cardBottom(spot) }, { spot(rows.lastIndex) },
                        // カードの下の文字と、うきわの下の分
                        with(density) { maxOf(lineOf(nowLeft), lineOf(sub.sized(NOW_SMALL)) + lineOf(span.sized(NOW_SMALL))) + CalendarDimens.nowPad.toPx() * 0.75f + 18.dp.toPx() }, with(density) { textX.toPx() }, line, shift, pulse, ink)
                    else rows.indexOfFirst { it is TimelineRow.Free }.takeIf { it > 0 }?.let { i ->
                        // 空きのピルの上に立つ
                        val top = lay.freeCenter(i) - lay.freeH / 2f
                        EmptyStanding(mood, agenda.date.dayOfMonth, Offset(railX + (wide - railX) / 2f, top + with(density) { 2.dp.toPx() }), top + lay.freeH + with(density) { Spacing.m.toPx() }, top - first - lay.pillH / 2f, reveal, shift, pane, side, pulse, ink, label, textX)
                    }
                }
                if (inDay) Text(
                    clock(at, zone), style = clockStyle.copy(fontWeight = FontWeight.Bold), color = ink.now, maxLines = 1, textAlign = TextAlign.End,
                    modifier = Modifier.width(timeW.toDp(density)).offset { IntOffset(timeAt.roundToInt(), (tip() - lineOf(clockStyle) / 2f).roundToInt()) }.ridesIn(pane, side).graphicsLayer { alpha = smooth(0.5f, 0.95f, line()) },
                )
            }
        }
    }
}

/** 行の見分け。始まって種類（これから・今・過ぎた）が替わっても、同じ行のまま動く。 */
private fun idOf(row: TimelineRow): Any = Triple(row.start, row.slice?.instance?.eventId, row is TimelineRow.Free)

private fun Float.toDp(density: androidx.compose.ui.unit.Density) = with(density) { this@toDp.toDp() }

/**
 * 行の高さと位置（px）。余れば時間に比例して伸ばし、足りなければ今の行を正面にしたダイヤルのように縮める。それでも入らなければ送る。
 * [titleAt] などは、文字の倍率を掛けた後の高さ。文字を大きくする設定では、小さい文字ほど大きく伸びるので、元の高さに倍率を掛けた値とは違う。
 * 今いる予定か空き（[now] 番目。無ければ -1）は、高さ [nowH] 以上のカードになり、縮めない。カードの上端が始まり、下端が終わり。
 */
internal class RowPlan(
    rows: List<TimelineRow>, spans: List<Long>, val minutes: List<Float>, height: Float, top: Float, private val titleH: Float, private val subH: Float, val pillH: Float, private val gap: Float,
    val freeH: Float = pillH, val titleAt: (Float) -> Float = { titleH * it }, private val subAt: (Float) -> Float = { subH * it }, val freeAt: (Float) -> Float = { freeH * it }, private val air: Float = 2f, private val nowH: Float = 0f, private val nowEnd: Float? = rows.currentEnd(minutes),
) {
    val now: Int = if (nowH > 0f && nowEnd != null) rows.indexOfFirst { it.isCurrent }.takeIf { it < rows.lastIndex } ?: -1 else -1
    private val kinds = rows.map { it is TimelineRow.Free }
    private val bounds = rows.map { it is TimelineRow.Bound }
    private val base = rows.mapIndexed { i, r ->
        when {
            i == now -> nowH + gap
            r is TimelineRow.Bound -> if (i == rows.lastIndex) 0f else pillH + if (rows.getOrNull(i + 1) is TimelineRow.Free && i + 1 != now) 0f else gap
            r is TimelineRow.Free -> freeH + gap
            else -> titleH + subH + gap
        }
    }
    private val dial = TimelineDial.scales(base, TimelineDial.focusIndex(rows), height) { i, s -> heightAt(i, s) }
    val scale: List<Float> = dial?.mapIndexed { i, s -> if (i == now) 1f else s } ?: List(rows.size) { 1f }
    private val heights: List<Float> = roomy(if (dial != null) base.indices.map { heightAt(it, scale[it]) } else TimelineStretch.extras(base, spans.mapIndexed { i, m -> if (i == now) (m * NOW_SIZE).toLong() else m }, height).mapIndexed { i, x -> base[i] + x })
    val total = heights.sum()
    val scrolls = total > height + 1f
    /** 点（予定は題の真ん中）の高さ。 */
    val y: List<Float> = heights.runningFold(top) { a, h -> a + h }.dropLast(1)

    /** 文字の倍率。奥へ回っても、読める大きさより小さくしない。 */
    fun font(s: Float) = 0.62f + 0.38f * s
    fun showsSub(s: Float) = s >= SUB_LEAST
    /** 縮めた行の高さ。前後の文字に重なる所までは縮めない（足りない分は送る）。 */
    private fun heightAt(i: Int, s: Float): Float = maxOf(shrunk(i, s), least(i, s, s, s) { shrunk(i - 1, s) })

    /** 文字が重ならない、行の高さの下限。空きは、前後の文字の間にピルが収まる高さ（[before] は前の行の高さ）。 */
    private fun least(i: Int, sBefore: Float, s: Float, sAfter: Float, before: () -> Float): Float = when {
        i == now || i == 0 || i == base.lastIndex || bounds[i] -> 0f
        kinds[i] -> freeAt(font(s)) + air * 2 + under(i - 1, sBefore) + over(i + 1, sAfter) - if (i - 1 == now) 0f else before()
        // 次が空きなら、空きの行が受け持つ
        kinds[i + 1] && i + 1 != now -> 0f
        else -> under(i, s) + over(i + 1, sAfter)
    }

    /** 行の点から、その行の文字の下の端・上の端までの長さ。 */
    private fun under(i: Int, s: Float) = if (i == now) -(titleH / 2f + gap) else if (bounds[i]) pillH / 2f else titleAt(font(s)) / 2f + if (showsSub(s)) subAt(font(s)) else 0f
    private fun over(i: Int, s: Float) = if (i == now) titleH / 2f else if (bounds[i]) pillH / 2f else titleAt(font(s)) / 2f

    /** 隣の行と縮み方が違って、まだ文字が重なるなら、その行だけ広げる。 */
    private fun roomy(heights: List<Float>): List<Float> = heights.mapIndexed { i, h ->
        maxOf(h, least(i, scale.getOrElse(i - 1) { 1f }, scale[i], scale.getOrElse(i + 1) { 1f }) { heights[i - 1] })
    }

    private fun shrunk(i: Int, s: Float) = if (bounds[i] || i == now) base[i] else (if (base[i] > 0f && !kinds[i] && !showsSub(s)) base[i] - subH else base[i]) * font(s) * (0.7f + 0.3f * s)

    /** 今のカードの上下。並びが動いている途中でも、前後の行の位置（[spot]）から決まる。 */
    fun cardTop(spot: (Int) -> Float = { y[it] }): Float = spot(now) - titleH / 2f
    fun cardBottom(spot: (Int) -> Float = { y[it] }): Float = spot(now + 1) - titleH / 2f - gap

    /**
     * 時刻（分）の、線の上の高さ。行と行の間は時間で結ぶ。同じ時刻の行が続くときは、その最初の行から次の時刻へ。
     * 今のカードの中は、点の高さ（始まり）から、下端の同じだけ手前（終わり）まで。
     */
    fun yOf(minute: Float, spot: (Int) -> Float = { y[it] }): Float {
        val end = nowEnd
        if (now >= 0 && end != null && minute >= minutes[now]) {
            val floor = cardBottom(spot) - titleH / 2f
            if (minute <= end) return lerp(spot(now), floor, ((minute - minutes[now]) / (end - minutes[now]).coerceAtLeast(1f)).coerceIn(0f, 1f))
            val next = minutes[now + 1]
            if (minute < next) return lerp(floor, spot(now + 1), (minute - end) / (next - end))
        }
        if (minute <= minutes.first()) return spot(0)
        for (i in 0 until y.lastIndex) if (minute < minutes[i + 1] && minutes[i + 1] > minutes[i]) {
            return lerp(spot(minutes.indexOf(minutes[i])), spot(i + 1), ((minute - minutes[i]) / (minutes[i + 1] - minutes[i])).coerceIn(0f, 1f))
        }
        return spot(y.lastIndex)
    }

    /** 空きの文字は、前の文字の下と次の文字の上の真ん中。 */
    fun freeCenter(i: Int, spot: (Int) -> Float = { y[it] }): Float {
        val above = if (i - 1 == now) cardBottom(spot) else spot(i - 1) + under(i - 1, scale[i - 1])
        val below = if (i + 1 == now) cardTop(spot) else spot(i + 1) - over(i + 1, scale[i + 1])
        return (above + below) / 2f
    }

    private companion object { const val SUB_LEAST = 0.62f }
}

/** 今その中にいる予定か空き。 */
private val TimelineRow.isCurrent: Boolean get() = this is TimelineRow.Focus && ongoing || this is TimelineRow.Free && current

/** 今いる予定か空きの終わり（[minutes] と同じ数え方の分）。 */
private fun List<TimelineRow>.currentEnd(minutes: List<Float>): Float? {
    val i = indexOfFirst { it.isCurrent }
    val row = getOrNull(i) ?: return null
    val end = row.slice?.visibleEnd ?: (row as TimelineRow.Free).end
    return minutes[i] + java.time.Duration.between(row.start, end).seconds / 60f
}

/** 予定の、線の上の点。始まった瞬間にふくらみ、輪が 1 つ広がる。 */
@Composable
private fun EventDot(row: TimelineRow, ink: CalendarInk, live: Boolean, passed: Boolean, railX: Float, y: () -> Float, modifier: Modifier, rise: () -> Float) {
    val e = row.slice?.instance ?: return
    val pop by animateFloatAsState(if (passed) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "timelineDot")
    val accent = ink.accent(e.color)
    Box(Modifier.offset { IntOffset(railX.roundToInt(), y().roundToInt()) }.then(modifier).drawBehind {
        val s = rise().coerceAtLeast(0f)
        val r = CalendarDimens.dot.toPx() * (1f + 0.25f * pop) * s
        // まとめた予定は、ほかのカレンダーの色の点を右下に覗かせる
        e.others.take(2).forEachIndexed { k, o -> drawCircle(ink.accent(o.color), r, Offset(4.dp.toPx(), 4.dp.toPx()) * (k + 1f)) }
        if (e.response == Response.NeedsAction) drawCircle(accent, r, Offset.Zero, style = Stroke(2.dp.toPx())) else drawCircle(accent, r, Offset.Zero)
        if (pop > 0.02f && pop < 0.98f && live) drawCircle(ink.lift(e.color), CalendarDimens.dot.toPx() + 18.dp.toPx() * pop, Offset.Zero, alpha = (1f - pop).coerceIn(0f, 1f), style = Stroke(2.dp.toPx()))
    })
}

/** 予定の 1 行: 名前と時刻、右端に長さ（次の予定なら、始まるまで）。 */
@Composable
private fun EventRow(row: TimelineRow, at: Instant, zone: java.time.ZoneId, title: TextStyle, sub: TextStyle, span: TextStyle, showSub: Boolean, ink: CalendarInk, live: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val res = LocalResources.current
    val slice = row.slice ?: return
    val e = slice.instance
    val ongoing = live && slice.visibleStart <= at && at < slice.visibleEnd
    val next = row is TimelineRow.Focus
    val length = if (ongoing) stringResource(R.string.calendar_left, res.span(minutesUp(at, slice.visibleEnd)))
        else if (row is TimelineRow.Focus) stringResource(R.string.calendar_in, res.span(row.minutes)) else res.span(minutesUp(slice.visibleStart, slice.visibleEnd))
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { CalendarApp.event(context, e.eventId, e.begin, e.end) }.padding(horizontal = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(res.eventTitle(e.title), style = title, color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showSub) Text(stringResource(R.string.calendar_range, clock(slice.visibleStart, zone), clock(slice.visibleEnd, zone)), style = sub, color = ink.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(length, style = if (ongoing || next) span.copy(fontWeight = FontWeight.Bold) else span, color = if (ongoing || next) ink.now else ink.sub, maxLines = 1, modifier = Modifier.heightIn(min = with(LocalDensity.current) { lineOf(title).toDp() }).wrapContentHeight())
    }
}

/**
 * 今いる予定か空きの、大きなカード（案 1「時間が満ちる」）。上端が始まり、下端が終わりで、過ぎた分だけ色が満ちる。
 * 水面（[water]。カードの上端からの px）は線の上の印と同じ高さで、面を引き出す間は線と一緒に下りてくる。今の印が応えるとき、波も 1 回揺れる。
 */
@Composable
private fun NowCard(
    row: TimelineRow, at: Instant, zone: java.time.ZoneId, name: TextStyle, left: TextStyle, from: TextStyle, until: TextStyle, ink: CalendarInk, pulse: CalendarPulse,
    rise: () -> Float, water: () -> Float,
    /** カードがある高さ（画面に対する割合）。 */
    spread: Pair<Float, Float>,
    modifier: Modifier,
    /** 予定が 1 件も無い日なら、その過ごし方（題が一言に替わる）。 */
    mood: EmptyMood? = null,
    /** めくりの子が題と同じ高さにいるか（題をその手前に収める）。 */
    crowded: Boolean = false,
) {
    val context = LocalContext.current
    val res = LocalResources.current
    val colors = MaterialTheme.colorScheme
    val e = row.slice?.instance
    // 透過効果がオンなら、下の操作と同じガラス（マスター指定 2026-12-24）。オフ・省電力モードではベタ塗り
    val env = LocalGlass.current
    val behind = LocalWallpaperTone.current
    val clear = !env.plain && env.real && env.commonStrength > 0 && behind != null
    val tone = if (clear) colors.primary.toArgb().let { ink.glass(it, e?.color ?: it) } else e?.let { ink.card(it.color) }
    val face = tone?.let { Color(it.container) } ?: colors.primaryContainer
    val on = tone?.let { Color(it.onContainer) } ?: colors.onPrimaryContainer
    val accent = tone?.let { Color(it.accent) } ?: colors.primary
    val start = row.start
    val end = row.slice?.visibleEnd ?: (row as TimelineRow.Free).end
    val title = e?.let { res.eventTitle(it.title) } ?: stringResource(mood?.words ?: R.string.calendar_free_title)
    val rest = stringResource(R.string.calendar_left, res.span(minutesUp(at, end)))
    val spoken = title + "、" + stringResource(R.string.calendar_sub_ongoing, clock(start, zone), clock(end, zone), res.span(minutesUp(at, end)))
    val open = { if (e != null) CalendarApp.event(context, e.eventId, e.begin, e.end) else CalendarApp.create(context, start, end, at) }
    val shape = RoundedCornerShape(CalendarDimens.nowCorner)
    val base = menuSpec()
    val spec = remember(clear, base, face, accent, on, behind, spread) {
        if (!clear || behind == null) null
        else {
            // カードのある高さの壁紙だけを見る（離れた所の明るさで、濃くしすぎない）
            val (from, to) = spread
            val backs = List(GLASS_SAMPLES) { behind.at(lerp(from, to, it / GLASS_SAMPLES.toFloat()), lerp(from, to, (it + 1) / GLASS_SAMPLES.toFloat())).toArgb() }
            base.copy(source = GlassSource.WallpaperOnly, tint = face, opacity = EventTones.glassOpacity(maxOf(base.opacity, GLASS_LEAST), face.toArgb(), accent.toArgb(), on.toArgb(), backs))
        }
    }
    val wave = remember { Path() }
    Column(
        modifier.graphicsLayer {
            val v = rise()
            val beat = 0.02f * pulse.glow.value
            transformOrigin = TransformOrigin(0f, 0.5f)
            alpha = v.coerceIn(0f, 1f)
            scaleX = lerp(0.72f, 1f, v) + beat
            scaleY = lerp(0.9f, 1f, v) + beat
        }.then(if (spec != null) Modifier.glassSurface(spec, shape) else Modifier.clip(shape).background(face)).clip(shape).drawBehind {
            val y = water()
            wave.rewind()
            for (k in 0..WAVE_STEPS) {
                val x = size.width * k / WAVE_STEPS
                val h = y + wave(x, pulse)
                if (k == 0) wave.moveTo(x, h) else wave.lineTo(x, h)
            }
            drawPath(wave, accent, style = Stroke(CalendarDimens.nowLine.toPx(), join = StrokeJoin.Round))
            wave.lineTo(size.width, 0f); wave.lineTo(0f, 0f); wave.close()
            if (y > 0f) drawPath(wave, accent, alpha = if (clear) EventTones.GLASS_FILL else EventTones.CARD_FILL)
        }.then(if (e?.response == Response.NeedsAction) Modifier.border(2.dp, accent, shape) else Modifier)
            .clickable(onClick = open).clearAndSetSemantics { contentDescription = spoken; role = Role.Button; onClick { open(); true } }
            .padding(horizontal = CalendarDimens.nowPad, vertical = CalendarDimens.nowPad * 0.75f),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (mood != null) Text(title, style = name, color = on, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = name.fontSize * 0.45f, maxFontSize = name.fontSize, stepSize = 0.5.sp), modifier = Modifier.padding(end = if (crowded) 104.dp else 0.dp))
        else Text(title, style = name, color = on, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            // 数字だけを大きく。長いとき（1 時間 25 分）は、入る大きさまで縮める
            val big = remember(rest) { buildAnnotatedString { append(rest); Regex("[^0-9]+").findAll(rest).forEach { addStyle(SpanStyle(fontSize = 0.34.em, letterSpacing = 0.em), it.range.first, it.range.last + 1) } } }
            Text(
                big, style = left, color = on, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = left.fontSize * 0.4f, maxFontSize = left.fontSize, stepSize = 1.sp),
                // 大きさは幅だけで決める（高さの端数で「入らない」とみなされると、一番小さい字になる）
                modifier = Modifier.weight(1f).layout { m, c ->
                    val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                    val h = p.height.coerceAtMost(c.maxHeight)
                    layout(p.width, h) { p.place(0, h - p.height) }
                },
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = Spacing.xxs)) {
                Text(stringResource(R.string.calendar_from, clock(start, zone)), style = from.copy(shadow = null), color = on, maxLines = 1)
                Text(stringResource(R.string.calendar_until, clock(end, zone)), style = until.copy(shadow = null, fontWeight = FontWeight.Bold), color = on, maxLines = 1)
            }
        }
    }
}

private const val WAVE_STEPS = 48
/** ガラスの「今」のカードの、色の濃さの下限（テーマの色がほのかに分かる濃さ）と、壁紙の明るさを見る数。 */
private const val GLASS_LEAST = 0.24f
/** 壁紙を見る範囲を、カードの上下に広げる量（画面に対する割合）。 */
private const val NEAR_CARD = 0.03f
private const val GLASS_SAMPLES = 8

/** 1 日の始まりと終わり。朝は「おはようございます」、終わった後は「おつかれさまでした」。 */
@Composable
private fun BoundPill(row: TimelineRow.Bound, live: Boolean, style: TextStyle, modifier: Modifier, ink: CalendarInk, end: Boolean, railX: Float, rise: () -> Float) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(if (row.morning) R.string.calendar_morning else if (row.finished) R.string.calendar_done else if (row.top) R.string.calendar_start else R.string.calendar_end)
    val count = row.count?.takeIf { it > 0 }?.let { stringResource(if (row.top) R.string.calendar_count else if (live) R.string.calendar_count_tomorrow else R.string.calendar_count_next, it) }
    val sky = if (row.morning) CalendarSky.morning else if (row.finished) CalendarSky.evening else null
    val on = if (sky != null) CalendarSky.onSky else colors.onSecondaryContainer
    Box(modifier.drawBehind {
        if (end) moon(Offset(railX, size.height / 2f), CalendarDimens.moon.toPx(), rise(), bright = row.finished)
    }) {
        Row(
            Modifier.clip(CircleShape).background(if (sky != null) Brush.horizontalGradient(sky) else Brush.horizontalGradient(listOf(colors.secondaryContainer, colors.secondaryContainer))).padding(horizontal = Spacing.m, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(name, style = style.copy(fontWeight = FontWeight.Bold), color = on, maxLines = 1)
            if (count != null) Text(count, style = style.copy(fontWeight = FontWeight.Normal), color = on, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f, fill = false).wholeOrNothing())
        }
    }
}

/** 幅に入りきらなければ、途中で切らずに出さない。 */
private fun Modifier.wholeOrNothing() = layout { measurable, constraints ->
    if (measurable.maxIntrinsicWidth(constraints.maxHeight) > constraints.maxWidth) layout(0, 0) { }
    else measurable.measure(constraints).let { p -> layout(p.width, p.height) { p.place(0, 0) } }
}

/**
 * 空き: 長さと時刻を 1 つの小さなピルで囲む（始まり・終わりのピルと同じ形）。文字だけだと予定の行と見分けにくかった。大きな面は「今」のカードだけなので、
 * 広い空きでもピルは大きくしない（マスター選択 2026-12-26。モック kobitolauncher-free-time）。押すと、その時間を入れて予定を作れる。
 */
@Composable
private fun FreeRow(row: TimelineRow.Free, at: Instant, zone: java.time.ZoneId, style: TextStyle, squeeze: Float, ink: CalendarInk, modifier: Modifier) {
    val context = LocalContext.current
    val res = LocalResources.current
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val words = style.copy(shadow = null)
    // 指は行の幅いっぱいで受け、押した印はピルの中だけに出す
    Row(modifier.fillMaxWidth().clickable(touch, indication = null) { CalendarApp.create(context, row.start, row.end, at) }.padding(horizontal = Spacing.s)) {
        Row(
            Modifier.clip(CircleShape).background(ink.freeFace).indication(touch, androidx.compose.material3.ripple()).padding(horizontal = Spacing.m, vertical = Spacing.xs * squeeze),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(stringResource(R.string.calendar_free_span, res.span(minutesUp(row.start, row.end))), style = words.copy(fontWeight = FontWeight.Bold), color = ink.free, maxLines = 1)
            Text(stringResource(R.string.calendar_range, clock(row.start, zone), clock(row.end, zone)), style = words, color = ink.free, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f, fill = false).wholeOrNothing())
        }
    }
}

/** 「今」のカードの大きさ（はじめの形に対して。大きすぎた。マスター指摘 2026-12-24）と、中の小さい文字（読める大きさは残す）。 */
private const val NOW_SIZE = 0.8f
private const val NOW_SMALL = 0.88f

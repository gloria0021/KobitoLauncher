package jp.miyavi.android.kobitolauncher.feature.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarDay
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
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.cookie
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * タイムライン。1 日を 1 本の線で結び、通った所は予定の色、今いる所はクッキー形の印（形は Zen カレンダー）。
 * [reveal] は面の出ている割合。線は指で引いた分だけ今の時刻まで伸び、通り過ぎた所から予定が現れる（毎フレーム描く所で読む）。
 * [line] は線の伸び具合。引き出した割合のほか、上下のスワイプで入ってくる割合にも付く。
 * [now] は今の分（ばねで動く。[minuteOf]）。
 */
@Composable
internal fun TimelineView(
    day: CalendarDay, view: CalendarView, at: Instant, today: LocalDate, now: Animatable<Float, *>,
    reveal: () -> Float, line: () -> Float, side: Float, pulse: CalendarPulse, ink: CalendarInk, textScale: Float, scroll: ScrollState, modifier: Modifier = Modifier,
) {
    val agenda = day.agenda
    val zone = agenda.zone
    val model = remember(day, view.startHour, view.endHour, at) { TimelineBuilder.build(agenda, at, view.startHour..view.endHour).copy(nextCount = day.nextCount) }
    val rows = remember(model) { model.day() }
    val hidden = remember(rows) { sameStartAsPrevious(rows) }
    val type = MaterialTheme.typography
    val title = type.titleMedium.sized(textScale).copy(fontWeight = FontWeight.Medium, shadow = ink.halo)
    val sub = type.bodySmall.sized(textScale).copy(shadow = ink.halo)
    val label = type.labelLarge.sized(textScale)
    val clockStyle = type.labelMedium.sized(textScale).copy(shadow = ink.halo)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val timeW = remember(clockStyle, density) { measurer.measure("00:00", clockStyle.copy(fontWeight = FontWeight.Bold)).size.width.toFloat() }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val whole = maxHeight
        val lay = remember(rows, constraints.maxHeight, title, sub, label, density) {
            with(density) {
                RowPlan(
                    rows, model.let { m -> TimelineStretch.minutes(m, rows) }, rows.map { minuteOf(it.start, agenda.date, zone) },
                    height = constraints.maxHeight - (CalendarDimens.sun + CalendarDimens.moon).toPx(),
                    top = CalendarDimens.sun.toPx() * 0.92f,
                    titleH = title.lineHeight.toPx(), subH = sub.lineHeight.toPx(), pillH = label.lineHeight.toPx() + 10.dp.toPx(), gap = Spacing.m.toPx(),
                )
            }
        }
        val railX = with(density) { Spacing.l.toPx() + timeW + CalendarDimens.railGap.toPx() }
        val textX = with(density) { (railX + CalendarDimens.textGap.toPx()).toDp() }
        val timeAt = with(density) { Spacing.l.toPx() }
        val past = today.isAfter(agenda.date)
        val live = today == agenda.date
        val first = lay.y.first()
        val last = lay.y.last()
        // 今の位置（別の日は、過ぎた日なら下の端、先の日なら上の端）
        fun nowY(): Float = if (live) lay.yOf(now.value) else if (past) last else first
        fun reach(part: Float): Float = lerp(first, nowY(), smooth(0f, LINE_ARRIVES, part))
        fun tip(): Float = reach(line())
        val inDay = live && now.value > lay.minutes.first() && now.value < lay.minutes.last()
        val colors = MaterialTheme.colorScheme
        val total = with(density) { (lay.total + (CalendarDimens.sun + CalendarDimens.moon).toPx()).toDp() }
        Box(Modifier.fillMaxSize().verticalScroll(scroll, overscrollEffect = null)) {
            Box(
                Modifier.fillMaxWidth().height(if (lay.scrolls) total else whole).drawWithCache {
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
                            val a = ((lay.y[i] - from) / span).coerceIn(0.05f, 1f)
                            add(a to ink.accent(e.color))
                            add(((lerp(lay.y[i], lay.y.getOrElse(i + 1) { end }, 0.9f) - from) / span).coerceIn(a, 1f) to ink.lift(e.color))
                        }
                        add(1f to CalendarSky.moonLight)
                    }.sortedBy { it.first }
                    val doneBrush = Brush.verticalGradient(*stops.toTypedArray(), startY = from, endY = end)
                    val path = Path()
                    onDrawBehind {
                        val r = reveal()
                        if (r <= 0f) return@onDrawBehind
                        val cut = tip().coerceIn(from, end.coerceAtLeast(from))
                        val wide = CalendarDimens.railDone.toPx()
                        drawLine(aheadBrush, Offset(railX, from), Offset(railX, end), CalendarDimens.railAhead.toPx(), StrokeCap.Round, alpha = smooth(0.35f, 0.9f, r))
                        if (cut > from + 1f) drawLine(doneBrush, Offset(railX, from), Offset(railX, cut), wide, StrokeCap.Round)
                        val c = pulse.light.value
                        if (c < 1f && cut > from + 1f) {
                            // 光は線の始まりから今へ。後ろに尾を引く
                            val y = lerp(from, cut, c)
                            val tail = maxOf(from, y - LIGHT_TAIL.toPx())
                            val a = sin(c.coerceIn(0f, 1f) * Math.PI.toFloat())
                            if (y > tail + 1f) drawLine(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White), tail, y), Offset(railX, tail), Offset(railX, y), wide, StrokeCap.Round, alpha = a)
                            halo(Offset(railX, y), 28.dp.toPx(), Color.White, a * 0.6f)
                        }
                        sun(Offset(railX, first), CalendarDimens.sun.toPx(), smooth(0f, 0.5f, r), warm = (rows.firstOrNull() as? TimelineRow.Bound)?.morning == true)
                        if (inDay) {
                            val s = smooth(0.5f, 0.95f, r)
                            val g = pulse.glow.value
                            val p = Offset(railX, cut)
                            halo(p, (26f + 20f * g.coerceIn(0f, 1.5f)).dp.toPx(), ink.now, (0.25f + 0.6f * g.coerceIn(0f, 1f)) * s)
                            cookie(path, p, CalendarDimens.cookie.toPx() * s * (1f + 0.22f * g), pulse.spin.value, ink.now)
                            drawCircle(if (ink.night) Color.Black.copy(alpha = 0.75f) else Color.White, 3.5.dp.toPx() * s, p)
                        }
                    }
                },
            ) {
                rows.forEachIndexed { i, row ->
                    key(row.start, row.slice?.instance?.eventId, row::class) {
                        val y = lay.y[i]
                        val far = (y - first) / (last - first).coerceAtLeast(1f)
                        val passed by rememberUpdatedState(!live && past || live && now.targetValue >= lay.minutes[i])
                        // 線が通り過ぎたら現れる。これからの予定は、線が今に着くころ上から順に
                        val shown by remember(y, far) { derivedStateOf { reveal().let { r -> if (passed && i < rows.lastIndex) r > 0.04f && reach(r) >= minOf(y, nowY()) - 2f else r > 0.4f + 0.5f * far } } }
                        val rise by animateFloatAsState(if (shown) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "timelineRow")
                        val scale = lay.scale[i]
                        val f = lay.font(scale)
                        if (i !in hidden && row !is TimelineRow.Free) Text(
                            clock(row.start, zone), style = clockStyle.sized(f), color = ink.sub, maxLines = 1,
                            modifier = Modifier.offset { IntOffset(timeAt.roundToInt(), (y - clockStyle.lineHeight.toPx() * f / 2f).roundToInt()) }.graphicsLayer {
                                // 今の時刻と並ぶ間は、今に場所を譲る
                                alpha = rise.coerceIn(0f, 1f) * if (inDay) smooth(0.85f, 1.3f, abs(nowY() - y) / clockStyle.lineHeight.toPx()) else 1f
                            }.clearAndSetSemantics { },
                        )
                        val enter = Modifier.graphicsLayer { alpha = rise.coerceIn(0f, 1f); translationX = (1f - rise) * -34.dp.toPx() * side }
                        when (row) {
                            is TimelineRow.Bound -> BoundPill(row, live, label, Modifier.padding(start = textX, end = Spacing.l).offset { IntOffset(0, (y - lay.pillH / 2f).roundToInt()) }.then(enter), ink, end = i == rows.lastIndex, railX = railX - with(density) { textX.toPx() }, rise = { rise })
                            is TimelineRow.Free -> FreePill(row, at, label.sized(f), Modifier.padding(start = textX, end = Spacing.l).offset { IntOffset(0, (lay.freeCenter(i) - lay.pillH * f / 2f).roundToInt()) }.then(enter))
                            else -> EventRow(row, at, zone, title.sized(f), sub.sized(f), lay.showsSub(scale), ink, live, passed, railX, y, textX, enter, colors.primary) { rise }
                        }
                    }
                }
                if (inDay) Text(
                    clock(at, zone), style = clockStyle.copy(fontWeight = FontWeight.Bold), color = ink.now, maxLines = 1,
                    modifier = Modifier.offset { IntOffset(timeAt.roundToInt(), (tip() - clockStyle.lineHeight.toPx() / 2f).roundToInt()) }.graphicsLayer { alpha = smooth(0.5f, 0.95f, reveal()) },
                )
            }
        }
    }
}

/** 行の高さと位置（px）。余れば時間に比例して伸ばし、足りなければ今の行を正面にしたダイヤルのように縮める。それでも入らなければ送る。 */
internal class RowPlan(rows: List<TimelineRow>, spans: List<Long>, val minutes: List<Float>, height: Float, top: Float, private val titleH: Float, private val subH: Float, val pillH: Float, gap: Float) {
    private val kinds = rows.map { it is TimelineRow.Free }
    private val bounds = rows.map { it is TimelineRow.Bound }
    private val base = rows.mapIndexed { i, r ->
        when (r) {
            is TimelineRow.Bound -> if (i == rows.lastIndex) 0f else pillH + if (rows.getOrNull(i + 1) is TimelineRow.Free) 0f else gap
            is TimelineRow.Free -> pillH + gap
            else -> titleH + subH + gap
        }
    }
    private val dial = TimelineDial.scales(base, TimelineDial.focusIndex(rows), height) { i, s -> heightAt(i, s) }
    val scale: List<Float> = dial ?: List(rows.size) { 1f }
    private val heights: List<Float> = if (dial != null) base.indices.map { heightAt(it, scale[it]) } else TimelineStretch.extras(base, spans, height).mapIndexed { i, x -> base[i] + x }
    val total = heights.sum()
    val scrolls = total > height + 1f
    /** 点（予定は題の真ん中）の高さ。 */
    val y: List<Float> = heights.runningFold(top) { a, h -> a + h }.dropLast(1)

    /** 文字の倍率。奥へ回っても、読める大きさより小さくしない。 */
    fun font(s: Float) = 0.62f + 0.38f * s
    fun showsSub(s: Float) = s >= SUB_LEAST
    private fun heightAt(i: Int, s: Float) = if (bounds[i]) base[i] else (if (base[i] > 0f && !kinds[i] && !showsSub(s)) base[i] - subH else base[i]) * font(s) * (0.7f + 0.3f * s)

    /** 時刻（分）の、線の上の高さ。行と行の間は時間で結ぶ。同じ時刻の行が続くときは、その最初の行から次の時刻へ。 */
    fun yOf(minute: Float): Float {
        if (minute <= minutes.first()) return y.first()
        for (i in 0 until y.lastIndex) if (minute < minutes[i + 1] && minutes[i + 1] > minutes[i]) {
            val from = y[minutes.indexOf(minutes[i])]
            return lerp(from, y[i + 1], ((minute - minutes[i]) / (minutes[i + 1] - minutes[i])).coerceIn(0f, 1f))
        }
        return y.last()
    }

    /** 空きの札は、前の文字の下と次の文字の上の真ん中。 */
    fun freeCenter(i: Int): Float {
        val above = y[i - 1] + if (bounds[i - 1]) pillH / 2f else titleH * font(scale[i - 1]) / 2f + if (showsSub(scale[i - 1])) subH * font(scale[i - 1]) else 0f
        val below = y[i + 1] - if (bounds[i + 1]) pillH / 2f else titleH * font(scale[i + 1]) / 2f
        return (above + below) / 2f
    }

    private companion object { const val SUB_LEAST = 0.62f }
}

/** 予定の 1 行と、線の上の点。始まった瞬間に点がふくらみ、輪が 1 つ広がる。 */
@Composable
private fun EventRow(
    row: TimelineRow, at: Instant, zone: java.time.ZoneId, title: TextStyle, sub: TextStyle, showSub: Boolean, ink: CalendarInk, live: Boolean, passed: Boolean,
    railX: Float, y: Float, textX: androidx.compose.ui.unit.Dp, enter: Modifier, focus: Color, rise: () -> Float,
) {
    val context = LocalContext.current
    val res = LocalResources.current
    val slice = row.slice ?: return
    val e = slice.instance
    val pop by animateFloatAsState(if (passed) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "timelineDot")
    val accent = ink.accent(e.color)
    val open = e.response == Response.NeedsAction
    Box(Modifier.offset { IntOffset(railX.roundToInt(), y.roundToInt()) }.drawBehind {
        val s = rise().coerceAtLeast(0f)
        val r = CalendarDimens.dot.toPx() * (1f + 0.25f * pop) * s
        // まとめた予定は、ほかのカレンダーの色の点を右下に覗かせる
        e.others.take(2).forEachIndexed { k, o -> drawCircle(ink.accent(o.color), r, Offset(4.dp.toPx(), 4.dp.toPx()) * (k + 1f)) }
        if (open) drawCircle(accent, r, Offset.Zero, style = Stroke(2.dp.toPx())) else drawCircle(accent, r, Offset.Zero)
        if (pop > 0.02f && pop < 0.98f && live) drawCircle(ink.lift(e.color), CalendarDimens.dot.toPx() + 18.dp.toPx() * pop, Offset.Zero, alpha = (1f - pop).coerceIn(0f, 1f), style = Stroke(2.dp.toPx()))
    })
    val ongoing = live && slice.visibleStart <= at && at < slice.visibleEnd
    val range = clock(slice.visibleStart, zone) to clock(slice.visibleEnd, zone)
    val note = when {
        ongoing -> stringResource(R.string.calendar_sub_ongoing, range.first, range.second, res.span(minutesUp(at, slice.visibleEnd)))
        row is TimelineRow.Focus -> stringResource(R.string.calendar_sub_next, range.first, range.second, res.span(row.minutes))
        else -> stringResource(R.string.calendar_sub, range.first, range.second, res.span(minutesUp(slice.visibleStart, slice.visibleEnd)))
    }
    Column(
        Modifier.padding(start = textX - Spacing.s, end = Spacing.l).offset { IntOffset(0, (y - title.lineHeight.toPx() / 2f).roundToInt()) }.then(enter)
            .clip(MaterialTheme.shapes.small).clickable { CalendarApp.event(context, e.eventId, e.begin, e.end) }.padding(horizontal = Spacing.s),
    ) {
        Text(res.eventTitle(e.title), style = title, color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showSub) Text(note, style = if (ongoing) sub.copy(fontWeight = FontWeight.Bold) else sub, color = if (ongoing || row is TimelineRow.Focus) ink.now else ink.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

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
        androidx.compose.foundation.layout.Row(
            Modifier.clip(CircleShape).background(if (sky != null) Brush.horizontalGradient(sky) else Brush.horizontalGradient(listOf(colors.secondaryContainer, colors.secondaryContainer))).padding(horizontal = Spacing.m, vertical = 5.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.s),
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

/** 空き。押すと、その時間を入れて予定を作れる。 */
@Composable
private fun FreePill(row: TimelineRow.Free, at: Instant, style: TextStyle, modifier: Modifier) {
    val context = LocalContext.current
    val res = LocalResources.current
    val colors = MaterialTheme.colorScheme
    val text = if (row.current) stringResource(R.string.calendar_free_now, res.span(minutesUp(at, row.end))) else stringResource(R.string.calendar_free, res.span(minutesUp(row.start, row.end)))
    Text(
        text, style = style.copy(fontWeight = if (row.current) FontWeight.Bold else FontWeight.Normal), color = if (row.current) colors.onTertiaryContainer else colors.tertiary, maxLines = 1,
        modifier = modifier.clip(MaterialTheme.shapes.small).background(if (row.current) colors.tertiaryContainer else colors.surfaceContainerHighest)
            .clickable { CalendarApp.create(context, row.start, row.end, at) }.padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** 線を走る光の尾の長さ。 */
private val LIGHT_TAIL = 110.dp

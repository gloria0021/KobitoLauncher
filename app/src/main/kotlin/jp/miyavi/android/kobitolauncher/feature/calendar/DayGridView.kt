package jp.miyavi.android.kobitolauncher.feature.calendar

import jp.miyavi.android.kobitolauncher.core.calendar.EmptyMood
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.BlockPlacement
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarDay
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarLabels
import jp.miyavi.android.kobitolauncher.core.calendar.DayBlock
import jp.miyavi.android.kobitolauncher.core.calendar.DayViewBuilder
import jp.miyavi.android.kobitolauncher.core.calendar.OwnerSpot
import jp.miyavi.android.kobitolauncher.core.calendar.Response
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarInk
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.cookie
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
import jp.miyavi.android.kobitolauncher.feature.feed.ridesIn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 日ビュー。時刻の目盛りに予定の帯を置き、今の線を引く（置き方は Zen カレンダーの [DayViewBuilder]）。
 * 今の線は範囲の始まりから今の時刻まで下り、通り過ぎた帯から下へ伸びて現れ、着くと弦のようにしなって落ち着く（マスター指定 2026-12-24）。進行中の予定は浮き、題は線をよける。
 * 面を出し入れする間は、時刻・罫線・帯が、フィードの記事と同じように高さごとに横から入る（[pane]。[ridesIn]）。
 * [line] は線の下り具合（面が開いた後と、上下のスワイプで入ってくるとき）。[reveal] は日を送ったときに、上から並び直す割合。
 */
@Composable
internal fun DayGridView(
    day: CalendarDay, view: CalendarView, at: Instant, today: LocalDate, now: Animatable<Float, *>,
    reveal: () -> Float, line: () -> Float, pane: SidePanel, side: Float, pulse: CalendarPulse, ink: CalendarInk, textScale: Float, corner: Dp, edge: Color, modifier: Modifier = Modifier,
) {
    val agenda = day.agenda
    val zone = agenda.zone
    val model = remember(day, view.startHour, view.endHour, at) { DayViewBuilder.build(agenda, view.startHour, view.endHour, at) }
    val type = MaterialTheme.typography
    val hour = type.labelMedium.sized(textScale).copy(shadow = ink.halo)
    val title = type.titleSmall.sized(textScale)
    val meta = type.labelMedium.sized(textScale).copy(fontWeight = FontWeight.Normal)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelW = remember(hour, density) { with(density) { measurer.measure("00:00", hour.copy(fontWeight = FontWeight.Bold)).size.width.toDp() } } + Spacing.s
    Column(modifier.fillMaxSize().padding(start = Spacing.s, end = Spacing.l)) {
        if (model.beforeCount > 0) Text(stringResource(R.string.calendar_before, model.beforeCount), style = hour, color = ink.sub, modifier = Modifier.ridesIn(pane, side).padding(start = labelW + Spacing.s).graphicsLayer { alpha = reveal() })
        BoxWithConstraints(Modifier.weight(1f)) {
            val labelH = with(density) { lineOf(hour).toDp() }
            val hours = view.endHour - view.startHour
            val hourH = (maxHeight - labelH) / hours
            // 文字が詰まる高さなら、入るまで刻みを広げる
            val step = listOf(1, 2, 3, 4, 6).firstOrNull { it >= view.gridHours && hourH * it >= labelH * 1.8f } ?: 6
            val left = labelW + Spacing.s
            val gridW = maxWidth - left - CalendarDimens.blockInset
            val top = labelH / 2
            val live = today == agenda.date
            val startMin = view.startHour * 60f
            val inRange = live && model.nowFraction != null
            fun yOf(minute: Float, unit: Float) = (minute - startMin) / 60f * unit
            val hourPx = with(density) { hourH.toPx() }
            val topPx = with(density) { top.toPx() }
            fun lineY(): Float = topPx + yOf(now.value, hourPx) * smooth(0f, LINE_ARRIVES, line())
            // 罫線は左から引かれる
            val grid = ink.text.copy(alpha = 0.16f)
            val root = remember { FloatArray(1) }
            val shift: (Float) -> Float = { y -> pane.stage.feedShift(root[0] + y) * side }
            Box(Modifier.fillMaxSize().onPlaced { root[0] = it.positionInRoot().y }.drawBehind {
                val r = reveal()
                var h = view.startHour
                while (h <= view.endHour) {
                    val e = smooth(0.1f + 0.4f * (h - view.startHour) / hours, 0.55f + 0.4f * (h - view.startHour) / hours, r)
                    val y = top.toPx() + (h - view.startHour) * hourPx
                    if (e > 0f) drawLine(grid, Offset(left.toPx() + shift(y), y), Offset(lerp(left.toPx(), size.width, e) + shift(y), y), 1.dp.toPx())
                    h += step
                }
            })
            for (h in view.startHour..view.endHour step step) Text(
                "$h:00", style = hour, color = ink.sub, maxLines = 1,
                modifier = Modifier.offset { IntOffset(Spacing.s.roundToPx(), ((h - view.startHour) * hourPx).roundToInt()) }.ridesIn(pane, side).graphicsLayer {
                    val near = if (inRange) smooth(0.8f, 1.3f, abs(lineY() - topPx - (h - view.startHour) * hourPx) / lineOf(hour)) else 1f
                    alpha = lerp(1f, near, smooth(0f, 0.3f, line())) * smooth(0.1f + 0.4f * (h - view.startHour) / hours, 0.55f + 0.4f * (h - view.startHour) / hours, reveal())
                }.clearAndSetSemantics { },
            )
            val twoLines = with(density) { (lineOf(title).toDp() + lineOf(meta).toDp()) } + Spacing.s
            val places = remember(model.blocks, twoLines, hourH) { DayViewBuilder.layout(model.blocks, twoLines / (hourH / 60)) }
            val seen = remember(model.blocks, places) { DayViewBuilder.visibleMinutes(model.blocks, places) }
            val covers = remember(model.blocks, places) { model.blocks.indices.map { OwnerSpot.covers(model.blocks, places, it) } }
            val leastH = with(density) { lineOf(title).toDp() } + Spacing.xs
            // 過ぎた・進行中の予定は、下りてきた線が始まりを通ったら。これからの予定は、線が今に着くころ上から順に
            fun appears(start: Int): Boolean {
                val r = reveal()
                val far = start / model.totalMinutes.toFloat()
                val minute = now.targetValue - startMin
                return if (!inRange) r > 0.16f + 0.5f * far else if (start <= minute) r > 0.04f && minute * smooth(0f, LINE_ARRIVES, r) >= start - 1f else r > 0.4f + 0.5f * far
            }
            model.blocks.forEachIndexed { i, b ->
                key(b.slice.instance.eventId, b.startMinute) {
                    Block(
                        b, places[i], seen[i], covers[i], measurer, hourH, leastH, maxHeight - top, gridW, zone, at, live, now = { lineY() - topPx }, inRange, line, appears = { appears(b.startMinute) }, ink, title, meta, corner, edge,
                        CalendarLabels.owners(day.names, b.slice.instance.calendarIds, stringResource(R.string.calendar_owners_all)),
                        Modifier.offset(left + CalendarDimens.blockInset + gridW * places[i].left, top + hourH * (b.startMinute / 60f)).ridesIn(pane, side),
                    )
                }
            }
            EmptyMood.of(agenda, at, today, view.endHour)?.let { mood ->
                val h = constraints.maxHeight.toFloat()
                if (inRange) EmptyOnLine(mood, agenda.date.dayOfMonth, { lineY() }, line, shift, pane, side, pulse, ink, hour, left)
                else with(density) { EmptyStanding(mood, agenda.date.dayOfMonth, Offset(left.toPx() + (constraints.maxWidth - left.toPx()) / 2f, h * 0.5f), h * 0.5f + Spacing.m.toPx(), h * 0.4f, reveal, shift, pane, side, pulse, ink, hour, left) }
            }
            if (inRange) NowLine(at, zone, { lineY() }, line, shift, pane, side, pulse, ink, hour, left, top)
        }
        if (model.afterCount > 0) Text(stringResource(R.string.calendar_after, model.afterCount), style = hour, color = ink.sub, modifier = Modifier.ridesIn(pane, side).padding(start = labelW + Spacing.s).graphicsLayer { alpha = reveal() })
    }
}

@Composable
private fun Block(
    b: DayBlock, place: BlockPlacement, visible: Int?, covers: List<OwnerSpot.Area>, measurer: TextMeasurer, hourH: Dp, leastH: Dp, room: Dp, gridW: Dp, zone: ZoneId, at: Instant, live: Boolean, now: () -> Float, inRange: Boolean,
    line: () -> Float, appears: () -> Boolean, ink: CalendarInk, title: TextStyle, meta: TextStyle, corner: Dp, edge: Color, owner: String?, modifier: Modifier,
) {
    val context = LocalContext.current
    val res = LocalResources.current
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val e = b.slice.instance
    val tone = ink.tone(e.color)
    val open = e.response == Response.NeedsAction
    val minuteH = hourH / 60
    val h = maxOf(minuteH * (b.endMinute - b.startMinute) - CalendarDimens.blockGap, leastH).coerceAtMost((room - minuteH * b.startMinute).coerceAtLeast(leastH))
    val w = (gridW * (place.right - place.left) - if (place.right < 0.999f) CalendarDimens.blockGap else 0.dp).coerceAtLeast(0.dp)
    val ongoing = live && inRange && b.slice.visibleStart <= at && at < b.slice.visibleEnd
    val rises by rememberUpdatedState(appears)
    val shown by remember { derivedStateOf { rises() } }
    // 始まりの時刻から下へ伸びる
    val grow by animateFloatAsState(if (shown) 1f else 0f, motion.defaultSpatialSpec(), label = "dayBlock")
    val lift by animateFloatAsState(if (ongoing) 1f else 0f, motion.defaultSpatialSpec(), label = "dayBlockLift")
    val shape = RoundedCornerShape(corner)
    val stack = e.others.take(2)
    val stackPad = CalendarDimens.mergeStep * stack.size
    val name = res.eventTitle(e.title)
    val range = stringResource(R.string.calendar_range, clock(b.slice.visibleStart, zone), clock(b.slice.visibleEnd, zone))
    val left = if (ongoing) stringResource(R.string.calendar_left, res.span(minutesUp(at, b.slice.visibleEnd))) else null
    Box(
        // 進行中の予定は手前に浮かせる。ただし、上に別の予定が重なっていれば浮かせない（その予定を丸ごと隠した。マスター指摘 2026-12-25）
        modifier.zIndex(if (ongoing && covers.isEmpty()) 1f else 0f).size(w, h).graphicsLayer {
            transformOrigin = TransformOrigin(0.5f, 0f)
            scaleY = grow.coerceAtLeast(0f) * (1f + LIFT * lift)
            scaleX = 1f + LIFT * lift
            alpha = (grow * 1.6f).coerceIn(0f, 1f)
        }.then(if (lift > 0.02f && !open) Modifier.shadow(6.dp * lift.coerceIn(0f, 1f), shape) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = "$name、${left ?: range}"; onClick { CalendarApp.event(context, e.eventId, e.begin, e.end); true } },
    ) {
        // まとめた予定は、ほかのカレンダーの色の面を右下へずらして重ねる
        for (k in stack.indices.reversed()) {
            val shift = CalendarDimens.mergeStep * (k + 1)
            Box(Modifier.fillMaxSize().padding(start = shift, top = shift, end = stackPad - shift, bottom = stackPad - shift).background(Color(ink.tone(stack[k].color).container), shape))
        }
        val line = with(density) { lineOf(title).toDp() }
        val metaLine = with(density) { lineOf(meta).toDp() }
        val inner = (visible?.let { minuteH * it - CalendarDimens.blockGap } ?: h).coerceIn(leastH.coerceAtMost(h), h) - stackPad
        val padX = if (w < MIN_META) Spacing.xs else CalendarDimens.blockPad
        val titleStyle = title.copy(fontWeight = FontWeight.SemiBold)
        val metaStyle = if (ongoing) meta.copy(fontWeight = FontWeight.Bold) else meta
        val ownerStyle = meta.copy(lineHeight = 1.2.em)
        // 詰めたときの題 1 行の高さ。字体ごとに違うので、実際に測る
        val tightStyle = titleStyle.copy(lineHeight = 1.2.em)
        val tightLine = remember(name, tightStyle, density) { with(density) { measurer.measure(name, tightStyle, maxLines = 1, softWrap = false).size.height.toDp() } }
        val leastLine = tightLine * FIT_LEAST
        // 名前を置く場所。題・時刻・上に重なる予定のどれとも重ならない所を探す
        val ownerSize = remember(owner, ownerStyle, padX, density) { owner?.let { with(density) { measurer.measure(it, ownerStyle, maxLines = 1, softWrap = false).size.let { t -> t.width.toDp() + padX * 2 to t.height.toDp() + Spacing.xs } } } }
        val inside = w - stackPad; val bottom = h - stackPad
        val ownerW = ownerSize?.first?.coerceAtMost(inside) ?: 0.dp
        val ownerH = ownerSize?.second ?: 0.dp
        val over = covers.map { OwnerSpot.Area((gridW * it.left).value, (minuteH * it.top).value, (gridW * it.right).value, (minuteH * it.bottom).value) }
        fun spot(taken: List<OwnerSpot.Area>) = if (owner == null) null else OwnerSpot.find(inside.value, bottom.value, ownerW.value, ownerH.value, over + taken)
        val roomForMeta = inner >= line + metaLine + Spacing.xs && w > MIN_META
        // 今の線が題や時刻に重なる間は、文字がよける。[room] は文字に使える高さ
        val lineAt = if (ongoing) (minuteH.value * (minuteOf(at, b.slice.visibleStart.atZone(zone).toLocalDate(), zone) - minuteOf(b.slice.visibleStart, b.slice.visibleStart.atZone(zone).toLocalDate(), zone))).dp else null
        fun under(room: Dp, need: Dp) = lineAt != null && lineAt < line + Spacing.xs && room - lineAt >= need + Spacing.xs
        fun split(room: Dp) = lineAt != null && lineAt >= line - Spacing.xxs && lineAt < line + metaLine + Spacing.xs && room - lineAt >= metaLine + Spacing.xxs
        val fullUnder = under(inner, line + if (roomForMeta) metaLine else 0.dp)
        val fullSplit = !fullUnder && roomForMeta && split(inner)
        val down = if (fullUnder) lineAt!! + 3.dp else 0.dp
        val downMeta = if (fullSplit) lineAt!! + 2.dp - line else 0.dp
        val normal = remember(name, left ?: range, over, inner, inside, bottom, ownerW, ownerH, roomForMeta, titleStyle, metaStyle, down, downMeta) {
            with(density) {
                val textW = (w - padX * 2).roundToPx().coerceAtLeast(1)
                val lines = ((inner - (if (roomForMeta) metaLine else 0.dp) - down - Spacing.xs) / line).toInt().coerceIn(1, 4)
                val t = measurer.measure(name, titleStyle, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = textW))
                val titleEnd = down + Spacing.xxs + line * t.lineCount
                val metaW = if (roomForMeta) measurer.measure(left ?: range, metaStyle, maxLines = 1, softWrap = false).size.width.toDp() + padX * 2 else 0.dp
                spot(listOfNotNull(
                    OwnerSpot.Area(0f, 0f, (t.size.width.toDp() + padX * 2).value, titleEnd.value),
                    if (roomForMeta) OwnerSpot.Area(0f, (titleEnd + downMeta).value, metaW.value, (titleEnd + downMeta + metaLine).value) else null,
                ))
            }
        }
        // 入らなければ、時刻をやめて題を詰める（いつの予定かは、帯の位置で分かる）
        // 下げる 3dp と上下の余白 2dp ずつを引いても、いちばん低い 1 行が入るときだけよける
        val tightUnder = under(inner - ownerH, leastLine + 3.dp)
        // 名前を入れると題が今の線をよけられなくなるなら、題を先にする（名前は出さない）
        val tight = normal == null && owner != null && inner - ownerH >= leastLine + Spacing.xxs * 2 && (tightUnder || !fullUnder)
        val titleRoom = if (tight) inner - ownerH else inner
        val ownerAt = normal ?: if (tight) spot(listOf(OwnerSpot.Area(0f, 0f, inside.value, titleRoom.value))) else null
        val showMeta = roomForMeta && !(tight && ownerAt != null)
        // 詰めたときは、名前の分を引いた高さの中だけでよける
        val packed = tight && ownerAt != null
        val under = if (packed) tightUnder else fullUnder
        // 自動の縮小は、1 行に収まる題の高さを見ない（字の下が切れた）。使える高さから上限を決める
        val titleMost = if (packed) title.fontSize * ((titleRoom - (if (under) lineAt!! + 3.dp else 0.dp) - Spacing.xxs * 2) / tightLine).coerceIn(FIT_LEAST, 1f) else title.fontSize
        val split = !packed && fullSplit
        val slide by animateFloatAsState(if (under) lineAt!!.value + 3f else 0f, motion.defaultSpatialSpec(), label = "dayTitleDodge")
        val slideMeta by animateFloatAsState(if (split) lineAt!!.value + 2f - line.value else 0f, motion.defaultSpatialSpec(), label = "dayMetaDodge")
        val face = if (open) Modifier.background(edge.copy(alpha = 0.6f), shape).border(2.dp, Color(tone.accent), shape)
        else Modifier.background(Brush.verticalGradient(listOf(Color(tone.container), Color(tone.containerDeep))), shape)
        val text = if (open) ink.text else Color(tone.onContainer)
        Box(
            Modifier.fillMaxSize().padding(end = stackPad, bottom = stackPad)
                .then(if (place.overlay || stack.isNotEmpty()) Modifier.border(1.dp, edge, shape).padding(1.dp) else Modifier)
                .then(face).clip(shape)
                .drawWithContent {
                    // 進行中の予定は、線のすぐ上に光が残る
                    if (lift > 0.02f && !open) {
                        val y = now() - b.startMinute / 60f * hourH.toPx()
                        val glow = Color(tone.accent)
                        drawRect(Brush.verticalGradient(listOf(glow.copy(alpha = 0f), glow), y - GLOW.toPx(), y), Offset(0f, y - GLOW.toPx()), Size(size.width, GLOW.toPx()), alpha = 0.5f * lift.coerceIn(0f, 1f) * smooth(0.7f, 1f, line()))
                        drawRoundRect(glow, cornerRadius = CornerRadius(corner.toPx()), alpha = lift.coerceIn(0f, 1f), style = Stroke(3.dp.toPx()))
                    }
                    drawContent()
                }
                .clickable { CalendarApp.event(context, e.eventId, e.begin, e.end) }.clearAndSetSemantics { },
        ) {
            Column(Modifier.size(w, (if (ownerAt != null) titleRoom else inner).coerceAtLeast(1.dp)).padding(horizontal = padX, vertical = Spacing.xxs)) {
                Text(
                    name, color = text, style = if (packed) tightStyle else titleStyle, overflow = TextOverflow.Ellipsis,
                    maxLines = if (packed) ((titleRoom - slide.dp.coerceAtLeast(0.dp) - Spacing.xs) / leastLine).toInt().coerceIn(1, 4) else ((inner - (if (showMeta) metaLine else 0.dp) - slide.dp.coerceAtLeast(0.dp) - Spacing.xs) / line).toInt().coerceIn(1, 4),
                    autoSize = TextAutoSize.StepBased(minFontSize = title.fontSize * FIT_LEAST, maxFontSize = titleMost, stepSize = 0.5.sp),
                    // 詰めたときは、下げた残りの高さに合わせて字を縮める（絵だけ下げると、短い題が縮まず名前に重なった。レビュー 2026-12-25）
                    modifier = Modifier.weight(1f, fill = false).then(if (packed) Modifier.padding(top = slide.dp.coerceAtLeast(0.dp)) else Modifier.graphicsLayer { translationY = slide.dp.toPx() }),
                )
                if (showMeta) Text(left ?: range, color = text.copy(alpha = if (ongoing) 1f else 0.85f), style = metaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.graphicsLayer { translationY = (slide + slideMeta).dp.toPx() })
            }
            if (owner != null && ownerAt != null) Text(owner, color = Color(tone.label), style = ownerStyle, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.offset(ownerAt.first.dp, ownerAt.second.dp).width(ownerW).padding(horizontal = padX))
        }
    }
}

private const val LIFT = 0.015f
private const val FIT_LEAST = 0.72f
private val GLOW = 46.dp
/** これより細い帯は、時刻をやめて題だけにする。 */
private val MIN_META = 84.dp

/** 今の線。範囲の始まりで左から引かれ、[line] の分だけ今へ下りる。着いた・予定が始まった時に 1 回しなる。 */
@Composable
private fun NowLine(at: Instant, zone: ZoneId, y: () -> Float, line: () -> Float, shift: (Float) -> Float, pane: SidePanel, side: Float, pulse: CalendarPulse, ink: CalendarInk, style: TextStyle, left: Dp, top: Dp) {
    val path = remember { Path() }
    val petal = remember { Path() }
    Box(Modifier.zIndex(2f).fillMaxSize().drawBehind {
        val e = smooth(0f, 0.3f, line())
        if (e <= 0f) return@drawBehind
        val y0 = y()
        val x0 = left.toPx() + shift(y0)
        val x1 = size.width + shift(y0)
        val xe = lerp(x0, x1, e)
        val a = pulse.bend.value.dp.toPx()
        val c = pulse.ripple.value.dp.toPx()
        fun bent(u: Float) = y0 + a * sin(PI.toFloat() * u) + c * sin(2f * PI.toFloat() * u)
        path.rewind()
        for (i in 0..LINE_STEPS) {
            val u = i / LINE_STEPS.toFloat()
            if (i == 0) path.moveTo(x0, bent(0f)) else path.lineTo(lerp(x0, xe, u), bent(u))
        }
        val w = CalendarDimens.nowLine.toPx()
        // 予定の上を渡るので、下に柔らかい影を敷いて読めるようにする
        translateDown(1.5.dp.toPx()) { drawPath(path, Color.Black, alpha = 0.22f * e, style = Stroke(w * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        drawPath(path, Brush.horizontalGradient(listOf(ink.now, ink.nowLift), x0, x1), alpha = e, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // 光は、タイムラインと同じく時刻に沿って下りる
        val shine = if (ink.night) Color.White else ink.now
        comet(x0, top.toPx(), y0, CalendarDimens.railDone.toPx(), line(), shine, shine)
        val g = pulse.glow.value
        halo(Offset(x0, y0), (18f + 16f * g.coerceIn(0f, 1.5f)).dp.toPx(), ink.now, (0.3f + 0.5f * g.coerceIn(0f, 1f)) * e)
        cookie(petal, Offset(x0, y0), 8.5.dp.toPx() * e * (1f + 0.2f * g), pulse.spin.value, ink.now)
    }) {
        Text(
            clock(at, zone), style = style.copy(fontWeight = FontWeight.Bold, shadow = null), color = if (ink.night) Color.Black.copy(alpha = 0.85f) else Color.White, maxLines = 1,
            modifier = Modifier.offset { IntOffset(0, (y() - (lineOf(style) + 4.dp.toPx()) / 2f).roundToInt()) }.ridesIn(pane, side).graphicsLayer { alpha = smooth(0.5f, 0.95f, line()) }
                .background(ink.now, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.translateDown(by: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    drawContext.transform.translate(0f, by)
    block()
    drawContext.transform.translate(0f, -by)
}

private const val LINE_STEPS = 40

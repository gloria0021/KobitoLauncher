package jp.miyavi.android.kobitolauncher.feature.home

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarDay
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberCalendarInk
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.feature.calendar.CalendarApp
import jp.miyavi.android.kobitolauncher.feature.calendar.CalendarPulse
import jp.miyavi.android.kobitolauncher.feature.calendar.clock
import jp.miyavi.android.kobitolauncher.feature.calendar.eventTitle
import jp.miyavi.android.kobitolauncher.feature.calendar.minutesUp
import jp.miyavi.android.kobitolauncher.feature.calendar.span
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 折り目が横で、半分開いて置いてある（卓上の形）ときの、折り目の範囲（窓の座標）。そうでなければ null。広い画面（[wide]）で、ホームが見えている間だけ見る。 */
@Composable
internal fun rememberTabletopFold(wide: Boolean): Rect? {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val fold by produceState<Rect?>(null, context, owner, wide) {
        if (wide) owner.repeatOnLifecycle(Lifecycle.State.STARTED) { context.launcherApp.tabletopFold(context).collect { value = it } } else value = null
    }
    return fold.takeIf { wide }
}

/**
 * 卓上の形のホーム（specs/005-foldable）。折り目の上は離れて見る時計と今の予定、下はさわる物だけ。
 * ホームの配置は変えず、ウィジェットのほかのアイコンとフォルダを、ページの順に並べて見せる。[item] は 1 マス、[dock] はドック。
 */
@Composable
internal fun Tabletop(
    fold: Rect, layout: HomeLayout, settings: LauncherSettings, calendar: Boolean, shown: () -> Float,
    /** 下の物の上に、フォルダ・アプリ一覧が重なっている割合。その分だけ薄れる。 */
    covered: () -> Float,
    onSearch: () -> Unit, item: @Composable (HomeItem, Dp, Dp) -> Unit, dock: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Column(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown() }
            // 下のホームへ指を渡さない
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        Glance(settings, calendar, shown, Modifier.fillMaxWidth().height(with(density) { fold.top.toDp() }))
        Column(Modifier.fillMaxWidth().padding(top = with(density) { fold.height.toDp() }).weight(1f).graphicsLayer { alpha = 1f - covered().coerceIn(0f, 1f) }.navigationBarsPadding().padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val cols = (maxWidth / CELL).toInt().coerceAtLeast(4)
                val rows = (maxHeight / CELL).toInt().coerceIn(1, 3)
                val items = remember(layout, cols, rows) {
                    layout.pages.flatMap { p -> p.items.filter { it is LeafItem || it is FolderItem }.sortedWith(compareBy({ it.cell.y }, { it.cell.x })) }.take(cols * rows)
                        .map { if (it is FolderItem && it.large) it.copy(large = false) else it }
                }
                val w = maxWidth / cols
                val h = maxHeight / rows
                Column { items.chunked(cols).forEach { line -> Row { line.forEach { i -> androidx.compose.runtime.key(i.id) { Box(Modifier.size(w, h)) { item(i, w, h) } } } } } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(R.drawable.ic_huge_search, stringResource(R.string.search_cd), onSearch)
                Box(Modifier.widthIn(max = DOCK).weight(1f, fill = false)) { dock() }
                val context = LocalContext.current
                if (calendar) RoundButton(R.drawable.ic_huge_calendar, stringResource(R.string.section_calendar)) { CalendarApp.day(context, context.launcherApp.calendarClock()) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RoundButton(icon: Int, name: String, onClick: () -> Unit) {
    val spec = menuSpec().copy(source = jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource.WallpaperOnly)
    val band = rememberGlassBand()
    val shape = MaterialTheme.shapes.extraLarge as androidx.compose.foundation.shape.RoundedCornerShape
    Box(Modifier.size(BUTTON).glassPanel(spec, shape, band).clip(shape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        GlassInk(spec, band) { Icon(painterResource(icon), contentDescription = name, modifier = Modifier.size(26.dp)) }
    }
}

/** 折り目の上: 時刻と日付、今の予定（無ければ次の予定）。壁紙の上に直接載せる。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Glance(settings: LauncherSettings, calendar: Boolean, shown: () -> Float, modifier: Modifier) {
    val context = LocalContext.current
    val app = context.launcherApp
    val owner = LocalLifecycleOwner.current
    val zone = ZoneId.systemDefault()
    var now by remember { mutableStateOf(app.calendarClock()) }
    var day by remember { mutableStateOf<CalendarDay?>(null) }
    // ホームが前にある間だけ、分ごとに進める（憲章 V）
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { now = app.calendarClock(); delay(MINUTE - now.toEpochMilli() % MINUTE) }
        }
    }
    val today = now.atZone(zone).toLocalDate()
    LaunchedEffect(owner, calendar, today, settings.calendarViews) {
        if (!calendar) { day = null; return@LaunchedEffect }
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            suspend fun read() { day = settings.calendarViews.firstOrNull()?.let { v -> app.calendar.load(listOf(v), today, zone, settings.calendarColors)?.get(v.id) } }
            read()
            app.calendar.changes().collect { read() }
        }
    }
    val events = day?.agenda?.timed.orEmpty()
    val current = events.filter { it.visibleStart <= now && it.visibleEnd > now }.maxByOrNull { it.visibleStart }
    val next = events.filter { it.visibleStart > now }.minByOrNull { it.visibleStart }
    val shows = current ?: next
    val band = rememberGlassBand()
    val ink = rememberCalendarInk(band)
    val res = LocalResources.current
    val type = MaterialTheme.typography
    Box(modifier.glassBand(band).statusBarsPadding().padding(horizontal = 44.dp, vertical = Spacing.l)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                val time = if (DateFormat.is24HourFormat(context)) clock(now, zone) else DateFormat.format("h:mm", now.toEpochMilli()).toString()
                Text(
                    time, Modifier.weight(1f), color = ink.text, maxLines = 1, softWrap = false,
                    style = type.displayLarge.copy(fontWeight = FontWeight.Light, letterSpacing = (-4).sp, shadow = ink.halo),
                    autoSize = TextAutoSize.StepBased(minFontSize = 64.sp, maxFontSize = if (shows == null) 260.sp else 190.sp, stepSize = 4.sp),
                )
                Column(Modifier.align(Alignment.Top).padding(top = Spacing.m), horizontalAlignment = Alignment.End) {
                    fun date(flags: Int) = DateUtils.formatDateTime(context, now.toEpochMilli(), flags)
                    Text(date(DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR), style = type.headlineSmall.copy(fontWeight = FontWeight.SemiBold, shadow = ink.halo), color = ink.text)
                    Text(date(DateUtils.FORMAT_SHOW_WEEKDAY), style = type.titleMedium.copy(shadow = ink.halo), color = ink.sub)
                }
            }
            shows?.let { e ->
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(role = Role.Button) { CalendarApp.event(context, e.instance.eventId, e.instance.begin, e.instance.end) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
                        Text(res.eventTitle(e.instance.title), Modifier.weight(1f), style = type.headlineMedium.copy(fontWeight = FontWeight.Bold, shadow = ink.halo), color = ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (e === current) stringResource(R.string.calendar_left, res.span(minutesUp(now, e.visibleEnd))) else stringResource(R.string.tabletop_until, res.span(minutesUp(now, e.visibleStart))),
                            style = type.headlineSmall.copy(fontWeight = FontWeight.Bold, shadow = ink.halo), color = ink.text, maxLines = 1,
                        )
                    }
                    if (e === current) Progress(e.visibleStart, e.visibleEnd, now, shown, ink.now, ink.text)
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.xxs, bottom = Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
                        val small = type.labelLarge.copy(shadow = ink.halo)
                        if (e === current) { Text(clock(e.visibleStart, zone), style = small, color = ink.sub); Text(clock(e.visibleEnd, zone), style = small, color = ink.sub, textAlign = TextAlign.End) }
                        else Text(stringResource(R.string.calendar_range, clock(e.visibleStart, zone), clock(e.visibleEnd, zone)), style = small, color = ink.sub)
                    }
                }
            }
        }
    }
}

/** 今の予定の進み具合。過ぎた分が波打ち、今の印はカレンダーと同じクッキー形。置いた瞬間に始まりから進み、着くと 1 回応える。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Progress(from: Instant, to: Instant, now: Instant, shown: () -> Float, color: androidx.compose.ui.graphics.Color, rest: androidx.compose.ui.graphics.Color) {
    val part = (Duration.between(from, now).toMillis().toFloat() / Duration.between(from, to).toMillis().coerceAtLeast(1)).coerceIn(0f, 1f)
    val at = remember { Animatable(0f) }
    val pulse = remember { CalendarPulse() }
    val removed = rememberAnimationsRemoved()
    LaunchedEffect(part) {
        if (removed) { at.snapTo(part); return@LaunchedEffect }
        val first = at.value == 0f
        at.animateTo(part, LargeMotionScheme.slowSpatialSpec())
        if (first) pulse.kick()
    }
    val eye = MaterialTheme.colorScheme.scrim.copy(alpha = 0.7f)
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    val stroke = with(LocalDensity.current) { Stroke(6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(MARK), contentAlignment = Alignment.CenterStart) {
        val run = maxWidth - MARK
        LinearWavyProgressIndicator(
            progress = { at.value }, modifier = Modifier.fillMaxWidth().padding(horizontal = MARK / 2).height(18.dp),
            color = color, trackColor = rest.copy(alpha = 0.35f), stroke = stroke, trackStroke = stroke, gapSize = MARK / 2, stopSize = 0.dp,
            amplitude = { 1f }, wavelength = 48.dp, waveSpeed = 0.dp,
        )
        Box(
            Modifier.size(MARK).graphicsLayer {
                translationX = run.toPx() * at.value
                val s = 1f + pulse.glow.value * 0.22f
                scaleX = s; scaleY = s
                rotationZ = pulse.spin.value
            }.clip(cookie).drawBehind { drawRect(color); drawCircle(eye, size.minDimension * 0.15f) },
        )
    }
}

private val CELL = 104.dp
private val DOCK = 480.dp
private val BUTTON = 64.dp
private val MARK = 36.dp
private const val MINUTE = 60_000L

package jp.miyavi.android.kobitolauncher.feature.calendar

import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as mix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.cookie
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.feature.feed.onBackdrop
import jp.miyavi.android.kobitolauncher.feature.home.stackOffset
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 下の操作: 左に今のビューの名前、右に日付のダイヤル（マスター選択 2026-12-24。モック kobitolauncher-calendar-dial の 2）。
 * 今日を離れると、名前の所が「今日 ↩」に変わり、押すと今日へ戻る。長い名前は 2 段に収め、名前の長さでも「今日 ↩」でも、
 * 名前の所とダイヤルの幅は変えない（マスター指定）。
 *
 * [offset] は今日からの日数（[limit] まで）。[pos] はビューの切り替えの位置（名前がその動きに付いて入れ替わる）。
 */
@Composable
internal fun CalendarDial(names: List<String>, front: Int, pos: () -> Float, today: LocalDate, offset: Int, limit: Int, onDay: (Int) -> Unit, modifier: Modifier) {
    val spec = onBackdrop()
    val band = rememberGlassBand()
    Row(modifier.widthIn(max = CalendarDimens.dialWidth).fillMaxWidth().height(CalendarDimens.dialHeight).glassPanel(spec, CircleShape, band).padding(start = (CalendarDimens.dialHeight - CalendarDimens.dialChip) / 2), verticalAlignment = Alignment.CenterVertically) {
        NameChip(names, front, pos, away = offset != 0) { onDay(0) }
        GlassInk(spec, band) { Days(today, offset, limit, onDay, Modifier.weight(1f).fillMaxHeight()) }
    }
}

@Composable
private fun NameChip(names: List<String>, front: Int, pos: () -> Float, away: Boolean, onToday: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val press = animateFloatAsState(if (down && away) 1f else 0f, motion.fastSpatialSpec(), label = "calendarChipPress")
    val gone = animateFloatAsState(if (away) 1f else 0f, motion.defaultSpatialSpec(), label = "calendarChipAway")
    val back = stringResource(R.string.calendar_back_today)
    val name = names.getOrNull(front).orEmpty()
    val move = with(LocalDensity.current) { 14.dp.toPx() }
    Box(
        Modifier.width(CalendarDimens.dialName).height(CalendarDimens.dialChip).graphicsLayer {
            val s = 1f - 0.06f * press.value
            scaleX = s; scaleY = s
            shape = RoundedCornerShape(lerp(size.height / 2f, 14.dp.toPx(), gone.value.coerceIn(0f, 1.2f)))
            clip = true
        }.drawBehind { drawRect(mix(colors.primaryContainer, colors.primary, gone.value.coerceIn(0f, 1f))) }
            .clickable(touch, LocalIndication.current, enabled = away, role = Role.Button, onClick = onToday)
            .semantics { contentDescription = if (away) "$name、$back" else name; liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        ViewName(names, pos, colors.onPrimaryContainer, Modifier.padding(horizontal = 6.dp).graphicsLayer { alpha = 1f - smooth(0f, 0.45f, gone.value); translationY = -gone.value * move })
        Row(
            Modifier.clearAndSetSemantics { }.graphicsLayer { alpha = smooth(0.35f, 0.9f, gone.value); translationY = (1f - gone.value) * move },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            BasicText(stringResource(R.string.feed_today), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = colors.onPrimary), maxLines = 1)
            Icon(painterResource(R.drawable.ic_huge_arrow_back_today), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(Dimens.actionIcon).graphicsLayer { rotationZ = (1f - gone.value) * 90f })
        }
    }
}

/** 今のビューの名前。長ければ 2 段にし、入る大きさまで縮める。切り替えの動きにそのまま付いて、上下に入れ替わる。 */
@Composable
private fun ViewName(names: List<String>, pos: () -> Float, color: Color, modifier: Modifier) {
    val style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = color, lineHeight = 1.25.em, textAlign = TextAlign.Center)
    Layout(
        content = { names.forEach { BasicText(it, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(NAME_LEAST, style.fontSize, 0.5.sp)) } },
        modifier = modifier.clearAndSetSemantics { },
    ) { parts, constraints ->
        val texts = parts.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val w = texts.maxOfOrNull { it.width } ?: 0
        val h = texts.maxOfOrNull { it.height } ?: 0
        layout(w, h) {
            texts.forEachIndexed { i, p ->
                val far = stackOffset(i, pos(), texts.size)
                val near = (1f - abs(far)).coerceAtLeast(0f)
                if (near > 0f) p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { alpha = near * near; translationY = far * (h + Spacing.xs.toPx()) }
            }
        }
    }
}

/** 日付のダイヤル。なぞると指に付いて回り、離すと近い日で止まる（速く払えば先まで）。押せばその日へ。選んだ日はクッキー形。 */
@Composable
private fun Days(today: LocalDate, offset: Int, limit: Int, onDay: (Int) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val haptics = LocalLauncherHaptics.current
    val scope = rememberCoroutineScope()
    val removed = rememberAnimationsRemoved()
    val colors = MaterialTheme.colorScheme
    val ink = LocalContentColor.current
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val locale = LocalConfiguration.current.locales[0]
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val turn = remember { Animatable(offset.toFloat()) }
    var held by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(offset)
    val pick by rememberUpdatedState(onDay)
    fun settle(to: Int, velocity: Float) { scope.launch(start = CoroutineStart.UNDISPATCHED) { if (removed) turn.snapTo(to.toFloat()) else turn.animateTo(to.toFloat(), spring, velocity) } }
    // 名前の所・見出しから今日へ戻ったとき
    LaunchedEffect(offset) { if (!held && turn.targetValue.roundToInt() != offset) settle(offset, turn.velocity) }
    val middle by remember { derivedStateOf { turn.value.roundToInt() } }
    val path = remember { Path() }
    val date = today.plusDays(offset.toLong())
    val spoken = remember(date, locale) {
        DateUtils.formatDateTime(context, date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_WEEKDAY)
    }
    val next = stringResource(R.string.calendar_next_day)
    val previous = stringResource(R.string.calendar_previous_day)
    val density = LocalDensity.current
    // 1 日の幅は決まっているので、文字の拡大は 1.3 倍までにする（見出しには同じ日付が大きく出る）
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(FONT_MOST))) {
        Box(
            // 端の日付が、名前の所やピルの角からはみ出さないように切る
            modifier.clip(RoundedCornerShape(topEnd = CalendarDimens.dialHeight / 2, bottomEnd = CalendarDimens.dialHeight / 2)).clearAndSetSemantics {
                contentDescription = spoken
                customActions = listOf(
                    CustomAccessibilityAction(next) { pick((now + 1).coerceAtMost(limit)); true },
                    CustomAccessibilityAction(previous) { pick((now - 1).coerceAtLeast(-limit)); true },
                )
            }.pointerInput(limit, way, removed) {
                val step = CalendarDimens.dialStep.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = true
                    val caught = turn.isRunning
                    scope.launch { turn.stop() }
                    val tracker = VelocityTracker()
                    var at = turn.value
                    var total = 0f
                    var moved = false
                    var last = turn.value.roundToInt()
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val dx = change.positionChange().x
                            change.consume()
                            if (!change.pressed) break
                            total += dx
                            if (!moved) { if (abs(total) < viewConfiguration.touchSlop) continue; moved = true; continue }
                            at = (at - dx * way / step).coerceIn(-limit - 0.3f, limit + 0.3f)
                            val to = at
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { turn.snapTo(to) }
                            val day = at.roundToInt().coerceIn(-limit, limit)
                            if (day != last) { last = day; haptics.frequentDetent(); pick(day) }
                        }
                    } finally {
                        held = false
                        val v = -tracker.calculateVelocity().x * way / step
                        val to = when {
                            moved -> (at + if (abs(v) > FLING_DAYS) v * FLING_REACH else 0f).roundToInt()
                            // 回っている途中を押したら、そこで止める
                            caught -> at.roundToInt()
                            else -> now + ((down.position.x - size.width / 2f) * way / step).roundToInt()
                        }.coerceIn(-limit, limit)
                        pick(to)
                        settle(to, if (moved) v else 0f)
                    }
                }
            }.drawBehind {
                // 動いている間は丸に近づき、止まるとクッキーに戻る
                val rush = (abs(turn.velocity) / 14f + abs(turn.value - turn.value.roundToInt())).coerceIn(0f, 1f)
                cookie(path, center, CalendarDimens.dialMark.toPx(), turn.value * 40f, colors.primary, depth = lerp(0.085f, 0.02f, rush))
            },
            contentAlignment = Alignment.Center,
        ) {
            for (d in (middle - DAYS_SIDE).coerceAtLeast(-limit)..(middle + DAYS_SIDE).coerceAtMost(limit)) key(d) {
                val day = today.plusDays(d.toLong())
                val tint = { mix(ink, colors.onPrimary, 1f - smooth(0.35f, 0.65f, abs(d - turn.value))) }
                Box(
                    Modifier.absoluteOffset { IntOffset(((d - turn.value) * CalendarDimens.dialStep.toPx() * way).roundToInt(), 0) }.width(CalendarDimens.dialStep).fillMaxHeight().graphicsLayer {
                        val far = d - turn.value
                        // 置かれる前（大きさ 0）にも呼ばれるので、大きさではなく決まった幅で計算する
                        val step = CalendarDimens.dialStep.toPx()
                        val x = far * step
                        val room = step * DAYS_SHOWN / 2f
                        val near = abs(far).coerceAtMost(1f)
                        val s = lerp(1.12f, 0.86f, near)
                        scaleX = s; scaleY = s
                        alpha = lerp(1f, 0.72f, near) * (1f - smooth(room - step * 0.75f, room, abs(x)))
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText(day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), style = MaterialTheme.typography.labelSmall.copy(lineHeight = 1.15.em), color = tint, maxLines = 1)
                        BasicText(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 1.15.em), color = tint, maxLines = 1)
                    }
                    // 今日は、離れても分かるように点を付ける
                    if (d == 0) Box(Modifier.align(Alignment.BottomCenter).offset(y = -Spacing.xs).size(Spacing.xs).graphicsLayer { alpha = smooth(0.4f, 0.8f, abs(turn.value)) }.background(ink, CircleShape))
                }
            }
        }
    }
}

private val NAME_LEAST = 10.sp
private const val FONT_MOST = 1.3f
/** 真ん中の左右に組んでおく日の数と、端で消えるまでに見せる日の数（全部で）。 */
private const val DAYS_SIDE = 3
private const val DAYS_SHOWN = 4.7f
/** これより速く払えば（日 / 秒）、その勢いのぶん先の日で止まる。 */
private const val FLING_DAYS = 4f
private const val FLING_REACH = 0.16f

package jp.miyavi.android.kobitolauncher.feature.calendar

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarDay
import jp.miyavi.android.kobitolauncher.core.calendar.EventInstance
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarInk
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FLING_VELOCITY_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberCalendarInk
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
import jp.miyavi.android.kobitolauncher.feature.feed.feedGround
import jp.miyavi.android.kobitolauncher.feature.feed.onBackdrop
import jp.miyavi.android.kobitolauncher.feature.feed.pullPanel
import jp.miyavi.android.kobitolauncher.feature.feed.ridesIn
import jp.miyavi.android.kobitolauncher.feature.home.SETTLED_EPSILON
import jp.miyavi.android.kobitolauncher.feature.home.STACK_CARD_GAP
import jp.miyavi.android.kobitolauncher.feature.home.STACK_LIFT_SHRINK
import jp.miyavi.android.kobitolauncher.feature.home.StackIndicator
import jp.miyavi.android.kobitolauncher.feature.home.stackOffset
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/** 読み込んだ 1 日分（ビューの id ごと）。 */
private class Loaded(val date: LocalDate, val zone: ZoneId, val days: Map<String, CalendarDay>)

/**
 * ホームの隣のカレンダー（specs/003-calendar-pane。モック kobitolauncher-calendar）。引いた分だけ線が今まで伸び、上下のスワイプで
 * ビューを切り替える（ウィジェットのスタックと同じ動き。今のビューの名前は下の操作の左）。予定は端末のカレンダーから読むだけで、手元に残さない。
 *
 * [outer] は、この左隣の面（フィード）。無ければ null。[side] は引き出す向き。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CalendarPanel(
    pane: SidePanel, settings: LauncherSettings, onSettings: () -> Unit, outer: () -> jp.miyavi.android.kobitolauncher.core.feed.FeedSurface?, side: Float,
    /** 予定の出どころと今の時刻。準備の見本では、端末の予定を読まずに作り物を見せる（specs/006-first-run）。 */
    repo: jp.miyavi.android.kobitolauncher.core.calendar.CalendarRepository = LocalContext.current.launcherApp.calendar,
    clock: () -> Instant = LocalContext.current.launcherApp.calendarClock,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = LocalLauncherHaptics.current
    val motion = MaterialTheme.motionScheme
    val removed = rememberAnimationsRemoved()
    val views = settings.calendarViews
    val viewsNow by rememberUpdatedState(views)

    // 今。見えている間だけ、分が変わるごとに進める（憲章 V）
    var at by remember { mutableStateOf(clock()) }
    val zone = ZoneId.systemDefault()
    val today = at.atZone(zone).toLocalDate()
    LaunchedEffect(pane) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow { pane.shown > 0f }.distinctUntilChanged().collectLatest { seen ->
                at = clock()
                while (seen) { delay(MINUTE - at.toEpochMilli() % MINUTE); at = clock() }
            }
        }
    }
    var offset by remember { mutableIntStateOf(0) }
    val date = today.plusDays(offset.toLong())

    // 予定は、日・設定・端末の知らせが変わったときだけ読む
    var changed by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf<Loaded?>(null) }
    var stamp by remember { mutableStateOf<Any?>(null) }
    val dayReveal = remember { Animatable(1f) }
    var turns by remember { mutableIntStateOf(0) }
    // 読めなかった日（権限が消えた・端末のカレンダーが応えない）。前の日の予定を、その日のものとして残さない
    var failed by remember { mutableStateOf(false) }
    val asked = remember { LongArray(1) }
    /** 最後に読み終えた（読めなかった分も）日。 */
    val answered = remember { arrayOfNulls<Pair<LocalDate, ZoneId>>(1) }
    /** 読めなかった後の、1 回だけの読み直し（見えるまで待たない）。 */
    val again = remember { booleanArrayOf(false) }
    // 端末の知らせは、ホームが前にある間だけ受ける。離れていた間の分は、戻ったときに変わったものとして扱う
    LaunchedEffect(repo) {
        var first = true
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!first) changed++
            first = false
            repo.changes().collect { changed++ }
        }
    }
    LaunchedEffect(date, zone, views, settings.calendarColors, changed) {
        val key = listOf(date, zone, views.map { Triple(it.id, it.pick, it.calendars) }, settings.calendarColors, changed)
        when {
            // 先に 1 回読んでおく分と、読めなかった後の読み直し
            answered[0] == null -> Unit
            again[0] -> again[0] = false
            // 同じ日の読み直しは、見えるときまで待つ（閉じている間の同期のたびには読まない）。見えていれば、同期の知らせが落ち着いてから
            answered[0] == date to zone -> if (pane.shown <= 0f) snapshotFlow { pane.shown > 0f }.first { it } else delay(SETTLE_MS)
            // 日を続けて送っている間は、通り過ぎる日を読まない
            android.os.SystemClock.uptimeMillis() - asked[0] < TURN_GAP_MS -> delay(SETTLE_MS)
        }
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (stamp == key) return@repeatOnLifecycle
            asked[0] = android.os.SystemClock.uptimeMillis()
            val days = repo.load(views, date, zone, settings.calendarColors)
            answered[0] = date to zone
            failed = days == null
            if (days == null) {
                // 別の日の予定は残さない。戻ってきたときに読み直せるよう、読んだ印も消す
                if (loaded?.date != date || loaded?.zone != zone) { loaded = null; stamp = null }
                return@repeatOnLifecycle
            }
            val turned = loaded != null && loaded?.date != date
            if (turned && !removed && pane.open.value > 0f) dayReveal.snapTo(0f)
            loaded = Loaded(date, zone, days)
            stamp = key
            if (dayReveal.value < 1f) scope.launch { dayReveal.animateTo(1f, motion.slowSpatialSpec()) }
            if (turned && pane.open.value > LINE_FROM) turns++
        }
    }

    // 閉じたら、次は今日から。読めなかったときは、閉じたとき・開いたときに 1 回ずつ読み直す
    LaunchedEffect(pane) {
        snapshotFlow { pane.open.value <= 0f }.distinctUntilChanged().collect { closed ->
            if (closed) offset = 0
            if (failed) { again[0] = true; changed++ }
        }
    }

    // 今の位置（分）。変わったときは、ばねで動く
    val minute = minuteOf(at, today, zone)
    val now = remember { Animatable(minute) }
    LaunchedEffect(minute) { if (removed || pane.open.value <= 0f || abs(now.value - minute) > 30f) now.snapTo(minute) else now.animateTo(minute, motion.slowSpatialSpec()) }
    val pulse = remember { CalendarPulse() }
    // 予定・時刻・線は、初めから全部並んだまま、フィードの記事と同じように高さごとに横から入る（ridesIn）。その場で上から描かれるのは、日を送ったときだけ
    val reveal: () -> Float = { dayReveal.value.coerceIn(0f, 1f) }
    // 今の線は、ビューごとに、始まりの時刻から今まで光と一緒にゆっくり下りる。始めるのは、面が開き終わった・ビューが替わった・日を送ったとき
    // （横から入る動きに、縦の動きを混ぜない。タイムラインも日ビューも同じ動き・同じ速さ。マスター指摘 2026-12-24）
    var front by rememberSaveable { mutableIntStateOf(0) }
    val travels = remember { HashMap<String, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    fun travelOf(id: String) = travels.getOrPut(id) { Animatable(0f) }
    val travelling = remember { arrayOfNulls<Job>(1) }
    fun travel(again: Boolean) {
        val line = travelOf(viewsNow.getOrNull(front)?.id ?: return)
        travelling[0]?.cancel()
        travelling[0] = scope.launch {
            if (removed) { line.snapTo(1f); return@launch }
            if (again) line.snapTo(0f)
            var arrived = line.value >= LINE_ARRIVES
            line.animateTo(1f, spring(1f, TRAVEL_STIFFNESS)) {
                // 着いたら、今の印が 1 回応える
                if (!arrived && value >= LINE_ARRIVES) { arrived = true; scope.launch { pulse.kick() } }
            }
        }
    }
    LaunchedEffect(pane, removed) {
        snapshotFlow { pane.open.value.let { if (it <= 0f) 0 else if (it > LINE_FROM) 2 else 1 } }.distinctUntilChanged().collect {
            when (it) {
                0 -> { travelling[0]?.cancel(); travels.values.forEach { t -> t.snapTo(0f) } }
                2 -> travel(again = false)
            }
        }
    }
    LaunchedEffect(turns) { if (turns > 0) travel(again = true) }
    // 予定が始まった
    val shownDays = loaded
    // 日を送った直後は、まだ前の日の予定。薄くして、押せないようにする（別の日の予定を開いたり、違う日に作ったりしない）
    val stale = shownDays != null && (shownDays.date != date || shownDays.zone != zone)
    val fresh = animateFloatAsState(if (stale) STALE_ALPHA else 1f, motion.fastEffectsSpec(), label = "calendarStale")
    LaunchedEffect(at) {
        if (removed || pane.open.value < 1f || offset != 0) return@LaunchedEffect
        val began = shownDays?.days?.values?.any { d -> d.agenda.timed.any { it.visibleStart <= at && at.epochSecond - it.visibleStart.epochSecond < 60 } } == true
        if (began) pulse.kick(0.8f)
    }

    // ビューの切り替え（WidgetStack と同じ決まり。上下で次・前、最後の次は最初）
    val n = views.size
    val pos = remember { Animatable(front.toFloat()) }
    val lift = remember { Animatable(0f) }
    val dots = remember { Animatable(0f) }
    LaunchedEffect(n) { if (front >= n) { front = 0; pos.snapTo(0f) } }
    fun goTo(target: Float, velocity: Float = 0f) {
        scope.launch {
            val index = Math.floorMod(target.roundToInt(), viewsNow.size)
            if (index != front) { haptics.detent(); front = index; travel(again = false) }
            launch { if (removed) lift.snapTo(0f) else lift.animateTo(0f, motion.defaultSpatialSpec()) }
            if (removed) pos.snapTo(target) else pos.animateTo(target, LargeMotionScheme.defaultSpatialSpec(), initialVelocity = velocity)
            pos.snapTo(index.toFloat())
            // 見えなくなったビューは、次に出るときまた始まりから
            viewsNow.forEachIndexed { i, v -> if (i != index) travelOf(v.id).snapTo(0f) }
            dots.animateTo(0f, motion.fastEffectsSpec())
        }
    }
    val scrolls = remember { mutableStateMapOf<String, androidx.compose.foundation.ScrollState>() }
    val stage = remember { arrayOf(Rect.Zero) }
    val dial = remember { arrayOf(Rect.Zero) }
    val outerNow by rememberUpdatedState(outer)
    val stackOn = rememberUpdatedState(n > 1)

    val plain = LocalGlass.current.plain
    val colors = MaterialTheme.colorScheme
    val ground = feedGround()
    val edge = if (plain) ground else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    val title = stringResource(R.string.section_calendar)
    val close = stringResource(R.string.calendar_close)
    val nextView = stringResource(R.string.calendar_next_view)
    val previousView = stringResource(R.string.calendar_previous_view)
    Box(
        Modifier.fillMaxSize()
            // 閉じている間は、下のホームやフィードの指を取らないように左の外に置き、描かない（FeedPanel と同じ）
            .absoluteOffset { IntOffset(if (pane.progress > 0f) 0 else (-pane.stage.width * side).roundToInt(), 0) }
            .drawWithContent { if (pane.progress > 0f) drawContent() }
            // クッキー・流体では、面をその形に切り抜く（FeedPanel と同じ）
            .then(pane.stage.mask(LocalCardBackdrop.current, plain, colors.surfaceContainer, colors.scrim, colors.primary, side))
            .then(if (plain) Modifier.drawBehind { pane.stage.sheet(this, ground, side, under = (outerNow()?.progress ?: 0f) > 0f) } else Modifier)
            .semantics { paneTitle = title; customActions = buildList {
                    if (n > 1) { add(CustomAccessibilityAction(nextView) { goTo(pos.value.roundToInt() + 1f); true }); add(CustomAccessibilityAction(previousView) { goTo(pos.value.roundToInt() - 1f); true }) }
                    add(CustomAccessibilityAction(close) { pane.close(!removed); true })
                } }
            // 横は面の出し入れ、縦はビューの切り替え。向きが決まったら、中の部品から取る
            .pointerInput(pane, side) {
                val fling = FLING_VELOCITY_DP.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // 出し入れの途中は、ホームの方でつかむ
                    if (pane.open.value < 1f || down.isConsumed) return@awaitEachGesture
                    // 日付のダイヤルをなぞるときは、面を出し入れしない
                    if (down.position in dial[0]) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    val caught = pos.isRunning
                    if (caught) scope.launch { pos.stop() }
                    var total = Offset.Zero
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    while (true) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed || c.isConsumed) { if (caught) goTo(pos.value.roundToInt().toFloat()); return@awaitEachGesture }
                        total += c.positionChangeIgnoreConsumed()
                        tracker.addPosition(c.uptimeMillis, c.position)
                        if (abs(total.x) > slop && abs(total.x) > abs(total.y)) {
                            if (caught) goTo(pos.value.roundToInt().toFloat())
                            // 閉じる向きならこの面、反対なら奥の面（フィード）を指に付ける
                            // 広い画面で奥の面が出ていれば、先にそちらが戻る
                            val panel = if (total.x * side < 0f) outerNow()?.takeIf { it.progress > 0f } ?: pane else outerNow() ?: return@awaitEachGesture
                            c.consume()
                            pullPanel(panel, down.id, total.x - slop * sign(total.x), down.position.y, side)
                            return@awaitEachGesture
                        }
                        if (abs(total.y) > slop) {
                            val list = scrolls[viewsNow.getOrNull(front)?.id]
                            val inner = !caught && list != null && if (total.y < 0f) list.canScrollForward else list.canScrollBackward
                            if (!stackOn.value || inner || down.position !in stage[0]) return@awaitEachGesture
                            c.consume()
                            break
                        }
                    }
                    val h = stage[0].height.coerceAtLeast(1f)
                    fun pitch() = h * (1f - STACK_LIFT_SHRINK * lift.value) + STACK_CARD_GAP.toPx() * lift.value
                    scope.launch { dots.animateTo(1f, motion.defaultEffectsSpec()) }
                    scope.launch { if (removed) lift.snapTo(1f) else lift.animateTo(1f, motion.fastSpatialSpec()) }
                    var cur = pos.value - (total.y - slop * sign(total.y)) / pitch()
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { pos.snapTo(cur) }
                    while (true) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        tracker.addPosition(c.uptimeMillis, c.position)
                        if (!c.pressed) { c.consume(); break }
                        cur -= c.positionChangeIgnoreConsumed().y / pitch()
                        c.consume()
                        val p = cur
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { pos.snapTo(p) }
                    }
                    val v = tracker.calculateVelocity().y
                    val p = pos.value
                    goTo(if (v < -fling) floor(p) + 1f else if (v > fling) ceil(p) - 1f else p.roundToInt().toFloat(), -v / pitch())
                }
            },
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).navigationBarsPadding()) {
            CalendarHeader(date, today, at, onSettings, onTitle = { if (offset != 0) offset = 0 else CalendarApp.day(context, at) }, Modifier.ridesIn(pane, side))
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = Spacing.s).onGloballyPositioned { stage[0] = it.boundsInRoot() }) {
                // 切り替えの間は、面の形の窓で切り抜く（見出しとピルに重ならない）
                val shape = MaterialTheme.shapes.extraLarge as androidx.compose.foundation.shape.RoundedCornerShape
                val lifted by remember { derivedStateOf { lift.value > 0f } }
                val gap = with(LocalDensity.current) { STACK_CARD_GAP.toPx() }
                val band = rememberGlassBand()
                val ink = rememberCalendarInk(band)
                Box(Modifier.fillMaxSize().glassBand(band))
                if (failed && shownDays == null) BasicText(
                    stringResource(R.string.calendar_failed), Modifier.align(Alignment.Center).padding(Spacing.xl).ridesIn(pane, side),
                    style = MaterialTheme.typography.bodyLarge.copy(color = ink.text, shadow = ink.halo, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                )
                Box(Modifier.fillMaxSize().then(if (stale) Modifier.clearAndSetSemantics { }.swallowTaps() else Modifier).graphicsLayer { alpha = fresh.value; clip = lift.value > 0f || abs(pos.value - pos.value.roundToInt()) > SETTLED_EPSILON; this.shape = shape }) { shownDays?.let { data ->
                    views.forEachIndexed { i, view ->
                        val day = data.days[view.id] ?: return@forEachIndexed
                        key(view.id) {
                            Box(
                                Modifier.fillMaxSize().zIndex(if (i == front) 1f else 0f).graphicsLayer {
                                    val r = stackOffset(i, pos.value, n)
                                    if (abs(r) >= 1f) { alpha = 0f; translationY = size.height * 2f; return@graphicsLayer }
                                    val e = lift.value
                                    val sc = 1f - STACK_LIFT_SHRINK * e
                                    scaleX = sc; scaleY = sc
                                    translationY = r * (size.height * sc + gap * e)
                                    clip = e > 0f || abs(r) > SETTLED_EPSILON
                                    this.shape = shape
                                },
                            ) {
                                if (lifted) Box(Modifier.fillMaxSize().padding(horizontal = Spacing.s).graphicsLayer { alpha = lift.value.coerceIn(0f, 1f) }.glassSurface(commonSpec(CommonOpacity.menu, GlassSource.WallpaperOnly), shape, depth = false))
                                val scale = settings.calendarTextScale / 100f
                                val line: () -> Float = { travelOf(view.id).value.coerceIn(0f, 1f) }
                                Column(Modifier.fillMaxSize()) {
                                    AllDayRow(day.agenda.allDay, ink, reveal, Modifier.ridesIn(pane, side))
                                    if (view.mode == CalendarViewMode.Timeline) {
                                        val scroll = rememberScrollState()
                                        LaunchedEffect(scroll) { scrolls[view.id] = scroll }
                                        TimelineView(day, view, at, today, now, reveal, line, pane, side, pulse, ink, scale, scroll, Modifier.weight(1f))
                                    } else DayGridView(day, view, at, today, now, reveal, line, pane, side, pulse, ink, scale, settings.calendarCorner.dp, edge, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                }
                if (n > 1) StackIndicator(n, { pos.value }, { dots.value }, Modifier.align(Alignment.CenterEnd).zIndex(2f))
            }
            val names = LocalResources.current.let { r -> views.map { r.viewName(it) } }
            CalendarDial(
                names, front, { pos.value }, today, offset, DAYS_MAX, onDay = { offset = it.coerceIn(-DAYS_MAX, DAYS_MAX) },
                Modifier.align(Alignment.CenterHorizontally).ridesIn(pane, side).padding(start = Spacing.l, end = Spacing.l, top = Spacing.s, bottom = Spacing.m).onGloballyPositioned { dial[0] = it.boundsInRoot() },
            )
        }
    }
}

/** 中の部品に、押したことを渡さない（指の動きは外側が先に見ているので、面の出し入れとビューの切り替えはできる）。 */
private fun Modifier.swallowTaps() = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.changedToUp()) it.consume() } }
}

private const val MINUTE = 60_000L
/** 同期の知らせが続けて届く間、読むのを待つ時間。 */
private const val SETTLE_MS = 150L
/** 前に読み始めてからこれより早く日を送ったら、続けて送っているとみなす。 */
private const val TURN_GAP_MS = 400L
/** まだ前の日の予定を見せている間の濃さ。 */
private const val STALE_ALPHA = 0.3f
/** 今の線と光が下りる速さ（約 1 秒で今に着く）。 */
private const val TRAVEL_STIFFNESS = 22f
private const val DAYS_MAX = 30
/** 面がここまで開いたら、今の線が下り始める。 */
private const val LINE_FROM = 0.92f

/** 見出し: 今日・日付と、設定のボタン（フィードと同じ所）。見出しを押すと今日へ戻り、今日ならカレンダーのアプリを開く。 */
@Composable
private fun CalendarHeader(date: LocalDate, today: LocalDate, at: Instant, onSettings: () -> Unit, onTitle: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val motion = MaterialTheme.motionScheme
    val band = rememberGlassBand()
    val ink = rememberCalendarInk(band)
    val zone = ZoneId.systemDefault()
    val millis = remember(date) { date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli() }
    val whole = remember(date, at) { DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_WEEKDAY) }
    val name = when (date) {
        today -> stringResource(R.string.feed_today)
        today.minusDays(1) -> stringResource(R.string.feed_yesterday)
        today.plusDays(1) -> stringResource(R.string.calendar_tomorrow)
        else -> remember(date) { DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_ABBREV_MONTH) }
    }
    Row(modifier.fillMaxWidth().heightIn(min = Dimens.feedBar + Spacing.l).glassBand(band).padding(start = Spacing.l, end = Spacing.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Column(Modifier.weight(1f).clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onTitle).padding(horizontal = Spacing.s)) {
            AnimatedContent(
                date to name,
                transitionSpec = {
                    val way = if (targetState.first >= initialState.first) 1 else -1
                    (slideInVertically(motion.defaultSpatialSpec()) { way * it / 2 } + fadeIn(motion.defaultEffectsSpec())) togetherWith (slideOutVertically(motion.defaultSpatialSpec()) { -way * it / 2 } + fadeOut(motion.fastEffectsSpec()))
                },
                label = "calendarDay",
            ) { Text(it.second, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, shadow = ink.halo), color = ink.text, maxLines = 1, modifier = Modifier.semantics { heading() }) }
            Text(whole, style = MaterialTheme.typography.bodyMedium.copy(shadow = ink.halo), color = ink.text, maxLines = 1)
        }
        GlassButton(R.drawable.ic_huge_settings, stringResource(R.string.calendar_settings_cd), CircleShape, onSettings)
    }
}

@Composable
private fun GlassButton(icon: Int, name: String, shape: RoundedCornerShape, onClick: () -> Unit) {
    val spec = onBackdrop()
    val band = rememberGlassBand()
    Box(Modifier.size(Dimens.minTouchTarget).glassPanel(spec, shape, band).clip(shape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        GlassInk(spec, band) { Icon(painterResource(icon), contentDescription = name, modifier = Modifier.size(22.dp)) }
    }
}

/** 終日の予定。2 件まで並べ、残りは件数。 */
@Composable
private fun AllDayRow(events: List<EventInstance>, ink: CalendarInk, reveal: () -> Float, modifier: Modifier) {
    if (events.isEmpty()) return
    val context = LocalContext.current
    val res = LocalResources.current
    Row(
        modifier.fillMaxWidth().padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.xs).graphicsLayer { alpha = smooth(0.3f, 0.8f, reveal()) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(stringResource(R.string.calendar_all_day), style = MaterialTheme.typography.labelMedium.copy(shadow = ink.halo), color = ink.sub)
        events.take(ALL_DAY_SHOWN).forEach { e ->
            val tone = ink.tone(e.color)
            Text(
                res.eventTitle(e.title), style = MaterialTheme.typography.labelLarge, color = androidx.compose.ui.graphics.Color(tone.onContainer), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clip(MaterialTheme.shapes.small).background(androidx.compose.ui.graphics.Color(tone.container)).clickable { CalendarApp.event(context, e.eventId, e.begin, e.end) }.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        if (events.size > ALL_DAY_SHOWN) Text("+${events.size - ALL_DAY_SHOWN}", style = MaterialTheme.typography.labelLarge.copy(shadow = ink.halo), color = ink.sub)
    }
}

private const val ALL_DAY_SHOWN = 2

package jp.miyavi.android.kobitolauncher.feature.setup

import jp.miyavi.android.kobitolauncher.feature.settings.openGesturePermission
import jp.miyavi.android.kobitolauncher.feature.settings.GestureDisclosure
import jp.miyavi.android.kobitolauncher.core.gestures.LauncherGestureService
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.OnWallpaper
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.feed.FeedCatalog
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.setup.SetupProgress
import jp.miyavi.android.kobitolauncher.core.setup.SetupStep
import jp.miyavi.android.kobitolauncher.core.setup.SetupDraft
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget
import jp.miyavi.android.kobitolauncher.feature.home.Faces
import jp.miyavi.android.kobitolauncher.feature.home.HomeUiState
import jp.miyavi.android.kobitolauncher.feature.home.HomeViewModel
import jp.miyavi.android.kobitolauncher.feature.home.SideGuest
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperRect
import jp.miyavi.android.kobitolauncher.feature.wallpaper.TranslucencyChoice
import jp.miyavi.android.kobitolauncher.feature.wallpaper.WallpaperChoices
import jp.miyavi.android.kobitolauncher.feature.wallpaper.effect
import jp.miyavi.android.kobitolauncher.feature.wallpaper.withEffect
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 見本を置く場所（窓の座標。px）と、選ぶシート・見出しの場所。 */
private class StageFrame {
    var headBottom by mutableFloatStateOf(0f)
    var sheetTop by mutableFloatStateOf(0f)
    /** 縮めた見本の倍率と左上。準備が終わると、[grown] が 1 へ向かって元の大きさになる。 */
    var scale: () -> Float = { 0.5f }
    var left: () -> Float = { 0f }
    var top: () -> Float = { 0f }
    var alpha: () -> Float = { 1f }
    val grown = Animatable(0f)
}

/**
 * はじめての起動の準備（specs/006-first-run）と、その後ろの本物のホーム [home]。
 *
 * 見本は、ホームをそのまま描く所だけで縮めたもの。置く場所は変えないので、透過効果が映す壁紙の位置もずれない。準備が終わると縮みが
 * 元に戻り、そのまま本物のホームになる（この 1 回だけの動き。FR-033）。準備が無ければ、何も足さない。
 */
@Composable
fun SetupHost(setup: SetupProgress, viewModel: HomeViewModel, isDefaultHome: Boolean, onDefaultHome: () -> Unit, home: @Composable (guest: SideGuest?, staged: Boolean) -> Unit) {
    val step by setup.step.collectAsStateWithLifecycle()
    // 準備の間と、終わって見本が大きくなりきるまで
    var needed by remember { mutableStateOf(step != null) }
    val state = if (needed) viewModel.state.collectAsStateWithLifecycle().value else null
    val frame = remember { StageFrame() }
    val removed = rememberAnimationsRemoved()
    if (needed) LaunchedEffect(step == null) {
        if (step != null) return@LaunchedEffect
        if (removed) frame.grown.snapTo(1f) else frame.grown.animateTo(1f, LargeMotionScheme.slowSpatialSpec())
        needed = false
    }
    val guest = if (state == null) null else when (step) {
        SetupStep.Calendar -> rememberCalendarGuest(state.settings)
        SetupStep.Feed -> rememberFeedGuest(state.settings)
        else -> null
    }
    // ホームは、準備の前も後も同じ所に置く（置き場所が替わると、終わった瞬間に丸ごと作り直される）
    Box(Modifier.fillMaxSize()) {
        if (state != null) Backdrop(state, frame)
        Box(
            // 見本は 1 つの絵。指も読み上げも受けない
            if (state != null) Modifier.fillMaxSize().stage(state, frame).clearAndSetSemantics { }.focusProperties { canFocus = false } else Modifier.fillMaxSize(),
        ) { home(guest, state != null) }
        if (state != null) SetupLayer(setup, step, viewModel, state, frame, isDefaultHome, onDefaultHome)
    }
}

/** 縮めた見本を描く。形は端末の画面のように角を丸め、薄い縁を付ける。 */
@Composable
private fun Modifier.stage(state: HomeUiState, frame: StageFrame): Modifier {
    val brush = lookBrush(state.wallpaperLook)
    val edge = MaterialTheme.colorScheme.outline
    val shade = MaterialTheme.colorScheme.scrim
    // 端末で選んだ壁紙は、ふだんは窓の後ろに透けて見える。見本の中では、壁紙の色で描いた代わりを敷く
    val standIn = state.wallpaperImage == null
    val path = remember { Path() }
    return drawWithContent {
        val g = frame.grown.value.coerceIn(0f, 1f)
        val s = lerp(frame.scale(), 1f, g)
        val x = lerp(frame.left(), 0f, g)
        val y = lerp(frame.top(), 0f, g)
        val a = lerp(frame.alpha(), 1f, g)
        if (a <= 0f) return@drawWithContent
        withTransform({ translate(x, y); scale(s, s, androidx.compose.ui.geometry.Offset.Zero) }) {
            val r = STAGE_CORNER.toPx() / s * (1f - g)
            path.rewind()
            path.addRoundRect(RoundRect(Rect(androidx.compose.ui.geometry.Offset.Zero, size), CornerRadius(r)))
            clipPath(path) {
                if (standIn) drawRect(brush, alpha = 1f - g)
                this@drawWithContent.drawContent()
                if (a < 1f) drawRect(shade, alpha = 1f - a)
            }
            if (g < 1f) drawPath(path, edge, alpha = 0.5f * (1f - g) * a, style = Stroke(1.dp.toPx() / s))
        }
    }
}

/** 見本の後ろ: 選んだ壁紙をぼかして暗くしたもの。ホームに着くにつれて消える。 */
@Composable
private fun Backdrop(state: HomeUiState, frame: StageFrame) {
    val scrim = MaterialTheme.colorScheme.scrim
    val brush = lookBrush(state.wallpaperLook)
    val image = state.wallpaperDepth ?: state.wallpaperImage
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - frame.grown.value.coerceIn(0f, 1f) }.drawBehind {
            if (image == null) drawRect(brush) else {
                val r = wallpaperRect(image.width, image.height, size, 0.5f)
                drawImage(image, dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()), dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()))
            }
            drawRect(scrim, alpha = BACKDROP_DIM)
        },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SetupLayer(setup: SetupProgress, step: SetupStep?, viewModel: HomeViewModel, state: HomeUiState, frame: StageFrame, isDefaultHome: Boolean, onDefaultHome: () -> Unit) {
    val context = LocalContext.current
    val app = context.launcherApp
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptics = LocalLauncherHaptics.current
    val removed = rememberAnimationsRemoved()
    val settings = state.settings
    // 終わって大きくなる間も、最後の画面の形のまま消えていく
    var shown by remember { mutableStateOf(step ?: SetupStep.Tips) }
    if (step != null) shown = step

    // ---- 壁紙と透過効果
    // 画面が作り直されても、アプリが終わっても、選んだところから続ける
    val draft = app.setupDraft
    var chosen by remember { mutableStateOf(draft.read().choice) }
    var touched by remember { mutableStateOf(draft.read().touched) }
    fun keep() { if (setup.step.value == null) return; val now = SetupDraft.Kept(chosen, touched); app.scope.launch { draft.keep(now) } }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val c = chosen
        if (!app.wallpaper.preview(c) && chosen == c) { chosen = null; keep() }
    }
    fun choose(c: WallpaperChoice) {
        if (step == null) return
        chosen = c; failed = false
        // 自分で透過効果を選ぶまでは、壁紙に合わせてぼかしをオンにする（FR-005）
        if (!touched) viewModel.updateSettings { it.copy(translucency = true, glassKind = GlassKind.Blur) }
        keep()
        scope.launch { if (!app.wallpaper.preview(c) && chosen == c) { chosen = app.wallpaper.trying; failed = true; keep() } }
    }
    fun keepCurrent() {
        chosen = null
        keep()
        if (!touched) viewModel.updateSettings { it.copy(translucency = false) }
        scope.launch { app.wallpaper.preview(null) }
    }

    // ---- 進む・戻る・終わる
    var ended by remember { mutableStateOf(false) }
    fun end() {
        if (ended) return
        ended = true
        // 端末の壁紙を変えるのは、ここで 1 回だけ（FR-007）。画面を離れても最後まで設定する
        val c = chosen
        app.scope.launch {
            if (c != null && !app.wallpaper.commit(c, WallpaperTarget.Home)) android.widget.Toast.makeText(app, R.string.wallpaper_pick_failed, android.widget.Toast.LENGTH_SHORT).show()
            draft.clear()
        }
        haptics.drop()
        setup.finish()
    }
    // 終わらせずに離れた（作り直しではない）: 試している壁紙をホームに残さない。次に開いたら、残したものから続ける
    DisposableEffect(Unit) {
        onDispose { if (!ended && (context as? Activity)?.isChangingConfigurations != true) {
            draft.leave()
            app.scope.launch { app.wallpaper.preview(null) }
        } }
    }
    fun go(by: Int) { if (!ended) SetupStep.entries.getOrNull(shown.ordinal + by)?.let(setup::go) }
    BackHandler(enabled = !ended) {
        when {
            shown.ordinal > 0 -> go(-1)
            // 既定のホームなら、ここより戻る所は無い
            !isDefaultHome -> (context as? Activity)?.finish()
        }
    }

    // ---- 許可
    val calendarGranted by app.calendar.granted.collectAsStateWithLifecycle()
    val calendarOn = settings.calendarEnabled && calendarGranted
    val feedConsent by androidx.compose.runtime.produceState(false) { app.store.feedConsent.collect { value = it } }
    val feedOn = settings.feedEnabled && feedConsent
    var refused by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { app.calendar.check(); onPauseOrDispose { } }
    val asker = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        app.calendar.check()
        if (ok) { viewModel.updateSettings { it.copy(calendarEnabled = true) }; haptics.toggle(true) }
        // 断られたら、もう聞かずに先へ進む（FR-008）
        else { refused = true; go(1) }
    }
    fun askCalendar() {
        if (calendarGranted) { viewModel.updateSettings { it.copy(calendarEnabled = true) }; haptics.toggle(true); return }
        val blocked = refused && (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) == false
        if (blocked) runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        else asker.launch(Manifest.permission.READ_CALENDAR)
    }
    // 端末の設定で許可して戻ってきた
    LaunchedEffect(calendarGranted) { if (calendarGranted && refused && !settings.calendarEnabled && shown == SetupStep.Calendar) viewModel.updateSettings { it.copy(calendarEnabled = true) } }
    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    fun allowFeed() {
        haptics.toggle(true)
        app.scope.launch {
            app.feed.setConsent(true)
            app.store.updateSettings { s -> s.copy(feedEnabled = true, feedSites = s.feedSites.ifEmpty { FeedCatalog.starters(language) }) }
        }
    }

    // ジェスチャー: 同意したら端末の設定を開き、許可して戻ってきたら、下へのスワイプで通知をオンにする
    var gestureGranted by remember { mutableStateOf(LauncherGestureService.isEnabled) }
    var agreed by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { gestureGranted = LauncherGestureService.isEnabled; onPauseOrDispose { } }
    LaunchedEffect(gestureGranted, agreed) { if (gestureGranted && agreed) { agreed = false; viewModel.updateSettings { it.copy(gestureNotifications = true) } } }
    val gestureOn = gestureGranted && settings.gestureNotifications

    // ---- 既定のホーム: 端末の確認から戻ってから終わる
    var asked by rememberSaveable { mutableStateOf(false) }
    var left by remember { mutableStateOf(false) }
    LifecycleResumeEffect(asked) {
        if (asked && left) end()
        onPauseOrDispose { left = true }
    }
    LaunchedEffect(asked) { if (asked) { delay(NO_DIALOG_MS); if (!left) end() } }

    // ---- 置き場所
    val window = LocalWindowInfo.current.containerSize
    val two = with(density) { Faces.two(window.width.toDp(), window.height.toDp()) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val area = if (two) window.width / 2f else window.width.toFloat()
    val gap = with(density) { Spacing.l.toPx() }
    val bottom = if (two || frame.sheetTop <= 0f) window.height - gap else frame.sheetTop - gap
    val room = (bottom - frame.headBottom - gap).coerceAtLeast(1f)
    val target = minOf(room / window.height.coerceAtLeast(1), (area - gap * 2) / window.width.coerceAtLeast(1), STAGE_MOST).coerceAtLeast(0.1f)
    val measured = frame.headBottom > 0f && frame.sheetTop > 0f
    val spec = LargeMotionScheme.defaultSpatialSpec<Float>()
    val scale = animateFloatAsState(target, if (measured && !removed) spec else androidx.compose.animation.core.snap(), label = "setupStageScale")
    val top = animateFloatAsState(frame.headBottom + gap + (room - window.height * target) / 2f, if (measured && !removed) spec else androidx.compose.animation.core.snap(), label = "setupStageTop")
    val alpha = animateFloatAsState(if (shown == SetupStep.Tips && !two) 0f else 1f, motion.defaultEffectsSpec(), label = "setupStageAlpha")
    frame.scale = { scale.value }
    frame.top = { top.value }
    frame.left = { (area - window.width * scale.value) / 2f + if (two && rtl) area else 0f }
    frame.alpha = { alpha.value }

    val leaving = { 1f - (frame.grown.value * 3f).coerceIn(0f, 1f) }
    // 見本に指を渡さない
    Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }.then(if (ended) Modifier.clearAndSetSemantics { } else Modifier)) {
        // ---- 見出し
        Column(
            Modifier.align(Alignment.TopStart).then(if (two) Modifier.fillMaxWidth(0.5f) else Modifier.fillMaxWidth())
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).graphicsLayer { this.alpha = leaving(); translationY = -frame.grown.value * 40.dp.toPx() },
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs).height(TOP_BAR), verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(shown.ordinal > 0, enter = fadeIn(motion.defaultEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it / 2 }, exit = fadeOut(motion.fastEffectsSpec()), label = "setupBack") {
                    IconButton(onClick = { go(-1) }) { Icon(painterResource(R.drawable.ic_huge_arrow_left), contentDescription = stringResource(R.string.setup_back_cd), tint = OnBackdrop) }
                }
                Box(Modifier.weight(1f))
                TextButton(onClick = { end() }) { Text(stringResource(R.string.setup_skip), color = OnBackdrop) }
            }
            AnimatedContent(
                shown,
                transitionSpec = {
                    val way = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (slideInHorizontally(motion.defaultSpatialSpec()) { way * it / 12 } + fadeIn(motion.defaultEffectsSpec())) togetherWith (slideOutHorizontally(motion.fastSpatialSpec()) { -way * it / 12 } + fadeOut(motion.fastEffectsSpec()))
                },
                modifier = Modifier.fillMaxWidth().onGloballyPositioned { frame.headBottom = it.boundsInRoot().bottom }, label = "setupHead",
            ) { s ->
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(stringResource(s.title()), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = OnBackdrop, modifier = Modifier.semantics { heading() })
                    s.summary(calendarOn)?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading), color = OnBackdrop) }
                }
            }
        }
        // ---- シート
        Column(
            Modifier.align(if (two) Alignment.CenterEnd else Alignment.BottomCenter)
                .then(if (two) Modifier.fillMaxWidth(0.5f).padding(Spacing.xl) else Modifier.widthIn(max = SHEET_WIDTH).fillMaxWidth())
                // 見出しの下まで。文字を大きくしても、進むボタンはいつも見えている（中身が送れる）
                .heightIn(max = with(density) { (window.height - (if (two) 0f else frame.headBottom + gap)).coerceAtLeast(1f).toDp() })
                .graphicsLayer { this.alpha = if (two) leaving() else 1f; translationY = frame.grown.value * size.height * 1.05f }
                .onGloballyPositioned { if (frame.grown.value == 0f) frame.sheetTop = it.boundsInRoot().top }
                .clip(if (two) RoundedCornerShape(SHEET_CORNER) else RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER))
                .background(colors.surfaceContainer)
                .navigationBarsPadding()
                .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.xl, bottom = Spacing.l),
        ) {
            AnimatedContent(
                shown, modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }, label = "setupSheet",
            ) { s ->
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    when (s) {
                        SetupStep.Wallpaper -> {
                            WallpaperChoices(chosen, ::choose)
                            if (failed) Text(stringResource(R.string.wallpaper_pick_failed), style = MaterialTheme.typography.bodySmall, color = colors.error)
                            TranslucencyChoice(settings.effect) { e -> touched = true; keep(); viewModel.updateSettings { it.withEffect(e) } }
                        }
                        SetupStep.Calendar -> { Sample(R.string.setup_calendar_sample); Points(R.string.setup_calendar_point_views, R.string.setup_calendar_point_swipe); Promise(R.string.setup_calendar_privacy) }
                        SetupStep.Feed -> { Sample(R.string.setup_feed_sample); Points(R.string.setup_feed_point_rss, R.string.setup_feed_point_keep); Promise(R.string.setup_feed_privacy) }
                        SetupStep.Gestures -> GestureDisclosure()
                        SetupStep.Tips -> Tricks(state)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Dots(shown.ordinal, Modifier.weight(1f))
                when (shown) {
                    SetupStep.Wallpaper -> {
                        if (chosen != null) TextButton(onClick = ::keepCurrent) { Text(stringResource(R.string.setup_keep)) }
                        Button(onClick = { go(1) }) { Text(stringResource(R.string.setup_next)) }
                    }
                    SetupStep.Calendar -> Ask(calendarOn, R.string.setup_calendar_allow, { askCalendar() }, { go(1) })
                    SetupStep.Feed -> Ask(feedOn, R.string.setup_feed_allow, { allowFeed() }, { go(1) })
                    SetupStep.Gestures -> Ask(gestureOn, R.string.gesture_consent_agree, { agreed = true; if (!gestureGranted) context.openGesturePermission() }, { go(1) })
                    SetupStep.Tips -> Button(onClick = { if (isDefaultHome) end() else { asked = true; onDefaultHome() } }) { Text(stringResource(if (isDefaultHome) R.string.setup_start else R.string.setup_make_home)) }
                }
            }
        }
    }
}

private fun SetupStep.title() = when (this) {
    SetupStep.Wallpaper -> R.string.setup_welcome
    SetupStep.Calendar -> R.string.section_calendar
    SetupStep.Feed -> R.string.setup_feed_title
    SetupStep.Gestures -> R.string.section_gestures
    SetupStep.Tips -> R.string.tricks_title
}

private fun SetupStep.summary(calendar: Boolean): Int? = when (this) {
    SetupStep.Wallpaper -> R.string.setup_welcome_summary
    SetupStep.Calendar -> R.string.setup_calendar_summary
    SetupStep.Feed -> if (calendar) R.string.setup_feed_summary_beyond else R.string.setup_feed_summary
    SetupStep.Gestures -> R.string.setup_gestures_summary
    SetupStep.Tips -> null
}

/** 見本の中身が作り物だと分かる札（US2-1）。 */
@Composable
private fun Sample(text: Int) = Text(
    stringResource(text), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, CircleShape).padding(horizontal = Spacing.m, vertical = Spacing.xs),
)

/** 許可を押す前に読める、読むだけ・通信しないの約束（FR-009、憲章 IV）。 */
@Composable
private fun Promise(text: Int) = Text(stringResource(text), Modifier.padding(horizontal = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** できることの紹介（つながったリストの形）。 */
@Composable
private fun Points(vararg texts: Int) = Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    texts.forEachIndexed { i, t ->
        val top = if (i == 0) POINT_OUTER else POINT_INNER
        val bottom = if (i == texts.lastIndex) POINT_OUTER else POINT_INNER
        Text(
            stringResource(t), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(top, top, bottom, bottom)).padding(horizontal = Spacing.l, vertical = Spacing.m),
        )
    }
}

/** 使うか・使わないか。オンにしたら「次へ」だけになる。 */
@Composable
private fun Ask(on: Boolean, allow: Int, onAllow: () -> Unit, onNext: () -> Unit) {
    if (on) Button(onClick = onNext) {
        Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.setup_next), Modifier.padding(start = Spacing.s))
    } else {
        TextButton(onClick = onNext) { Text(stringResource(R.string.setup_not_now)) }
        Button(onClick = onAllow) { Text(stringResource(allow)) }
    }
}

/** 何画面目か。今の画面だけ横に長い（色だけに頼らない）。 */
@Composable
private fun Dots(at: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val spoken = stringResource(R.string.setup_progress_cd, at + 1, SetupStep.entries.size)
    Row(modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        SetupStep.entries.forEach { s ->
            val w by animateDpAsState(if (s.ordinal == at) 20.dp else 7.dp, motion.fastSpatialSpec(), label = "setupDot")
            Box(Modifier.height(7.dp).width(w.coerceAtLeast(1.dp)).background(if (s.ordinal == at) colors.primary else colors.outlineVariant, CircleShape))
        }
    }
}

/** 見本の後ろは、いつも暗くした壁紙なので、文字は白。 */
private val OnBackdrop = OnWallpaper
private const val BACKDROP_DIM = 0.55f
private val TOP_BAR = 48.dp
private val SHEET_CORNER = 32.dp
private val SHEET_WIDTH = 600.dp
private val STAGE_CORNER = 26.dp
/** 見本の大きさの上限（画面に対する割合）。 */
private const val STAGE_MOST = 0.6f
private val POINT_OUTER = 20.dp
private val POINT_INNER = 6.dp
/** 既定のホームの確認が出なかったとみなすまで。 */
private const val NO_DIALOG_MS = 1500L

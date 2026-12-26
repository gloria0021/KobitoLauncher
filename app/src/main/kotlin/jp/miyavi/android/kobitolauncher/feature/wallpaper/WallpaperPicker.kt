package jp.miyavi.android.kobitolauncher.feature.wallpaper

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FLING_VELOCITY_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget
import jp.miyavi.android.kobitolauncher.feature.settings.ConnectedChoice
import jp.miyavi.android.kobitolauncher.feature.settings.StepTrack
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 選ぶ列に出す小さな絵。付属の絵は 1 回だけ読む。 */
private object Thumbnails {
    private val kept = HashMap<BundledWallpaper, ImageBitmap>()
    private const val SIDE = 280

    suspend fun of(context: Context, choice: WallpaperChoice): ImageBitmap? {
        val bundled = (choice as? WallpaperChoice.Bundled)?.wallpaper
        bundled?.let { kept[it] }?.let { return it }
        val image = withContext(Dispatchers.IO) {
            runCatching {
                val source = when (choice) {
                    is WallpaperChoice.Bundled -> ImageDecoder.createSource(context.resources, choice.wallpaper.image)
                    is WallpaperChoice.Photo -> ImageDecoder.createSource(context.contentResolver, choice.uri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val k = SIDE / minOf(info.size.width, info.size.height).toFloat()
                    if (k < 1f) decoder.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                }.asImageBitmap()
            }.getOrNull()
        }
        if (bundled != null && image != null) kept[bundled] = image
        return image
    }
}

/**
 * 壁紙を選ぶ列（FR-006・006c）。付属の 3 枚と、4 つ目の「写真から選ぶ」を同じ大きさで並べる。準備・ホームの長押し・設定で同じものを使う。
 * 写真は Android の写真の選択画面で選ぶ（許可は要らない）。
 */
@Composable
fun WallpaperChoices(chosen: WallpaperChoice?, onChoose: (WallpaperChoice) -> Unit, modifier: Modifier = Modifier) {
    val pick by rememberUpdatedState(onChoose)
    val haptics = LocalLauncherHaptics.current
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> uri?.let { pick(WallpaperChoice.Photo(it)) } }
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        BundledWallpaper.entries.forEach { w ->
            val choice = WallpaperChoice.Bundled(w)
            val on = chosen == choice
            val name = stringResource(w.title)
            Tile(choice, on, Modifier.weight(1f).semantics { contentDescription = name }) { if (!on) haptics.toggle(true); pick(choice) }
        }
        val photo = chosen as? WallpaperChoice.Photo
        Tile(photo, photo != null, Modifier.weight(1f)) { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}

/** 列の 1 つ。[choice] が null か写真なら「写真から選ぶ」。 */
@Composable
private fun Tile(choice: WallpaperChoice?, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val image by produceState<ImageBitmap?>(null, choice) { value = choice?.let { Thumbnails.of(context, it) } }
    val corner by animateDpAsState(if (on) TILE_CORNER_ON else TILE_CORNER, motion.fastSpatialSpec(), label = "wallpaperTile")
    val ring by animateFloatAsState(if (on) 1f else 0f, motion.defaultEffectsSpec(), label = "wallpaperRing")
    val photo = choice !is WallpaperChoice.Bundled
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    Box(
        modifier
            .height(TILE_HEIGHT)
            // 選んだ印は、色だけでなく形（角が丸くなり、離れた輪が付く）でも分かるようにする
            .border(RING * ring, colors.primary.copy(alpha = ring), RoundedCornerShape((corner + RING_GAP).coerceAtLeast(0.dp)))
            .padding((RING + RING_GAP / 2) * ring)
            .clip(shape)
            .background(if (photo) colors.primaryContainer else colors.surfaceContainerHighest)
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (photo) {
            if (image != null) Box(Modifier.fillMaxSize().background(colors.scrim.copy(alpha = PHOTO_SCRIM)))
            val ink = if (image != null) colors.inverseSurface.takeIf { it.luminanceAbove() } ?: colors.inverseOnSurface else colors.onPrimaryContainer
            Column(Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.s), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Icon(painterResource(R.drawable.ic_huge_image), contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                // 文字を大きくしている人でも、切れずに入る大きさまで縮める
                Text(
                    stringResource(R.string.wallpaper_from_photos), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium, color = ink, textAlign = TextAlign.Center, maxLines = 2,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize, stepSize = 0.5.sp),
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.Color.luminanceAbove() = red * 0.299f + green * 0.587f + blue * 0.114f > 0.5f

/** 透過効果の選び方（準備と壁紙のシートで同じ並び）。「なし」は透過効果のオフ。 */
enum class Translucency { Blur, Glass, None }

val LauncherSettings.effect: Translucency get() = when { !translucency -> Translucency.None; glassKind == GlassKind.Blur -> Translucency.Blur; else -> Translucency.Glass }

fun LauncherSettings.withEffect(e: Translucency) = copy(
    translucency = e != Translucency.None,
    glassKind = when (e) { Translucency.Blur -> GlassKind.Blur; Translucency.Glass -> GlassKind.Glass; Translucency.None -> glassKind },
)

@Composable
fun TranslucencyChoice(selected: Translucency, onSelect: (Translucency) -> Unit) = ConnectedChoice(
    listOf(Translucency.Blur to stringResource(R.string.glass_kind_blur), Translucency.Glass to stringResource(R.string.glass_kind_glass), Translucency.None to stringResource(R.string.setup_effect_none)),
    selected, onSelect, rest = MaterialTheme.colorScheme.surfaceContainerHighest,
)

/**
 * 壁紙と透過効果をまとめて決めるシート（specs/006-first-run FR-006c〜f）。ホームの長押しの「壁紙」と設定の「壁紙」で開く。
 * 変えると後ろのホームがその場で変わるが、保存する・端末の壁紙を変えるのは「設定」を押したときだけで、閉じる・戻る・外を押すと、
 * 全部が開く前に戻る。[settings] は開いたときの値だけを使う。[onTry] は試す見た目（null で元に戻す）、[onCommit] は決めた見た目、
 * [onFailed] は壁紙を設定できなかったとき。
 */
@Composable
fun WallpaperPickerSheet(
    settings: LauncherSettings,
    wallpaper: WallpaperState,
    powerSave: Boolean,
    windowBlur: Boolean,
    onTry: (LauncherSettings?) -> Unit,
    onCommit: (LauncherSettings) -> Unit,
    onDismiss: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.launcherApp
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val removed = rememberAnimationsRemoved()
    val haptics = LocalLauncherHaptics.current
    val spatial = LargeMotionScheme.defaultSpatialSpec<Float>()
    val progress = remember { Animatable(if (removed) 1f else 0f) }
    var height by remember { mutableFloatStateOf(1f) }
    /** 持ち手と見出しだけを残して下げている（後ろのホームを広く見る。調整したものは消えない）。 */
    var lowered by remember { mutableStateOf(false) }
    var header by remember { mutableFloatStateOf(0f) }
    val bar = rememberUpdatedState(WindowInsets.navigationBars.getBottom(density))
    /** 下げて止まる所の開き具合。 */
    fun low() = ((header + bar.value) / height).coerceIn(0f, 1f)
    var closing by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<WallpaperChoice?>(null) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val done by rememberUpdatedState(onDismiss)
    val failed by rememberUpdatedState(onFailed)
    val tryLook by rememberUpdatedState(onTry)
    val start = remember { settings }
    var look by remember { mutableStateOf(start) }
    fun tune(next: LauncherSettings) { if (closing) return; look = next; tryLook(next) }
    /** 決めた（片付けるときに、元の壁紙へ戻さない）。 */
    val decided = remember { booleanArrayOf(false) }
    DisposableEffect(app) { onDispose { if (!decided[0]) { tryLook(null); app.scope.launch { app.wallpaper.preview(null) } } } }

    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        if (!decided[0]) { tryLook(null); app.scope.launch { app.wallpaper.preview(null) } }
        scope.launch {
            // 途中で動きが取り消されても、必ず片付ける（閉じかけをつかむと、閉じることも戻すこともできなくなった。コードレビュー 2026-12-26）
            try { if (removed) progress.snapTo(0f) else progress.animateTo(0f, spatial, initialVelocity = velocity) } finally { done() }
        }
    }
    fun rest(low: Boolean, velocity: Float = 0f) {
        if (closing) return
        lowered = low
        scope.launch { (if (low) low() else 1f).let { if (removed) progress.snapTo(it) else progress.animateTo(it, spatial, initialVelocity = velocity) } }
    }
    LaunchedEffect(Unit) { if (!removed) progress.animateTo(1f, spatial) }
    PredictiveBackHandler(enabled = !closing) { events ->
        val from = if (lowered) low() else 1f
        try {
            events.collect { e -> progress.snapTo(from * (1f - e.progress * BACK_PEEK)) }
            close()
        } catch (e: CancellationException) {
            rest(lowered)
            throw e
        }
    }
    /** 決める。[target] が null なら、壁紙は選んでいない（透過効果とぼかしだけを保存する）。 */
    fun decide(target: WallpaperTarget?) {
        if (closing) return
        decided[0] = true
        if (look != start) onCommit(look) else tryLook(null)
        // 画面を離れても最後まで設定する（アプリの寿命のスコープ）
        val c = chosen
        if (target != null && c != null) app.scope.launch { if (!app.wallpaper.commit(c, target)) failed() }
        haptics.drop()
        close()
    }
    if (asking) TargetDialog(onDismiss = { asking = false }) { target -> asking = false; decide(target) }

    val title = stringResource(R.string.menu_pick_wallpaper)
    val fling = with(density) { FLING_VELOCITY_DP.dp.toPx() }
    Box(modifier.fillMaxSize().semantics { paneTitle = title }) {
        // 後ろは暗くもぼかしもしない（壁紙が替わるのを見せる）。押すと閉じる。下げて見ている間は、閉じずにシートを戻す（調整したものを消さない）
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(if (lowered) R.string.wallpaper_raise else R.string.cancel)) { if (lowered) rest(false) else close() })
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .widthIn(max = SHEET_WIDTH)
                .fillMaxWidth()
                .graphicsLayer {
                    height = size.height.coerceAtLeast(1f)
                    translationY = (1f - progress.value) * size.height
                }
                .clip(RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER))
                .background(colors.surfaceContainer)
                // シートの上は、後ろに指を渡さない。下へ引くと、持ち手と見出しを残して止まり、そこからさらに引くと閉じる
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .draggable(
                    rememberDraggableState { d -> if (!closing) scope.launch { progress.snapTo((progress.value - d / height).coerceIn(0f, 1f)) } }, Orientation.Vertical, enabled = !closing,
                    onDragStarted = { if (!closing) progress.stop() },
                    onDragStopped = { v ->
                        val low = low()
                        val p = progress.value
                        when {
                            closing -> Unit
                            v < -fling -> rest(false, -v / height)
                            // 下げた所から下へ払う・半分より下まで引くと閉じる
                            p < low * CLOSE_SHARE || v > fling && lowered && p <= low -> close(-v / height)
                            v > fling || p < (1f + low) / 2f -> rest(true, -v / height)
                            else -> rest(false, -v / height)
                        }
                    },
                )
                .navigationBarsPadding()
                .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.l),
        ) {
            // 持ち手と見出し。押しても、下げる・戻すができる
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { header = it.height.toFloat() }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                        onClickLabel = stringResource(if (lowered) R.string.wallpaper_raise else R.string.wallpaper_lower),
                    ) { rest(!lowered) },
            ) {
                Box(Modifier.fillMaxWidth().height(HANDLE_AREA), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = HANDLE_WIDTH, height = HANDLE_HEIGHT).background(colors.onSurfaceVariant.copy(alpha = 0.6f), CircleShape))
                }
                Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface, modifier = Modifier.padding(bottom = Spacing.l).semantics { heading() })
            }
            Column(
                // 下げている間は、見出しの下の物を画面の下の端に覗かせない
                Modifier.weight(1f, fill = false).fillMaxWidth().graphicsLayer { val low = low(); alpha = ((progress.value - low) / ((1f - low).coerceAtLeast(0.01f) * BODY_FADE)).coerceIn(0f, 1f) },
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
            // 文字を大きくしている・画面が低いときだけ、ここだけスクロールする（収まっていれば、下へ引くとシートが下がる）
            val scroll = rememberScrollState()
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll, enabled = scroll.canScrollForward || scroll.canScrollBackward),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                WallpaperChoices(chosen, onChoose = { c ->
                    if (!closing) {
                        chosen = c
                        scope.launch { if (!app.wallpaper.preview(c) && chosen == c) { chosen = app.wallpaper.trying; failed() } }
                    }
                })
                val on = look.translucency
                val glass = look.glassKind == GlassKind.Glass
                val canBlur = wallpaper is WallpaperState.Ready || windowBlur
                TranslucencyChoice(look.effect) { tune(look.withEffect(it)) }
                // 透過効果が思ったとおりに出ないときだけ、理由を 1 つ添える
                val reason = (wallpaper as? WallpaperState.Unavailable)?.reason
                val note = when {
                    on && powerSave -> R.string.glass_power_save
                    !canBlur -> if (on) R.string.glass_os_blur_off else R.string.wallpaper_adjust_unavailable
                    !on || reason == null -> null
                    reason == WallpaperState.Reason.LiveWallpaper -> R.string.wallpaper_state_live
                    reason == WallpaperState.Reason.ReadFailed -> R.string.wallpaper_state_failed
                    else -> R.string.wallpaper_pick_summary
                }
                if (note != null) Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                // 細かい調整は畳んでおく（はじめは、準備で見た形のまま。案 B。マスター指定 2026-12-26）
                MoreRow(more) { more = !more }
                AnimatedVisibility(
                    more,
                    enter = expandVertically(LargeMotionScheme.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                    exit = shrinkVertically(LargeMotionScheme.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        if (on) {
                            SheetSlider(stringResource(R.string.glass_strength), look.commonStrength, LauncherSettings.STRENGTH, 1) { tune(if (glass) look.copy(glassStrength = it) else look.copy(blurKindStrength = it)) }
                            // 今の種類の値（ガラスとぼかしで別に覚える。マスター指定 2026-12-18）
                            SheetSlider(stringResource(R.string.glass_opacity), look.commonOpacity, LauncherSettings.OPACITY, 5, suffix = "%") { tune(if (glass) look.copy(glassKindOpacity = it) else look.copy(blurKindOpacity = it)) }
                        }
                        SheetSlider(stringResource(R.string.wallpaper_blur), look.wallpaperBlur, LauncherSettings.WALLPAPER_BLUR, 1, enabled = canBlur) { tune(look.copy(wallpaperBlur = it)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { close() }) { Text(stringResource(R.string.wallpaper_close)) }
                Button(onClick = { if (chosen != null) asking = true else decide(null) }, enabled = chosen != null || look != start) { Text(stringResource(R.string.wallpaper_set)) }
            }
            }
        }
    }
}

/** 細かい調整を開く・畳む行。印は開くと上を向く。 */
@Composable
private fun MoreRow(open: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (open) -90f else 90f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "wallpaperMore")
    val state = stringResource(if (open) R.string.wallpaper_more_open else R.string.wallpaper_more_closed)
    Row(
        Modifier.clip(RoundedCornerShape(TILE_CORNER)).clickable(role = Role.Button, onClick = onClick).semantics { stateDescription = state }
            .heightIn(min = Dimens.minTouchTarget).padding(horizontal = Spacing.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(stringResource(R.string.wallpaper_more), style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Icon(painterResource(R.drawable.ic_huge_chevron_right), contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn })
    }
}

/** シートの中の 1 行のスライダー（名前・つまみ・値を横に並べて、後ろのホームを広く見せる）。段の触感は設定と同じ。 */
@Composable
private fun SheetSlider(label: String, value: Int, range: IntRange, step: Int, enabled: Boolean = true, suffix: String = "", onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Text(label, Modifier.weight(LABEL_SHARE), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, maxLines = 2)
        StepTrack(value, range, step, onChange, onFinished = {}, enabled = enabled, modifier = Modifier.weight(1f - LABEL_SHARE - VALUE_SHARE).semantics { contentDescription = label })
        Text("$value$suffix", Modifier.weight(VALUE_SHARE), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1)
    }
}

/** シートのスライダーの、名前と値に使う幅の割合。 */
private const val LABEL_SHARE = 0.32f
private const val VALUE_SHARE = 0.16f

/** 設定する場所（ホーム画面／ホーム画面とロック画面）を聞く。 */
@Composable
private fun TargetDialog(onDismiss: () -> Unit, onChoose: (WallpaperTarget) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_huge_image), contentDescription = null) },
        title = { Text(stringResource(R.string.wallpaper_target_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                TargetRow(R.drawable.ic_huge_home, stringResource(R.string.wallpaper_target_home), first = true) { onChoose(WallpaperTarget.Home) }
                TargetRow(R.drawable.ic_huge_lock, stringResource(R.string.wallpaper_target_home_lock), first = false) { onChoose(WallpaperTarget.HomeAndLock) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** 選択肢の 1 行（M3 Expressive のつながったリストの形。外側の角を大きく、内側を小さく）。 */
@Composable
private fun TargetRow(icon: Int, label: String, first: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val outer = 20.dp
    val inner = 4.dp
    val shape = if (first) RoundedCornerShape(outer, outer, inner, inner) else RoundedCornerShape(inner, inner, outer, outer)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .heightIn(min = Dimens.minTouchTarget + Spacing.s)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
    }
}

private val TILE_HEIGHT = 84.dp
private val TILE_CORNER = 18.dp
private val TILE_CORNER_ON = 26.dp
private val RING = 3.dp
private val RING_GAP = 3.dp
private const val PHOTO_SCRIM = 0.45f
private val SHEET_CORNER = 28.dp
private val SHEET_WIDTH = 560.dp
/** 下げて止まる所の、どこまで引いたら閉じるか（止まる所の開き具合に対する割合）。 */
private const val CLOSE_SHARE = 0.5f
/** 見出しの下の物が、上げきるまでのどこで濃くなりきるか。 */
private const val BODY_FADE = 0.5f
/** 持ち手の大きさと、持ち手に使う高さ。 */
private val HANDLE_WIDTH = 36.dp
private val HANDLE_HEIGHT = 4.dp
private val HANDLE_AREA = 28.dp
/** 予測型「戻る」の途中で下がる量。 */
private const val BACK_PEEK = 0.15f

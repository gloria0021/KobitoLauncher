package jp.miyavi.android.kobitolauncher.feature.wallpaper

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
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
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget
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

/**
 * ホームと設定から壁紙を選ぶシート（FR-006c〜e）。選ぶと後ろの壁紙がその場で替わるが、端末の壁紙を変えるのは「設定」を押したときだけで、
 * 閉じる・戻る・外を押すと、開く前の壁紙に戻る。[onFailed] は、設定できなかったとき。
 */
@Composable
fun WallpaperPickerSheet(onDismiss: () -> Unit, onFailed: () -> Unit, modifier: Modifier = Modifier) {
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
    var closing by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<WallpaperChoice?>(null) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val done by rememberUpdatedState(onDismiss)
    val failed by rememberUpdatedState(onFailed)
    /** 決めた（片付けるときに、元の壁紙へ戻さない）。 */
    val decided = remember { booleanArrayOf(false) }
    DisposableEffect(app) { onDispose { if (!decided[0]) app.scope.launch { app.wallpaper.preview(null) } } }

    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        if (!decided[0]) app.scope.launch { app.wallpaper.preview(null) }
        scope.launch {
            if (removed) progress.snapTo(0f) else progress.animateTo(0f, spatial, initialVelocity = velocity)
            done()
        }
    }
    LaunchedEffect(Unit) { if (!removed) progress.animateTo(1f, spatial) }
    PredictiveBackHandler(enabled = !closing) { events ->
        try {
            events.collect { e -> progress.snapTo(1f - e.progress * BACK_PEEK) }
            close()
        } catch (e: CancellationException) {
            scope.launch { progress.animateTo(1f, spatial) }
            throw e
        }
    }
    if (asking) TargetDialog(onDismiss = { asking = false }) { target ->
        asking = false
        decided[0] = true
        // 画面を離れても最後まで設定する（アプリの寿命のスコープ）
        app.scope.launch { if (!app.wallpaper.commit(target)) failed() }
        haptics.drop()
        close()
    }

    val title = stringResource(R.string.menu_pick_wallpaper)
    val fling = with(density) { FLING_VELOCITY_DP.dp.toPx() }
    Box(modifier.fillMaxSize().semantics { paneTitle = title }) {
        // 後ろは暗くもぼかしもしない（壁紙が替わるのを見せる）。押すと閉じる
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.cancel)) { close() })
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = SHEET_WIDTH)
                .fillMaxWidth()
                .graphicsLayer {
                    height = size.height.coerceAtLeast(1f)
                    translationY = (1f - progress.value) * size.height
                }
                .clip(RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER))
                .background(colors.surfaceContainer)
                // シートの上は、後ろに指を渡さない。下へ引くと閉じる
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .draggable(
                    rememberDraggableState { d -> scope.launch { progress.snapTo((progress.value - d / height).coerceIn(0f, 1f)) } }, Orientation.Vertical,
                    onDragStarted = { progress.stop() },
                    onDragStopped = { v -> if (v > fling || v >= 0f && progress.value < DISMISS_THRESHOLD) close(-v / height) else progress.animateTo(1f, spatial, initialVelocity = -v / height) },
                )
                .navigationBarsPadding()
                .padding(horizontal = Spacing.xl, vertical = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface, modifier = Modifier.semantics { heading() })
            WallpaperChoices(chosen, onChoose = { c ->
                val before = chosen
                chosen = c
                scope.launch { if (!app.wallpaper.preview(c)) { if (chosen == c) chosen = before; failed() } }
            })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { close() }) { Text(stringResource(R.string.wallpaper_close)) }
                Button(onClick = { asking = true }, enabled = chosen != null) { Text(stringResource(R.string.wallpaper_set)) }
            }
        }
    }
}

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
/** これより下がっていたら、離すと閉じる。 */
private const val DISMISS_THRESHOLD = 0.75f
/** 予測型「戻る」の途中で下がる量。 */
private const val BACK_PEEK = 0.15f

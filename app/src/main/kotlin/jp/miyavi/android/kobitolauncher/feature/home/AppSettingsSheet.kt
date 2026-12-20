package jp.miyavi.android.kobitolauncher.feature.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.ReportWindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.backdropBlur
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.effectiveColor
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.IconOverride
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class AppSettingsPage { Main, Swipe, Icon }

/**
 * アプリ設定（案 A「ヒーローとまとまった一覧」。マスター選択 2026-12-20。モック kobitolauncher-app-settings）。
 * アイコンの長押しのメニューの「アプリ設定」から開く下のシート。見出しはアイコンを M3 Expressive の形（クッキー）の台に載せ、
 * 名前は押すとその場で入力欄になる。下は区切られた一覧（外の角は大きく、内の角は小さく、押すと丸くなる）で、
 * スワイプ（押すとシートの中で選択のページへ）、アプリ一覧に表示（スイッチ）、アプリ情報（外の画面）。
 * 開く・切り替える・外へ出るの違いは右端の印（＞・スイッチ・↗）で分かる。
 * 位置は Animatable で持ち、引く・払う・予測型「戻る」の途中でもつかめる（AGENTS.md 2.8。ウィジェットの一覧と同じ）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppSettingsSheet(
    entry: AppEntry,
    shown: Boolean,
    swipeTarget: AppKey?,
    swipeApps: List<AppEntry>,
    spec: IconSpec,
    iconOverride: IconOverride?,
    globalPack: String?,
    onRename: (String) -> Unit,
    onIcon: (IconOverride?) -> Unit,
    onSwipe: (AppKey?) -> Unit,
    onShown: (Boolean) -> Unit,
    onAppInfo: (Rect) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val spatial = LargeMotionScheme.defaultSpatialSpec<Float>()
    val progress = remember { Animatable(0f) }
    /**
     * 見えているシートの高さ（px）。ページを移るときはこの値だけをばねで動かし、面は大きさを変えずに位置を、中身は切り抜きを変える
     * （高さそのものを毎フレーム変えると、透過効果の面が影とぼかしを毎フレーム作り直してカクついた。マスター指摘 2026-12-20）。
     */
    val visible = remember { Animatable(0f) }
    fun heightPx(): Float = visible.value.coerceAtLeast(1f)
    val pageHeights = remember { androidx.compose.runtime.mutableStateMapOf<AppSettingsPage, Int>() }
    var contentPx by remember { mutableStateOf(0) }
    var pagesPx by remember { mutableStateOf(0) }
    var closing by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(AppSettingsPage.Main) }
    val focusManager = LocalFocusManager.current

    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        focusManager.clearFocus()
        scope.launch {
            progress.animateTo(0f, spatial, initialVelocity = velocity)
            onDismiss()
        }
    }
    // 見えるシートの高さの目標: 持ち手＋今のページ＋下の余白（ナビゲーションバー・キーボード）
    val handlePx = with(density) { HANDLE_AREA.roundToPx() }
    val target = pageHeights[page]?.let { it + handlePx + (contentPx - pagesPx).coerceAtLeast(0) }
    var shownPage by remember { mutableStateOf<AppSettingsPage?>(null) }
    // ページを移る動きの途中で目標が変わった（中身を測り直した）ときも、跳ばずにばねを続ける
    var settling by remember { mutableStateOf(false) }
    LaunchedEffect(target) {
        val t = target?.toFloat() ?: return@LaunchedEffect
        if (shownPage == null) {
            // 初めて測れたら、その高さで下から出す
            visible.snapTo(t)
            shownPage = page
            progress.animateTo(1f, spatial)
        } else if (shownPage != page || settling) {
            // ページを移った: 高さはばね（大きいものは弾ませない）
            shownPage = page
            settling = true
            visible.animateTo(t, spatial)
            settling = false
        } else {
            // キーボードの出入りなど、同じページの中の変化はそのまま付いていく
            visible.snapTo(t)
        }
    }
    PredictiveBackHandler(enabled = !closing) { events ->
        try {
            events.collect { e -> progress.snapTo(1f - e.progress * BACK_PEEK) }
            close()
        } catch (e: CancellationException) {
            progress.animateTo(1f, spatial)
            throw e
        }
    }
    // 選択のページからの「戻る」は、シートを閉じずに最初のページへ（後に置いた方が先に受ける）
    BackHandler(enabled = !closing && page != AppSettingsPage.Main) { page = AppSettingsPage.Main }

    val dragState = rememberDraggableState { delta ->
        scope.launch { progress.snapTo((progress.value - delta / heightPx()).coerceIn(0f, 1f)) }
    }
    val dismissVelocity = with(density) { DISMISS_VELOCITY_DP.dp.toPx() }

    // 後ろの壁紙は開く割合で OS がぼかす（ページの中身は backdropBlur）
    ReportWindowDepth { progress.value }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .backdropBlur(6)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
        )
        val shape = RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER)
        // 面の透過効果は中身と別の層に置く（スクロールのたびに描き直さない）
        val sheetSpec = commonSpec(CommonOpacity.settingsSheet)
        val sheetFace = sheetSpec.effectiveColor()
        // 面: 使える高さいっぱいの大きさで固定し、見えている高さの所まで上げる（大きさは変えない）
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = Spacing.xl)
                .graphicsLayer {
                    translationY = size.height - visible.value + (1f - progress.value) * visible.value
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Box(Modifier.fillMaxSize().glassSurface(sheetSpec, shape))
            // 持ち手: ここを引くと閉じる
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(HANDLE_AREA)
                    .draggable(
                        dragState,
                        Orientation.Vertical,
                        onDragStarted = { progress.stop() },
                        onDragStopped = { v ->
                            val perSecond = -v / heightPx()
                            if (v > dismissVelocity || (v >= 0f && progress.value < DISMISS_THRESHOLD)) close(perSecond)
                            else progress.animateTo(1f, spatial, initialVelocity = perSecond)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(2.dp)),
                )
            }
        }
        // 中身: 下に置き、見えている高さより上は描かない（切り抜きは描く所で読む。再配置しない）
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = (1f - progress.value) * visible.value }
                .onSizeChanged { contentPx = it.height }
                .drawWithContent {
                    val top = size.height - (visible.value - handlePx)
                    clipRect(top = top) { this@drawWithContent.drawContent() }
                },
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.onSizeChanged { pagesPx = it.height },
                    contentAlignment = Alignment.BottomCenter,
                    transitionSpec = {
                        val forward = targetState != AppSettingsPage.Main
                        val enterSpec = LargeMotionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                        (slideInHorizontally(enterSpec) { w -> if (forward) w / 3 else -w / 3 } + fadeIn(LargeMotionScheme.defaultEffectsSpec()))
                            .togetherWith(slideOutHorizontally(enterSpec) { w -> if (forward) -w / 3 else w / 3 } + fadeOut(LargeMotionScheme.fastEffectsSpec()))
                            // 高さは上の visible で見せる（ここでは大きさを動かさない）
                            .using(SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() })
                    },
                    label = "appSettingsPage",
                ) { p ->
                  Box(Modifier.onSizeChanged { pageHeights[p] = it.height }) {
                    when (p) {
                        AppSettingsPage.Main -> MainPage(
                            entry = entry,
                            shown = shown,
                            swipeTarget = swipeTarget?.let { key -> swipeApps.firstOrNull { it.key == key } },
                            spec = spec,
                            face = sheetFace,
                            onRename = onRename,
                            onIcon = { page = AppSettingsPage.Icon },
                            onSwipe = { page = AppSettingsPage.Swipe },
                            onShown = onShown,
                            onAppInfo = { bounds -> onAppInfo(bounds); close() },
                        )
                        AppSettingsPage.Icon -> Column(Modifier.padding(bottom = Spacing.l)) {
                            SubPageHeader(stringResource(R.string.app_settings_icon), sheetFace) { page = AppSettingsPage.Main }
                            IconPickerPage(
                                entry = entry,
                                current = iconOverride,
                                globalPack = globalPack,
                                spec = spec,
                                under = sheetFace,
                                gridMaxHeight = PICKER_LIST_MAX,
                                onPick = onIcon,
                            )
                        }
                        AppSettingsPage.Swipe -> Column(Modifier.padding(bottom = Spacing.l)) {
                            SubPageHeader(stringResource(R.string.app_settings_swipe), sheetFace) { page = AppSettingsPage.Main }
                            Spacer(Modifier.height(Spacing.s))
                            SwipePickerPage(
                                source = entry,
                                current = swipeTarget,
                                apps = swipeApps,
                                spec = spec,
                                onPick = onSwipe,
                                listMaxHeight = PICKER_LIST_MAX,
                                under = sheetFace,
                            )
                        }
                    }
                  }
                }
            }
        }
    }
}

/** シートの中のページの見出し（左に戻る矢印）。 */
@Composable
private fun SubPageHeader(title: String, face: Color, onBack: () -> Unit) {
    val band = rememberGlassBand()
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.xs, end = Spacing.l, bottom = Spacing.s).glassBand(band),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassInk(face, band) {
            Box(
                Modifier
                    .size(MIN_TOUCH)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_huge_arrow_left),
                    contentDescription = stringResource(R.string.app_settings_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.onGlass(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MainPage(
    entry: AppEntry,
    shown: Boolean,
    swipeTarget: AppEntry?,
    spec: IconSpec,
    face: Color,
    onRename: (String) -> Unit,
    onIcon: () -> Unit,
    onSwipe: () -> Unit,
    onShown: (Boolean) -> Unit,
    onAppInfo: (Rect) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.xl)) {
        NameHeader(entry, spec, face, onRename, onIcon)
        Spacer(Modifier.height(Spacing.l))
        // スワイプと表示は 1 つのまとまり、アプリ情報（外の画面）は別のまとまり
        SettingRow(
            polygon = MaterialShapes.Clover4Leaf,
            badge = colors.primaryContainer,
            onBadge = colors.onPrimaryContainer,
            icon = R.drawable.ic_huge_touch,
            title = stringResource(R.string.app_settings_swipe),
            summary = swipeTarget?.let { stringResource(R.string.app_settings_swipe_target, it.label) } ?: stringResource(R.string.app_settings_swipe_none),
            first = true,
            last = false,
            onClick = { onSwipe() },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = swipeTarget,
                    contentKey = { it?.key },
                    transitionSpec = {
                        (scaleIn(motion.defaultSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.defaultEffectsSpec()))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    },
                    label = "appSettingsSwipeTarget",
                ) { t ->
                    if (t != null) {
                        val image = rememberAppIcon(t, spec)
                        Box(Modifier.size(TRAIL_ICON)) { image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
                    } else {
                        Text(
                            stringResource(R.string.app_settings_swipe_unset),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .border(1.dp, colors.outlineVariant, CircleShape)
                                .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
                        )
                    }
                }
                Icon(painterResource(R.drawable.ic_huge_chevron_right), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(SEGMENT_GAP))
        val toggle = withToggleHaptics { on -> onShown(on) }
        SettingRow(
            polygon = MaterialShapes.SoftBurst,
            badge = colors.tertiaryContainer,
            onBadge = colors.onTertiaryContainer,
            icon = if (shown) R.drawable.ic_huge_view else R.drawable.ic_huge_view_off,
            title = stringResource(R.string.app_settings_show),
            summary = stringResource(if (shown) R.string.app_settings_show_on else R.string.app_settings_show_off),
            first = false,
            last = true,
            toggle = shown,
            onClick = { toggle(!shown) },
        ) {
            Switch(
                checked = shown,
                onCheckedChange = null,
                thumbContent = if (shown) ({ Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) else null,
            )
        }
        Spacer(Modifier.height(Spacing.m))
        var infoBounds by remember { mutableStateOf(Rect.Zero) }
        SettingRow(
            polygon = MaterialShapes.Cookie4Sided,
            badge = colors.secondaryContainer,
            onBadge = colors.onSecondaryContainer,
            icon = R.drawable.ic_huge_app_info,
            title = stringResource(R.string.menu_app_info),
            summary = stringResource(R.string.app_settings_info_summary),
            first = true,
            last = true,
            modifier = Modifier.onGloballyPositioned { infoBounds = it.boundsInRoot() },
            onClick = { onAppInfo(infoBounds) },
        ) {
            Icon(painterResource(R.drawable.ic_huge_arrow_up_right), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

/** アイコンを Expressive の形の台に載せた見出しと名前。名前は押すとその場で入力欄になる（フォルダの名前の変更と同じ作法）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NameHeader(entry: AppEntry, spec: IconSpec, face: Color, onRename: (String) -> Unit, onIcon: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var text by remember(entry.label) { mutableStateOf(entry.label) }
    val latestText = rememberUpdatedState(text)
    val latestLabel = rememberUpdatedState(entry.label)
    val latestEditing = rememberUpdatedState(editing)
    // 入力の途中でシートを閉じても、打った名前は残す
    DisposableEffect(Unit) {
        onDispose { if (latestEditing.value && latestText.value.trim() != latestLabel.value) onRename(latestText.value) }
    }
    fun done() {
        onRename(text)
        editing = false
    }
    val band = rememberGlassBand()
    val image = rememberAppIcon(entry, spec)
    Column(
        Modifier.fillMaxWidth().glassBand(band),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // アイコンを押すとアイコンを選ぶページへ（右下の小さな印で、押せることを示す。プロフィールの写真と同じ作法）
        val changeIcon = stringResource(R.string.app_settings_change_icon)
        val haloInteraction = remember { MutableInteractionSource() }
        val haloPressed by haloInteraction.collectIsPressedAsState()
        val haloTurn by animateFloatAsState(if (haloPressed) BADGE_TURN else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "appSettingsHaloTurn")
        Box(
            Modifier
                .size(HALO)
                .clip(CircleShape)
                .clickable(interactionSource = haloInteraction, indication = null, role = Role.Button, onClickLabel = changeIcon, onClick = onIcon)
                .semantics { contentDescription = changeIcon },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = haloTurn }
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            )
            Box(Modifier.size(HERO_ICON).align(Alignment.Center)) { image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(HALO_BADGE_INSET)
                    .size(HALO_BADGE)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_huge_image), contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(Spacing.m))
        GlassInk(face, band) {
            val colors = MaterialTheme.colorScheme
            val renameLabel = stringResource(R.string.app_settings_rename)
            if (!editing) {
                Row(
                    Modifier.heightIn(min = MIN_TOUCH),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    Text(
                        entry.label,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold).onGlass(),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(onClickLabel = renameLabel) { text = entry.label; editing = true },
                    )
                    Box(
                        Modifier
                            .size(MIN_TOUCH)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = renameLabel) { text = entry.label; editing = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(EDIT_BUTTON).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_huge_edit), contentDescription = renameLabel, tint = colors.onSecondaryContainer, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(LauncherSettings.APP_LABEL_MAX) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { done() }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        decorationBox = { inner ->
                            Box(
                                Modifier
                                    .heightIn(min = FIELD_HEIGHT)
                                    .background(colors.onSurface.copy(alpha = FIELD_ALPHA), CircleShape)
                                    .border(2.dp, colors.primary, CircleShape)
                                    .padding(horizontal = Spacing.l),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (text.isEmpty()) Text(entry.originalLabel, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                                inner()
                            }
                        },
                    )
                    Box(
                        Modifier
                            .size(FIELD_HEIGHT)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.folder_rename_done)) { done() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_huge_check), contentDescription = stringResource(R.string.folder_rename_done), tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            // 変えた名前は 1 回の操作で元に戻せる
            AnimatedVisibility(
                visible = entry.renamed && !editing,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                label = "appSettingsResetName",
            ) {
                Box(Modifier.padding(top = Spacing.xs)) {
                    Text(
                        stringResource(R.string.app_settings_reset_name, entry.originalLabel),
                        style = MaterialTheme.typography.labelLarge.onGlass(),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .heightIn(min = CHIP_HEIGHT)
                            .clip(CircleShape)
                            .border(1.dp, colors.outlineVariant, CircleShape)
                            .clickable(role = Role.Button) { onRename(entry.originalLabel) }
                            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    )
                }
            }
        }
    }
}

/**
 * 区切られた一覧の 1 行（M3 Expressive）。[first]・[last] の外の角は大きく、内の角は小さく、押すと 4 つとも丸くなる。
 * 角は描く所で読み、押した間も再構成しない（AGENTS.md 2.8）。印は Expressive の形の台に載せ、押すと台が回る。
 * [toggle] があればスイッチの行（行全体で切り替わる）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingRow(
    polygon: RoundedPolygon,
    badge: Color,
    onBadge: Color,
    icon: Int,
    title: String,
    summary: String,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    toggle: Boolean? = null,
    trailing: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val top = remember { Animatable(if (first) SEGMENT_OUTER else SEGMENT_INNER, Dp.VectorConverter) }
    val bottom = remember { Animatable(if (last) SEGMENT_OUTER else SEGMENT_INNER, Dp.VectorConverter) }
    val cornerSpec = motion.fastSpatialSpec<Dp>()
    LaunchedEffect(pressed) {
        launch { top.animateTo(if (pressed || first) SEGMENT_OUTER else SEGMENT_INNER, cornerSpec) }
        launch { bottom.animateTo(if (pressed || last) SEGMENT_OUTER else SEGMENT_INNER, cornerSpec) }
    }
    val container by animateColorAsState(
        if (pressed) colors.surfaceContainerHighest else colors.surfaceContainerHigh,
        motion.defaultEffectsSpec(),
        label = "appSettingsRowColor",
    )
    val turn by animateFloatAsState(if (pressed) BADGE_TURN else 0f, motion.defaultSpatialSpec(), label = "appSettingsBadgeTurn")
    val action = if (toggle != null) Modifier.toggleable(value = toggle, interactionSource = interaction, indication = null, role = Role.Switch) { onClick() }
    else Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .drawBehind {
                val t = top.value.toPx()
                val b = bottom.value.toPx()
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f, top = 0f, right = size.width, bottom = size.height,
                            topLeftCornerRadius = CornerRadius(t, t), topRightCornerRadius = CornerRadius(t, t),
                            bottomRightCornerRadius = CornerRadius(b, b), bottomLeftCornerRadius = CornerRadius(b, b),
                        ),
                    )
                }
                drawPath(path, container.copy(alpha = ROW_ALPHA))
            }
            .then(action)
            .semantics(mergeDescendants = true) { }
            .padding(start = Spacing.s, end = Spacing.l, top = Spacing.s, bottom = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Box(
            Modifier
                .size(BADGE)
                .graphicsLayer { rotationZ = turn }
                .background(badge, polygon.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = onBadge, modifier = Modifier.size(BADGE_ICON).graphicsLayer { rotationZ = -turn })
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        trailing()
    }
}

private val SHEET_CORNER = 32.dp
private val HANDLE_AREA = 28.dp
/** アイコンの台（クッキー）とアイコンの大きさ。 */
private val HALO = 104.dp
private val HALO_BADGE = 32.dp
private val HALO_BADGE_INSET = 4.dp
private val HERO_ICON = 68.dp
private val EDIT_BUTTON = 36.dp
private val MIN_TOUCH = 48.dp
private val FIELD_HEIGHT = 48.dp
private const val FIELD_ALPHA = 0.08f
private val CHIP_HEIGHT = 32.dp
/** 区切られた一覧（ウィジェットの一覧と同じ角）。 */
private val SEGMENT_OUTER = 24.dp
private val SEGMENT_INNER = 6.dp
private val SEGMENT_GAP = 2.dp
private val ROW_MIN_HEIGHT = 72.dp
private const val ROW_ALPHA = 0.85f
private val BADGE = 44.dp
private val BADGE_ICON = 20.dp
private const val BADGE_TURN = 30f
private val TRAIL_ICON = 30.dp
private val PICKER_LIST_MAX = 360.dp
/** シートを引いて閉じる境（開いている割合）と速さ（dp/秒）、予測型「戻る」で下がる量。 */
private const val DISMISS_THRESHOLD = 0.75f
private const val DISMISS_VELOCITY_DP = 600f
private const val BACK_PEEK = 0.15f

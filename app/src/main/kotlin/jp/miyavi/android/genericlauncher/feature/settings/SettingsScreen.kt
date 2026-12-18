package jp.miyavi.android.genericlauncher.feature.settings

import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import jp.miyavi.android.genericlauncher.feature.drawer.searchBarSurface
import jp.miyavi.android.genericlauncher.feature.home.labelStyle
import jp.miyavi.android.genericlauncher.core.designsystem.OnWallpaper
import jp.miyavi.android.genericlauncher.core.model.AppItem
import jp.miyavi.android.genericlauncher.core.designsystem.DRAWER_CORNER
import jp.miyavi.android.genericlauncher.feature.home.rememberIconSpec
import jp.miyavi.android.genericlauncher.feature.home.rememberAppIcon
import jp.miyavi.android.genericlauncher.core.icons.IconSpec
import jp.miyavi.android.genericlauncher.core.apps.AppEntry
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import jp.miyavi.android.genericlauncher.core.designsystem.commonSpec
import jp.miyavi.android.genericlauncher.core.designsystem.CommonOpacity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.width
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import jp.miyavi.android.genericlauncher.core.designsystem.LargeMotionScheme
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import jp.miyavi.android.genericlauncher.core.model.ColorTheme
import jp.miyavi.android.genericlauncher.core.designsystem.DefaultCustomSeed
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.chrisbanes.haze.rememberHazeState
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.wallpaper.blurPermissionIntent
import jp.miyavi.android.genericlauncher.core.wallpaper.wallpaperPickerIntent
import jp.miyavi.android.genericlauncher.core.wallpaper.rememberBlurPermissionPrompt
import jp.miyavi.android.genericlauncher.core.badges.BadgeListenerService
import jp.miyavi.android.genericlauncher.core.designsystem.Dimens
import jp.miyavi.android.genericlauncher.core.designsystem.GlassEnvironment
import jp.miyavi.android.genericlauncher.core.designsystem.HAZE_KEY_WALLPAPER
import jp.miyavi.android.genericlauncher.core.designsystem.LocalGlass
import jp.miyavi.android.genericlauncher.core.designsystem.Spacing
import jp.miyavi.android.genericlauncher.core.designsystem.composeShape
import jp.miyavi.android.genericlauncher.core.designsystem.glassSource
import jp.miyavi.android.genericlauncher.core.designsystem.glassSurface
import jp.miyavi.android.genericlauncher.core.designsystem.rememberDetentFeedback
import jp.miyavi.android.genericlauncher.core.designsystem.toSpec
import jp.miyavi.android.genericlauncher.core.designsystem.toDrawerSpec
import jp.miyavi.android.genericlauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.genericlauncher.core.gestures.LauncherGestureService
import jp.miyavi.android.genericlauncher.core.model.AppKey
import jp.miyavi.android.genericlauncher.core.model.BadgeStyle
import jp.miyavi.android.genericlauncher.core.model.GlassKind
import jp.miyavi.android.genericlauncher.core.model.IconShape
import jp.miyavi.android.genericlauncher.core.model.LauncherSettings
import jp.miyavi.android.genericlauncher.core.model.SurfaceKind
import jp.miyavi.android.genericlauncher.core.model.SurfaceStyle
import jp.miyavi.android.genericlauncher.core.store.BackupCodec
import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperState
import jp.miyavi.android.genericlauncher.feature.home.GridPlacement
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.launcherApp
    val stored by app.store.settings.collectAsStateWithLifecycle(LauncherSettings())
    val hidden by app.store.hidden.collectAsStateWithLifecycle(emptySet())
    val apps by app.apps.apps.collectAsStateWithLifecycle()
    val wallpaper by app.wallpaper.state.collectAsStateWithLifecycle()
    val powerSave by app.powerSave.powerSave.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // 動かしている間の値（見本はこれで描き、指を離したら保存する。FR-039）
    var draft by remember { mutableStateOf<LauncherSettings?>(null) }
    LaunchedEffect(stored) { if (draft == stored) draft = null }
    val s = draft ?: stored
    fun preview(next: LauncherSettings) { draft = next }
    fun commit(next: LauncherSettings = s) {
        draft = next
        scope.launch { app.store.updateSettings { next } }
    }

    // 許可の状態は画面に戻るたびに見直す
    var filesGranted by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var notifGranted by remember { mutableStateOf(false) }
    var gestureGranted by remember { mutableStateOf(false) }
    var defaultHome by remember { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            filesGranted = Environment.isExternalStorageManager()
            app.wallpaper.refresh()
            notifGranted = context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(ComponentName(context, BadgeListenerService::class.java))
            gestureGranted = LauncherGestureService.isEnabled
            defaultHome = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
    }

    // ガラス・ぼかしを触ったとき、許可が無ければ聞く（マスター指定 2026-12-18）
    val blurPrompt = rememberBlurPermissionPrompt()
    fun askBlur() { blurPrompt.askIfNeeded() }

    var message by remember { mutableStateOf<String?>(null) }
    var customColorDialog by remember { mutableStateOf(false) }
    if (customColorDialog) {
        CustomColorDialog(
            initial = s.customSeedArgb ?: DefaultCustomSeed.toArgb(),
            onDismiss = { customColorDialog = false },
            onSave = { argb ->
                customColorDialog = false
                commit(s.copy(colorTheme = ColorTheme.Custom, customSeedArgb = argb))
            },
        )
    }
    var importText by remember { mutableStateOf<String?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val (layout, hiddenSet, settings) = app.store.snapshot()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(BackupCodec.encode(layout, hiddenSet, settings, System.currentTimeMillis()).toByteArray()) }
                }.isSuccess
            }
            message = resources.getString(if (ok) R.string.backup_exported else R.string.backup_invalid)
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            importText = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull() }
            if (importText == null) message = resources.getString(R.string.backup_invalid)
        }
    }

    val iconSpec = rememberIconSpec(s.iconShape, s.themedIcons)
    // アイコンの見本に出すアプリ（ホームの 1 ページ目から 8 つ。足りなければアプリ一覧の頭から）
    val layout by app.store.layout.collectAsStateWithLifecycle(null)
    val previewApps = remember(layout, apps) {
        val all = apps.orEmpty()
        val onHome = layout?.pages?.firstOrNull()?.items.orEmpty().filterIsInstance<AppItem>()
            .mapNotNull { item -> all.firstOrNull { it.component.packageName == item.app.packageName && it.component.className == item.app.className } }
        (onHome + all).distinctBy { it.component }.take(ICON_PREVIEW_COUNT)
    }
    // ドックの見本に出すアプリ（今のドックの並び。数の設定に合わせて切る・足す）
    val dockApps = remember(layout, apps, s.dockSize) {
        val all = apps.orEmpty()
        val dock = layout?.dock.orEmpty().map { item ->
            (item as? AppItem)?.let { a -> all.firstOrNull { it.component.packageName == a.app.packageName && it.component.className == a.app.className } }
        }
        List(s.dockSize) { i -> dock.getOrNull(i) }
    }

    // 階層（最初の画面は項目の一覧、押すとその項目のページ。非表示のアプリはアプリ一覧の下の 3 階層目。マスター指定 2026-12-18）
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    val backProgress = remember { Animatable(0f) }
    PredictiveBackHandler(enabled = page != null) { events ->
        try {
            events.collect { e -> backProgress.snapTo(e.progress) }
            page = page?.parent
            backProgress.snapTo(0f)
        } catch (e: CancellationException) {
            backProgress.animateTo(0f, LargeMotionScheme.fastSpatialSpec())
            throw e
        }
    }

    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(page?.title ?: R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = { if (page != null) page = page?.parent else onBack() }) {
                        Icon(painterResource(R.drawable.ic_huge_arrow_left), contentDescription = stringResource(R.string.back_cd))
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        val spatial = LargeMotionScheme.defaultSpatialSpec<IntOffset>()
        val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState.depth() > initialState.depth()
                (slideInHorizontally(spatial) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(effects)) togetherWith
                    (slideOutHorizontally(spatial) { w -> if (forward) -w / 4 else w / 4 } + fadeOut(fastEffects))
            },
            label = "settingsPage",
        ) { current ->
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // 予測型「戻る」の途中は、ページを少し右へ寄せて縮める
                        if (current != null) {
                            val p = backProgress.value
                            translationX = size.width * BACK_SHIFT * p
                            scaleX = 1f - BACK_SCALE * p
                            scaleY = 1f - BACK_SCALE * p
                        }
                    },
                contentPadding = padding,
            ) {
                when (current) {
                    null -> {
                    if (!defaultHome) {
                        section(R.string.section_default_home)
                        item {
                            ActionRow(stringResource(R.string.default_home_title), stringResource(R.string.default_home_action)) {
                                val roles = context.getSystemService(RoleManager::class.java)
                                context.startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    }

                        settingsGroup(listOf(SettingsPage.Look, SettingsPage.Home, SettingsPage.Dock, SettingsPage.Drawer)) { page = it }
                        settingsGroup(listOf(SettingsPage.Badges, SettingsPage.Gestures, SettingsPage.Haptics)) { page = it }
                        settingsGroup(listOf(SettingsPage.Layout)) { page = it }
                    }
                    SettingsPage.Look -> {
                    item {
                        Choice(
                            stringResource(R.string.color_theme),
                            listOf(ColorTheme.Dynamic to R.string.color_theme_dynamic, ColorTheme.Standard to R.string.color_theme_standard, ColorTheme.Custom to R.string.color_theme_custom),
                            s.colorTheme,
                        ) { theme ->
                            // カスタムをまだ選んでいなければ、先に色を選んでもらう
                            if (theme == ColorTheme.Custom && s.customSeedArgb == null) customColorDialog = true else commit(s.copy(colorTheme = theme))
                        }
                    }
                    if (s.colorTheme == ColorTheme.Custom) {
                        item {
                            CustomColorRow(s.customSeedArgb ?: DefaultCustomSeed.toArgb()) { customColorDialog = true }
                        }
                    }
                    // ガラスとぼかしは壁紙の絵が要る。効かないときは、その理由と直し方をここで出す
                    item {
                        val status = when {
                            !filesGranted -> null
                            (wallpaper as? WallpaperState.Unavailable)?.reason == WallpaperState.Reason.LiveWallpaper -> stringResource(R.string.wallpaper_live)
                            (wallpaper as? WallpaperState.Unavailable)?.reason == WallpaperState.Reason.ReadFailed -> stringResource(R.string.wallpaper_failed)
                            powerSave -> stringResource(R.string.glass_power_save)
                            else -> stringResource(R.string.wallpaper_permission_granted)
                        }
                        PermissionRow(stringResource(R.string.wallpaper_permission_title), stringResource(R.string.wallpaper_permission_summary), filesGranted, status) {
                            runCatching { context.startActivity(context.blurPermissionIntent()) }
                        }
                    }
                    item { CommonPreview(wallpaper, powerSave, s) }
                    item {
                        Choice(
                            stringResource(R.string.glass_kind),
                            listOf(GlassKind.Glass to R.string.glass_kind_glass, GlassKind.Blur to R.string.glass_kind_blur),
                            s.glassKind,
                        ) { commit(s.copy(glassKind = it)); askBlur() }
                    }
                    item { StepSlider(stringResource(R.string.glass_strength), s.glassStrength, LauncherSettings.STRENGTH, 1, { preview(s.copy(glassStrength = it)) }, { commit(); askBlur() }) }
                    item { StepSlider(stringResource(R.string.opacity), s.glassOpacity, LauncherSettings.OPACITY, 5, { preview(s.copy(glassOpacity = it)) }, { commit(); askBlur() }, suffix = "%") }
                    item { Note(stringResource(R.string.glass_opacity_note)) }
                    item { IconPreview(wallpaper, s, iconSpec, previewApps) }
                    item {
                        Choice(
                            stringResource(R.string.icon_shape),
                            listOf(IconShape.Circle to R.string.icon_shape_circle, IconShape.Square to R.string.icon_shape_square),
                            s.iconShape,
                        ) { commit(s.copy(iconShape = it)) }
                    }
                    item { SwitchRow(stringResource(R.string.themed_icons), stringResource(R.string.themed_icons_summary), s.themedIcons) { commit(s.copy(themedIcons = it)) } }

                    }
                    SettingsPage.Home -> {
                    item { StepSlider(stringResource(R.string.grid_columns), s.columns, LauncherSettings.COLUMNS, 1, { preview(s.copy(columns = it)) }, { commit() }) }
                    item { StepSlider(stringResource(R.string.grid_rows), s.rows, LauncherSettings.ROWS, 1, { preview(s.copy(rows = it)) }, { commit() }) }
                    item { StepSlider(stringResource(R.string.icon_scale), s.home.iconScale, LauncherSettings.ICON_SCALE, 5, { preview(s.copy(home = s.home.copy(iconScale = it))) }, { commit() }, suffix = "%") }
                    item { StepSlider(stringResource(R.string.label_scale), s.home.labelScale, LauncherSettings.LABEL_SCALE, 5, { preview(s.copy(home = s.home.copy(labelScale = it))) }, { commit() }, suffix = "%") }
                    item { SwitchRow(stringResource(R.string.show_label), null, s.home.showLabel) { commit(s.copy(home = s.home.copy(showLabel = it))) } }
                    item { SwitchRow(stringResource(R.string.show_search_pill), stringResource(R.string.show_search_pill_summary), s.showSearchPill) { commit(s.copy(showSearchPill = it)) } }
                    item {
                        SwitchRow(stringResource(R.string.widget_translucent), stringResource(R.string.widget_translucent_summary), s.widgetTranslucent) {
                            commit(s.copy(widgetTranslucent = it))
                            if (it) askBlur()
                        }
                    }
                    if (s.widgetTranslucent) {
                        item { StepSlider(stringResource(R.string.widget_opacity), s.widgetOpacity, LauncherSettings.OPACITY, 5, { preview(s.copy(widgetOpacity = it)) }, { commit() }, suffix = "%") }
                    }
                    item { SwitchRow(stringResource(R.string.wallpaper_scroll), stringResource(R.string.wallpaper_scroll_summary), s.wallpaperScroll) { commit(s.copy(wallpaperScroll = it)) } }

                        section(R.string.section_wallpaper)
                        item { ActionRow(stringResource(R.string.wallpaper_change), stringResource(R.string.wallpaper_change_action)) { runCatching { context.startActivity(context.wallpaperPickerIntent()) } } }
                    // 許可が無いときは触れるようにしておき、触ったら許可を聞く
                    val canAdjust = wallpaper is WallpaperState.Ready || !filesGranted
                    item { StepSlider(stringResource(R.string.wallpaper_blur), s.wallpaperBlur, LauncherSettings.WALLPAPER_BLUR, 1, { preview(s.copy(wallpaperBlur = it)) }, { commit(); askBlur() }, enabled = canAdjust) }
                    if (!canAdjust) item { Note(stringResource(R.string.wallpaper_adjust_unavailable)) }

                    }
                    SettingsPage.Dock -> {
                    item { SurfacePreview(wallpaper, powerSave, s, s.dockSurface, isDock = true, iconSpec = iconSpec, apps = dockApps) }
                    surfaceControls(s.dockSurface, allowNone = true, onPreview = { preview(s.copy(dockSurface = it)) }, onCommit = { commit(s.copy(dockSurface = it)) }, onBlurUsed = ::askBlur)
                    item { StepSlider(stringResource(R.string.dock_size), s.dockSize, LauncherSettings.DOCK_SIZE, 1, { preview(s.copy(dockSize = it)) }, { commit() }) }
                    item { StepSlider(stringResource(R.string.icon_scale), s.dock.iconScale, LauncherSettings.ICON_SCALE, 5, { preview(s.copy(dock = s.dock.copy(iconScale = it))) }, { commit() }, suffix = "%") }

                    }
                    SettingsPage.Drawer -> {
                    item { SurfacePreview(wallpaper, powerSave, s, s.drawerSurface, isDock = false, iconSpec = iconSpec, apps = previewApps) }
                    surfaceControls(s.drawerSurface, allowNone = false, onPreview = { preview(s.copy(drawerSurface = it)) }, onCommit = { commit(s.copy(drawerSurface = it)) }, onBlurUsed = ::askBlur, showOpacity = false, showCorner = false)

                        item { Spacer(Modifier.height(Spacing.m)) }
                        item(key = "page:HiddenApps") {
                            val count = apps.orEmpty().count { e -> hidden.any { it.packageName == e.component.packageName && it.className == e.component.className } }
                            PageRow(
                                SettingsPage.HiddenApps,
                                RoundedCornerShape(GROUP_OUTER),
                                summary = if (count == 0) stringResource(R.string.hidden_none) else stringResource(R.string.hidden_count, count),
                            ) { page = SettingsPage.HiddenApps }
                        }
                    }
                    SettingsPage.HiddenApps -> {
                        item { Note(stringResource(R.string.hidden_grid_summary)) }
                        val all = apps.orEmpty()
                        val hiddenNames = hidden.map { it.packageName to it.className }.toSet()
                        items(all.chunked(HIDDEN_GRID_COLUMNS), key = { row -> "hidden:" + row.first().componentKeyString() }) { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                row.forEach { entry ->
                                    val isHidden = (entry.component.packageName to entry.component.className) in hiddenNames
                                    HiddenTile(entry, isHidden, iconSpec, Modifier.weight(1f)) { on ->
                                        scope.launch {
                                            app.store.updateHidden { set ->
                                                val rest = set.filterNot { it.packageName == entry.component.packageName && it.className == entry.component.className }.toSet()
                                                if (on) rest + entry.key else rest
                                            }
                                        }
                                    }
                                }
                                repeat(HIDDEN_GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    SettingsPage.Badges -> {
                    item {
                        PermissionRow(stringResource(R.string.section_badges), stringResource(R.string.badge_permission_summary), notifGranted, null) {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, BadgeListenerService::class.java).flattenToString())
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }
                    item {
                        Choice(
                            stringResource(R.string.badge_style),
                            listOf(BadgeStyle.Count to R.string.badge_count, BadgeStyle.Dot to R.string.badge_dot, BadgeStyle.None to R.string.badge_none),
                            s.badgeStyle,
                        ) { commit(s.copy(badgeStyle = it)) }
                    }

                    }
                    SettingsPage.Gestures -> {
                    item { SwitchRow(stringResource(R.string.gesture_notifications), null, s.gestureNotifications) { commit(s.copy(gestureNotifications = it)) } }
                    item { SwitchRow(stringResource(R.string.gesture_double_tap), null, s.gestureDoubleTapLock) { commit(s.copy(gestureDoubleTapLock = it)) } }
                    if (s.gestureNotifications || s.gestureDoubleTapLock) {
                        item {
                            PermissionRow(stringResource(R.string.gesture_service_label), stringResource(R.string.gesture_permission_summary), gestureGranted, null) {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    }

                    }
                    SettingsPage.Haptics -> {
                    val h = s.haptics
                    item { SwitchRow(stringResource(R.string.haptic_grab), null, h.grab) { commit(s.copy(haptics = h.copy(grab = it))) } }
                    item { SwitchRow(stringResource(R.string.haptic_drop), null, h.drop) { commit(s.copy(haptics = h.copy(drop = it))) } }
                    item { SwitchRow(stringResource(R.string.haptic_threshold), null, h.threshold) { commit(s.copy(haptics = h.copy(threshold = it))) } }
                    item { SwitchRow(stringResource(R.string.haptic_detent), null, h.detent) { commit(s.copy(haptics = h.copy(detent = it))) } }
                    item { SwitchRow(stringResource(R.string.haptic_toggle), null, h.toggle) { commit(s.copy(haptics = h.copy(toggle = it))) } }

                    }
                    SettingsPage.Layout -> {
                    item { SwitchRow(stringResource(R.string.layout_lock), stringResource(R.string.layout_lock_summary), s.layoutLocked) { commit(s.copy(layoutLocked = it)) } }
                    item { ActionRow(stringResource(R.string.backup_export), null) { exporter.launch("genericlauncher-backup.json") } }
                    item { ActionRow(stringResource(R.string.backup_import), null) { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } }
                    }
                }
                item { Spacer(Modifier.height(Spacing.xxl)) }
            }
        }
    }

    importText?.let { text ->
        AlertDialog(
            onDismissRequest = { importText = null },
            text = { Text(stringResource(R.string.backup_import_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    importText = null
                    scope.launch {
                        val installed = apps.orEmpty()
                        val result = BackupCodec.decode(text, app.apps.myUserSerial) { pkg, cls ->
                            installed.any { it.component.packageName == pkg && (cls == null || it.component.className == cls) }
                        }
                        message = when (result) {
                            is BackupCodec.Result.Ok -> {
                                app.store.replaceAll(result.layout, result.hidden, result.settings)
                                resources.getString(R.string.backup_import_done, result.skipped, result.widgets)
                            }
                            BackupCodec.Result.Invalid -> resources.getString(R.string.backup_invalid)
                        }
                    }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { importText = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    message?.let { m ->
        AlertDialog(onDismissRequest = { message = null }, text = { Text(m) }, confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(R.string.ok)) } })
    }
}

private fun LazyListScope.section(title: Int) {
    item(key = "section:$title") {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.xl, bottom = Spacing.xs).semantics { heading() },
        )
    }
}

private fun LazyListScope.surfaceControls(
    style: SurfaceStyle,
    allowNone: Boolean,
    onPreview: (SurfaceStyle) -> Unit,
    onCommit: (SurfaceStyle) -> Unit,
    /** ガラス・ぼかしを選んだ・強さを変えた（許可が無ければ聞く）。 */
    onBlurUsed: () -> Unit,
    /** 不透明度・角丸のスライダーを出すか（アプリ一覧は 0%・48dp に固定。マスター指定 2026-12-18）。 */
    showOpacity: Boolean = true,
    showCorner: Boolean = true,
) {
    item {
        val options = buildList {
            if (allowNone) add(SurfaceKind.None to R.string.glass_kind_none)
            add(SurfaceKind.Blur to R.string.glass_kind_blur)
            add(SurfaceKind.Glass to R.string.glass_kind_glass)
        }
        Choice(stringResource(R.string.glass_kind), options, style.kind) {
            onCommit(style.copy(kind = it))
            if (it != SurfaceKind.None) onBlurUsed()
        }
    }
    if (style.kind != SurfaceKind.None) {
        item { StepSlider(stringResource(R.string.glass_strength), style.strength, LauncherSettings.STRENGTH, 1, { onPreview(style.copy(strength = it)) }, { onCommit(style); onBlurUsed() }) }
        if (showCorner) item { StepSlider(stringResource(R.string.corner), style.cornerDp, LauncherSettings.CORNER, 2, { onPreview(style.copy(cornerDp = it)) }, { onCommit(style) }, suffix = "dp") }
        if (showOpacity) item { StepSlider(stringResource(R.string.opacity), style.opacity, LauncherSettings.OPACITY, 5, { onPreview(style.copy(opacity = it)) }, { onCommit(style) }, suffix = "%") }
    }
}

/** 今の壁紙の上に載せた、その面の見本（FR-039）。 */
@Composable
private fun SurfacePreview(
    wallpaper: WallpaperState,
    powerSave: Boolean,
    settings: LauncherSettings,
    style: SurfaceStyle,
    isDock: Boolean,
    iconSpec: IconSpec,
    /** 見本に描く実際のアプリ（ドックは並びどおり、空きは null）。 */
    apps: List<AppEntry?>,
) {
    val image: ImageBitmap? = (wallpaper as? WallpaperState.Ready)?.bitmap
    val haze = rememberHazeState()
    val shape = RoundedCornerShape(24.dp)
    CompositionLocalProvider(LocalGlass provides GlassEnvironment(haze, real = image != null && !powerSave, commonKind = settings.glassKind, commonStrength = settings.glassStrength, commonOpacity = settings.glassOpacity)) {
        Box(
            Modifier
                .padding(horizontal = Spacing.l, vertical = Spacing.s)
                .fillMaxWidth()
                .height(if (isDock) 160.dp else DRAWER_PREVIEW_HEIGHT)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            if (image != null) {
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().glassSource(haze, HAZE_KEY_WALLPAPER, 0f))
            }
            val corner = if (isDock) style.cornerDp.dp else DRAWER_CORNER
            if (isDock) {
                // ホームのドックと同じ決め方: 数で割った幅に入る大きさを上限に、アイコンの大きさを掛ける
                BoxWithConstraints(Modifier.align(Alignment.BottomCenter).padding(Spacing.l).fillMaxWidth()) {
                    val slot = (maxWidth - Spacing.l * 2) / settings.dockSize
                    val icon = minOf(Dimens.iconBase * (settings.dock.iconScale / 100f), slot - Spacing.xs * 2)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(icon + Dimens.dockVerticalPadding * 2)
                            .glassSurface(style.toSpec(), RoundedCornerShape(corner))
                            .padding(horizontal = Spacing.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        apps.forEach { entry ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PreviewAppIcon(entry, iconSpec, settings, icon) }
                        }
                    }
                }
            } else {
                // アプリ一覧のシート（持ち手・検索欄・4 列のアイコンと名前）。下は見本の外へ続いて見える
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(DRAWER_PREVIEW_SHEET)
                        .glassSurface(style.toDrawerSpec(), RoundedCornerShape(topStart = corner, topEnd = corner))
                        .padding(horizontal = Spacing.m),
                ) {
                    Box(
                        Modifier
                            .padding(top = Spacing.s)
                            .align(Alignment.CenterHorizontally)
                            .size(width = 28.dp, height = 3.dp)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(2.dp)),
                    )
                    Box(
                        Modifier
                            .padding(top = Spacing.s)
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f), CircleShape),
                    )
                    repeat(2) { rowIndex ->
                        Row(Modifier.fillMaxWidth().padding(top = Spacing.m), horizontalArrangement = Arrangement.SpaceEvenly) {
                            repeat(4) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    PreviewAppIcon(apps.getOrNull(it + rowIndex * 4), iconSpec, settings, 40.dp)
                                    Box(Modifier.size(width = 32.dp, height = 6.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), CircleShape))
                                }
                            }
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.preview),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.TopStart).padding(Spacing.s).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/** 段のあるスライダー。段が変わるたびに目盛りの触感、離したら保存（AGENTS.md 2.11）。 */
@Composable
private fun StepSlider(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit,
    enabled: Boolean = true,
    suffix: String = "",
) {
    val detent = rememberDetentFeedback(value)
    val steps = ((range.last - range.first) / step - 1).coerceAtLeast(0)
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("$value$suffix", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { v ->
                val snapped = (range.first + ((v - range.first) / step).let { Math.round(it) } * step).coerceIn(range)
                detent.onValue(snapped)
                if (snapped != value) onChange(snapped)
            },
            onValueChangeFinished = onFinished,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = steps,
            enabled = enabled,
        )
    }
}

@Composable
private fun SwitchRow(label: String, summary: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val toggle = withToggleHaptics(onChange)
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.minTouchTarget).padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = toggle, enabled = enabled)
    }
}

@Composable
private fun <T> Choice(label: String, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    val toggle = withToggleHaptics { }
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = Spacing.xs))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (value, text) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { if (value != selected) { toggle(true); onSelect(value) } },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(stringResource(text)) }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, summary: String, granted: Boolean, status: String?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (granted) {
            Text(status ?: stringResource(R.string.wallpaper_permission_granted), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Spacing.xs))
        } else {
            FilledTonalButton(onClick = onOpen, modifier = Modifier.padding(top = Spacing.s)) { Text(stringResource(R.string.open_permission)) }
        }
    }
}

@Composable
private fun ActionRow(label: String, action: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.minTouchTarget).padding(horizontal = Spacing.l, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = onClick) { Text(action ?: label) }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs))
}

/** カスタムの色の行（今の色の丸と色のコード。押すと選び直す）。 */
@Composable
private fun CustomColorRow(argb: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Box(Modifier.size(32.dp).background(Color(argb), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.custom_color), style = MaterialTheme.typography.bodyLarge)
            Text(colorHex(argb), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** カスタムの色を選ぶ（SumahoClaw と同じ。色のコードと、赤・緑・青のスライダー）。 */
@Composable
private fun CustomColorDialog(initial: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var value by rememberSaveable { mutableStateOf(colorHex(initial)) }
    val parsed = remember(value) { parseHex(value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_color)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.custom_color_hint)) },
                        isError = parsed == null,
                        supportingText = if (parsed == null) ({ Text(stringResource(R.string.custom_color_invalid)) }) else null,
                        modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.size(Dimens.minTouchTarget).background(parsed?.let(::Color) ?: Color.Transparent, CircleShape))
                }
                if (parsed != null) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(top = Spacing.s)) {
                        listOf(R.string.color_red to 16, R.string.color_green to 8, R.string.color_blue to 0).forEach { (label, shift) ->
                            val channel = (parsed shr shift) and 0xFF
                            Text(stringResource(R.string.color_channel, stringResource(label), channel), style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = channel.toFloat(),
                                valueRange = 0f..255f,
                                onValueChange = { new ->
                                    val changed = (parsed and (0xFF shl shift).inv()) or (new.roundToInt() shl shift)
                                    value = colorHex(changed)
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onSave) }, enabled = parsed != null) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

internal fun colorHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

internal fun parseHex(text: String): Int? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6) return null
    return hex.toIntOrNull(16)?.let { it or (0xFF shl 24) }
}

/** 予測型「戻る」で、ページを右へ寄せる量と縮める量（幅・大きさに対する割合）。 */
private const val BACK_SHIFT = 0.12f
private const val BACK_SCALE = 0.06f

/** 設定のページ（最初の画面に並べる項目）。 */
private enum class SettingsPage(val title: Int, val summary: Int, val icon: Int, val parent: SettingsPage? = null) {
    Look(R.string.section_look, R.string.page_look_summary, R.drawable.ic_huge_palette),
    Home(R.string.section_home, R.string.page_home_summary, R.drawable.ic_huge_home),
    Dock(R.string.section_dock, R.string.page_dock_summary, R.drawable.ic_huge_layers),
    Drawer(R.string.section_drawer, R.string.page_drawer_summary, R.drawable.ic_huge_grid),
    Badges(R.string.section_badges, R.string.page_badges_summary, R.drawable.ic_huge_notification),
    Gestures(R.string.section_gestures, R.string.page_gestures_summary, R.drawable.ic_huge_drag),
    Haptics(R.string.section_haptics, R.string.page_haptics_summary, R.drawable.ic_huge_touch),
    Layout(R.string.section_layout, R.string.page_layout_summary, R.drawable.ic_huge_lock),
    /** 3 階層目（アプリ一覧の下）。 */
    HiddenApps(R.string.section_hidden, R.string.page_hidden_summary, R.drawable.ic_huge_view_off, parent = Drawer),
}

/** 階層の深さ（一覧 0・ページ 1・その下 2）。進む向きのアニメーションに使う。 */
private fun SettingsPage?.depth(): Int = when {
    this == null -> 0
    parent == null -> 1
    else -> 2
}

/** 非表示のアプリの格子の列数。 */
private const val HIDDEN_GRID_COLUMNS = 4

private fun AppEntry.componentKeyString() = "${component.packageName}/${component.className}"

/**
 * 非表示のアプリの格子の 1 つ（マスター指定 2026-12-18。押すだけでオン/オフ）。
 * 隠しているアプリはアイコンを薄くし、右上に primary の丸いチェック。隠していなければ空の丸。
 */
@Composable
private fun HiddenTile(entry: AppEntry, hidden: Boolean, spec: IconSpec, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val image = rememberAppIcon(entry, spec)
    val toggle = withToggleHaptics(onChange)
    val iconAlpha by animateFloatAsState(if (hidden) HIDDEN_ICON_ALPHA else 1f, motion.defaultEffectsSpec(), label = "hiddenIconAlpha")
    val checkScale by animateFloatAsState(if (hidden) 1f else 0f, motion.fastSpatialSpec(), label = "hiddenCheckScale")
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .toggleable(value = hidden, role = Role.Checkbox, onValueChange = toggle)
            .padding(vertical = Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(HIDDEN_TILE_ICON + 8.dp)) {
            Box(Modifier.align(Alignment.Center).size(HIDDEN_TILE_ICON).graphicsLayer { alpha = iconAlpha }) {
                image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
            }
            // チェック（隠していなければ空の丸、隠していれば primary の丸にチェック）
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
                    .background(colors.surface, CircleShape)
                    .padding(2.dp)
                    .border(1.5.dp, if (hidden) colors.primary else colors.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer { scaleX = checkScale; scaleY = checkScale }.background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(12.dp))
                }
            }
        }
        Text(
            entry.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (hidden) colors.onSurfaceVariant else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xs, start = 2.dp, end = 2.dp),
        )
    }
}

private val HIDDEN_TILE_ICON = 48.dp
/** 隠しているアプリのアイコンの不透明度。 */
private const val HIDDEN_ICON_ALPHA = 0.4f

/** 区切られた一覧の角丸（端／間）。 */
private val GROUP_OUTER = 24.dp
private val GROUP_INNER = 6.dp

/** 最初の画面の項目のまとまり（Expressive の区切られた一覧）。 */
private fun LazyListScope.settingsGroup(pages: List<SettingsPage>, onOpen: (SettingsPage) -> Unit) {
    item(key = "group:${pages.first()}") { Spacer(Modifier.height(Spacing.m)) }
    itemsIndexed(pages, key = { _, p -> "page:$p" }) { index, p ->
        val top = if (index == 0) GROUP_OUTER else GROUP_INNER
        val bottom = if (index == pages.lastIndex) GROUP_OUTER else GROUP_INNER
        PageRow(p, RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)) { onOpen(p) }
    }
}

@Composable
private fun PageRow(page: SettingsPage, shape: RoundedCornerShape, summary: String? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(horizontal = Spacing.l, vertical = 1.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Box(
            Modifier.size(40.dp).background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(page.icon), contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(page.title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(summary ?: stringResource(page.summary), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_huge_chevron_right), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** アプリ一覧の見本の高さと、その中のシートの高さ。 */
private val DRAWER_PREVIEW_HEIGHT = 240.dp
private val DRAWER_PREVIEW_SHEET = 212.dp

/** 見本のアイコン（実際のアプリがあればその絵、無ければ形だけ）。 */
@Composable
private fun PreviewAppIcon(entry: AppEntry?, spec: IconSpec, settings: LauncherSettings, size: Dp) {
    val image = rememberAppIcon(entry, spec)
    if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(size)) else PreviewIcon(settings, size)
}

@Composable
private fun PreviewIcon(settings: LauncherSettings, size: Dp) {
    Box(Modifier.size(size).clip(settings.iconShape.composeShape()).background(MaterialTheme.colorScheme.primaryContainer))
}

/** 共通の透過効果の見本（検索のピルとメニュー）。強さ・不透明度を動かした瞬間に変わる。 */
@Composable
private fun CommonPreview(wallpaper: WallpaperState, powerSave: Boolean, settings: LauncherSettings) {
    val image: ImageBitmap? = (wallpaper as? WallpaperState.Ready)?.bitmap
    val haze = rememberHazeState()
    val shape = RoundedCornerShape(24.dp)
    CompositionLocalProvider(
        LocalGlass provides GlassEnvironment(haze, real = image != null && !powerSave, commonKind = settings.glassKind, commonStrength = settings.glassStrength, commonOpacity = settings.glassOpacity),
    ) {
        Box(
            Modifier
                .padding(horizontal = Spacing.l, vertical = Spacing.s)
                .fillMaxWidth()
                .height(180.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            if (image != null) {
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().glassSource(haze, HAZE_KEY_WALLPAPER, 0f))
            }
            val menuShape = MaterialTheme.shapes.large as? RoundedCornerShape ?: RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.m)
                    .width(150.dp)
                    .glassSurface(commonSpec(CommonOpacity.menu), menuShape)
                    .padding(vertical = Spacing.xs),
            ) {
                listOf(R.string.menu_app_info, R.string.menu_hide, R.string.menu_settings).forEach {
                    Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s))
                }
            }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(Spacing.m)
                    .fillMaxWidth()
                    .height(44.dp)
                    .searchBarSurface()
                    .padding(horizontal = Spacing.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(painterResource(R.drawable.ic_huge_search), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                stringResource(R.string.preview),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.TopStart).padding(Spacing.s).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private const val ICON_PREVIEW_COUNT = 8

/** アイコンの見本（今の壁紙の上に、実際のアプリのアイコンを今の形・テーマアイコンで並べる）。 */
@Composable
private fun IconPreview(wallpaper: WallpaperState, settings: LauncherSettings, spec: IconSpec, entries: List<AppEntry>) {
    val image: ImageBitmap? = (wallpaper as? WallpaperState.Ready)?.bitmap
    val shape = RoundedCornerShape(24.dp)
    val label = labelStyle(settings.home, shadow = true)
    Box(
        Modifier
            .padding(horizontal = Spacing.l, vertical = Spacing.s)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(vertical = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { entry ->
                        val icon = rememberAppIcon(entry, spec)
                        Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(52.dp)) { icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
                            Text(entry.label, style = label, color = OnWallpaper, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Spacing.xs))
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.width(72.dp)) }
                }
            }
        }
        Text(
            stringResource(R.string.preview),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.TopStart).padding(Spacing.s).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

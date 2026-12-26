package jp.miyavi.android.kobitolauncher.feature.settings

import androidx.compose.ui.semantics.role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ToggleButton
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.asAndroidBitmap
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.iconPlate
import jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator
import jp.miyavi.android.kobitolauncher.core.model.FeedEntrance
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import androidx.compose.foundation.layout.imePadding
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import jp.miyavi.android.kobitolauncher.feature.drawer.searchBarSurface
import jp.miyavi.android.kobitolauncher.feature.home.labelStyle
import jp.miyavi.android.kobitolauncher.core.designsystem.OnWallpaper
import jp.miyavi.android.kobitolauncher.core.designsystem.GoogleMark
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAWER_CORNER
import jp.miyavi.android.kobitolauncher.feature.home.rememberIconSpec
import jp.miyavi.android.kobitolauncher.feature.home.rememberAppIcon
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.BoxScope
import jp.miyavi.android.kobitolauncher.core.designsystem.WALLPAPER_DIM_DARK
import jp.miyavi.android.kobitolauncher.core.designsystem.WALLPAPER_BLUR_STEP
import jp.miyavi.android.kobitolauncher.core.designsystem.drawerBackdropRadius
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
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
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.produceState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.focus.FocusRequester
import jp.miyavi.android.kobitolauncher.core.designsystem.FontCatalog
import jp.miyavi.android.kobitolauncher.core.designsystem.fontFamilyFor
import jp.miyavi.android.kobitolauncher.core.designsystem.FontAvailability
import jp.miyavi.android.kobitolauncher.core.designsystem.FontStatus
import jp.miyavi.android.kobitolauncher.feature.drawer.SearchField
import androidx.compose.ui.graphics.Color
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperLook
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberCrossWindowBlurEnabled
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_PAGE
import androidx.compose.ui.graphics.toArgb
import jp.miyavi.android.kobitolauncher.core.model.ColorTheme
import jp.miyavi.android.kobitolauncher.core.designsystem.DefaultCustomSeed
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.Immutable
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_WALLPAPER
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState
import jp.miyavi.android.kobitolauncher.feature.wallpaper.WallpaperPickerSheet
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
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.badges.BadgeListenerService
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.glassEnvironment
import jp.miyavi.android.kobitolauncher.core.designsystem.withCommon
import jp.miyavi.android.kobitolauncher.core.designsystem.dockSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.composeShape
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberDetentFeedback
import jp.miyavi.android.kobitolauncher.core.designsystem.toSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.kobitolauncher.core.gestures.LauncherGestureService
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.BadgeStyle
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.HapticSettings
import jp.miyavi.android.kobitolauncher.core.model.DarkMode
import jp.miyavi.android.kobitolauncher.core.model.SurfaceKind
import jp.miyavi.android.kobitolauncher.core.model.SurfaceStyle
import jp.miyavi.android.kobitolauncher.core.store.BackupCodec
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 外から開くページ（SettingsActivity の PAGE_*）。値ではなく、作るたびに別のものとして比べる。 */
class StartPage(val name: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, start: StartPage? = null) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.launcherApp
    val stored by app.store.settings.collectAsStateWithLifecycle(LauncherSettings())
    val hidden by app.store.hidden.collectAsStateWithLifecycle(emptySet())
    val apps by app.apps.apps.collectAsStateWithLifecycle()
    // 端末のアイコンパック（アプリが増減したら探し直す）
    val iconPacks by produceState<List<jp.miyavi.android.kobitolauncher.core.icons.IconPackInfo>?>(null, apps) {
        value = withContext(Dispatchers.IO) { app.iconPacks.installed() }
    }
    val wallpaperLook by app.wallpaper.look.collectAsStateWithLifecycle()
    val wallpaperState by app.wallpaper.shown.collectAsStateWithLifecycle(WallpaperState.Unknown)
    val wallpaper = remember(wallpaperLook, wallpaperState) { PreviewBackdrop(wallpaperLook, (wallpaperState as? WallpaperState.Ready)?.bitmap) }
    var pickFailed by remember { mutableStateOf(false) }
    var showWallpapers by remember { mutableStateOf(false) }
    // 壁紙のぼかしは OS に任せる。OS が切っているとき（省電力モードなど）は、透過効果を色の面で見せる
    val windowBlur = rememberCrossWindowBlurEnabled()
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
    var notifGranted by remember { mutableStateOf(false) }
    var gestureGranted by remember { mutableStateOf(false) }
    var defaultHome by remember { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notifGranted = context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(ComponentName(context, BadgeListenerService::class.java))
            gestureGranted = LauncherGestureService.isEnabled
            defaultHome = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
    }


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
    // 読み込む前に検査した結果（外れる数を、置き換える前に見せる）
    var importResult by remember { mutableStateOf<BackupCodec.Result.Ok?>(null)}
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val (layout, hiddenSet, settings) = app.store.snapshot()
            // フィードを使っていない人に、記事の倉庫を作らせない
            val articles = if (jp.miyavi.android.kobitolauncher.core.feed.FeedRepository.hasAny(context)) app.feed.ready().articles else emptyList()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(BackupCodec.encode(layout, hiddenSet, settings, System.currentTimeMillis(), articles).toByteArray()) }
                }.isSuccess
            }
            message = resources.getString(if (ok) R.string.backup_exported else R.string.backup_invalid)
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            // 大きさに上限を設けて、画面の処理の外で読む（誤って大きなファイルを選んでも止まらない。コードレビュー 2026-12-19）
            importText = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytes(BackupCodec.MAX_BYTES + 1)
                        if (bytes.size > BackupCodec.MAX_BYTES) null else bytes.decodeToString()
                    }
                }.getOrNull()
            }
            if (importText == null) message = resources.getString(R.string.backup_invalid)
        }
    }

    val iconSpec = rememberIconSpec(s.iconShape, s.effectiveIconStyle, wallpaper.look?.primary?.let { androidx.compose.ui.graphics.Color(it) })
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
    LaunchedEffect(start) { when (start?.name) { SettingsActivity.PAGE_FEED -> page = SettingsPage.Feed; SettingsActivity.PAGE_CALENDAR -> page = SettingsPage.Calendar } }
    val feedRepo = app.feed
    val feedList = androidx.compose.foundation.lazy.rememberLazyListState()
    val haptics = jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics.current
    val feedConsent by feedRepo.consent.collectAsStateWithLifecycle()
    // 端末の中の AI は、許可した後に、フィードのページを見ている間だけ確かめる（取得の見守りも、離れたら止まる）
    var translation by remember { mutableStateOf<FeedTranslator.State>(FeedTranslator.State.Checking) }
    LaunchedEffect(page == SettingsPage.Feed, feedConsent == true) {
        if (page != SettingsPage.Feed || feedConsent != true) return@LaunchedEffect
        val translator = context.launcherApp.translator
        launch { translator.state.collect { translation = it } }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { translator.watch() }
    }
    // 確かめるのに時間がかかるときだけ、確かめていることを見せる（すぐ分かる端末で、カードを一瞬だけ出さない）
    val slowCheck by produceState(false, translation == FeedTranslator.State.Checking) {
        value = false
        if (translation == FeedTranslator.State.Checking) { kotlinx.coroutines.delay(SLOW_CHECK_MS); value = true }
    }
    // カレンダーの許可は端末の設定でも変わるので、画面に戻るたびに見直す。一覧は、許可があってページを見ている間だけ読む
    val calendarRepo = app.calendar
    val calendarGranted by calendarRepo.granted.collectAsStateWithLifecycle()
    val calendarList = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { calendarRepo.check() } }
    val calendars by produceState(emptyList<jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo>(), calendarGranted, page == SettingsPage.Calendar || page == SettingsPage.CalendarColors) {
        if (calendarGranted && (page == SettingsPage.Calendar || page == SettingsPage.CalendarColors)) value = calendarRepo.calendars()
    }
    val feedOpml = rememberFeedOpml(s, { commit(it) }) { message = it }
    // ライセンスの一覧（ページを開いたときだけ読む）と、全文を開いている行
    val licenses by produceState<List<jp.miyavi.android.kobitolauncher.core.licenses.OssEntry>?>(null, page == SettingsPage.Licenses) {
        if (page == SettingsPage.Licenses && value == null) value = runCatching { jp.miyavi.android.kobitolauncher.core.licenses.OssLicenses.load(context) }.getOrDefault(emptyList())
    }
    var openedLicense by remember { mutableStateOf<jp.miyavi.android.kobitolauncher.core.licenses.OssEntry?>(null) }
    var fontQuery by rememberSaveable { mutableStateOf("") }
    val fontFocus = remember { FocusRequester() }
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
            // 見本はページの一番上に固定し、項目だけをその下でスクロールする（見ながら数値を変えられる。マスター指定 2026-12-18）
            val header: (@Composable () -> Unit)? = when (current) {
                SettingsPage.Look -> { { LookPreview(wallpaper, powerSave, s, iconSpec, previewApps) } }
                SettingsPage.Home, SettingsPage.Glass -> { { HomePreview(wallpaper, powerSave, s, iconSpec, layout, apps.orEmpty(), dockApps) } }
                SettingsPage.Dock -> { { SurfacePreview(wallpaper, powerSave, s, s.dockSurface.withCommon(s.glassKind, s.commonStrength), isDock = true, iconSpec = iconSpec, apps = dockApps) } }
                // フォントは上に検索欄を固定する（項目だけがスクロールする）
                SettingsPage.Fonts -> { {
                    SearchField(
                        query = fontQuery,
                        onQuery = { fontQuery = it },
                        focus = fontFocus,
                        onSubmit = {},
                        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
                        hint = stringResource(R.string.font_search_hint),
                    )
                } }
                else -> null
            }
            Column(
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
                    }
                    .padding(top = padding.calculateTopPadding()),
            ) {
            header?.invoke()
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().imePadding(),
                state = if (current == SettingsPage.Feed) feedList else if (current == SettingsPage.Calendar) calendarList else androidx.compose.foundation.lazy.rememberLazyListState(),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
            ) {
                when (current) {
                    null -> {
                    if (!defaultHome) {
                        section(R.string.section_default_home)
                        item {
                            ActionRow(R.drawable.ic_huge_home, stringResource(R.string.default_home_title), stringResource(R.string.default_home_summary), highlight = true) {
                                val roles = context.getSystemService(RoleManager::class.java)
                                context.startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    }

                        settingsGroup(listOf(SettingsPage.Look, SettingsPage.Glass, SettingsPage.Home, SettingsPage.Dock, SettingsPage.Feed, SettingsPage.Calendar, SettingsPage.HiddenApps, SettingsPage.Badges, SettingsPage.Gestures)) { page = it }
                        // ここからは 1 階層目にそのまま置く（マスター指定 2026-12-18。通知ドットは 2 階層目へ）
                    // 触感・配置のロック・バックアップは「その他」に 1 つにまとめる（マスター指定 2026-12-18）
                    section(R.string.section_other)
                    // 触感はオン・オフの 1 つだけ。オンなら全部の触感が鳴る（マスター指定 2026-12-18）
                    val h = s.haptics
                    val hapticsOn = h.grab && h.drop && h.threshold && h.detent && h.toggle
                    item {
                        SwitchRow(stringResource(R.string.haptics_enabled), stringResource(R.string.haptics_enabled_summary), hapticsOn) { on ->
                            commit(s.copy(haptics = HapticSettings(grab = on, drop = on, threshold = on, detent = on, toggle = on)))
                        }
                    }
                    item { SwitchRow(stringResource(R.string.layout_lock), stringResource(R.string.layout_lock_summary), s.layoutLocked) { commit(s.copy(layoutLocked = it)) } }
                    item { Spacer(Modifier.height(Spacing.s)) }
                    item { ActionRow(R.drawable.ic_huge_touch, stringResource(R.string.tricks_title), stringResource(R.string.tricks_summary)) { page = SettingsPage.Tricks } }
                    item { Spacer(Modifier.height(Spacing.s)) }
                    item {
                        TransferCard(
                            R.drawable.ic_huge_layers, stringResource(R.string.section_backup), stringResource(R.string.backup_summary),
                            onExport = { exporter.launch("kobitolauncher-backup.json") },
                            onImport = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        )
                    }
                    // ストアのページを開くだけ。評価したかは分からないので、押した後も消さない（マスター指定 2026-12-25）
                    item { Spacer(Modifier.height(Spacing.s)) }
                    item { ActionRow(R.drawable.ic_huge_star, stringResource(R.string.rate_title), stringResource(R.string.rate_summary), external = true) { openStorePage(context) } }
                    // 同梱したライブラリ・アイコンのライセンス（Apache 2.0・MIT などの表示の義務。端末内の文だけを使う）
                    item { Spacer(Modifier.height(Spacing.s)) }
                    item {
                        ActionRow(R.drawable.ic_huge_info, stringResource(R.string.licenses_title), stringResource(R.string.licenses_summary)) {
                            page = SettingsPage.Licenses
                        }
                    }
                    // 版の表示（オープンソースのライセンスの下。押す所ではないので印も矢印も出さない。マスター指定 2026-12-20）
                    item { VersionRow() }
                    }
                    SettingsPage.Licenses -> {
                        licensesList(licenses) { openedLicense = it }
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
                    // テーマの下に明暗（マスター指定 2026-12-18）
                    item {
                        Choice(
                            stringResource(R.string.dark_mode),
                            listOf(DarkMode.Auto to R.string.dark_mode_auto, DarkMode.Light to R.string.dark_mode_light, DarkMode.Dark to R.string.dark_mode_dark),
                            s.darkMode,
                        ) { commit(s.copy(darkMode = it)) }
                    }
                    // アイコンと名前の大きさ（ホーム・ドック・アプリ一覧で共通）
                    item { StepSlider(stringResource(R.string.icon_scale), s.home.iconScale, LauncherSettings.ICON_SCALE, 5, { preview(s.copy(home = s.home.copy(iconScale = it))) }, { commit() }, suffix = "%") }
                    item { StepSlider(stringResource(R.string.label_scale), s.home.labelScale, LauncherSettings.LABEL_SCALE, 5, { preview(s.copy(home = s.home.copy(labelScale = it))) }, { commit() }, suffix = "%") }
                    item {
                        Choice(
                            stringResource(R.string.icon_shape),
                            listOf(IconShape.Normal to R.string.icon_shape_normal, IconShape.Circle to R.string.icon_shape_circle, IconShape.Square to R.string.icon_shape_square),
                            s.iconShape,
                        ) { commit(s.copy(iconShape = it)) }
                    }
                    // アイコンの見た目: 通常・ミニマル・透過効果（マスター指定 2026-12-18）
                    item {
                        Choice(
                            stringResource(R.string.icon_style),
                            listOf(
                                IconStyle.Normal to R.string.icon_style_normal,
                                IconStyle.Minimal to R.string.icon_style_minimal,
                                IconStyle.AiEra to R.string.icon_style_ai_era,
                                IconStyle.Glass to R.string.icon_style_glass,
                            ),
                            s.effectiveIconStyle,
                        ) { commit(s.copy(iconStyle = it, themedIcons = it == IconStyle.Minimal)) }
                    }
                    // 見た目を、アプリ一覧にも使うか（通常なら違いが無いので出さない。形はいつも両方に使う。マスター指定 2026-12-24）
                    if (s.effectiveIconStyle != IconStyle.Normal) item {
                        Choice(
                            stringResource(R.string.icon_scope),
                            listOf(false to R.string.icon_scope_all, true to R.string.icon_scope_home),
                            s.drawerPlainIcons,
                        ) { commit(s.copy(drawerPlainIcons = it)) }
                    }
                    // アイコンパック（マスター指定 2026-12-20）。パックの絵をそのまま見たいなら形と見た目を「通常」に
                    item {
                        val packLabel = iconPacks?.firstOrNull { it.packageName == s.iconPack }?.label
                        ActionRow(R.drawable.ic_huge_grid, stringResource(R.string.icon_pack), packLabel ?: stringResource(R.string.icon_pack_none)) { page = SettingsPage.IconPacks }
                    }
                    // フォント（ミニマルアイコンの下。押すとフォントの一覧へ。マスター指定 2026-12-18）
                    section(R.string.section_font)
                    item {
                        ActionRow(R.drawable.ic_huge_text_font, stringResource(R.string.font_setting), s.fontFamily ?: stringResource(R.string.font_device)) { page = SettingsPage.Fonts }
                    }

                    }
                    SettingsPage.Tricks -> item { jp.miyavi.android.kobitolauncher.feature.setup.Tricks(trickState(s, layout, apps, wallpaper, powerSave), Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.l)) }
                    SettingsPage.Glass -> {
                    // 透過効果と壁紙をここにまとめる（マスター指定 2026-12-19）。壁紙はランチャーで選ぶと透過効果が壁紙まで届く
                    // 透過効果そのもののオン・オフは根幹の設定なので、ページの一番上（使いたくない人もいる。オフは Android 標準の
                    // 透けないベタ塗り。マスター指定 2026-12-21）
                    item { SwitchRow(stringResource(R.string.translucency), stringResource(R.string.translucency_summary), s.translucency) { commit(s.copy(translucency = it)) } }
                    section(R.string.section_wallpaper)
                    // 壁紙を選ぶ場所は設定ではここ 1 つ（マスター指定 2026-12-18。2026-12-19 に透過効果のページへ移した）。ランチャーで選んだ壁紙だけ透過効果が壁紙まで届く（案 A）。
                    // 状態をカードで見せ、その場で選べる。端末の「壁紙とスタイル」はホームの長押しのメニューから開く（設定には置かない。マスター指定 2026-12-21）
                    item { WallpaperCard(wallpaperState, pickFailed) { pickFailed = false; showWallpapers = true } }
                    item { SwitchRow(stringResource(R.string.wallpaper_scroll), stringResource(R.string.wallpaper_scroll_summary), s.wallpaperScroll) { commit(s.copy(wallpaperScroll = it)) } }
                    // 壁紙のぼかし。ランチャーで選んだ壁紙は自前でぼかし、それ以外は OS のぼかし（ライブ壁紙もぼける）。
                    // どちらもできないとき（OS がぼかしを切っている）は触れなくし、理由を出す
                    val canBlurWallpaper = wallpaper.image != null || windowBlur
                    item { StepSlider(stringResource(R.string.wallpaper_blur), s.wallpaperBlur, LauncherSettings.WALLPAPER_BLUR, 1, { preview(s.copy(wallpaperBlur = it)) }, { commit() }, enabled = canBlurWallpaper) }
                    if (!canBlurWallpaper) item { Note(stringResource(R.string.wallpaper_adjust_unavailable)) }
                    if (s.translucency) {
                    section(R.string.section_glass)
                    // 省電力モードなどで効かないときだけ、理由を添える
                    if (powerSave || (!windowBlur && wallpaper.image == null)) item { Note(stringResource(if (powerSave) R.string.glass_power_save else R.string.glass_os_blur_off)) }
                    item {
                        Choice(
                            stringResource(R.string.glass_kind),
                            listOf(GlassKind.Blur to R.string.glass_kind_blur, GlassKind.Glass to R.string.glass_kind_glass),
                            s.glassKind,
                        ) { commit(s.copy(glassKind = it)) }
                    }
                    item { StepSlider(stringResource(R.string.glass_strength), s.commonStrength, LauncherSettings.STRENGTH, 1, { preview(if (s.glassKind == GlassKind.Glass) s.copy(glassStrength = it) else s.copy(blurKindStrength = it)) }, { commit() }) }
                    // 不透明度（今の種類の値。ガラスとぼかしで別に覚える。マスター指定 2026-12-18）
                    item {
                        val value = s.commonOpacity
                        StepSlider(stringResource(R.string.glass_opacity), value, LauncherSettings.OPACITY, 5, {
                            preview(if (s.glassKind == GlassKind.Glass) s.copy(glassKindOpacity = it) else s.copy(blurKindOpacity = it))
                        }, { commit() }, suffix = "%")
                    }
                    }
                    if (s.translucency) {
                    section(R.string.section_widgets)
                    item {
                        SwitchRow(stringResource(R.string.widget_translucent), stringResource(R.string.widget_translucent_summary), s.widgetTranslucent) {
                            commit(s.copy(widgetTranslucent = it))
                        }
                    }
                    if (s.widgetTranslucent) {
                        // 適用率（大きいほど透ける）= 100 - 背景の不透明度。保存は不透明度のまま
                        item {
                            StepSlider(
                                stringResource(R.string.widget_opacity),
                                100 - s.widgetOpacity,
                                LauncherSettings.OPACITY,
                                5,
                                { preview(s.copy(widgetOpacity = 100 - it)) },
                                { commit() },
                                suffix = "%",
                            )
                        }
                    }
                    }

                    }
                    SettingsPage.Home -> {
                    section(R.string.section_home_screen)
                    item { StepSlider(stringResource(R.string.grid_columns), s.columns, LauncherSettings.COLUMNS, 1, { preview(s.copy(columns = it)) }, { commit() }) }
                    item { StepSlider(stringResource(R.string.grid_rows), s.rows, LauncherSettings.ROWS, 1, { preview(s.copy(rows = it)) }, { commit() }) }
                    // ホームの隣の面の出方なので、フィードのページではなくここに置く。フィードにもカレンダーにも効く（マスター指定 2026-12-24）
                    item { Choice(stringResource(R.string.side_entrance), listOf(FeedEntrance.Rows to R.string.feed_entrance_rows, FeedEntrance.Bloom to R.string.feed_entrance_bloom, FeedEntrance.Edge to R.string.feed_entrance_edge), s.feedEntrance) { commit(s.copy(feedEntrance = it)) } }
                    section(R.string.section_widgets)
                    // 選んだフォントをウィジェットの文字にも当てる（崩れるウィジェットもあるので既定オフ。フォントが端末のままなら触れない）
                    item {
                        Gated(s.fontFamily == null, onLockedTap = { page = SettingsPage.Fonts }) {
                            SwitchRow(
                                stringResource(R.string.widget_custom_font),
                                if (s.fontFamily == null) stringResource(R.string.widget_custom_font_none) else stringResource(R.string.widget_custom_font_summary, s.fontFamily),
                                s.widgetCustomFont && s.fontFamily != null,
                            ) { commit(s.copy(widgetCustomFont = it)) }
                        }
                    }
                    }
                    SettingsPage.Feed -> {
                    // 接続の許可を一番上に（通知ドットと同じ作り。マスター指定 2026-12-23）
                    item(key = "feed:consent") {
                        jp.miyavi.android.kobitolauncher.feature.feed.FeedConsentCard(
                            feedConsent == true, feedRepo.blockedByDevice,
                            onAllow = { scope.launch { feedRepo.setConsent(true) } },
                            onRevoke = { scope.launch { feedRepo.setConsent(false) } },
                            onOpenDevice = { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                        )
                    }
                    // 許可するまで、フィードはオフのまま、設定も触れない（押すと、上の許可のカードへ戻る。マスター指定 2026-12-24）。
                    val locked = feedConsent != true
                    val language = resources.configuration.locales[0].language
                    val ask: () -> Unit = { haptics.threshold(); scope.launch { feedList.animateScrollToItem(0) } }
                    item { Gated(locked, ask) { SwitchRow(stringResource(R.string.feed_show), stringResource(R.string.feed_show_summary), s.feedEnabled && !locked) { on ->
                        // サイトが 1 つも無ければ、はじめのサイトを登録する（マスター指定 2026-12-25）
                        commit(s.copy(feedEnabled = on, feedSites = if (on) s.feedSites.ifEmpty { jp.miyavi.android.kobitolauncher.core.feed.FeedCatalog.starters(language) } else s.feedSites))
                    } } }
                    item { Gated(locked, ask) { Choice(stringResource(R.string.feed_layout), listOf(FeedLayout.Magazine to R.string.feed_layout_magazine, FeedLayout.List to R.string.feed_layout_list), s.feedLayout) { commit(s.copy(feedLayout = it)) } } }
                    // 端末の中の AI が使えない機種でも、薄くして見せる（こういう機能があると分かるように。マスター指定 2026-12-24）。
                    // モデルがまだ無ければ、オンにしたときに取得のカードを出す
                    val noModel = translation == FeedTranslator.State.Unsupported
                    val noModelText = resources.getString(R.string.feed_translate_unsupported)
                    item {
                        Gated(locked || noModel, { if (locked) ask() else message = noModelText }, if (locked) null else noModelText) {
                            SwitchRow(stringResource(R.string.feed_translate), stringResource(R.string.feed_translate_summary), s.feedTranslate && !noModel) { on ->
                                commit(s.copy(feedTranslate = on))
                                if (on) scope.launch { context.launcherApp.translator.recheck() }
                            }
                        }
                    }
                    if (!locked && !noModel && s.feedTranslate && translation != FeedTranslator.State.Ready && (translation != FeedTranslator.State.Checking || slowCheck)) {
                        item { FeedModelCard(translation) { context.launcherApp.translator.download() } }
                    }
                    item { Gated(locked, ask) { SwitchRow(stringResource(R.string.feed_fill), stringResource(R.string.feed_fill_summary), s.feedFillImages) { on -> commit(s.copy(feedFillImages = on)); if (on) scope.launch { feedRepo.retryPictures() } } } }
                    section(R.string.feed_section_sites)
                    item { Gated(locked, ask) { ActionRow(R.drawable.ic_huge_news, stringResource(R.string.feed_sites), if (s.feedSites.isEmpty()) stringResource(R.string.feed_sites_none) else stringResource(R.string.feed_sites_count, s.feedSites.size), shape = groupShape(0, 3)) { page = SettingsPage.FeedSites } } }
                    item { Gated(locked, ask) { ActionRow(R.drawable.ic_huge_plus, stringResource(R.string.feed_add), stringResource(R.string.feed_add_summary), shape = groupShape(1, 3)) { page = SettingsPage.FeedAdd } } }
                    item { Gated(locked, ask) { ActionRow(R.drawable.ic_huge_blocked, stringResource(R.string.feed_mute), if (s.feedMutedWords.isEmpty()) stringResource(R.string.feed_mute_none) else s.feedMutedWords.joinToString("、"), shape = groupShape(2, 3)) { page = SettingsPage.FeedMute } } }
                    item {
                        Gated(locked, ask) {
                            TransferCard(R.drawable.ic_huge_news, stringResource(R.string.feed_transfer), stringResource(R.string.feed_transfer_summary), canExport = s.feedSites.isNotEmpty(), onExport = { feedOpml.second() }, onImport = { feedOpml.first() })
                        }
                    }
                    }
                    SettingsPage.Calendar -> {
                    // フィードと同じ作り: 一番上に許可、許可するまで下は薄くして触れない（押すと、上のカードへ戻る。マスター指定 2026-12-24）
                    item(key = "calendar:permission") { CalendarPermissionCard(calendarGranted) { calendarRepo.check() } }
                    val locked = !calendarGranted
                    val ask: () -> Unit = { haptics.threshold(); scope.launch { calendarList.animateScrollToItem(0) } }
                    item { Gated(locked, ask) { SwitchRow(stringResource(R.string.calendar_show), stringResource(R.string.calendar_show_summary), s.calendarEnabled && !locked) { commit(s.copy(calendarEnabled = it)) } } }
                    item { Gated(locked, ask) { SwitchRow(stringResource(R.string.calendar_before_feed), stringResource(R.string.calendar_before_feed_summary), s.calendarBeforeFeed) { commit(s.copy(calendarBeforeFeed = it)) } } }
                    section(R.string.calendar_section_views)
                    item { Gated(locked, ask) { CalendarViewsList(s, calendars, locked) { commit(it) } } }
                    section(R.string.calendar_section_look)
                    item { Gated(locked, ask) { StepSlider(stringResource(R.string.calendar_text_size), s.calendarTextScale, LauncherSettings.LABEL_SCALE, 10, { preview(s.copy(calendarTextScale = it)) }, { commit() }, suffix = "%") } }
                    item { Gated(locked, ask) { StepSlider(stringResource(R.string.calendar_corner), s.calendarCorner, LauncherSettings.CALENDAR_CORNER, 1, { preview(s.copy(calendarCorner = it)) }, { commit() }, suffix = "dp") } }
                    item { Gated(locked, ask) { ActionRow(R.drawable.ic_huge_palette, stringResource(R.string.calendar_colors), stringResource(R.string.calendar_colors_summary)) { page = SettingsPage.CalendarColors } } }
                    }
                    SettingsPage.CalendarColors -> {
                        item { Note(stringResource(R.string.calendar_colors_note)) }
                        item { CalendarColorsList(s, calendars) { commit(it) } }
                    }
                    SettingsPage.FeedSites -> item { FeedSitesList(s) { commit(it) } }
                    SettingsPage.FeedAdd -> item { FeedAddPage(s) { commit(it) } }
                    SettingsPage.FeedMute -> {
                        item { Note(stringResource(R.string.feed_mute_summary)) }
                        item { FeedMutePage(s) { commit(it) } }
                    }
                    SettingsPage.Dock -> {
                    // 背景をオフで使いたい人がいる（マスター指定 2026-12-21）。オフでも不透明度は検索のピルに効くので、ピルを出していれば残す
                    item { SwitchRow(stringResource(R.string.dock_background), stringResource(R.string.dock_background_summary), s.dockBackground) { commit(s.copy(dockBackground = it)) } }
                    surfaceControls(
                        s.dockSurface,
                        onPreview = { preview(s.copy(dockSurface = it)) },
                        onCommit = { commit(s.copy(dockSurface = it)) },
                        // 透過効果を切っていれば面はベタ塗りなので、不透明度は効かない
                        showOpacity = s.translucency && (s.dockBackground || s.showSearchPill),
                        showCorner = s.dockBackground,
                    )
                    item { StepSlider(stringResource(R.string.dock_size), s.dockSize, LauncherSettings.DOCK_SIZE, 1, { preview(s.copy(dockSize = it)) }, { commit() }) }
                    // 検索のピルはドックの面と同じ作りなので、ドックに置く（マスター指定 2026-12-18）
                    item { SwitchRow(stringResource(R.string.show_search_pill), stringResource(R.string.show_search_pill_summary), s.showSearchPill) { commit(s.copy(showSearchPill = it)) } }

                    }
                    SettingsPage.IconPacks -> {
                        item { Note(stringResource(R.string.icon_pack_note)) }
                        item(key = "pack:none") {
                            IconPackRow(null, stringResource(R.string.icon_pack_none), selected = s.iconPack == null) { commit(s.copy(iconPack = null)) }
                        }
                        val packs = iconPacks.orEmpty()
                        items(packs, key = { "pack:" + it.packageName }) { pack ->
                            IconPackRow(pack.packageName, pack.label, selected = s.iconPack == pack.packageName) { commit(s.copy(iconPack = pack.packageName)) }
                        }
                        if (iconPacks != null && packs.isEmpty()) item { Note(stringResource(R.string.icon_pack_empty)) }
                        item { Spacer(Modifier.height(Spacing.m)) }
                        item {
                            ActionRow(R.drawable.ic_huge_search, stringResource(R.string.icon_pack_find), stringResource(R.string.icon_pack_find_summary), external = true) {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ICON_PACK_STORE_SEARCH)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                        }
                    }
                    SettingsPage.Fonts -> {
                        val q = fontQuery.trim()
                        val matches = if (q.isEmpty()) FontCatalog else FontCatalog.filter { it.name.contains(q, ignoreCase = true) }
                        item(key = "font:device") {
                            FontRow(null, stringResource(R.string.font_device), japanese = true, selected = s.fontFamily == null) { commit(s.copy(fontFamily = null)) }
                        }
                        items(matches, key = { "font:" + it.name }) { choice ->
                            FontRow(choice.name, choice.name, choice.japanese, selected = s.fontFamily == choice.name) { commit(s.copy(fontFamily = choice.name)) }
                        }
                        // 一覧に無い名前でも、Google Fonts の名前どおりなら使える
                        if (q.isNotEmpty() && FontCatalog.none { it.name.equals(q, ignoreCase = true) }) {
                            item(key = "font:custom") {
                                FontRow(q, stringResource(R.string.font_try_name, q), japanese = false, selected = s.fontFamily == q, unknown = true) { commit(s.copy(fontFamily = q)) }
                            }
                        }
                    }
                    SettingsPage.HiddenApps -> {
                        item { Note(stringResource(R.string.hidden_grid_summary)) }
                        // ランチャーで変えた名前で並べる（ホームと同じ名前）
                        val all = jp.miyavi.android.kobitolauncher.core.apps.AppLabels.apply(apps.orEmpty(), s.appLabels)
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
                    val requestNotif = {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, BadgeListenerService::class.java).flattenToString())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    item {
                        PermissionCard(
                            R.drawable.ic_huge_notification, stringResource(R.string.permission_notif_title), stringResource(R.string.badge_permission_summary),
                            if (notifGranted) PermissionState.Granted else PermissionState.Needed, null, requestNotif,
                        )
                    }
                    item {
                        Gated(!notifGranted, requestNotif) {
                            Choice(
                                stringResource(R.string.badge_style),
                                listOf(BadgeStyle.Count to R.string.badge_count, BadgeStyle.Dot to R.string.badge_dot, BadgeStyle.None to R.string.badge_none),
                                s.badgeStyle,
                            ) { commit(s.copy(badgeStyle = it)) }
                        }
                    }

                    }
                    SettingsPage.Gestures -> {
                    val requestGesture = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    item {
                        PermissionCard(
                            R.drawable.ic_huge_touch, stringResource(R.string.permission_gesture_title), stringResource(R.string.gesture_permission_summary),
                            if (gestureGranted) PermissionState.Granted else PermissionState.Needed, null, requestGesture,
                        )
                    }
                    item { Gated(!gestureGranted, requestGesture) { SwitchRow(stringResource(R.string.gesture_notifications), null, s.gestureNotifications) { commit(s.copy(gestureNotifications = it)) } } }
                    item { Gated(!gestureGranted, requestGesture) { SwitchRow(stringResource(R.string.gesture_double_tap), null, s.gestureDoubleTapLock) { commit(s.copy(gestureDoubleTapLock = it)) } } }

                    }
                }
                item { Spacer(Modifier.height(Spacing.xxl)) }
            }
            }
        }
    }

    // アプリの一覧ができてから検査する（一覧が無いと「入っているアプリは 0 個」と見なして全部外していた。コードレビュー 2026-12-19）
    val installedApps = apps
    LaunchedEffect(importText, installedApps != null) {
        val text = importText ?: return@LaunchedEffect
        val installed = installedApps ?: return@LaunchedEffect
        val result = withContext(Dispatchers.Default) {
            val providers = android.appwidget.AppWidgetManager.getInstance(context)
                .getInstalledProvidersForProfile(android.os.Process.myUserHandle())
                .map { it.provider.flattenToString() }.toSet()
            val activities = installed.mapTo(HashSet()) { it.component.packageName + "/" + it.component.className }
            val packages = HashMap<String, Boolean>()
            fun hasPackage(pkg: String) = packages.getOrPut(pkg) {
                runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
            }
            BackupCodec.decode(text, app.apps.myUserSerial, hasWidgetProvider = { it in providers }) { pkg, cls ->
                // アプリはランチャーの一覧で、ショートカットは提供元のパッケージがあるかで見る
                if (cls != null) "$pkg/$cls" in activities else hasPackage(pkg)
            }
        }
        importText = null
        when (result) {
            is BackupCodec.Result.Ok -> importResult = result
            BackupCodec.Result.Invalid -> message = resources.getString(R.string.backup_invalid)
        }
    }
    importResult?.let { result ->
        AlertDialog(
            onDismissRequest = { importResult = null },
            text = {
                val counts = stringResource(R.string.backup_import_confirm_counts, result.skipped, result.widgets)
                Text(if (result.saved.isEmpty()) counts else counts + "\n\n" + stringResource(R.string.backup_import_confirm_saved, result.saved.size))
            },
            confirmButton = {
                TextButton(onClick = {
                    importResult = null
                    scope.launch {
                        // 保存が成功してから、前のホームのウィジェットの結び付けを外す（先に外すと、保存が失敗したとき
                        // 前の配置のままウィジェットだけ消えていた。コードレビュー 2026-12-19）
                        val old = runCatching { app.store.replaceAll(result.layout, result.hidden, result.settings) }.getOrNull()
                        message = if (old == null) {
                            resources.getString(R.string.backup_invalid)
                        } else {
                            old.widgets()
                                .forEach { if (!it.unbound) app.widgets.deleteId(it.appWidgetId) }
                            if (result.saved.isNotEmpty()) app.feed.restoreSaved(result.saved)
                            resources.getString(R.string.backup_import_done, result.skipped, result.widgets)
                        }
                    }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { importResult = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showWallpapers) WallpaperPickerSheet(onDismiss = { showWallpapers = false }, onFailed = { pickFailed = true })
    message?.let { m ->
        openedLicense?.let { entry -> LicenseDialog(entry) { openedLicense = null } }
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
    onPreview: (SurfaceStyle) -> Unit,
    onCommit: (SurfaceStyle) -> Unit,
    /** 不透明度・角丸のスライダーを出すか（アプリ一覧は 0%・48dp に固定。マスター指定 2026-12-18）。 */
    showOpacity: Boolean = true,
    showCorner: Boolean = true,
) {
    // 種類（ガラス／ぼかし）と強さは「透過効果」のページの 1 つで決める。ここは角丸・不透明度だけ
    if (showCorner || showOpacity) item { Note(stringResource(R.string.glass_kind_from_look)) }
    if (showCorner) item { StepSlider(stringResource(R.string.corner), style.cornerDp, LauncherSettings.CORNER, 2, { onPreview(style.copy(cornerDp = it)) }, { onCommit(style) }, suffix = "dp") }
    if (showOpacity) item { StepSlider(stringResource(R.string.opacity), style.opacity, LauncherSettings.OPACITY, 5, { onPreview(style.copy(opacity = it)) }, { onCommit(style) }, suffix = "%") }
}

/** 今の壁紙の上に載せた、その面の見本（FR-039）。 */
@Composable
private fun SurfacePreview(
    wallpaper: PreviewBackdrop,
    powerSave: Boolean,
    settings: LauncherSettings,
    style: SurfaceStyle,
    isDock: Boolean,
    iconSpec: IconSpec,
    /** 見本に描く実際のアプリ（ドックは並びどおり、空きは null）。 */
    apps: List<AppEntry?>,
) {
    val haze = rememberHazeState()
    val shape = RoundedCornerShape(24.dp)
    CompositionLocalProvider(LocalGlass provides glassEnvironment(haze, real = !powerSave, kind = settings.glassKind, strength = settings.commonStrength, opacity = settings.commonOpacity, wallpaper = wallpaper.image != null, plain = !settings.translucency)) {
        Box(
            Modifier
                .padding(horizontal = Spacing.l, vertical = Spacing.s)
                .fillMaxWidth()
                .height(if (isDock) (if (settings.showSearchPill) 200.dp else 160.dp) else DRAWER_PREVIEW_HEIGHT)
                .clip(shape),
        ) {
            // アプリ一覧は、開いたときの後ろの壁紙のぼけ（OS のぼかし）を見せる
            WallpaperStandIn(wallpaper, haze, blur = if (isDock) 0.dp else drawerBackdropRadius(settings.commonStrength) * PREVIEW_SCALE)
            val corner = if (isDock) style.cornerDp.dp else DRAWER_CORNER
            if (isDock) {
                // ホームのドックと同じ決め方: 数で割った幅に入る大きさを上限に、アイコンの大きさを掛ける
                BoxWithConstraints(Modifier.align(Alignment.BottomCenter).padding(Spacing.l).fillMaxWidth()) {
                    val slot = (maxWidth - Spacing.l * 2) / settings.dockSize
                    val icon = minOf(Dimens.iconBase * (settings.home.iconScale / 100f), slot - Spacing.xs * 2)
                    Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(icon + Dimens.dockVerticalPadding * 2)
                            .glassSurface(if (settings.dockBackground) style.toSpec() else settings.dockSpec(), RoundedCornerShape(corner))
                            .padding(horizontal = Spacing.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        apps.forEach { entry ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PreviewAppIcon(entry, iconSpec, settings, icon) }
                        }
                    }
                    // 検索のピル（ドックと同じ面）
                    if (settings.showSearchPill) {
                        Row(
                            Modifier
                                .padding(top = Dimens.searchPillToDock * PREVIEW_SCALE)
                                .fillMaxWidth()
                                .height(Dimens.searchPillHeight * 0.7f)
                                .glassSurface(style.toSpec(), CircleShape)
                                .padding(horizontal = Spacing.l),
                            verticalAlignment = Alignment.CenterVertically,
                        ) { GoogleMark(20.dp, contentDescription = null) }
                    }
                    }
                }
            } else {
                // アプリ一覧（持ち手・検索欄・4 列のアイコンと名前）。面は描かず、後ろの壁紙がぼける。下は見本の外へ続いて見える
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(DRAWER_PREVIEW_SHEET)
                        // 透過効果を切っていれば、一覧は透けないベタ塗りの面（AppDrawer と同じ）
                        .then(if (settings.translucency) Modifier else Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = DRAWER_CORNER * PREVIEW_SCALE, topEnd = DRAWER_CORNER * PREVIEW_SCALE)))
                        .padding(horizontal = Spacing.m),
                ) {
                    Box(
                        Modifier
                            .padding(top = Spacing.s)
                            .align(Alignment.CenterHorizontally)
                            .size(width = 28.dp, height = 3.dp)
                            .background((if (settings.translucency) OnWallpaper else MaterialTheme.colorScheme.onSurface).copy(alpha = 0.6f), RoundedCornerShape(2.dp)),
                    )
                    Box(
                        Modifier
                            .padding(top = Spacing.s)
                            .fillMaxWidth()
                            .height(32.dp)
                            .searchBarSurface(CircleShape),
                    )
                    repeat(2) { rowIndex ->
                        Row(Modifier.fillMaxWidth().padding(top = Spacing.m), horizontalArrangement = Arrangement.SpaceEvenly) {
                            repeat(4) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    PreviewAppIcon(apps.getOrNull(it + rowIndex * 4), iconSpec, settings, 40.dp)
                                    // 一覧の名前は壁紙の上の文字（白）
                                    Box(Modifier.size(width = 32.dp, height = 6.dp).background((if (settings.translucency) OnWallpaper else MaterialTheme.colorScheme.onSurface).copy(alpha = 0.7f), CircleShape))
                                }
                            }
                        }
                    }
                }
            }
            PreviewTag()
        }
    }
}

/** 段のあるスライダー。段が変わるたびに目盛りの触感、離したら保存（AGENTS.md 2.11）。 */
@Composable
internal fun StepSlider(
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
internal fun SwitchRow(label: String, summary: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val toggle = withToggleHaptics(onChange)
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.minTouchTarget).padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 文言とスイッチの間を空ける（スイッチのすぐ脇まで文字が来ていた。マスター指摘 2026-12-24）
        Column(Modifier.weight(1f).padding(end = Spacing.xl)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = toggle, enabled = enabled)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> Choice(label: String, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) =
    TextChoice(label, options.map { (v, text) -> v to stringResource(text) }, selected, onSelect)

@Composable
internal fun <T> TextChoice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = Spacing.xs))
        ConnectedChoice(options, selected, onSelect)
    }
}

/**
 * M3 Expressive のつながったボタン（ToggleButton の群れ）。押すと形が変わり、選んだものはテーマの強い色の面で丸くなる
 * （古い SegmentedButton の枠線の並びをやめる。SumahoClaw の ConnectedChoiceRow と同じ作り。マスター指摘 2026-12-19）
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ConnectedChoice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val toggle = withToggleHaptics { }
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { i, (value, text) ->
            ToggleButton(
                checked = value == selected,
                onCheckedChange = { if (value != selected) { toggle(true); onSelect(value) } },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f).heightIn(min = Dimens.minTouchTarget).semantics { role = androidx.compose.ui.semantics.Role.RadioButton },
            ) { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** 許可の状態（カードの見た目を決める）。 */
internal enum class PermissionState { Needed, Granted, Limited }

/**
 * 透過効果が壁紙まで届くかのカード（案 A。許可のカードと同じ作り）。ランチャーで選んだ壁紙なら「届いている」、
 * 選んでいない・ランチャーの外で変わったなら目立つ色で「壁紙を選ぶ」、ライブ壁紙なら理由。
 */
@Composable
private fun WallpaperCard(state: WallpaperState, failed: Boolean, onPick: () -> Unit) {
    val reason = (state as? WallpaperState.Unavailable)?.reason
    val status = when {
        failed && state !is WallpaperState.Ready -> stringResource(R.string.wallpaper_pick_failed)
        reason == WallpaperState.Reason.ChangedOutside -> stringResource(R.string.wallpaper_state_changed)
        reason == WallpaperState.Reason.LiveWallpaper -> stringResource(R.string.wallpaper_state_live)
        reason == WallpaperState.Reason.ReadFailed -> stringResource(R.string.wallpaper_state_failed)
        reason == WallpaperState.Reason.NotChosen -> stringResource(R.string.wallpaper_state_not_chosen)
        else -> null
    }
    val cardState = when {
        state is WallpaperState.Ready -> PermissionState.Granted
        state is WallpaperState.Unknown -> PermissionState.Limited
        else -> PermissionState.Needed
    }
    PermissionCard(
        icon = R.drawable.ic_huge_image,
        title = stringResource(R.string.wallpaper_pick_title),
        summary = stringResource(R.string.wallpaper_pick_summary),
        state = cardState,
        status = status,
        onRequest = onPick,
        grantedLabel = stringResource(R.string.wallpaper_state_ready),
        actionLabel = stringResource(R.string.wallpaper_pick_action),
        neededIcon = R.drawable.ic_huge_info,
        laterAction = stringResource(R.string.wallpaper_pick_again),
    )
}

/**
 * 許可のカード（Expressive。マスター指定 2026-12-18: 許可が要ること・今の状態が見た目で分かるように）。
 * - 要る: tertiaryContainer の大きい面に鍵の印、何のための許可かと「許可する」ボタン
 * - 許可済み: 落ち着いた面にチェックの印と「許可済み」。角丸と色は動きで移る
 * - 許可済みだが効かない（ライブ壁紙・省電力など）: 注意の印と理由
 * このカードの下の項目は、許可されるまで [Gated] で触れなくする。
 */
@Composable
internal fun PermissionCard(
    icon: Int,
    title: String,
    summary: String,
    state: PermissionState,
    status: String?,
    onRequest: () -> Unit,
    /** 許可ではない状態のカード（壁紙）で、文言と印を差し替える。 */
    neededLabel: String? = null,
    grantedLabel: String? = null,
    actionLabel: String? = null,
    neededIcon: Int = R.drawable.ic_huge_lock,
    /** 要るとき以外も、小さいボタンで同じ操作を出す（選び直す）。 */
    laterAction: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val needed = state == PermissionState.Needed
    val container by animateColorAsState(
        when (state) {
            PermissionState.Needed -> colors.tertiaryContainer
            PermissionState.Granted -> colors.surfaceContainerLow
            PermissionState.Limited -> colors.secondaryContainer
        },
        motion.defaultEffectsSpec(), label = "permissionContainer",
    )
    val content = when (state) {
        PermissionState.Needed -> colors.onTertiaryContainer
        PermissionState.Granted -> colors.onSurface
        PermissionState.Limited -> colors.onSecondaryContainer
    }
    val corner by animateDpAsState(if (needed) 28.dp else 20.dp, motion.defaultSpatialSpec(), label = "permissionCorner")
    val badge = when (state) {
        PermissionState.Needed -> colors.tertiary to colors.onTertiary
        PermissionState.Granted -> colors.primary to colors.onPrimary
        PermissionState.Limited -> colors.secondary to colors.onSecondary
    }
    val stateIcon = when (state) {
        PermissionState.Needed -> neededIcon
        PermissionState.Granted -> R.drawable.ic_huge_check
        PermissionState.Limited -> R.drawable.ic_huge_info
    }
    Column(
        Modifier
            .padding(horizontal = Spacing.l, vertical = Spacing.s)
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .background(container)
            .animateContentSize(motion.defaultSpatialSpec())
            .padding(Spacing.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Box(Modifier.size(40.dp).background(content.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
                // 状態の小さな印（鍵・チェック・注意）を右下に重ねる。色が無くても形で分かる（AGENTS.md 2.2）
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(20.dp).background(badge.first, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(stateIcon), contentDescription = null, tint = badge.second, modifier = Modifier.size(12.dp)) }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = content)
                Text(
                    when (state) {
                        PermissionState.Needed -> status ?: neededLabel ?: stringResource(R.string.permission_needed)
                        PermissionState.Granted -> grantedLabel ?: stringResource(R.string.permission_granted)
                        PermissionState.Limited -> status ?: grantedLabel ?: stringResource(R.string.permission_granted)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (needed) colors.tertiary else content.copy(alpha = 0.8f),
                )
            }
        }
        if (needed) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = content, modifier = Modifier.padding(top = Spacing.m))
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(containerColor = colors.tertiary, contentColor = colors.onTertiary),
                modifier = Modifier.padding(top = Spacing.m).align(Alignment.End),
            ) { Text(actionLabel ?: stringResource(R.string.permission_allow)) }
        } else if (laterAction != null) {
            TextButton(onClick = onRequest, modifier = Modifier.align(Alignment.End)) { Text(laterAction) }
        }
    }
}

/**
 * 許可が要る項目。許可されるまでは薄くして触れなくし（項目そのものは見せて、何ができるかは分かるように）、
 * 押したら許可を頼む（[onLockedTap]）。許可されたら動きで元の濃さに戻る。
 */
@Composable
internal fun Gated(locked: Boolean, onLockedTap: () -> Unit, lockedCd: String? = null, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (locked) LOCKED_ALPHA else 1f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "gatedAlpha")
    val lockedDescription = lockedCd ?: stringResource(R.string.permission_locked_cd)
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha }) { content() }
        if (locked) {
            Box(
                Modifier
                    .matchParentSize()
                    .semantics { contentDescription = lockedDescription }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onLockedTap),
            )
        }
    }
}

/** 許可が無いときの項目の濃さ（M3 の使えない部品と同じ 38%）。 */
private const val LOCKED_ALPHA = 0.38f

/**
 * フォントの 1 行（マスター指定 2026-12-18: フォント名＋見本）。名前と見本をそのフォントで描く（見えている行だけ取りに行く）。
 * 英字だけのフォントは、その旨を添える（日本語は端末のフォントで描かれる）。
 */
@Composable
private fun FontRow(name: String?, title: String, japanese: Boolean, selected: Boolean, unknown: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val family = remember(name) { name?.let { fontFamilyFor(it) } ?: FontFamily.Default }
    // 使えるかを取得元に問い合わせる（見えている行だけ）。使えないフォントは薄くして選べなくする
    val context = LocalContext.current
    // まだ調べていないフォントは「問い合わせ中」から始める（端末のフォントの行は札を出さない）
    val status by produceState(name?.let { FontAvailability.peek(it) ?: FontStatus.Checking } ?: FontStatus.Available, name) {
        if (name != null && value != FontStatus.Available && value != FontStatus.NotFound) {
            value = FontStatus.Checking
            value = FontAvailability.check(context, name)
        }
    }
    val usable = status != FontStatus.NotFound
    val container by animateColorAsState(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, motion.defaultEffectsSpec(), label = "fontRowContainer")
    val corner by animateDpAsState(if (selected) GROUP_OUTER else FONT_ROW_CORNER, motion.fastSpatialSpec(), label = "fontRowCorner")
    Row(
        Modifier
            .padding(horizontal = Spacing.l, vertical = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .background(container)
            .graphicsLayer { alpha = if (usable) 1f else LOCKED_ALPHA }
            .selectable(selected = selected, enabled = usable, onClick = onClick, role = Role.RadioButton)
            .heightIn(min = 72.dp)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontFamily = family), color = colors.onSurface, maxLines = 1)
            Text(
                stringResource(if (japanese) R.string.font_sample else R.string.font_sample_latin),
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = family),
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            if (!japanese && !unknown) Text(stringResource(R.string.font_latin_only), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        if (name != null) FontStatusChip(status)
        if (selected) {
            Box(Modifier.size(28.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * フォントの状態の小さな札。使える（取れた）は落ち着いた色、問い合わせ中は進む印、使えないは error の色と × の形で示す
 * （色が無くても形と文字で分かる。AGENTS.md 2.2）。
 */
@Composable
private fun FontStatusChip(status: FontStatus) {
    val colors = MaterialTheme.colorScheme
    when (status) {
        FontStatus.Checking -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.onSurfaceVariant)
        else -> {
            val (label, container, content, icon) = when (status) {
                FontStatus.Available -> FontChip(R.string.font_status_available, colors.surfaceContainerHighest, colors.onSurfaceVariant, R.drawable.ic_huge_check)
                FontStatus.NotFound -> FontChip(R.string.font_status_not_found, colors.errorContainer, colors.onErrorContainer, R.drawable.ic_huge_close)
                else -> FontChip(R.string.font_status_unavailable, colors.secondaryContainer, colors.onSecondaryContainer, R.drawable.ic_huge_info)
            }
            Row(
                Modifier.clip(CircleShape).background(container).padding(horizontal = Spacing.s, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(12.dp))
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = content, modifier = Modifier.padding(start = 2.dp))
            }
        }
    }
}

private data class FontChip(val label: Int, val container: androidx.compose.ui.graphics.Color, val content: androidx.compose.ui.graphics.Color, val icon: Int)

/** アイコンパックの行（フォントの行と同じ作り。左にパックのアイコン、選ぶと丸くなって色が付き、チェック）。[packageName] が null なら「なし」。 */
@Composable
private fun IconPackRow(packageName: String?, title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val context = LocalContext.current
    val container by animateColorAsState(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, motion.defaultEffectsSpec(), label = "iconPackRowContainer")
    val corner by animateDpAsState(if (selected) GROUP_OUTER else FONT_ROW_CORNER, motion.fastSpatialSpec(), label = "iconPackRowCorner")
    val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, packageName) {
        if (packageName != null) value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(ICON_PACK_ROW_ICON_PX, ICON_PACK_ROW_ICON_PX).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier
            .padding(horizontal = Spacing.l, vertical = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .background(container)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .heightIn(min = 72.dp)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            val i = icon
            if (i != null) Image(i, contentDescription = null, modifier = Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_huge_grid), contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) colors.onSecondaryContainer else colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (selected) {
            Box(Modifier.size(28.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** アイコンパックの行のアイコンの絵の大きさ（px）と、Play ストアでパックを探す検索。 */
private const val ICON_PACK_ROW_ICON_PX = 120
private const val ICON_PACK_STORE_SEARCH = "market://search?q=icon%20pack&c=apps"

/** このアプリのストアのページを開く。Play ストアが無ければブラウザで。デバッグ版でも、公開しているアプリのページにする。 */
private fun openStorePage(context: android.content.Context) {
    val id = context.packageName.removeSuffix(".debug")
    fun open(intent: Intent) = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!open(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).setPackage("com.android.vending"))) open(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")))
}

/** 選んでいないフォントの行の角。 */
private val FONT_ROW_CORNER = 12.dp

/** つながったグループの [index] 番目（全 [count]）の形。外側の角を大きく、内側を小さく（M3 Expressive のリスト）。 */
internal fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) GROUP_OUTER else GROUP_INNER
    val bottom = if (index == count - 1) GROUP_OUTER else GROUP_INNER
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * 操作の行（ページの行と同じ作り）。行全体を押せ、左に印、右に「進む」か「外の画面へ」の印。
 * ラベルの横に同じ言葉のボタンを並べる事務的な形はやめた（マスター指摘 2026-12-18）。[highlight] は目立たせたい案内。
 */
@Composable
internal fun ActionRow(
    icon: Int,
    label: String,
    summary: String?,
    shape: RoundedCornerShape = RoundedCornerShape(GROUP_OUTER),
    highlight: Boolean = false,
    external: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (highlight) colors.tertiaryContainer else colors.surfaceContainerHigh
    val content = if (highlight) colors.onTertiaryContainer else colors.onSurface
    Row(
        Modifier
            .padding(horizontal = Spacing.l, vertical = 1.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Box(
            Modifier.size(40.dp).background(if (highlight) colors.tertiary else colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = if (highlight) colors.onTertiary else colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = content)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.75f))
        }
        Icon(
            painterResource(if (external) R.drawable.ic_huge_arrow_up_right else R.drawable.ic_huge_chevron_right),
            contentDescription = null, tint = content.copy(alpha = 0.75f), modifier = Modifier.size(20.dp),
        )
    }
}

/** アプリの版（versionName と versionCode）。読むだけの行。 */
@Composable
private fun VersionRow() {
    val colors = MaterialTheme.colorScheme
    val version = stringResource(R.string.version_value, jp.miyavi.android.kobitolauncher.BuildConfig.VERSION_NAME, jp.miyavi.android.kobitolauncher.BuildConfig.VERSION_CODE)
    Row(
        Modifier
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { }
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.version_label), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(version, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

/**
 * ファイルとやり取りするカード（バックアップと、フィードのサイトの一覧。マスター指摘 2026-12-18: ラベルの横に同じ言葉のボタンは
 * 事務的）。何が入るかを短く言い、エクスポート・インポートはつながったボタン（M3 Expressive の ButtonGroup の形。押すと角が変わる）で並べる。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TransferCard(icon: Int, title: String, summary: String, canExport: Boolean = true, onExport: () -> Unit, onImport: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerHigh)
            .padding(Spacing.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            Box(Modifier.size(40.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Row(
            Modifier.padding(top = Spacing.l).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            Button(
                onClick = onExport,
                enabled = canExport,
                shapes = ButtonDefaults.shapes(ButtonGroupDefaults.connectedLeadingButtonShape, ButtonGroupDefaults.connectedLeadingButtonPressShape),
                modifier = Modifier.weight(1f).heightIn(min = TRANSFER_BUTTON_HEIGHT),
            ) {
                Icon(painterResource(R.drawable.ic_huge_upload), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.s))
                Text(stringResource(R.string.backup_export))
            }
            FilledTonalButton(
                onClick = onImport,
                shapes = ButtonDefaults.shapes(ButtonGroupDefaults.connectedTrailingButtonShape, ButtonGroupDefaults.connectedTrailingButtonPressShape),
                modifier = Modifier.weight(1f).heightIn(min = TRANSFER_BUTTON_HEIGHT),
            ) {
                Icon(painterResource(R.drawable.ic_huge_download), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.s))
                Text(stringResource(R.string.backup_import))
            }
        }
    }
}

/** エクスポート・インポートのボタンの高さ（M3 Expressive の中くらいのボタン）。 */
private val TRANSFER_BUTTON_HEIGHT = 52.dp

@Composable
internal fun Note(text: String) {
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
internal fun CustomColorDialog(initial: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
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
    /** 透過効果と壁紙（見た目のすぐ下。このランチャーのきれいさの要なので 1 ページにまとめる。マスター指定 2026-12-19）。 */
    Glass(R.string.section_glass, R.string.page_glass_summary, R.drawable.ic_huge_blur),
    Home(R.string.section_home, R.string.page_home_summary, R.drawable.ic_huge_home),
    Dock(R.string.section_dock, R.string.page_dock_summary, R.drawable.ic_huge_layers),
    /** 左端のフィード（独立したページ。マスター指定 2026-12-23）。 */
    Feed(R.string.section_feed, R.string.page_feed_summary, R.drawable.ic_huge_news),
    /** ホームの隣のカレンダー（端末の許可が要る。フィードと同じ作りの専用のページ。マスター指定 2026-12-24）。 */
    Calendar(R.string.section_calendar, R.string.page_calendar_summary, R.drawable.ic_huge_calendar),
    /** 非表示にしたアプリ。以前は「アプリ一覧」のページの下にあった（マスター指定 2026-12-23）。 */
    HiddenApps(R.string.section_hidden, R.string.page_hidden_summary, R.drawable.ic_huge_view_off),
    Badges(R.string.section_badges, R.string.page_badges_summary, R.drawable.ic_huge_notification),
    Gestures(R.string.section_gestures, R.string.page_gestures_summary, R.drawable.ic_huge_drag),
    FeedSites(R.string.feed_sites, R.string.feed_sites_page_summary, R.drawable.ic_huge_news, parent = Feed),
    FeedAdd(R.string.feed_add, R.string.feed_add_summary, R.drawable.ic_huge_plus, parent = Feed),
    FeedMute(R.string.feed_mute, R.string.feed_mute_summary, R.drawable.ic_huge_blocked, parent = Feed),
    CalendarColors(R.string.calendar_colors, R.string.calendar_colors_summary, R.drawable.ic_huge_palette, parent = Calendar),
    /** 便利な機能の動く見本（最初の画面の「その他」から。specs/006-first-run FR-030）。 */
    Tricks(R.string.tricks_title, R.string.tricks_summary, R.drawable.ic_huge_touch),
    /** オープンソースのライセンス（最初の画面の「その他」から）。 */
    Licenses(R.string.licenses_title, R.string.licenses_summary, R.drawable.ic_huge_info),
    /** 3 階層目（見た目の下）。 */
    Fonts(R.string.font_setting, R.string.font_page_summary, R.drawable.ic_huge_text_font, parent = Look),
    /** 3 階層目（見た目の下）。マスター指定 2026-12-20。 */
    IconPacks(R.string.icon_pack, R.string.icon_pack_page_summary, R.drawable.ic_huge_grid, parent = Look),
}

/** 便利な機能の見本に渡す、ホームの様子（今の設定・壁紙・自分のアプリ）。 */
@Composable
private fun trickState(s: LauncherSettings, layout: jp.miyavi.android.kobitolauncher.core.model.HomeLayout?, apps: List<AppEntry>?, wallpaper: PreviewBackdrop, powerSave: Boolean): jp.miyavi.android.kobitolauncher.feature.home.HomeUiState {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val image = wallpaper.image
    val strength = if (powerSave) 0 else s.commonStrength
    val soft by produceState<Pair<ImageBitmap?, jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands?>>(null to null, image, strength) {
        value = if (image == null) null to null else withContext(Dispatchers.Default) {
            (if (strength == 0) null else jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperSource.depthBlurred(image, jp.miyavi.android.kobitolauncher.core.designsystem.drawerBackdropRadius(strength).value * density)) to
                jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands.of(image.asAndroidBitmap())
        }
    }
    return remember(s, layout, apps, wallpaper, powerSave, soft) {
        val all = apps.orEmpty()
        jp.miyavi.android.kobitolauncher.feature.home.HomeUiState(
            layout = layout ?: jp.miyavi.android.kobitolauncher.core.model.HomeLayout(), settings = s, appsByComponent = all.associateBy { jp.miyavi.android.kobitolauncher.feature.home.componentKey(it.component.packageName, it.component.className) }, drawerApps = all, allApps = all,
            wallpaperImage = image, wallpaperDepth = soft.first, wallpaperBands = soft.second, wallpaperLook = wallpaper.look, powerSave = powerSave, appsLoaded = apps != null,
        )
    }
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
    val plate = if (spec.glass) jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate.Live else jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate.None
    if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(size).iconPlate(plate, settings.iconShape.composeShape())) else PreviewIcon(settings, size)
}

@Composable
private fun PreviewIcon(settings: LauncherSettings, size: Dp) {
    Box(Modifier.size(size).clip(settings.iconShape.composeShape()).background(MaterialTheme.colorScheme.primaryContainer))
}


private const val ICON_PREVIEW_COUNT = 8

/** 見本はホームより小さいので、ぼかしの半径もこの割合で縮める。 */
private const val PREVIEW_SCALE = 0.5f

/** 見本の背景の元。ランチャーで選んだ壁紙があればその絵、無ければ壁紙の色。 */
@Immutable
private class PreviewBackdrop(val look: WallpaperLook?, val image: ImageBitmap?)

/**
 * 見本の背景。ランチャーで選んだ壁紙があれば、ホームと同じくその絵を描いて透かす元にする。
 * 無ければ（端末で選んだ壁紙は読めない）壁紙の色（WallpaperColors）で壁紙の代わりを描く。ぼかしが見て分かるよう色の丸を 2 つ置く。
 * [blur] は壁紙のぼかしの見本、ダークのときはホームと同じく暗くする。
 */
@Composable
private fun BoxScope.WallpaperStandIn(backdrop: PreviewBackdrop, haze: dev.chrisbanes.haze.HazeState, blur: Dp = 0.dp) {
    val colors = MaterialTheme.colorScheme
    val dim = if (androidx.compose.foundation.isSystemInDarkTheme()) WALLPAPER_DIM_DARK else 0f
    val soften = if (blur > 0.dp) Modifier.blur(blur, BlurredEdgeTreatment.Rectangle) else Modifier
    val image = backdrop.image
    if (image != null) {
        Box(Modifier.matchParentSize().glassSource(haze, HAZE_KEY_WALLPAPER, 0f)) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().then(soften))
            if (dim > 0f) Box(Modifier.matchParentSize().background(colors.scrim.copy(alpha = dim)))
        }
        return
    }
    val look = backdrop.look
    Canvas(Modifier.matchParentSize().then(soften)) {
        if (look == null) {
            drawRect(colors.surfaceContainerHighest)
        } else {
            drawRect(Brush.linearGradient(listOf(Color(look.primary), Color(look.secondary), Color(look.tertiary))))
            drawCircle(Color(look.tertiary), radius = size.minDimension * 0.32f, center = Offset(size.width * 0.78f, size.height * 0.28f))
            drawCircle(Color(look.secondary), radius = size.minDimension * 0.22f, center = Offset(size.width * 0.2f, size.height * 0.7f))
        }
        if (dim > 0f) drawRect(colors.scrim.copy(alpha = dim))
    }
}

/**
 * 見た目の見本（1 つにまとめる。マスター指定 2026-12-18）。今の壁紙の上に、ホームの実際のアプリ 8 つ（形・ミニマルアイコン）、
 * それに重なる長押しのメニューと、下の検索欄（共通の透過効果）を描く。テーマ・透過効果・形を変えた瞬間に変わる。
 */
@Composable
private fun LookPreview(wallpaper: PreviewBackdrop, powerSave: Boolean, settings: LauncherSettings, spec: IconSpec, entries: List<AppEntry>) {
    val haze = rememberHazeState()
    val shape = RoundedCornerShape(24.dp)
    val label = labelStyle(settings.home, shadow = true)
    // 見本の中のメニューも、ホームと同じく後ろの壁紙の色で文字の明暗を決める（見本の壁紙の平均の色。ダークの暗さも重ねる）
    val scrim = MaterialTheme.colorScheme.scrim
    val dim = if (androidx.compose.foundation.isSystemInDarkTheme()) WALLPAPER_DIM_DARK else 0f
    val previewTone by androidx.compose.runtime.produceState<jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone?>(null, wallpaper, dim, scrim) {
        val base = wallpaper.image?.let { img ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands.of(img.asAndroidBitmap()).average(0f, 1f)
            }
        } ?: wallpaper.look?.let { Color(it.primary) }
        value = base?.let { c ->
            val shown = if (dim > 0f) scrim.copy(alpha = dim).compositeOver(c) else c
            jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone { _, _ -> shown }
        }
    }
    CompositionLocalProvider(
        LocalGlass provides glassEnvironment(haze, real = !powerSave, kind = settings.glassKind, strength = settings.commonStrength, opacity = settings.commonOpacity, wallpaper = wallpaper.image != null, plain = !settings.translucency),
        jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone provides previewTone,
    ) {
        Box(
            Modifier
                .padding(horizontal = Spacing.l, vertical = Spacing.s)
                .fillMaxWidth()
                .height(LOOK_PREVIEW_HEIGHT)
                .clip(shape),
        ) {
            WallpaperStandIn(wallpaper, haze)
            // 透かす元（アイコン。ホームと同じく、壁紙の代わりの色は透かす元に入れない）
            Box(Modifier.matchParentSize().glassSource(haze, HAZE_KEY_PAGE, 1f)) {
                Column(Modifier.fillMaxWidth().padding(top = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    entries.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { entry ->
                                val icon = rememberAppIcon(entry, spec)
                                Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(48.dp * (settings.home.iconScale / 100f))) { icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
                                    Text(entry.label, style = label, color = OnWallpaper, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Spacing.xs))
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.width(72.dp)) }
                        }
                    }
                }
            }
            // 長押しのメニュー（アイコンに重ねて、透過効果の効き方を見せる）
            // バブルとランチャーの設定は、アプリ情報の面の下に左から並ぶ丸いボタン（ホームのメニューと同じ並び）
            Column(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = Spacing.m, top = Spacing.xl)
                    .width(150.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val menu = menuSpec()
                val band = jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand()
                Box(Modifier.fillMaxWidth().glassSurface(menu, RoundedCornerShape(20.dp))) {
                    jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk(menu, band) {
                        Text(
                            stringResource(R.string.menu_app_info), style = MaterialTheme.typography.bodyMedium.onGlass(), color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.s + Spacing.xs),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.drawable.ic_huge_layers, R.drawable.ic_huge_settings).forEach {
                        Box(Modifier.size(36.dp).glassSurface(menu, CircleShape), contentAlignment = Alignment.Center) {
                            jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk(menu, band) {
                                Icon(painterResource(it), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            // 検索欄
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
                GoogleMark(18.dp, contentDescription = null)
            }
        }
    }
}

private val LOOK_PREVIEW_HEIGHT = 300.dp

private val HOME_PREVIEW_HEIGHT = 320.dp

/**
 * ホームの見本（マスター指定 2026-12-18）。ウィジェットの透過効果が必ず見えるよう、1〜2 段目に時計のダミーのウィジェットを
 * 横いっぱいに置き、その下に実際のアプリを今の格子の数で 2 段並べる。ウィジェットの透過効果と適用率、壁紙のぼかし、
 * ドック、検索のピルを描く。
 */
@Composable
private fun HomePreview(
    wallpaper: PreviewBackdrop,
    powerSave: Boolean,
    settings: LauncherSettings,
    spec: IconSpec,
    layout: HomeLayout?,
    apps: List<AppEntry>,
    dockApps: List<AppEntry?>,
) {
    val haze = rememberHazeState()
    val shape = RoundedCornerShape(24.dp)
    val dock = settings.dockSurface.withCommon(settings.glassKind, settings.commonStrength)
    // 1 ページ目のアプリを先に、足りなければほかのアプリで埋める
    val homeApps = remember(layout, apps, settings.columns) {
        val onHome = layout?.pages?.firstOrNull()?.items.orEmpty().filterIsInstance<AppItem>()
            .mapNotNull { item -> apps.firstOrNull { it.component.packageName == item.app.packageName && it.component.className == item.app.className } }
        (onHome + apps).distinctBy { it.component }.take(settings.columns * HOME_PREVIEW_APP_ROWS)
    }
    CompositionLocalProvider(LocalGlass provides glassEnvironment(haze, real = !powerSave, kind = settings.glassKind, strength = settings.commonStrength, opacity = settings.commonOpacity, wallpaper = wallpaper.image != null, plain = !settings.translucency)) {
        Box(
            Modifier
                .padding(horizontal = Spacing.l, vertical = Spacing.s)
                .fillMaxWidth()
                .height(HOME_PREVIEW_HEIGHT)
                .clip(shape),
        ) {
            WallpaperStandIn(wallpaper, haze, blur = WALLPAPER_BLUR_STEP * settings.wallpaperBlur * PREVIEW_SCALE)
            Column(Modifier.matchParentSize().padding(Spacing.s)) {
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = Spacing.l)
                        .glassSource(haze, HAZE_KEY_PAGE, 1f),
                ) {
                    val cellW = maxWidth / settings.columns
                    val cellH = maxHeight / settings.rows
                    val icon = minOf(Dimens.iconBase * (settings.home.iconScale / 100f) * PREVIEW_SCALE, cellW - Spacing.xs, cellH - Spacing.xs)
                    // ダミーのウィジェット（横いっぱい × 2 段）
                    Box(Modifier.size(cellW * settings.columns, cellH * HOME_PREVIEW_WIDGET_ROWS)) { PreviewWidget(settings) }
                    homeApps.forEachIndexed { i, entry ->
                        val x = i % settings.columns
                        val y = HOME_PREVIEW_WIDGET_ROWS + i / settings.columns
                        if (y < settings.rows) {
                            Box(Modifier.offset(cellW * x, cellH * y).size(cellW, cellH), contentAlignment = Alignment.Center) {
                                PreviewAppIcon(entry, spec, settings, icon)
                            }
                        }
                    }
                }
                // ドック（ホームと同じ並び。名前は出さない）
                val dockIcon = Dimens.iconBase * (settings.home.iconScale / 100f) * PREVIEW_SCALE
                Row(
                    Modifier
                        .padding(top = Spacing.s)
                        .fillMaxWidth()
                        .height(dockIcon + Dimens.dockVerticalPadding)
                        .glassSurface(settings.dockSpec(), RoundedCornerShape(dock.cornerDp.dp * PREVIEW_SCALE))
                        .padding(horizontal = Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dockApps.forEach { entry -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PreviewAppIcon(entry, spec, settings, dockIcon) } }
                }
                if (settings.showSearchPill) {
                    Row(
                        Modifier
                            .padding(top = Spacing.s)
                            .fillMaxWidth()
                            .height(Dimens.searchPillHeight * PREVIEW_SCALE)
                            .glassSurface(dock.toSpec(), CircleShape)
                            .padding(horizontal = Spacing.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GoogleMark(14.dp, contentDescription = null)
                    }
                }
            }
            PreviewTag()
        }
    }
}

/** ホームの見本のダミーのウィジェットの段数と、その下のアプリの段数。 */
private const val HOME_PREVIEW_WIDGET_ROWS = 2
private const val HOME_PREVIEW_APP_ROWS = 2

/**
 * ダミーのウィジェット（時計と日付）。ホームと同じ作りで、透過効果を適用するときは背景を適用率のぶん薄くし、
 * その下にメニューと同じ濃さの透過効果を敷く（壁紙だけを映す）。適用しないときは不透明な背景。
 */
@Composable
private fun PreviewWidget(settings: LauncherSettings) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val now = remember { java.time.LocalDateTime.now() }
    val time = remember(now) { now.format(java.time.format.DateTimeFormatter.ofPattern("H:mm")) }
    val date = remember(now) { now.format(java.time.format.DateTimeFormatter.ofPattern("M/d E")) }
    Box(Modifier.fillMaxSize().padding(Spacing.xs)) {
        if (settings.widgetTranslucent && settings.translucency) Box(Modifier.matchParentSize().glassSurface(commonSpec(CommonOpacity.menu, GlassSource.WallpaperOnly), shape))
        val alpha = if (settings.widgetTranslucent && settings.translucency) settings.widgetOpacity / 100f else 1f
        Box(Modifier.matchParentSize().background(colors.surfaceContainer.copy(alpha = alpha), shape))
        Row(
            Modifier.align(Alignment.CenterStart).padding(horizontal = Spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(time, style = MaterialTheme.typography.displaySmall, color = colors.onSurface, maxLines = 1)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(date, style = MaterialTheme.typography.labelLarge, color = colors.primary, maxLines = 1)
                Box(Modifier.size(width = 72.dp, height = 6.dp).background(colors.onSurfaceVariant.copy(alpha = 0.5f), CircleShape))
            }
        }
    }
}

/** 見本の左上の「見本」の札。 */
@Composable
private fun BoxScope.PreviewTag() {
    Text(
        stringResource(R.string.preview),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.align(Alignment.TopStart).padding(Spacing.s).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** ライセンスの一覧（名前の順。行は名前と許諾の種類・版）。押すと全文。 */
private fun androidx.compose.foundation.lazy.LazyListScope.licensesList(
    entries: List<jp.miyavi.android.kobitolauncher.core.licenses.OssEntry>?,
    onOpen: (jp.miyavi.android.kobitolauncher.core.licenses.OssEntry) -> Unit,
) {
    if (entries == null) {
        item(key = "licenses:loading") {
            Box(Modifier.fillMaxWidth().padding(Spacing.xl), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
        }
        return
    }
    if (entries.isEmpty()) {
        item(key = "licenses:failed") { Note(stringResource(R.string.licenses_load_failed)) }
        return
    }
    items(entries, key = { "license:" + it.id }) { entry ->
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onOpen(entry) }
                .heightIn(min = Dimens.minTouchTarget)
                .padding(horizontal = Spacing.xl, vertical = Spacing.m),
        ) {
            Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(entry.licenseNames.ifEmpty { null }, entry.version).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 許諾の全文（長い文はダイアログの中だけスクロールする）。 */
@Composable
private fun LicenseDialog(entry: jp.miyavi.android.kobitolauncher.core.licenses.OssEntry, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                val texts = entry.licenses.mapNotNull { it.text ?: it.url }
                if (texts.isEmpty()) Text(stringResource(R.string.licenses_no_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                texts.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

/** ローカル AI の用意を確かめていることを、見せ始めるまで。 */
private const val SLOW_CHECK_MS = 400L

package jp.miyavi.android.kobitolauncher

import android.app.ActivityOptions
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalAnimationsRemoved
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.kobitolauncher.core.designsystem.ProvideLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.feature.home.HomeScreen
import jp.miyavi.android.kobitolauncher.feature.home.HomeViewModel
import jp.miyavi.android.kobitolauncher.feature.home.LauncherActions
import jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity
import jp.miyavi.android.kobitolauncher.feature.setup.SetupHost
import jp.miyavi.android.kobitolauncher.feature.split.SplitPickerActivity
import jp.miyavi.android.kobitolauncher.feature.widgets.spanFor
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import jp.miyavi.android.kobitolauncher.core.model.FeedSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope
import android.os.Process
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem

/**
 * ホーム（FR-001）。表示の前に重い処理を置かない（憲章 I）。一覧・アイコン・壁紙は裏で作る。
 */
class LauncherActivity : ComponentActivity(), LauncherActions {
    private val viewModel: HomeViewModel by viewModels()
    private val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var animationsRemoved by mutableStateOf(false)
    private var isDefaultHome by mutableStateOf(true)
    private var resumed = false
    /** 見えている間（onStart〜onStop）。ホームのジェスチャーは onPause の後に届くので、resumed では判定できない。 */
    private var started = false
    private var restoring = false
    /** 画面分割の 2 つ目を選ぶ画面を出すまでの待ち。 */
    private var splitting: kotlinx.coroutines.Job? = null

    /** ウィジェットを置く途中の状態（許可・設定画面から戻るまで）。 */
    private var pendingWidget: PendingWidget? = null

    /** [restoreItem] はバックアップから戻したウィジェットの項目（結び直すとき）。null なら新しく置く。 */
    private data class PendingWidget(val id: Int, val info: AppWidgetProviderInfo, val span: Span, val page: Int, val restoreItem: Long? = null)

    /**
     * 結び直しの結果は保存し終えてから次へ進むので、試した項目の記録は持たない（同じバックアップをもう一度戻すと、
     * 前に試した番号が飛ばされていた。コードレビュー 2026-12-19）。
     */

    private val bindWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val p = pendingWidget ?: return@registerForActivityResult
        if (result.resultCode == RESULT_OK) configureOrPlace(p) else cancelWidget()
    }

    private val configureWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val p = pendingWidget ?: return@registerForActivityResult
        if (result.resultCode == RESULT_OK) placeWidget(p) else cancelWidget()
    }

    override val feed by lazy { jp.miyavi.android.kobitolauncher.core.feed.NeoFeed(this) }

    override val originalFeed by lazy { jp.miyavi.android.kobitolauncher.feature.feed.OriginalFeed() }
    override val calendarPane by lazy { jp.miyavi.android.kobitolauncher.feature.feed.SidePanel() }

    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshDefaultHome() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { true },
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { true },
        )
        super.onCreate(savedInstanceState)
        followScreen(resources.configuration)
        // ウィジェットの許可・設定の画面に出ている間にランチャーが作り直されても、結果を受け取れるようにする
        savedInstanceState?.let(::restorePending)
        // 左端のフィード。オフの間はつながない
        lifecycleScope.launch {
            launcherApp.store.settings.map { it.feedEnabled && it.feedSource == FeedSource.NeoFeed }.distinctUntilChanged().collect { feed.setEnabled(it) }
        }
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            LauncherTheme(state.settings.colorTheme, state.settings.customSeedArgb, state.settings.fontFamily) {
                ProvideLauncherHaptics(state.settings.haptics) {
                    CompositionLocalProvider(LocalAnimationsRemoved provides animationsRemoved) {
                        SetupHost(launcherApp.setup, viewModel, isDefaultHome, ::requestDefaultHome) { guest, staged ->
                            HomeScreen(viewModel, this, homePressed, isDefaultHome, guest, staged)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        viewModel.setVisible(true)
        launcherApp.widgets.startListening()
        feed.onStart()
        launcherApp.wallpaper.refresh()
        refreshDefaultHome()
    }

    override fun onResume() {
        super.onResume()
        animationsRemoved = !android.animation.ValueAnimator.areAnimatorsEnabled()
        resumed = true
        restoreNextWidget()
    }

    /**
     * バックアップから戻したウィジェット（未接続）を 1 つずつ結び直す。ウィジェットを置くときと同じく、
     * 許可（ACTION_APPWIDGET_BIND）と設定の画面を通す。取り消したら、その項目はホームから外す。
     */
    private fun restoreNextWidget() {
        if (!resumed || restoring || pendingWidget != null) return
        restoring = true
        lifecycleScope.launch {
            val layout = launcherApp.store.layout.first()
            val item = layout.widgets().firstOrNull { it.unbound }
            if (item == null || !resumed || pendingWidget != null) {
                restoring = false
                return@launch
            }
            val provider = ComponentName.unflattenFromString(item.provider)
            val info = provider?.let { p ->
                withContext(Dispatchers.IO) {
                    AppWidgetManager.getInstance(this@LauncherActivity).getInstalledProvidersForProfile(Process.myUserHandle()).firstOrNull { it.provider == p }
                }
            }
            if (!resumed || pendingWidget != null) {
                restoring = false
                return@launch
            }
            if (info == null) {
                viewModel.removeWidgetNow(item.id)
                restoring = false
                restoreNextWidget()
                return@launch
            }
            val host = launcherApp.widgets
            val id = host.allocateId()
            val pending = PendingWidget(id, info, item.span, 0, restoreItem = item.id)
            pendingWidget = pending
            restoring = false
            if (host.bindIfAllowed(id, info.provider)) {
                configureOrPlace(pending)
            } else {
                bindWidget.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider),
                )
            }
        }
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onStop() {
        started = false
        viewModel.setVisible(false)
        launcherApp.widgets.stopListening()
        feed.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        feed.onDestroy()
        super.onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        feed.attach()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        followScreen(newConfig)
        feed.attach()
    }

    /**
     * スマホの大きさでは縦向き、広い画面（折りたたみの内側・タブレット）では端末の向きに従う。Android 17 からは広い画面で縦の固定が
     * 効かないので、前の版でも同じにそろえる（卓上の形は、横に持ち替えて使う）。
     */
    private fun followScreen(config: android.content.res.Configuration) {
        val wanted = if (config.smallestScreenWidthDp >= WIDE_SCREEN_DP) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (requestedOrientation != wanted) requestedOrientation = wanted
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // ホームにいるときのホームボタン（AGENTS.md 2.8、contracts/ui.md）
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // ホームの画面が見えている間に届いたら「ホームにいるときのホーム」。ジェスチャーでは onPause の後に届き、
            // 検索欄に入力中（キーボードが出ている）だとフォーカスも外れていて、アプリ一覧が閉じなかった（マスター指摘 2026-12-20）。
            // 別のアプリから戻ってきたときは、ランチャーは止まっている（onStop の後）ので、ここには入らない
            // フィードから開いた記事を見ているときのホームは、フィードではなくホームへ戻る（「戻る」ならフィードのまま）
            if (started || resumed || hasWindowFocus()) homePressed.tryEmit(Unit) else { feed.close(animate = false); originalFeed.close(animate = false); calendarPane.close(animate = false) }
        }
    }

    private fun refreshDefaultHome() {
        isDefaultHome = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    }

    // ---- LauncherActions ----

    /**
     * アプリを開く動き。アイコンの絵があれば、その絵が押した所から画面いっぱいへ広がりながらアプリに変わる
     * （ActivityOptions.makeThumbnailScaleUpAnimation。公開の API で Pixel の「アイコンが窓に変わる」に一番近い）。
     * 絵が無ければ、アプリの窓が押した所から広がる。
     */
    private fun options(bounds: androidx.compose.ui.geometry.Rect, icon: androidx.compose.ui.graphics.ImageBitmap? = null): Bundle? {
        if (bounds.isEmpty) return null
        val w = bounds.width.toInt().coerceAtLeast(1)
        val h = bounds.height.toInt().coerceAtLeast(1)
        if (icon != null) {
            val thumb = android.graphics.Bitmap.createScaledBitmap(icon.asAndroidBitmap(), w, h, true)
            return ActivityOptions.makeThumbnailScaleUpAnimation(window.decorView, thumb, bounds.left.toInt(), bounds.top.toInt()).toBundle()
        }
        return ActivityOptions.makeScaleUpAnimation(
            window.decorView,
            bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt(),
        ).toBundle()
    }

    private fun androidx.compose.ui.geometry.Rect.toAndroid(): Rect? =
        if (isEmpty) null else Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())

    override fun launchApp(entry: AppEntry, bounds: androidx.compose.ui.geometry.Rect, icon: androidx.compose.ui.graphics.ImageBitmap?, systemAnimation: Boolean) {
        if (entry.component.packageName == jp.miyavi.android.kobitolauncher.core.feed.FeedProtocol.PACKAGE) jp.miyavi.android.kobitolauncher.core.feed.NeoFeed.visited = true
        // 押した所（sourceBounds）はいつも渡す。動きの指定は、ランチャー側で飛び込む動きをしないときだけ
        runCatching { launcherApp.apps.launch(entry, bounds.toAndroid(), if (systemAnimation) options(bounds, icon) else null) }
    }

    override fun startShortcut(packageName: String, id: String, bounds: androidx.compose.ui.geometry.Rect): Boolean =
        launcherApp.shortcuts.start(packageName, id, bounds.toAndroid())

    override fun openAppInfo(entry: AppEntry, bounds: androidx.compose.ui.geometry.Rect) {
        runCatching { launcherApp.apps.openAppInfo(entry, bounds.toAndroid()) }
    }

    override fun uninstall(packageName: String) {
        runCatching { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))) }
    }

    override fun openSplit(entry: AppEntry) {
        splitting?.cancel()
        splitting = lifecycleScope.launch {
            launchApp(entry, androidx.compose.ui.geometry.Rect.Zero, null, systemAnimation = false)
            // アプリが前に出てから、その隣に選ぶ画面を出す（前に出る前に頼むと、組む相手がいない）
            val covered = kotlinx.coroutines.withTimeoutOrNull(SPLIT_COVER_MS) { while (resumed) kotlinx.coroutines.delay(SPLIT_POLL_MS); true }
            if (covered == null) {
                // 開けなかった・すぐ戻ってきた
                android.widget.Toast.makeText(applicationContext, jp.miyavi.android.kobitolauncher.R.string.split_failed, android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            kotlinx.coroutines.delay(SPLIT_SETTLE_MS)
            // 待っている間にホームへ戻っていたら、やめる
            if (!resumed) runCatching { startActivity(SplitPickerActivity.beside(this@LauncherActivity, entry.component)) }
        }
    }

    override fun reconfigureWidget(appWidgetId: Int) {
        // 置いた後の設定し直しなので、結果は待たない（取り消してもウィジェットはそのまま）
        runCatching { launcherApp.widgets.host.startAppWidgetConfigureActivityForResult(this, appWidgetId, 0, REQUEST_RECONFIGURE, null) }
    }

    override fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    /**
     * 検索の結果の一番下の「ブラウザで検索」。既定のブラウザで Google の検索結果を開く（2026-12-19 改訂。以前は Google アプリに渡していた。
     * マスター指定）。ランチャーは通信しない（開くのはブラウザ）。ブラウザが無ければ出さない。
     */
    override val webSearch: ((String) -> Unit)? by lazy {
        val probe = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(WEB_SEARCH_URL)).addCategory(Intent.CATEGORY_BROWSABLE)
        if (probe.resolveActivity(packageManager) == null) null else { query: String ->
            val uri = android.net.Uri.parse(WEB_SEARCH_URL).buildUpon().appendQueryParameter("q", query).build()
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            Unit
        }
    }

    override fun openLink(url: String, bounds: androidx.compose.ui.geometry.Rect) {
        // 開くのはブラウザ。https のほかは開かない（記事の場所は、よそから届いた値）
        val uri = Uri.parse(url)
        if (uri.scheme != "https") return
        val view = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            // 対応するブラウザは、戻りやすい簡単な画面（カスタムタブ）で開く
            .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
        runCatching { startActivity(view, options(bounds)) }
    }

    override fun shareLink(title: String, url: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_TITLE, title)
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    override fun openFeedSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_FEED))
    }

    override fun openCalendarSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_CALENDAR))
    }

    override fun openAppDetails() {
        runCatching { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
    }

    override fun requestDefaultHome() {
        val roles = getSystemService(RoleManager::class.java)
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }
        }
    }

    override fun addWidget(info: AppWidgetProviderInfo, cellWidthPx: Float, cellHeightPx: Float, page: Int) {
        if (pendingWidget != null) return
        val settings = viewModel.state.value.settings
        val (w, h) = spanFor(info, cellWidthPx, cellHeightPx, settings.columns, settings.rows)
        val host = launcherApp.widgets
        val id = host.allocateId()
        val pending = PendingWidget(id, info, Span(w, h), page)
        pendingWidget = pending
        if (host.bindIfAllowed(id, info.provider)) {
            configureOrPlace(pending)
        } else {
            bindWidget.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider),
            )
        }
    }

    private fun configureOrPlace(p: PendingWidget) {
        val optional = p.info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        val configure: ComponentName? = p.info.configure
        if (configure != null && !optional) {
            runCatching {
                configureWidget.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                        .setComponent(configure)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, p.id),
                )
            }.onFailure {
                // ほかのアプリの設定画面を直接開けないときは、ホストに頼む
                runCatching { launcherApp.widgets.host.startAppWidgetConfigureActivityForResult(this, p.id, 0, REQUEST_CONFIGURE, null) }
                    .onFailure { placeWidget(p) }
            }
        } else {
            placeWidget(p)
        }
    }

    @Deprecated("startAppWidgetConfigureActivityForResult の結果だけを受ける")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIGURE) {
            val p = pendingWidget ?: return
            if (resultCode == RESULT_OK) placeWidget(p) else cancelWidget()
        }
    }

    private fun placeWidget(p: PendingWidget) {
        pendingWidget = null
        if (p.restoreItem != null) {
            restoring = true
            lifecycleScope.launch {
                viewModel.bindRestoredWidgetNow(p.restoreItem, p.id)
                restoring = false
                restoreNextWidget()
            }
        } else {
            viewModel.addWidget(p.id, p.info.provider, p.span, p.page)
        }
    }

    private fun cancelWidget() {
        val p = pendingWidget
        pendingWidget = null
        p?.let { launcherApp.widgets.deleteId(it.id) }
        if (p?.restoreItem != null) {
            restoring = true
            lifecycleScope.launch {
                viewModel.removeWidgetNow(p.restoreItem)
                restoring = false
                restoreNextWidget()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingWidget?.let { p ->
            outState.putInt(STATE_PENDING_ID, p.id)
            outState.putParcelable(STATE_PENDING_PROVIDER, p.info.provider)
            outState.putInt(STATE_PENDING_W, p.span.w)
            outState.putInt(STATE_PENDING_H, p.span.h)
            outState.putInt(STATE_PENDING_PAGE, p.page)
            outState.putLong(STATE_PENDING_RESTORE, p.restoreItem ?: -1L)
        }
    }

    private fun restorePending(state: Bundle) {
        if (!state.containsKey(STATE_PENDING_ID)) return
        val provider = state.getParcelable(STATE_PENDING_PROVIDER, ComponentName::class.java) ?: return
        val info = AppWidgetManager.getInstance(this).getInstalledProvidersForProfile(Process.myUserHandle()).firstOrNull { it.provider == provider }
        val id = state.getInt(STATE_PENDING_ID)
        if (info == null) {
            launcherApp.widgets.deleteId(id)
            return
        }
        pendingWidget = PendingWidget(
            id, info, Span(state.getInt(STATE_PENDING_W), state.getInt(STATE_PENDING_H)), state.getInt(STATE_PENDING_PAGE),
            restoreItem = state.getLong(STATE_PENDING_RESTORE).takeIf { it >= 0 },
        )
    }

    private companion object {
        const val WIDE_SCREEN_DP = 600
        const val STATE_PENDING_ID = "pendingWidgetId"
        const val STATE_PENDING_PROVIDER = "pendingWidgetProvider"
        const val STATE_PENDING_W = "pendingWidgetW"
        const val STATE_PENDING_H = "pendingWidgetH"
        const val STATE_PENDING_PAGE = "pendingWidgetPage"
        const val STATE_PENDING_RESTORE = "pendingWidgetRestore"
        const val WEB_SEARCH_URL = "https://www.google.com/search"
        const val REQUEST_CONFIGURE = 41
        const val REQUEST_RECONFIGURE = 42
        /** 画面分割: アプリが前に出るのを待つ長さ・見る間隔と、出てから隣を開くまでの間。 */
        const val SPLIT_COVER_MS = 2000L
        const val SPLIT_POLL_MS = 50L
        const val SPLIT_SETTLE_MS = 600L
    }
}

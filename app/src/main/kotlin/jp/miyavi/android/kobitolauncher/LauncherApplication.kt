package jp.miyavi.android.kobitolauncher

import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.app.Application
import android.app.UiModeManager
import jp.miyavi.android.kobitolauncher.core.model.DarkMode
import android.content.Context
import jp.miyavi.android.kobitolauncher.core.apps.AppRepository
import jp.miyavi.android.kobitolauncher.core.icons.IconCache
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.shortcuts.ShortcutRepository
import jp.miyavi.android.kobitolauncher.core.store.LauncherStore
import jp.miyavi.android.kobitolauncher.core.wallpaper.PowerSaveMonitor
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperSource
import jp.miyavi.android.kobitolauncher.core.widgets.LauncherWidgetHost
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 依存の組み立て（ホームと設定で共有する）。 */
class LauncherApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** はじめての起動の準備の進み。設定の保存（[store]）を作る前に決める。 */
    val setup by lazy { jp.miyavi.android.kobitolauncher.core.setup.SetupProgress.of(this) }
    /** 準備で選んでいる途中の壁紙。準備の間だけ使う。 */
    val setupDraft by lazy { jp.miyavi.android.kobitolauncher.core.setup.SetupDraft.of(this) }
    val store by lazy { LauncherStore(this, onReplaced = { jp.miyavi.android.kobitolauncher.feature.home.WidgetStacks.forget(); endSetup() }) }

    /** バックアップを戻したら準備は終わり。準備の画面が開いていなくても、選びかけの壁紙と写真の写しを片付ける。 */
    private fun endSetup() {
        if (setup.step.value == null) return
        setup.finish()
        scope.launch { wallpaper.preview(null); setupDraft.clear() }
    }
    val apps by lazy { AppRepository(this, scope) }
    private val iconCache = lazy { IconCache(this) }
    val icons by iconCache
    val iconPacks by lazy { jp.miyavi.android.kobitolauncher.core.icons.IconPackRepository(this) }
    /** アイコンの出どころ（差し替え → アイコンパック → アプリの絵。マスター指定 2026-12-20）。 */
    val iconSource by lazy { jp.miyavi.android.kobitolauncher.core.icons.AppIconSource(this, scope, store, apps, iconPacks) }
    private val wallpaperSource = lazy { WallpaperSource(this, scope) }
    val wallpaper by wallpaperSource
    /** 設定の「壁紙」から、ホームの壁紙のシートを開く頼み。前に出たホームが受けて消す。 */
    val wallpaperRequest = kotlinx.coroutines.flow.MutableStateFlow(false)
    val powerSave by lazy { PowerSaveMonitor(this) }
    val widgets by lazy { LauncherWidgetHost(this) }
    val shortcuts by lazy { ShortcutRepository(this) }
    /** フィードの通信。試験で差し替える。 */
    internal var feedNet: (() -> Boolean) -> jp.miyavi.android.kobitolauncher.core.feed.FeedNet = { jp.miyavi.android.kobitolauncher.core.feed.FeedNet(it) }
    private val feedRepository = lazy { jp.miyavi.android.kobitolauncher.core.feed.FeedRepository(this, scope, store, { feedNet(it) }) }
    /** オリジナルのフィード（specs/002-original-feed）。使うまで作らない。 */
    val feed by feedRepository
    /** 端末の中の AI。試験で差し替える。 */
    internal var localModel: () -> jp.miyavi.android.kobitolauncher.core.ai.LocalModel = { jp.miyavi.android.kobitolauncher.core.ai.NanoModel(this) }
    private val feedTranslator = lazy {
        jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator(this, scope, localModel(), known = { feed.cache.value?.articles?.mapTo(HashSet()) { it.id } })
    }
    /** 記事の翻訳。設定のフィードのページを開くか、オンにするまで作らない（AICore にもつながない）。 */
    val translator by feedTranslator

    /** 端末のカレンダーの読み方。試験で差し替える。 */
    internal var calendarReader: () -> jp.miyavi.android.kobitolauncher.core.calendar.CalendarReader = { jp.miyavi.android.kobitolauncher.core.calendar.DeviceCalendars(this) }
    /** 端末のカレンダー（specs/003-calendar-pane）。読むだけで、手元には残さない。 */
    val calendar by lazy { jp.miyavi.android.kobitolauncher.core.calendar.CalendarRepository(calendarReader()) }

    /** 今の時刻。試験で止める。 */
    internal var calendarClock: () -> java.time.Instant = { java.time.Instant.now() }

    /** 折り目が横で、半分開いて置いてあるときの折り目の範囲（窓の座標。px）。試験で差し替える。 */
    internal var tabletopFold: (android.content.Context) -> kotlinx.coroutines.flow.Flow<androidx.compose.ui.geometry.Rect?> = { context ->
        androidx.window.layout.WindowInfoTracker.getOrCreate(context).windowLayoutInfo(context).map { info ->
            info.displayFeatures.filterIsInstance<androidx.window.layout.FoldingFeature>()
                .firstOrNull { it.state == androidx.window.layout.FoldingFeature.State.HALF_OPENED && it.orientation == androidx.window.layout.FoldingFeature.Orientation.HORIZONTAL }
                ?.bounds?.let { androidx.compose.ui.geometry.Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
        }.distinctUntilChanged().catch { emit(null) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && feedTranslator.isInitialized()) translator.rest()
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            if (iconCache.isInitialized()) icons.trimMemory()
            if (feedRepository.isInitialized()) feed.pictures.trimMemory()
            // 壁紙の絵は捨てない。捨てると、戻った直後に後ろの端末の壁紙（OS が 1.1 倍で描く）が見え、読み直した所で大きさが変わって見えた
            // （マスター指摘 2026-12-26）。持つのは画面 1 枚ぶん
        }
    }

    override fun onCreate() {
        super.onCreate()
        // 新しく入れた端末かは、設定がまだ 1 度も保存されていない今だけ分かる
        setup
        // 明暗（自動・ライト・ダーク）。アプリ単位の夜のモードにすると、ランチャーの画面もウィジェットも同じ明暗になる。
        // 自動は端末の設定に従う（MODE_NIGHT_AUTO はアプリ単位では「端末に従う」）。値が変われば画面は作り直される
        scope.launch {
            store.settings.map { it.darkMode }.distinctUntilChanged().collect { mode ->
                val ui = getSystemService(UiModeManager::class.java)
                val target = when (mode) {
                    DarkMode.Auto -> UiModeManager.MODE_NIGHT_AUTO
                    DarkMode.Light -> UiModeManager.MODE_NIGHT_NO
                    DarkMode.Dark -> UiModeManager.MODE_NIGHT_YES
                }
                runCatching { ui.setApplicationNightMode(target) }
            }
        }
        // 格子とドックの数が変わったら、入らなくなった要素を消さずに移す（FR-040）
        scope.launch {
            store.settings.map { Triple(it.columns, it.rows, it.dockSize) }.distinctUntilChanged().collect { (cols, rows, dock) ->
                val (cellW, cellH) = jp.miyavi.android.kobitolauncher.core.widgets.CellMetrics.cell(this@LauncherApplication, cols, rows)
                store.updateLayout { layout ->
                    GridPlacement.trimEmptyPages(
                        GridPlacement.reflow(layout, cols, rows, dock) { w ->
                            val (mw, mh) = jp.miyavi.android.kobitolauncher.feature.widgets.minSpanFor(widgets.info(w.appWidgetId), cellW, cellH)
                            jp.miyavi.android.kobitolauncher.core.model.Span(mw, mh)
                        },
                    )
                }
            }
        }
        // アイコンの形・テーマが変わったら古い絵は使わない（キャッシュのキーに含むので、ここではファイルの掃除だけ）
        // アンインストールされたアプリを、ホーム・ドック・フォルダ・非表示から取り除く（FR-007・023・027・051）
        scope.launch {
            apps.removedPackages.collect { pkg ->
                val removedWidgets = mutableListOf<Int>()
                store.updateLayout { layout ->
                    GridPlacement.removePackage(layout, pkg) { w: WidgetItem ->
                        val owner = widgets.info(w.appWidgetId)?.provider?.packageName
                            ?: android.content.ComponentName.unflattenFromString(w.provider)?.packageName
                        if (owner == pkg && !w.unbound) removedWidgets += w.appWidgetId
                        owner
                    }
                }
                removedWidgets.forEach { widgets.deleteId(it) }
                store.updateHidden { set -> set.filterNot { it.packageName == pkg }.toSet() }
            }
        }
    }
}

val Context.launcherApp: LauncherApplication get() = applicationContext as LauncherApplication

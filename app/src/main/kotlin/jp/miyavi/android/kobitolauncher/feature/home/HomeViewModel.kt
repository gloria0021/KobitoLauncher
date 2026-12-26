package jp.miyavi.android.kobitolauncher.feature.home

import android.app.Application
import android.content.ComponentName
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.apps.AppLabels
import jp.miyavi.android.kobitolauncher.core.badges.BadgeListenerService
import jp.miyavi.android.kobitolauncher.core.model.BadgeStyle
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.apps.DrawerPins
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperSource
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState
import jp.miyavi.android.kobitolauncher.core.designsystem.drawerBackdropRadius
import jp.miyavi.android.kobitolauncher.core.designsystem.sideBackdropRadius
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** ホームの UI 状態（不変。AGENTS.md 1）。 */
@Immutable
data class HomeUiState(
    val layout: HomeLayout = HomeLayout(),
    val settings: LauncherSettings = LauncherSettings(),
    /** パッケージ名/クラス名 → アプリ。 */
    val appsByComponent: Map<String, AppEntry> = emptyMap(),
    /** アプリ一覧（非表示を除く。ピン留め（[pinnedApps] の順）→ 50 音順）。 */
    val drawerApps: List<AppEntry> = emptyList(),
    /** アプリ一覧の先頭に出しているピン留めの「パッケージ名/クラス名」（並びの順。[drawerApps] の先頭と同じ）。 */
    val pinnedApps: List<String> = emptyList(),
    /** 検索の対象（非表示を含む、50 音順）。 */
    val allApps: List<AppEntry> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val badges: Map<String, Int> = emptyMap(),
    val wallpaper: WallpaperState = WallpaperState.Unknown,
    /** ランチャーで選んだ壁紙（調整＝ぼかし済み）。描けないときは null（システムの壁紙が窓の後ろに透ける）。 */
    val wallpaperImage: ImageBitmap? = null,
    /** [wallpaperImage] の壁紙の ID。[wallpaper] の ID は絵より先に変わるので、絵と一組で届くこちらで入れ替わりを見分ける。 */
    val wallpaperImageId: Int? = null,
    /** アプリ一覧の後ろに重ねる、ぼかし済みの壁紙（1/4 の大きさ）。 */
    val wallpaperDepth: ImageBitmap? = null,
    /** カレンダーとフィードの後ろの、強くぼかした壁紙と、その色の帯。 */
    val wallpaperSide: ImageBitmap? = null,
    val wallpaperSideBands: jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands? = null,
    /** ランチャーで選んだ壁紙の一番下あたり（検索のピルの後ろ）の色。 */
    val wallpaperBottom: Int? = null,
    /** ランチャーで選んだ壁紙の、上から下への色の帯（透過効果の面の上の文字の明暗を決める）。 */
    val wallpaperBands: jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands? = null,
    /** 壁紙の主な色（許可は要らない）。 */
    val wallpaperLook: jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperLook? = null,
    val powerSave: Boolean = false,
    val shortcutsVersion: Int = 0,
    val appsLoaded: Boolean = false,
) {
    /** 本物のガラスを使えるか（FR-016）。壁紙の絵は使わないので、省電力モードのときだけ代わりの面。 */
    val glassReal: Boolean get() = !powerSave

    fun app(key: AppKey): AppEntry? = appsByComponent[componentKey(key.packageName, key.className)]
    fun badgeFor(packageName: String): Int = badges[packageName] ?: 0
    fun isPinned(entry: AppEntry): Boolean = entry.componentKey() in pinnedApps
}

fun componentKey(pkg: String, cls: String) = "$pkg/$cls"
fun AppEntry.componentKey() = componentKey(component.packageName, component.className)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.launcherApp
    private val store = app.store

    /** 壁紙のシートで試している見た目（決めるまで保存しない）。null なら保存どおり。 */
    private val lookTrial = MutableStateFlow<LauncherSettings?>(null)
    fun tryLook(look: LauncherSettings?) { lookTrial.value = look }

    /** 試していた見た目に決める。保存が届いてから試しを外す（一瞬だけ前の見た目に戻って見えないように）。 */
    fun commitLook(look: LauncherSettings) {
        lookTrial.value = look
        viewModelScope.launch {
            try {
                store.updateSettings { it.withLookOf(look) }
                withTimeoutOrNull(LOOK_ARRIVES_MS) { store.settings.first { it.withLookOf(look) == it } }
            } finally {
                // 待っている間に次の試しが始まっていたら、そちらは消さない
                lookTrial.compareAndSet(look, null)
            }
        }
    }

    private val latestSettings = combine(store.settings, lookTrial) { s, look -> if (look == null) s else s.withLookOf(look) }.shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    init {
        // 初めての起動: アプリの一覧ができたら、最初の配置を入れる（空のホームから始めない）
        viewModelScope.launch(Dispatchers.Default) {
            val apps = app.apps.apps.filterNotNull().first()
            val s = latestSettings.first()
            store.seedLayout { DefaultLayout.build(application, apps.map { it.key }, s.columns, s.rows, s.dockSize) }
        }
    }

    private val visible = MutableStateFlow(false)
    fun setVisible(value: Boolean) { visible.value = value }

    // 非表示中の変更は復帰時にまとめる。同じ入力なら保持している画像を再利用する。
    private val pictured = combine(
        app.wallpaper.shown,
        latestSettings.map { it.wallpaperBlur }.distinctUntilChanged(),
        visible,
    ) { state, blur, active -> if (active || state == WallpaperState.Unknown) state to blur else null }
        .filterNotNull().distinctUntilChanged().map { (state, blur) ->
            (state as? WallpaperState.Ready)?.let { WallpaperSource.blurred(it.bitmap, blur) to it.id }
        }.flowOn(Dispatchers.Default)
        // 1 回作ったものを、表示・奥行き・下の色の 3 か所で分け合う（別々に作っていて、約 45MB を 3 回使っていた。コードレビュー 2026-12-19）。
        // ホームが見えていない間も覚えておき、戻ったときに作り直さない
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** 絵だけ（ID だけが変わったときは、下の色やぼけた絵を作り直さない）。 */
    private val blurredWallpaper = pictured.map { it?.first }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** ぼかす元の絵と強さ（使わないときは 0）。見えていない間の変化は、戻ったときにまとめる。 */
    private val soft = combine(
        blurredWallpaper,
        combine(latestSettings, app.powerSave.powerSave) { settings, saving ->
            if (saving) 0 else settings.commonStrength
        }.distinctUntilChanged(),
        visible,
    ) { image, strength, active -> if (active || strength == 0 || image == null) image to strength else null }
        .filterNotNull().distinctUntilChanged()
    private val screenDensity get() = getApplication<Application>().resources.displayMetrics.density

    private val depthWallpaper = soft.map { (image, strength) ->
        if (strength == 0) null else image?.let { WallpaperSource.depthBlurred(it, drawerBackdropRadius(strength).value * screenDensity) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** カレンダーとフィードの後ろの、強くぼかした壁紙と、その色の帯（一組で届ける）。透過効果を切っている間は使わないので作らない。 */
    private val sideWallpaper = combine(soft, latestSettings.map { it.translucency }.distinctUntilChanged()) { (image, strength), on -> if (on) image to strength else null to 0 }.distinctUntilChanged().map { (image, strength) ->
        if (strength == 0) null else image?.let {
            val side = WallpaperSource.sideBlurred(it, sideBackdropRadius(strength).value * screenDensity)
            side to jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands.of(side.asAndroidBitmap())
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 壁紙の一番下 [BOTTOM_FRACTION] の平均の色（1 回だけ数える）。 */
    private val wallpaperBottom = blurredWallpaper.map { image ->
        image?.let { img ->
            val bmp = img.asAndroidBitmap()
            val top = (bmp.height * (1f - BOTTOM_FRACTION)).toInt().coerceIn(0, bmp.height - 1)
            val small = android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createBitmap(bmp, 0, top, bmp.width, bmp.height - top), 1, 1, true)
            small.getPixel(0, 0).also { small.recycle() }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 壁紙の上から下への色の帯（1 回だけ数える）。 */
    private val wallpaperBands = blurredWallpaper.map { image ->
        image?.let { jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands.of(it.asAndroidBitmap()) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** アプリの索引と一覧。アプリか非表示が変わったときだけ、画面の処理の外で作る（通知の件数の変化では作り直さない）。 */
    private class AppIndex(val byComponent: Map<String, AppEntry>, val drawer: List<AppEntry>, val pinned: List<String>, val all: List<AppEntry>, val hidden: Set<String>, val loaded: Boolean)

    private val appsFlow = combine(
        app.apps.apps,
        store.hidden,
        latestSettings.map { it.appLabels }.distinctUntilChanged(),
        latestSettings.map { it.drawerPins }.distinctUntilChanged(),
    ) { apps, hidden, labels, pins ->
        val hiddenKeys = hidden.map { componentKey(it.packageName, it.className) }.toSet()
        // ランチャーで変えた名前はここで 1 回だけ当てる（ホーム・フォルダ・一覧・検索が同じ名前になる）
        val list = AppLabels.apply(apps.orEmpty(), labels)
        // ピン留めは一覧の先頭へ（隠したアプリは出さない）
        val drawer = DrawerPins.arrange(list.filterNot { it.componentKey() in hiddenKeys }, pins) { it.componentKey() }
        AppIndex(list.associateBy { it.componentKey() }, drawer.items, drawer.pinned, list, hiddenKeys, apps != null)
    }.flowOn(Dispatchers.Default)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val badgeCounts = combine(visible, latestSettings) { active, settings ->
        active && settings.badgeStyle != BadgeStyle.None
    }.distinctUntilChanged()
        .flatMapLatest { if (it) BadgeListenerService.counts else flowOf(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyMap())

    private val base = combine(store.layout, latestSettings, appsFlow, badgeCounts, app.shortcuts.version) { layout, settings, apps, badges, sv ->
        HomeUiState(
            layout = layout,
            settings = settings,
            appsByComponent = apps.byComponent,
            drawerApps = apps.drawer,
            pinnedApps = apps.pinned,
            allApps = apps.all,
            hidden = apps.hidden,
            badges = badges,
            shortcutsVersion = sv,
            appsLoaded = apps.loaded,
        )
    }

    val state: StateFlow<HomeUiState> = combine(
        combine(base, app.wallpaper.shown, pictured, depthWallpaper, app.powerSave.powerSave) { s, wp, img, depth, ps ->
            s.copy(wallpaper = wp, wallpaperImage = img?.first, wallpaperImageId = img?.second, wallpaperDepth = depth, powerSave = ps)
        },
        wallpaperBottom,
        wallpaperBands,
        app.wallpaper.look,
        sideWallpaper,
    ) { s, bottom, bands, look, side -> s.copy(wallpaperBottom = bottom, wallpaperBands = bands, wallpaperLook = look, wallpaperSide = side?.first, wallpaperSideBands = side?.second) }
        // ホームが見えている間だけ作る（ほかのアプリを使っている間に、通知やショートカットの変化で作り直し続けていた。コードレビュー 2026-12-19）。
        // 壁紙の絵は上で覚えているので、戻ったときに作り直すのは軽いものだけ
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STATE_KEEP_MS), HomeUiState())

    /** 保存に使う設定（画面が見えていなくても最新。state は見えている間だけ作る）。 */
    private val settings get() = latestSettings.replayCache.firstOrNull() ?: LauncherSettings()

    // ---- 配置の変更（離したときに 1 回だけ。AGENTS.md 2.8） ----

    fun updateLayout(transform: (HomeLayout) -> HomeLayout) {
        viewModelScope.launch { store.updateLayout { GridPlacement.trimEmptyPages(transform(it)) } }
    }

    /** [source] のアイコンを上へスワイプしたときに開くアプリ。null なら外す。 */
    fun setSwipeApp(source: AppKey, target: AppKey?) = updateSettings { s ->
        val key = componentKey(source.packageName, source.className)
        s.copy(swipeApps = if (target == null) s.swipeApps - key else s.swipeApps + (key to target))
    }

    /** ランチャーの中でのアプリの名前。空・元の名前と同じなら上書きを外す。 */
    fun renameApp(entry: AppEntry, name: String) = updateSettings { s ->
        val key = entry.componentKey()
        val next = name.trim().take(LauncherSettings.APP_LABEL_MAX)
        s.copy(appLabels = if (next.isEmpty() || next == entry.originalLabel) s.appLabels - key else s.appLabels + (key to next))
    }

    /** 1 つのアプリのアイコンの差し替え。null で元に戻す。写真の絵を使わなくなったらファイルも消す。 */
    fun setIconOverride(entry: AppEntry, override: jp.miyavi.android.kobitolauncher.core.model.IconOverride?) {
        val key = entry.componentKey()
        val old = settings.iconOverrides[key]
        updateSettings { s -> s.copy(iconOverrides = if (override == null) s.iconOverrides - key else s.iconOverrides + (key to override)) }
        if (old?.image != null && override?.image == null) viewModelScope.launch { app.iconSource.deleteImage(key) }
    }

    /** アプリ一覧に出すか。隠すとホーム・ドック・フォルダからも外れる（[hide]）。戻してもホームには置き直さない。 */
    fun setShown(key: AppKey, shown: Boolean) {
        if (!shown) hide(key)
        else viewModelScope.launch { store.updateHidden { set -> set.filterNot { it.packageName == key.packageName && it.className == key.className }.toSet() } }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch { store.updateSettings(transform) }
    }

    /** アプリ一覧の先頭にピン留めする（末尾に足す）。隠していたら一覧に戻す（ピン留めしたのに出ないことが無いように）。 */
    fun pin(key: AppKey) {
        val k = componentKey(key.packageName, key.className)
        updateSettings { s -> s.copy(drawerPins = DrawerPins.pin(s.drawerPins, k)) }
        unhide(key)
    }

    fun unpin(key: AppKey) = updateSettings { s -> s.copy(drawerPins = DrawerPins.unpin(s.drawerPins, componentKey(key.packageName, key.className))) }

    /** 一覧に出ているピン留めを [shownOrder] の並びにする（ドラッグで並び替えた）。 */
    fun reorderPins(shownOrder: List<String>) = updateSettings { s -> s.copy(drawerPins = DrawerPins.reorder(s.drawerPins, shownOrder)) }

    fun newLeafFromApp(entry: AppEntry, id: Long): AppItem =
        AppItem(id, AppKey(entry.component.packageName, entry.component.className, app.apps.myUserSerial))

    fun removeItem(id: Long) = updateLayout { GridPlacement.removeItem(it, id) }

    /** 「元に戻す」: 外した [item] を戻す（[before] は外す前の配置）。 */
    fun restoreRemoved(before: HomeLayout, item: HomeItem) = updateLayout { GridPlacement.restoreRemoved(it, before, item, settings.columns, settings.rows) }

    /**
     * 外したものの後始末（ウィジェットの番号を返し、ショートカットのピン留めを外す）。「元に戻す」が押せなくなってから呼ぶ。
     * 待つ間に同じショートカットを置き直していたら（[layout]）、ピン留めは残す。
     */
    fun releaseRemoved(item: HomeItem, layout: HomeLayout) {
        if (item is WidgetItem) item.members.forEach { if (!it.unbound) app.widgets.deleteId(it.appWidgetId) }
        if (item is ShortcutItem) {
            val used = layout.allItems().flatMap { if (it is FolderItem) it.contents.asSequence() else sequenceOf(it) }
                .any { it is ShortcutItem && it.packageName == item.packageName && it.shortcutId == item.shortcutId }
            if (!used) unpinIfShortcut(item)
        }
    }

    fun hide(key: AppKey) {
        // 隠したらピン留めも外す（戻したときに勝手に先頭へ出ないように）
        unpin(key)
        viewModelScope.launch {
            store.updateHidden { it + key.copy(user = app.apps.myUserSerial) }
            // ホーム・ドックに置いてあれば、そこからも消す（FR-024）。フォルダの中からも消す
            store.updateLayout { layout ->
                fun HomeItem.matches() = this is AppItem && app.packageName == key.packageName && app.className == key.className
                GridPlacement.trimEmptyPages(
                    layout.copy(
                        pages = layout.pages.map { p ->
                            p.copy(items = p.items.mapNotNull { item ->
                                when {
                                    item.matches() -> null
                                    item is FolderItem -> FolderRules.normalize(item.copy(contents = item.contents.filterNot { it.matches() }))
                                    else -> item
                                }
                            })
                        },
                        dock = layout.dock.map { item ->
                            when {
                                item == null -> null
                                item.matches() -> null
                                item is FolderItem -> FolderRules.normalize(item.copy(contents = item.contents.filterNot { it.matches() }))
                                else -> item
                            }
                        },
                    ),
                )
            }
        }
    }

    fun unhide(key: AppKey) {
        viewModelScope.launch { store.updateHidden { set -> set.filterNot { it.packageName == key.packageName && it.className == key.className }.toSet() } }
    }

    fun setLocked(locked: Boolean) = updateSettings { it.copy(layoutLocked = locked) }

    fun resizeWidget(id: Long, cell: Cell, span: Span) = updateLayout { layout ->
        layout.copy(pages = layout.pages.map { p ->
            val item = p.items.firstOrNull { it.id == id } as? WidgetItem ?: return@map p
            if (!GridPlacement.canPlace(p.items, cell, span, settings.columns, settings.rows, ignoreId = id)) return@map p
            p.copy(items = p.items.map { if (it.id == id) item.copy(cell = cell).resized(span) else it })
        })
    }

    fun addWidget(appWidgetId: Int, provider: ComponentName, span: Span, preferredPage: Int) = updateLayout { layout ->
        val s = settings
        val item = WidgetItem(layout.nextId, appWidgetId, provider.flattenToString(), Cell(0, 0), Span(span.w.coerceIn(1, s.columns), span.h.coerceIn(1, s.rows)))
        GridPlacement.addToHome(layout.copy(nextId = layout.nextId + 1), item, preferredPage, s.columns, s.rows)
    }

    /** バックアップから戻したウィジェット（未接続）に、結び付けた ID を入れる。項目が無くなっていれば ID を返す。 */
    /** バックアップから戻したウィジェットの結び直しの結果を保存し終えるまで待つ（次の項目を、保存の前の古い配置で選ばない）。 */
    suspend fun bindRestoredWidgetNow(itemId: Long, appWidgetId: Int) = store.updateLayout { layout ->
        val found = layout.widgets().any { it.id == itemId && it.unbound }
        if (!found) {
            app.widgets.deleteId(appWidgetId)
            layout
        } else GridPlacement.mapWidget(layout, itemId) { it.copy(appWidgetId = appWidgetId) }
    }

    /** 戻したウィジェットの 1 つを外す（スタックの中なら、そのウィジェットだけ）。 */
    suspend fun removeWidgetNow(id: Long) = store.updateLayout { GridPlacement.trimEmptyPages(GridPlacement.mapWidget(it, id) { null }) }

    /** スタックの並びを [order]（中のウィジェットの ID）にする。 */
    fun reorderStack(order: List<Long>) = updateLayout { layout ->
        layout.copy(pages = layout.pages.map { p ->
            p.copy(items = p.items.map { item ->
                if (item !is WidgetItem || item.members.none { it.id == order.firstOrNull() }) item
                else {
                    val byId = item.members.associateBy { it.id }
                    // 並びに無いもの（その間に増えた）は後ろに残す
                    val sorted = order.mapNotNull { byId[it] } + item.members.filter { it.id !in order }
                    WidgetItem.stackOf(sorted, item) ?: item
                }
            })
        })
    }

    /** スタックの中の 1 つを消す（ウィジェットの番号も返す）。 */
    fun deleteStackMember(member: WidgetItem) {
        if (!member.unbound) app.widgets.deleteId(member.appWidgetId)
        updateLayout { GridPlacement.mapWidget(it, member.id) { null } }
    }

    /** スタックから外して、空いている所へ置く。 */
    fun unstackWidget(memberId: Long) = updateLayout { GridPlacement.unstack(it, memberId, settings.columns, settings.rows) }


    fun renameFolder(id: Long, name: String) = updateLayout { layout ->
        val folder = GridPlacement.findItem(layout, id) as? FolderItem ?: return@updateLayout layout
        FolderRules.replace(layout, id, folder.copy(name = name.take(MAX_FOLDER_NAME)))
    }

    /** フォルダの大きさ（小・大）。大にする場所が無ければ変えない。 */
    fun setFolderLarge(id: Long, large: Boolean) = updateLayout { layout ->
        val s = settings
        FolderRules.resize(layout, id, large, s.columns, s.rows) ?: layout
    }

    fun reorderInFolder(id: Long, from: Int, to: Int) = updateLayout { layout ->
        val folder = GridPlacement.findItem(layout, id) as? FolderItem ?: return@updateLayout layout
        FolderRules.replace(layout, id, FolderRules.reorder(folder, from, to))
    }

    /** ショートカットをホームに置いたときはピン留めを保つ。 */
    /** メニューの「＋」: ショートカットをホームの空きへ置く（今のページから探し、無ければ新しいページ）。 */
    fun addShortcut(packageName: String, shortcutId: String, preferredPage: Int) {
        viewModelScope.launch {
            var added: ShortcutItem? = null
            store.updateLayout { layout ->
                val item = ShortcutItem(layout.nextId, packageName, shortcutId, 0L)
                added = item
                val s = settings
                GridPlacement.addToHome(layout.copy(nextId = layout.nextId + 1), item, preferredPage, s.columns, s.rows)
            }
            added?.let { pinShortcutIfNeeded(it) }
        }
    }

    fun pinShortcutIfNeeded(item: HomeItem) {
        if (item is ShortcutItem) app.shortcuts.pin(item.packageName, item.shortcutId)
        if (item is FolderItem) item.contents.filterIsInstance<ShortcutItem>().forEach { app.shortcuts.pin(it.packageName, it.shortcutId) }
    }

    fun unpinIfShortcut(item: HomeItem?) {
        if (item is ShortcutItem) app.shortcuts.unpin(item.packageName, item.shortcutId)
    }

    fun isLeaf(item: HomeItem?) = item is LeafItem

    companion object {
        const val MAX_FOLDER_NAME = 40
    }
}

/** 検索のピルの後ろとみなす、壁紙の一番下の割合。 */
private const val BOTTOM_FRACTION = 0.12f
/** ホームが見えなくなってから、状態を作るのをやめるまで（画面の回転などで作り直さない）。 */
/** 決めた見た目が保存から届くのを待つ上限（届かなくても、試しを残さない）。 */
private const val LOOK_ARRIVES_MS = 3_000L
private const val STATE_KEEP_MS = 5_000L

package jp.miyavi.android.genericlauncher

import android.app.Application
import android.content.Context
import jp.miyavi.android.genericlauncher.core.apps.AppRepository
import jp.miyavi.android.genericlauncher.core.icons.IconCache
import jp.miyavi.android.genericlauncher.core.model.WidgetItem
import jp.miyavi.android.genericlauncher.core.shortcuts.ShortcutRepository
import jp.miyavi.android.genericlauncher.core.store.LauncherStore
import jp.miyavi.android.genericlauncher.core.wallpaper.PowerSaveMonitor
import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperSource
import jp.miyavi.android.genericlauncher.core.widgets.LauncherWidgetHost
import jp.miyavi.android.genericlauncher.feature.home.GridPlacement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 依存の組み立て（ホームと設定で共有する）。 */
class LauncherApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { LauncherStore(this) }
    val apps by lazy { AppRepository(this, scope) }
    val icons by lazy { IconCache(this) }
    val wallpaper by lazy { WallpaperSource(this, scope) }
    val powerSave by lazy { PowerSaveMonitor(this) }
    val widgets by lazy { LauncherWidgetHost(this) }
    val shortcuts by lazy { ShortcutRepository(this) }

    override fun onCreate() {
        super.onCreate()
        // アンインストールされたアプリを、ホーム・ドック・フォルダ・非表示から取り除く（FR-007・023・027・051）
        scope.launch {
            apps.removedPackages.collect { pkg ->
                val removedWidgets = mutableListOf<Int>()
                store.updateLayout { layout ->
                    GridPlacement.removePackage(layout, pkg) { w: WidgetItem ->
                        val owner = widgets.info(w.appWidgetId)?.provider?.packageName
                            ?: android.content.ComponentName.unflattenFromString(w.provider)?.packageName
                        if (owner == pkg) removedWidgets += w.appWidgetId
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

package jp.miyavi.android.genericlauncher.core.shortcuts

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * アプリのショートカット（FR-048〜051、research R16）。既定のホームアプリのときだけ使える。
 */
class ShortcutRepository(context: Context) {
    private val ownPackage = context.packageName
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val density = context.resources.displayMetrics.densityDpi
    private val myUser = Process.myUserHandle()

    private val _version = MutableStateFlow(0)
    /** ショートカットが変わるたびに増える（ホームの描き直しの合図）。 */
    val version: StateFlow<Int> = _version

    init {
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) = Unit
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = Unit
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = Unit
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = Unit
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = Unit
            override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) {
                _version.value++
            }
        }, Handler(Looper.getMainLooper()))
    }

    val available: Boolean get() = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)

    /** 長押しのメニューの項目（最大 4。動的とマニフェスト）。 */
    fun forActivity(component: ComponentName): List<ShortcutInfo> {
        if (!available) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(component.packageName)
            .setActivity(component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        return runCatching { launcherApps.getShortcuts(query, myUser).orEmpty() }.getOrDefault(emptyList())
            .filter { it.isEnabled && !(component.packageName == ownPackage && it.id.startsWith("bubble:")) }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .take(MAX_MENU_SHORTCUTS)
    }

    /** ホームに置いたショートカット（ピン留め）の今の情報。無効なものも返す。 */
    fun pinned(packageName: String, id: String): ShortcutInfo? {
        if (!available) return null
        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setShortcutIds(listOf(id))
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
            )
        return runCatching { launcherApps.getShortcuts(query, myUser)?.firstOrNull() }.getOrNull()
    }

    /** ホームに置いたショートカットをピン留めにして保つ（メニューからホームへドラッグしたとき）。 */
    fun pin(packageName: String, id: String) {
        if (!available) return
        val current = runCatching {
            launcherApps.getShortcuts(
                LauncherApps.ShortcutQuery().setPackage(packageName).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
                myUser,
            )?.map { it.id }
        }.getOrNull().orEmpty()
        runCatching { launcherApps.pinShortcuts(packageName, (current + id).distinct(), myUser) }
    }

    fun unpin(packageName: String, id: String) {
        if (!available) return
        val current = runCatching {
            launcherApps.getShortcuts(
                LauncherApps.ShortcutQuery().setPackage(packageName).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
                myUser,
            )?.map { it.id }
        }.getOrNull().orEmpty()
        runCatching { launcherApps.pinShortcuts(packageName, current - id, myUser) }
    }

    fun start(packageName: String, id: String, sourceBounds: Rect?) =
        runCatching { launcherApps.startShortcut(packageName, id, sourceBounds, null, myUser) }.isSuccess

    fun icon(info: ShortcutInfo): Drawable? = runCatching { launcherApps.getShortcutIconDrawable(info, density) }.getOrNull()

    companion object {
        const val MAX_MENU_SHORTCUTS = 4
    }
}

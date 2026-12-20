package jp.miyavi.android.kobitolauncher.core.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

/** 起動できるアプリ（毎回端末から作る。ランチャーは正本を持たない）。 */
data class AppEntry(
    val key: AppKey,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val info: LauncherActivityInfo,
    /** 検索用に揃えた名前（SearchMatcher.normalize）。 */
    val searchKey: String,
    /** スクロールバーの頭の文字。 */
    val indexLetter: String,
    val versionStamp: Long,
    /** アプリの元の名前（[label] はランチャーで変えた名前のことがある。[AppLabels]）。 */
    val originalLabel: String = label,
) {
    val renamed: Boolean get() = label != originalLabel
}

/**
 * LauncherApps から一覧を作り、追加・削除・変更を Callback で受けて作り直す（research R4）。
 * 一覧と名前はログに出さない（憲章 IV）。
 */
class AppRepository(context: Context, private val scope: CoroutineScope) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val myUser = Process.myUserHandle()
    val myUserSerial: Long = userManager.getSerialNumberForUser(myUser)

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)
    /** null は読み込み中。名前の 50 音順。 */
    val apps: StateFlow<List<AppEntry>?> = _apps

    private val _removed = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** アンインストールされたパッケージ（ホーム・非表示の掃除に使う）。 */
    val removedPackages: SharedFlow<String> = _removed

    private val changes = MutableStateFlow(0L)

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            if (user == myUser) _removed.tryEmit(packageName)
            reload()
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        scope.launch {
            var loaded = -1L
            val visible = _apps.subscriptionCount.map { it > 0 }.distinctUntilChanged()
            combine(visible, changes) { active, version -> if (active) version else null }
                .distinctUntilChanged().collectLatest { version ->
                    if (version == null || loaded == version) return@collectLatest
                    if (loaded >= 0) delay(RELOAD_DEBOUNCE_MS)
                    _apps.value = withContext(Dispatchers.Default) { load() }
                    loaded = version
                }
        }
    }

    private fun reload() { changes.value++ }

    private fun load(): List<AppEntry> {
        val collator = Collator.getInstance(Locale.JAPANESE)
        return launcherApps.getActivityList(null, myUser).map { info ->
            val label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName }
            val normalized = SearchMatcher.normalize(label)
            AppEntry(
                key = AppKey(info.componentName.packageName, info.componentName.className, myUserSerial),
                label = label,
                component = info.componentName,
                user = info.user,
                info = info,
                searchKey = normalized,
                indexLetter = normalized.firstOrNull()?.uppercaseChar()?.toString() ?: "#",
                versionStamp = runCatching { info.applicationInfo.sourceDir.hashCode().toLong() xor info.firstInstallTime }.getOrDefault(0L),
            )
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun find(key: AppKey): AppEntry? = _apps.value?.firstOrNull { it.key.packageName == key.packageName && it.key.className == key.className }

    /** アイコンの位置から広がる動きで開く（FR-043）。 */
    fun launch(entry: AppEntry, sourceBounds: Rect?, options: Bundle?) {
        launcherApps.startMainActivity(entry.component, entry.user, sourceBounds, options)
    }

    fun openAppInfo(entry: AppEntry, sourceBounds: Rect?) {
        launcherApps.startAppDetailsActivity(entry.component, entry.user, sourceBounds, null)
    }

    private companion object {
        const val RELOAD_DEBOUNCE_MS = 150L
    }
}

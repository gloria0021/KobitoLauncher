package jp.miyavi.android.genericlauncher.core.store

import jp.miyavi.android.genericlauncher.core.model.AppItem
import jp.miyavi.android.genericlauncher.core.model.AppKey
import jp.miyavi.android.genericlauncher.core.model.FolderItem
import jp.miyavi.android.genericlauncher.core.model.HomeItem
import jp.miyavi.android.genericlauncher.core.model.HomeLayout
import jp.miyavi.android.genericlauncher.core.model.LauncherSettings
import jp.miyavi.android.genericlauncher.core.model.ShortcutItem
import jp.miyavi.android.genericlauncher.core.model.WidgetItem
import jp.miyavi.android.genericlauncher.feature.home.FolderRules
import jp.miyavi.android.genericlauncher.feature.home.GridPlacement
import kotlinx.serialization.Serializable

/** 書き出すファイル（data-model.md の Backup）。通知の件数・壁紙の絵は含めない（FR-054）。 */
@Serializable
data class Backup(
    val format: String = FORMAT,
    val version: Int = 1,
    val exportedAt: Long,
    val layout: HomeLayout,
    val hidden: List<AppKey>,
    val settings: LauncherSettings,
) {
    companion object {
        const val FORMAT = "jp.miyavi.genericlauncher.backup"
    }
}

/** バックアップの書き出しと読み込み（FR-054・055、research R17）。 */
object BackupCodec {

    sealed interface Result {
        data class Ok(
            val layout: HomeLayout,
            val hidden: Set<AppKey>,
            val settings: LauncherSettings,
            /** その端末に無くて飛ばしたアプリ・ショートカットの数。 */
            val skipped: Int,
            /** ホームに戻ったときに結び直すウィジェットの数（ID は端末ごとなので、場所と大きさだけ戻して結び直す）。 */
            val widgets: Int,
        ) : Result
        data object Invalid : Result
    }

    fun encode(layout: HomeLayout, hidden: Set<AppKey>, settings: LauncherSettings, now: Long): String {
        // ウィジェットの ID は端末ごとなので書かない（提供元・位置・大きさだけ）
        val stripped = layout.copy(
            pages = layout.pages.map { p -> p.copy(items = p.items.map { if (it is WidgetItem) it.copy(appWidgetId = WidgetItem.UNBOUND) else it }) },
        )
        return LauncherJson.encodeToString(Backup(exportedAt = now, layout = stripped, hidden = hidden.toList(), settings = settings))
    }

    /**
     * 読み込む。壊れたファイル・形式の違うファイルは Invalid（何も変えない）。
     * [isInstalled] はパッケージ名とクラス名（ショートカットはクラス名 null）でその端末にあるかを答える。
     * [hasWidgetProvider] は提供元（`ComponentName.flattenToString()`）がその端末にあるかを答える。あるウィジェットは
     * 場所と大きさを残し、ID を [WidgetItem.UNBOUND] にして返す（ホームが結び直す）。
     */
    fun decode(text: String, userSerial: Long, hasWidgetProvider: (String) -> Boolean = { false }, isInstalled: (String, String?) -> Boolean): Result {
        val backup = runCatching { LauncherJson.decodeFromString<Backup>(text) }.getOrNull() ?: return Result.Invalid
        if (backup.format != Backup.FORMAT) return Result.Invalid
        var skipped = 0
        var widgets = 0
        fun keep(item: HomeItem): HomeItem? = when (item) {
            is AppItem -> if (isInstalled(item.app.packageName, item.app.className)) item.copy(app = item.app.copy(user = userSerial)) else { skipped++; null }
            is ShortcutItem -> if (isInstalled(item.packageName, null)) item.copy(user = userSerial) else { skipped++; null }
            is WidgetItem -> if (hasWidgetProvider(item.provider)) { widgets++; item.copy(appWidgetId = WidgetItem.UNBOUND) } else { skipped++; null }
            is FolderItem -> FolderRules.normalize(item.copy(contents = item.contents.mapNotNull { keep(it) as? jp.miyavi.android.genericlauncher.core.model.LeafItem }))
        }
        val settings = backup.settings.sanitized()
        var layout = backup.layout.copy(
            pages = backup.layout.pages.map { p -> p.copy(items = p.items.mapNotNull(::keep)) },
            dock = backup.layout.dock.map { it?.let(::keep) },
        )
        layout = GridPlacement.trimEmptyPages(GridPlacement.reflow(layout, settings.columns, settings.rows, settings.dockSize))
        val maxId = layout.allItems().flatMap { if (it is FolderItem) sequenceOf(it) + it.contents else sequenceOf(it) }.maxOfOrNull { it.id } ?: 0
        layout = layout.copy(nextId = maxOf(layout.nextId, maxId + 1))
        val hidden = backup.hidden.filter { isInstalled(it.packageName, it.className) }.map { it.copy(user = userSerial) }.toSet()
        return Result.Ok(layout, hidden, settings, skipped, widgets)
    }
}

package jp.miyavi.android.kobitolauncher.core.store

import jp.miyavi.android.kobitolauncher.core.calendar.CalendarKeys
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedText
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.home.FolderRules
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import kotlinx.serialization.Serializable

/** 書き出すファイル（data-model.md の Backup）。通知の件数・壁紙の絵は含めない（FR-054）。 */
@Serializable
data class Backup(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val layout: HomeLayout,
    val hidden: List<AppKey>,
    val settings: LauncherSettings,
    /** フィードで保存した記事（2026-12-26 から。前のファイルには無い）。画像の絵は含めない。 */
    val savedArticles: List<FeedArticle> = emptyList(),
) {
    companion object {
        const val FORMAT = "jp.miyavi.kobitolauncher.backup"
        /** 読める版の上限（これより新しい版のファイルは、形が分からないので受け付けない）。 */
        const val VERSION = 1

        /** 改名前（GenericLauncher）に書き出したファイルも読めるようにする（2026-12-18）。 */
        val ACCEPTED_FORMATS = setOf(FORMAT, "jp.miyavi.genericlauncher.backup")
    }
}

/** バックアップの書き出しと読み込み（FR-054・055、research R17）。 */
object BackupCodec {

    /** 読めるファイルの上限（バイト）。誤って大きなファイルを選んでも、メモリを使い切らない。 */
    const val MAX_BYTES = 16 * 1024 * 1024
    /** 入れる保存した記事の数と、合わせた大きさの上限（新しい順。残りは配置と設定の分。書いたファイルは必ず読み戻せる）。 */
    internal const val MAX_SAVED = 1000
    internal const val MAX_SAVED_BYTES = 12 * 1024 * 1024
    /** 記事・画像の場所の長さの上限。 */
    private const val MAX_LINK = 4096
    /** 1 つのファイルに入れてよい要素の数の上限。 */
    private const val MAX_ITEMS = 5000
    private const val MAX_PAGES = 100

    /** 版・番号の重複・大きさ・置き場所の決まりを満たすか。 */
    internal fun isSound(backup: Backup): Boolean {
        if (backup.version > Backup.VERSION || backup.layout.version > HomeLayout().version) return false
        val layout = backup.layout
        if (layout.pages.size > MAX_PAGES || layout.dock.size > MAX_PAGES) return false
        if (layout.pages.map { it.id }.toSet().size != layout.pages.size) return false
        val all = layout.allItems().flatMap {
            when (it) {
                is FolderItem -> sequenceOf(it) + it.contents
                is WidgetItem -> it.members.asSequence()
                else -> sequenceOf(it)
            }
        }.toList()
        if (all.size > MAX_ITEMS) return false
        if (all.map { it.id }.toSet().size != all.size) return false
        if (all.any { it.span.w < 1 || it.span.h < 1 || it.cell.x < 0 || it.cell.y < 0 }) return false
        // ドックに置けるのは 1×1 のアプリ・ショートカット・小のフォルダだけ
        if (layout.dock.filterNotNull().any { it is WidgetItem || it.span != jp.miyavi.android.kobitolauncher.core.model.Span() }) return false
        // フォルダの中はアプリとショートカットだけ（型で決まる）。空のフォルダは受け付けない
        if (all.any { it is FolderItem && it.contents.isEmpty() }) return false
        return true
    }

    sealed interface Result {
        data class Ok(
            val layout: HomeLayout,
            val hidden: Set<AppKey>,
            val settings: LauncherSettings,
            /** その端末に無くて飛ばしたアプリ・ショートカットの数。 */
            val skipped: Int,
            /** ホームに戻ったときに結び直すウィジェットの数（ID は端末ごとなので、場所と大きさだけ戻して結び直す）。 */
            val widgets: Int,
            /** フィードで保存した記事。今ある記事に足す。 */
            val saved: List<FeedArticle>,
        ) : Result
        data object Invalid : Result
    }

    fun encode(layout: HomeLayout, hidden: Set<AppKey>, settings: LauncherSettings, now: Long, articles: List<FeedArticle> = emptyList()): String {
        // ウィジェットの ID は端末ごとなので書かない（提供元・位置・大きさだけ）
        val stripped = layout.copy(
            pages = layout.pages.map { p -> p.copy(items = p.items.map { if (it is WidgetItem) it.copy(appWidgetId = WidgetItem.UNBOUND, stack = it.stack.map { s -> s.copy(appWidgetId = WidgetItem.UNBOUND) }) else it }) },
        )
        // 写真から選んだアイコンの絵は手元のファイルなので書かない（アイコンパックの差し替えは書く）
        // この端末の中でだけ通じるカレンダーの値も書かない（ほかの端末では、別のカレンダーのことになる）。選び方はそのままなので、勝手に別のものは出ない
        val portable = settings.copy(
            iconOverrides = settings.iconOverrides.filterValues { it.image == null },
            calendarViews = settings.calendarViews.map { v -> v.copy(calendars = v.calendars.filterNotTo(LinkedHashSet(), CalendarKeys::onlyHere)) },
            calendarColors = settings.calendarColors.filterKeys { !CalendarKeys.onlyHere(it) },
        )
        return LauncherJson.encodeToString(Backup(exportedAt = now, layout = stripped, hidden = hidden.toList(), settings = portable, savedArticles = saved(articles)))
    }

    /**
     * 保存した記事だけを、ほかの端末でも使える形にそろえる。画像の絵は手元のファイルなので外し、戻した先で取り直す。
     * 人が書き換えたファイルも来るので、場所は https だけを受け付け、番号は場所から作り直し、文は受け取るときと同じ長さに切る。
     */
    fun saved(articles: List<FeedArticle>): List<FeedArticle> = articles.asSequence().filter { it.saved }.mapNotNull { a ->
        val link = FeedText.https(a.link)?.takeIf { it.length <= MAX_LINK } ?: return@mapNotNull null
        a.copy(
            id = FeedText.articleId(link), site = FeedText.https(a.site)?.takeIf { it.length <= MAX_LINK }.orEmpty(), siteName = a.siteName.take(LauncherSettings.FEED_NAME_MAX),
            title = a.title.take(FeedText.TITLE_MAX), summary = a.summary.take(FeedText.SUMMARY_MAX), link = link,
            time = a.time.coerceAtLeast(0), feedImage = a.feedImage?.let(FeedText::https)?.takeIf { it.length <= MAX_LINK }, picture = null,
        )
    }.sortedByDescending { it.time }.distinctBy { it.id }.take(MAX_SAVED).toList().let { list ->
        var bytes = 0
        list.takeWhile { bytes += LauncherJson.encodeToString(it).encodeToByteArray().size + 1; bytes <= MAX_SAVED_BYTES }
    }

    /**
     * 読み込む。壊れたファイル・形式の違うファイルは Invalid（何も変えない）。
     * [isInstalled] はパッケージ名とクラス名（ショートカットはクラス名 null）でその端末にあるかを答える。
     * [hasWidgetProvider] は提供元（`ComponentName.flattenToString()`）がその端末にあるかを答える。あるウィジェットは
     * 場所と大きさを残し、ID を [WidgetItem.UNBOUND] にして返す（ホームが結び直す）。
     */
    fun decode(text: String, userSerial: Long, hasWidgetProvider: (String) -> Boolean = { false }, isInstalled: (String, String?) -> Boolean): Result {
        val backup = runCatching { LauncherJson.decodeFromString<Backup>(text) }.getOrNull() ?: return Result.Invalid
        if (backup.format !in Backup.ACCEPTED_FORMATS) return Result.Invalid
        // 壊れた・書き換えられたファイルは全体を受け付けない（保存すると再起動しても直らない。コードレビュー 2026-12-19）
        if (!isSound(backup)) return Result.Invalid
        var skipped = 0
        var widgets = 0
        fun keep(item: HomeItem): HomeItem? = when (item) {
            is AppItem -> if (isInstalled(item.app.packageName, item.app.className)) item.copy(app = item.app.copy(user = userSerial)) else { skipped++; null }
            is ShortcutItem -> if (isInstalled(item.packageName, null)) item.copy(user = userSerial) else { skipped++; null }
            is WidgetItem -> WidgetItem.stackOf(
                item.members.mapNotNull { if (hasWidgetProvider(it.provider)) { widgets++; it.copy(appWidgetId = WidgetItem.UNBOUND) } else { skipped++; null } },
                item,
            )
            is FolderItem -> FolderRules.normalize(item.copy(contents = item.contents.mapNotNull { keep(it) as? jp.miyavi.android.kobitolauncher.core.model.LeafItem }))
        }
        val settings = backup.settings.sanitized()
        var layout = backup.layout.copy(
            pages = backup.layout.pages.map { p -> p.copy(items = p.items.mapNotNull(::keep)) },
            dock = backup.layout.dock.map { it?.let(::keep) },
        )
        layout = GridPlacement.trimEmptyPages(GridPlacement.reflow(layout, settings.columns, settings.rows, settings.dockSize))
        val maxId = (layout.allItems().flatMap { if (it is FolderItem) sequenceOf(it) + it.contents else sequenceOf(it) } + layout.widgets()).maxOfOrNull { it.id } ?: 0
        layout = layout.copy(nextId = maxOf(layout.nextId, maxId + 1))
        val hidden = backup.hidden.filter { isInstalled(it.packageName, it.className) }.map { it.copy(user = userSerial) }.toSet()
        return Result.Ok(layout, hidden, settings, skipped, widgets, saved(backup.savedArticles))
    }
}

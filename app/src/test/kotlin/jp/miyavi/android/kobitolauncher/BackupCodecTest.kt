package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedPicture
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.IconOverride
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.store.Backup
import jp.miyavi.android.kobitolauncher.core.store.BackupCodec
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private fun app(id: Long, pkg: String, x: Int, y: Int = 0) = AppItem(id, AppKey(pkg, "$pkg.Main"), Cell(x, y))

    @Test fun roundTripRestoresSameDevice() {
        val layout = HomeLayout(
            pages = listOf(Page(1, listOf(app(1, "a", 0), FolderItem(2, "f", listOf(app(3, "b", 0), app(4, "c", 0)), Cell(1, 0))))),
            dock = listOf(app(5, "d", 0), null, null, null),
            nextId = 6,
        )
        val settings = LauncherSettings(iconShape = IconShape.Square, columns = 5)
        val text = BackupCodec.encode(layout, setOf(AppKey("e", "e.Main")), settings, now = 1)
        val result = BackupCodec.decode(text, userSerial = 0) { _, _ -> true } as BackupCodec.Result.Ok
        assertEquals(layout.pages, result.layout.pages)
        assertEquals(layout.dock, result.layout.dock)
        assertEquals(settings, result.settings)
        assertEquals(setOf(AppKey("e", "e.Main")), result.hidden)
        assertEquals(0, result.skipped)
    }

    @Test fun skipsMissingAppsAndWidgets() {
        val layout = HomeLayout(pages = listOf(Page(1, listOf(app(1, "a", 0), app(2, "gone", 1), WidgetItem(3, 42, "w/x", Cell(0, 2), Span(2, 2))))))
        val text = BackupCodec.encode(layout, emptySet(), LauncherSettings(), now = 1)
        assertTrue(!text.contains("42"))
        val result = BackupCodec.decode(text, 0) { pkg, _ -> pkg != "gone" } as BackupCodec.Result.Ok
        assertEquals(listOf(1L), result.layout.pages.flatMap { it.items }.map { it.id })
        // 提供元が無いウィジェットも飛ばす
        assertEquals(2, result.skipped)
        assertEquals(0, result.widgets)
    }

    /** ウィジェットは場所と大きさを残し、未接続（ID なし）で戻す。ホームが結び直す。 */
    @Test fun keepsWidgetsAsUnboundWhenProviderExists() {
        val widget = WidgetItem(3, 42, "w/w.Provider", Cell(0, 2), Span(2, 2))
        val layout = HomeLayout(pages = listOf(Page(1, listOf(app(1, "a", 0), widget))), nextId = 4)
        val text = BackupCodec.encode(layout, emptySet(), LauncherSettings(), now = 1)
        val result = BackupCodec.decode(text, 0, hasWidgetProvider = { it == "w/w.Provider" }) { _, _ -> true } as BackupCodec.Result.Ok
        val restored = result.layout.pages.flatMap { it.items }.filterIsInstance<WidgetItem>().single()
        assertEquals(widget.copy(appWidgetId = WidgetItem.UNBOUND), restored)
        assertTrue(restored.unbound)
        assertEquals(1, result.widgets)
        assertEquals(0, result.skipped)
    }

    @Test fun rejectsBrokenOrForeignFiles() {
        assertEquals(BackupCodec.Result.Invalid, BackupCodec.decode("{not json", 0) { _, _ -> true })
        assertEquals(BackupCodec.Result.Invalid, BackupCodec.decode("""{"format":"other","exportedAt":1,"layout":{},"hidden":[],"settings":{}}""", 0) { _, _ -> true })
    }

    @Test fun readsBackupsWrittenBeforeRename() {
        val text = BackupCodec.encode(HomeLayout(), emptySet(), LauncherSettings(), 1)
            .replace(Backup.FORMAT, "jp.miyavi.genericlauncher.backup")
        assertTrue(BackupCodec.decode(text, 0) { _, _ -> true } is BackupCodec.Result.Ok)
    }

    @Test fun keepsSwipeApps() {
        val settings = LauncherSettings(swipeApps = mapOf("a/a.Main" to AppKey("b", "b.Main")))
        val text = BackupCodec.encode(HomeLayout(), emptySet(), settings, 1)
        val result = BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok
        assertEquals(settings.swipeApps, result.settings.swipeApps)
    }

    @Test fun keepsIconPackOverridesButNotPhotos() {
        val pack = IconOverride(pack = "p", drawable = "d")
        val settings = LauncherSettings(iconPack = "p", iconOverrides = mapOf("a/a.Main" to pack, "b/b.Main" to IconOverride(image = 1L)))
        val text = BackupCodec.encode(HomeLayout(), emptySet(), settings, 1)
        val result = BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok
        assertEquals("p", result.settings.iconPack)
        assertEquals(mapOf("a/a.Main" to pack), result.settings.iconOverrides)
    }

    /** この端末の中でだけ通じるカレンダーの値は書かない。選び方は「選んだもの」のままで、全部にも、表示中のものにも戻らない。 */
    @Test fun leavesOutCalendarKeysOfThisDevice() {
        val view = jp.miyavi.android.kobitolauncher.core.model.CalendarView("v", pick = jp.miyavi.android.kobitolauncher.core.model.CalendarPick.Chosen, calendars = setOf("here:1"))
        val settings = LauncherSettings(calendarViews = listOf(view, view.copy(id = "w", calendars = setOf("here:1", "ab"))), calendarColors = mapOf("here:1" to 1, "ab" to 2))
        val text = BackupCodec.encode(HomeLayout(), emptySet(), settings, 1)
        assertTrue("here:" !in text)
        val result = (BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok).settings
        assertEquals(listOf(emptySet(), setOf("ab")), result.calendarViews.map { it.calendars })
        assertTrue(result.calendarViews.all { it.pick == jp.miyavi.android.kobitolauncher.core.model.CalendarPick.Chosen }); assertEquals(mapOf("ab" to 2), result.calendarColors)
    }

    @Test fun keepsAppLabels() {
        val settings = LauncherSettings(appLabels = mapOf("a/a.Main" to "ブラウザ"))
        val text = BackupCodec.encode(HomeLayout(), emptySet(), settings, 1)
        val result = BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok
        assertEquals(settings.appLabels, result.settings.appLabels)
    }

    @Test fun rejectsDuplicateIdsBadSpansAndDockWidgets() {
        fun text(layout: HomeLayout) = BackupCodec.encode(layout, emptySet(), LauncherSettings(), 1)
        val dup = HomeLayout(pages = listOf(Page(1, listOf(app(1, "a", 0), app(1, "b", 1)))))
        assertEquals(BackupCodec.Result.Invalid, BackupCodec.decode(text(dup), 0) { _, _ -> true })
        val badSpan = HomeLayout(pages = listOf(Page(1, listOf(WidgetItem(2, -1, "p/q", Cell(0, 0), Span(0, 2))))))
        assertEquals(BackupCodec.Result.Invalid, BackupCodec.decode(text(badSpan), 0, hasWidgetProvider = { true }) { _, _ -> true })
        val dockWidget = HomeLayout(dock = listOf(WidgetItem(3, -1, "p/q", Cell(0, 0), Span(1, 1)), null, null, null))
        assertEquals(BackupCodec.Result.Invalid, BackupCodec.decode(text(dockWidget), 0, hasWidgetProvider = { true }) { _, _ -> true })
    }

    @Test fun rejectsNewerVersion() {
        val text = BackupCodec.encode(HomeLayout(), emptySet(), LauncherSettings(), 1).replace("\"version\":1", "\"version\":99")
        assertEquals(BackupCodec.Result.Invalid, BackupCodec.decode(text, 0) { _, _ -> true })
    }

    /** 保存した記事だけを書く。画像の絵は手元のファイルなので書かない。前のファイル（記事の欄が無い）も読める。 */
    @Test fun keepsSavedArticles() {
        val a = FeedArticle(id = "https://a.example/1", site = "https://a.example/feed", siteName = "a", title = "一", summary = "文", link = "https://a.example/1", time = 5, feedImage = "https://a.example/1.png", saved = true, read = true, picture = FeedPicture("key", true))
        val text = BackupCodec.encode(HomeLayout(), emptySet(), LauncherSettings(), 1, listOf(a, a.copy(id = "https://a.example/2", link = "https://a.example/2", saved = false)))
        val result = BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok
        assertEquals(listOf(a.copy(picture = null)), result.saved)
        assertTrue("key" !in text)
        val old = text.replace(Regex(",\"savedArticles\":\\[.*?]"), "")
        assertTrue("savedArticles" !in old)
        assertEquals(emptyList<FeedArticle>(), (BackupCodec.decode(old, 0) { _, _ -> true } as BackupCodec.Result.Ok).saved)
    }

    /** 記事がどれだけ多くて長くても、書いたファイルは必ず読み戻せる大きさに収まる。新しいものから入る。 */
    @Test fun keepsTheFileReadable() {
        val long = FeedArticle(id = "", site = "https://a.example/feed", siteName = "a", title = "題".repeat(900), summary = "\"文\n".repeat(4000), link = "", time = 0, feedImage = "https://a.example/" + "x".repeat(9000), saved = true)
        val many = List(1200) { long.copy(link = "https://a.example/$it", time = it.toLong()) } + long.copy(link = "https://a.example/" + "y".repeat(9000), time = 9999)
        val saved = BackupCodec.saved(many)
        assertTrue(saved.isNotEmpty() && saved.size < many.size)
        assertEquals("https://a.example/1199", saved.first().link); assertEquals(null, saved.first().feedImage)
        val text = BackupCodec.encode(HomeLayout(), emptySet(), LauncherSettings(), 1, saved)
        assertTrue(text.toByteArray().size <= BackupCodec.MAX_BYTES)
        assertEquals(saved, (BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok).saved)
    }

    /** 書き換えられたファイルの記事は、https の場所のものだけを受け付け、番号は場所から作り直す。 */
    @Test fun cleansSavedArticles() {
        val a = FeedArticle(id = "x", site = "file:///etc", siteName = "a", title = "一", link = "https://a.example/1?utm_source=z", time = -5, feedImage = "content://b/c", saved = true)
        val text = LauncherJson.encodeToString(Backup(exportedAt = 1, layout = HomeLayout(), hidden = emptyList(), settings = LauncherSettings(), savedArticles = listOf(a, a.copy(id = "y"), a.copy(link = "intent://a.example/1"), a.copy(link = "javascript:alert(1)"))))
        val saved = (BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok).saved.single()
        assertEquals("https://a.example/1", saved.id); assertEquals("", saved.site); assertEquals(null, saved.feedImage); assertEquals(0L, saved.time)
    }

    @Test fun clampsOutOfRangeSettings() {
        val text = BackupCodec.encode(HomeLayout(), emptySet(), LauncherSettings(columns = 99, glassStrength = -3), now = 1)
        val result = BackupCodec.decode(text, 0) { _, _ -> true } as BackupCodec.Result.Ok
        assertEquals(6, result.settings.columns)
        assertEquals(0, result.settings.glassStrength)
    }
}

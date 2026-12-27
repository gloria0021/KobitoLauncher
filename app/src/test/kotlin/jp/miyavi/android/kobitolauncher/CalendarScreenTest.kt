package jp.miyavi.android.kobitolauncher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedCache
import jp.miyavi.android.kobitolauncher.core.feed.FeedPicture
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.CalendarPick
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FeedEntrance
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** ホームの隣のカレンダーを、ホームから指で触って確かめる。予定は架空。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalendarScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val fake = FakeCalendars().fill()
    private var controller: org.robolectric.android.controller.ActivityController<LauncherActivity>? = null
    private var time = FakeCalendars.at(13, 12)
    private var views = listOf(
        CalendarView("own", pick = CalendarPick.Primary, startHour = 7, endHour = 22),
        CalendarView("work", "仕事", CalendarViewMode.Day, CalendarPick.Chosen, setOf("k-school")),
    )

    private fun home(feed: Boolean = true, before: Boolean = true, glass: Boolean = false, entrance: FeedEntrance = FeedEntrance.Rows, then: (ScreenDriver, LauncherActivity) -> Unit) {
        TimeZone.setDefault(TimeZone.getTimeZone(FakeCalendars.ZONE))
        ScreenDriver.paced()
        app.calendarReader = { fake }
        app.calendarClock = { time }
        val icons = List(12) { i -> AppItem(10L + i, AppKey("a$i", "a"), Cell(i % 4, 1 + i / 4)) }
        val site = FeedSite("https://a.example/feed", "あさの技術")
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1, icons)), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(
                calendarEnabled = true, calendarBeforeFeed = before, calendarViews = views, feedEnabled = feed, feedSites = listOf(site), feedLayout = FeedLayout.List, translucency = glass, feedEntrance = entrance,
            ))
            app.store.setFeedConsent(true)
        }
        val now = System.currentTimeMillis()
        app.filesDir.resolve("feed.json").writeText(LauncherJson.encodeToString(FeedCache.serializer(), FeedCache(List(8) { FeedArticle("https://x.example/$it", site.url, site.name, "記事 $it 折りたたむ太陽電池", "朝の光", "https://x.example/$it", now - it * 60_000L, picture = FeedPicture(null)) }, refreshedAt = now)))
        if (glass) {
            val b = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
            Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1200f, intArrayOf(0xFF6F7058.toInt(), 0xFF8E8A5E.toInt(), 0xFF2A2C14.toInt(), 0xFF4A4A20.toInt()), floatArrayOf(0f, 0.14f, 0.24f, 1f), Shader.TileMode.CLAMP) })
            val dir = app.filesDir.resolve("wallpaper").apply { mkdirs() }
            dir.resolve("home.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            dir.resolve("system-id").writeText(android.app.WallpaperManager.getInstance(app).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM).toString())
        }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        controller = c
        val s = ScreenDriver(c.get())
        s.pass(2500)
        then(s, c.get())
        c.pause().stop().destroy()
    }

    private fun ScreenDriver.at(x: Float, y: Float) = Offset(decor.width * x, decor.height * y)
    private fun ScreenDriver.right() { swipe(at(0.15f, 0.62f), at(0.85f, 0.62f)); pass(900) }
    private fun ScreenDriver.left() { swipe(at(0.85f, 0.62f), at(0.15f, 0.62f)); pass(900) }
    private fun LauncherActivity.open() = calendarPane.progress.let { it > 0.99f } to originalFeed.progress.let { it > 0.99f }

    private companion object {
        const val SCREEN = "ja-w411dp-h914dp-420dpi"
        const val FAILED = "予定を読み込めませんでした。カレンダーを閉じて開き直すと、もう一度読み込みます。"
    }

    /** ホーム・カレンダー・フィードのどれでも、左右の端で「戻る」を出さない。端から払って面を行き来できる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.back"]) fun neverOffersBackAtTheEdges() = home { s, a ->
        fun excluded(v: android.view.View): List<android.graphics.Rect> = v.systemGestureExclusionRects + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { excluded(g.getChildAt(it)) } } ?: emptyList())
        fun check(where: String) {
            // 試験の画面には、端末の「戻る」が反応する幅が無い
            s.decor.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(android.view.WindowInsets.Type.systemGestures(), android.graphics.Insets.of(80, 0, 80, 0)).build())
            s.pass(300)
            val tall = excluded(s.decor).filter { it.width() > 0 && it.height() > s.decor.height / 2 }
            assertTrue("$where の左", tall.any { it.left <= 0 }); assertTrue("$where の右", tall.any { it.right >= s.decor.width })
        }
        check("ホーム")
        s.right(); assertEquals(true to false, a.open()); check("カレンダー")
        s.right(); assertEquals(true to true, a.open()); check("フィード")
        s.swipe(s.at(0.99f, 0.62f), s.at(0.2f, 0.62f)); s.pass(900)
        assertEquals("右の端から払うと、手前の面へ", true to false, a.open())
        s.swipe(s.at(0.99f, 0.62f), s.at(0.2f, 0.62f)); s.pass(900)
        assertEquals("もう一度で、ホームへ", false to false, a.open())
    }

    /** 面が開ききる・閉じきる前に続けて払っても、その 1 回で次の面へ進む（カレンダーで引っかかっていた。マスター指摘 2026-12-27）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.rhythm"]) fun keepsUpWithQuickSwipes() = home { s, a ->
        val l = s.at(0.3f, 0.62f); val r = s.at(0.7f, 0.62f)
        s.dash(l, r); s.pass(48)
        assertTrue("カレンダーはまだ動いている（${a.calendarPane.progress}）", a.calendarPane.progress in 0.01f..0.99f)
        s.dash(l, r); s.pass(1500)
        assertEquals("2 回でフィードまで", true to true, a.open())
        s.dash(r, l); s.pass(48)
        assertTrue("フィードはまだ動いている（${a.originalFeed.progress}）", a.originalFeed.progress in 0.01f..0.99f)
        s.dash(r, l); s.pass(1500)
        assertEquals("2 回でホームまで", false to false, a.open())
        // 開く途中で逆へ払えば、その面をつかんで戻す
        s.dash(l, r); s.pass(48)
        s.dash(r, l); s.pass(1500)
        assertEquals("逆へ払えば戻る", false to false, a.open())
    }

    /** ホーム 3 → 2 → 1 → カレンダー → フィードと、その逆を、同じ調子で払って止まらずに進む（ホーム 1 で 1 回止まっていた。マスター指摘 2026-12-27）。 */
    private fun rhythm(gap: Long) { val names = listOf("ひとつめ", "ふたつめ", "みっつめ"); FakeApps.install(app, names); home { s, a ->
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = names.mapIndexed { i, n -> Page(i + 1L, listOf(AppItem(50L + i, AppKey(FakeApps.packageOf(n), FakeApps.CLASS), Cell(1, 2)))) }, nextId = 90), emptySet(), app.store.settings.first())
        }
        s.pass(1500)
        fun page() = names.indexOfFirst { n -> s.all(n).any { it.boundsInRoot.center.x in 1f..s.decor.width - 1f && it.boundsInRoot.center.y in 1f..s.decor.height * 0.8f } }
        // 指はアイコンの無い高さに置く
        val l = s.at(0.3f, 0.62f); val r = s.at(0.7f, 0.62f)
        repeat(2) { s.dash(r, l); s.pass(1200) }
        assertEquals("ホーム 3 から始める", 2, page())
        repeat(4) { s.dash(l, r); s.pass(gap) }
        s.pass(1500)
        assertEquals("4 回でフィードまで", true to true, a.open())
        repeat(4) { s.dash(r, l); s.pass(gap) }
        s.pass(1500)
        assertEquals("4 回で隣の面は閉じる", false to false, a.open())
        assertEquals("ホーム 3 まで戻る", 2, page())
    } }
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.beat1"]) fun keepsTheBeatFast() = rhythm(48)
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.beat2"]) fun keepsTheBeat() = rhythm(128)
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.beat3"]) fun keepsTheBeatSlowly() = rhythm(240)

    /** アプリ一覧の持ち手の高さ（閉じている間は画面の下）。 */
    private fun ScreenDriver.drawerTop() = described("ドラッグ ハンドル")?.boundsInRoot?.top ?: decor.height.toFloat()
    private fun ScreenDriver.closeDrawerHalf() {
        swipe(at(0.5f, 0.8f), at(0.5f, 0.3f)); pass(900)
        assertTrue("一覧が開いた", drawerTop() < decor.height * 0.3f)
        val h = described("ドラッグ ハンドル")!!.boundsInRoot.center
        dash(h, h + Offset(0f, decor.height * 0.3f)); pass(48)
        assertTrue("一覧はまだ閉じる途中（${drawerTop()}）", drawerTop() < decor.height)
    }

    /** アプリ一覧が閉じきる前に横へ払っても、カレンダーへ行く（マスター指摘 2026-12-27）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.fromdrawer"]) fun leavesTheClosingDrawerAtOnce() = home { s, a ->
        s.closeDrawerHalf()
        s.dash(s.at(0.3f, 0.85f), s.at(0.7f, 0.85f)); s.pass(1500)
        assertEquals("カレンダーへ", true to false, a.open())
        assertTrue("一覧は閉じた", s.drawerTop() >= s.decor.height)
    }

    /** カレンダーが閉じきる前に上へ払っても、アプリ一覧が開く。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.todrawer"]) fun opensTheDrawerFromTheClosingPane() = home { s, a ->
        s.right(); assertEquals(true to false, a.open())
        s.dash(s.at(0.7f, 0.62f), s.at(0.3f, 0.62f)); s.pass(48)
        assertTrue("カレンダーはまだ動いている（${a.calendarPane.progress}）", a.calendarPane.progress in 0.01f..0.99f)
        s.dash(s.at(0.5f, 0.75f), s.at(0.5f, 0.45f)); s.pass(1500)
        assertEquals("カレンダーは閉じた", false to false, a.open())
        assertTrue("一覧が開いた", s.drawerTop() < s.decor.height * 0.3f)
    }

    /** 奥のフィードだけを閉じる途中に上へ払っても、カレンダーが開いているならアプリ一覧は重ねない（コードレビュー 2026-12-27）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.nostack"]) fun keepsTheDrawerAwayFromAnOpenPane() = home { s, a ->
        s.right(); s.right(); assertEquals(true to true, a.open())
        s.dash(s.at(0.7f, 0.62f), s.at(0.3f, 0.62f)); s.pass(48)
        assertTrue("フィードはまだ動いている（${a.originalFeed.progress}）", a.originalFeed.progress in 0.01f..0.99f)
        s.dash(s.at(0.5f, 0.75f), s.at(0.5f, 0.45f)); s.pass(1500)
        assertTrue("一覧は開かない", s.drawerTop() >= s.decor.height)
        assertEquals("フィードは閉じ、カレンダーは残る", true to false, a.open())
        // 両方を続けて閉じる途中なら、待たずに開く
        s.right(); assertEquals(true to true, a.open())
        repeat(2) { s.dash(s.at(0.7f, 0.62f), s.at(0.3f, 0.62f)); s.pass(48) }
        s.dash(s.at(0.5f, 0.75f), s.at(0.5f, 0.45f)); s.pass(1500)
        assertEquals("両方とも閉じた", false to false, a.open())
        assertTrue("一覧が開いた", s.drawerTop() < s.decor.height * 0.3f)
    }

    /** ホーム → カレンダー → フィード。戻りは逆。上下でビューが替わる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.walk"]) fun walksThroughAndSwitchesViews() = home { s, a ->
        s.shot("c1_home")
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.15f, 0.62f), s.at(0.72f, 0.62f), atOnce = true) { s.pass(400); s.shot("c2_half") }
        s.pass(900)
        assertEquals(true to false, a.open())
        s.shot("c3_timeline")
        assertNotNull(s.find("友人とランチ"))
        assertNotNull("今の予定は大きなカード", s.described("友人とランチ、12:30〜14:00 / 進行中 あと 48分"))
        assertNotNull(s.find("12:30から")); assertNotNull(s.find("14:00まで"))
        assertNotNull(s.find("16:00〜16:30")); assertNotNull("空きは時刻と長さ", s.find("8:15〜10:00")); assertNotNull(s.find("空き 1時間45分"))
        assertTrue("空きは長さと時刻が並ぶ", s.find("8:15〜10:00")!!.boundsInRoot.left in s.find("空き 1時間45分")!!.boundsInRoot.right..s.find("空き 1時間45分")!!.boundsInRoot.right + 60f)
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.5f, 0.75f), s.at(0.5f, 0.25f), atOnce = true) { s.pass(300); s.shot("c4_between") }
        s.pass(1200)
        s.shot("c5_day")
        // 日ビューのまま閉じて引き直すと、線は始まりから下りてくる
        s.left()
        assertEquals(false to false, a.open())
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.1f, 0.62f), s.at(0.42f, 0.62f), atOnce = true) { s.pass(400); s.shot("d1_down") }
        s.pass(900)
        // 開いた後、線は光と一緒にゆっくり下りる
        s.swipe(s.at(0.15f, 0.62f), s.at(0.85f, 0.62f)); s.shot("d3_going"); s.pass(130); s.shot("d4_going"); s.pass(1600)
        s.shot("d2_there")
        assertTrue(s.reads("体験レッスン、あと 1時間18分"))
        // ばねで動いている途中の今の線
        time = FakeCalendars.at(14, 2); s.pass(200)
        s.right()
        assertEquals("奥のフィードへ", true to true, a.open())
        s.shot("c6_feed")
        s.left()
        assertEquals(true to false, a.open())
        s.left()
        assertEquals(false to false, a.open())
    }

    /** 「フィード/カレンダーのアニメーション」は、カレンダーにも効く。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.cal.bloom"]) fun bloomsLikeTheFeed() = entrance(FeedEntrance.Bloom, glass = true)
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.edge"]) fun flowsLikeTheFeed() = entrance(FeedEntrance.Edge, glass = false)

    private fun entrance(e: FeedEntrance, glass: Boolean) = home(entrance = e, glass = glass) { s, a ->
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.1f, 0.6f), s.at(0.6f, 0.6f), atOnce = true) { s.pass(400); s.shot("e_${e}_1") }
        s.pass(900); if (a.calendarPane.progress < 0.99f) s.right()
        assertEquals(true to false, a.open())
        assertNotNull(s.find("友人とランチ"))
        s.shot("e_${e}_2")
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.1f, 0.6f), s.at(0.6f, 0.6f), atOnce = true) { s.pass(400); s.shot("e_${e}_3") }
        s.pass(900); if (a.originalFeed.progress < 0.99f) s.right()
        assertEquals(true to true, a.open())
        s.left(); s.left()
        assertEquals(false to false, a.open())
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.cal.freeglass"]) fun freeTimeIsGlassToo() {
        time = FakeCalendars.at(15, 0)
        home(feed = false, glass = true) { s, _ -> s.right(); s.pass(900); s.shot("g1_free_glass") }
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.cal.eventglass"]) fun eventGlassKeepsTheTheme() {
        home(feed = false, glass = true) { s, _ -> s.right(); s.pass(900); s.shot("g2_event_glass") }
    }

    /** 名前がどれだけ長くても、ダイヤルの幅は同じ。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.names"]) fun longNamesKeepTheDial() {
        views = listOf(views[0], views[0].copy(id = "mid", name = "家族の予定"), views[0].copy(id = "long", name = "キッズAIスクールハックの全部の予定"))
        home(feed = false) { s, _ ->
            s.right()
            val rest = s.described("12月24日木曜日")!!.boundsInRoot
            s.shot("n1_short")
            s.swipe(s.at(0.5f, 0.75f), s.at(0.5f, 0.25f)); s.pass(1500)
            assertNotNull(s.described("家族の予定")); assertEquals(rest, s.described("12月24日木曜日")!!.boundsInRoot)
            s.shot("n2_mid")
            s.swipe(s.at(0.5f, 0.75f), s.at(0.5f, 0.25f)); s.pass(1500)
            assertNotNull(s.described("キッズAIスクールハックの全部の予定")); assertEquals(rest, s.described("12月24日木曜日")!!.boundsInRoot)
            s.shot("n3_long")
        }
    }

    /** 空きの間は、空きが大きなカードになる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.free"]) fun freeTimeTakesTheStage() {
        time = FakeCalendars.at(15, 0)
        home(feed = false) { s, _ ->
            s.right()
            assertNotNull(s.described("空き時間、14:00〜16:00 / 進行中 あと 1時間")); assertNotNull(s.find("1時間後"))
            s.shot("c13_free")
            time = FakeCalendars.at(16, 0); s.pass(200)
        }
    }

    /** フィードの奥に置くと、記事の上を右へ引いてもカレンダーへ行ける（長押しで保存に変えたので、ぶつからない）。 */
    /** 端末の知らせが続いても、閉じている間は読まず、開いたときに 1 回だけ読む。読めない日に、前の日の予定を残さない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.quiet"]) fun readsOnlyWhenSeen() = home(feed = false) { s, a ->
        val first = fake.reads
        fake.add("留守の間の予定", 17.0, 17.5, 1)
        repeat(4) { fake.changed.tryEmit(Unit); s.pass(400) }
        assertEquals("閉じている間は読まない", first, fake.reads)
        s.right(); s.pass(600)
        assertEquals(first + 1, fake.reads); assertNotNull(s.find("留守の間の予定"))
        val step = 54 * s.decor.resources.displayMetrics.density
        fake.broken = true
        s.touch(s.described("12月24日木曜日")!!.boundsInRoot.center + Offset(step, 0f), 40); s.pass(1500)
        s.shot("f1_failed")
        assertNull("前の日の予定を残さない", s.find("友人とランチ")); assertNotNull(s.find(FAILED))
        // 閉じずに今日へ戻っても、読み直す
        fake.broken = false
        s.touch(s.described("自分、今日へ戻る")!!.boundsInRoot.center, 40); s.pass(1500)
        assertNotNull(s.find("友人とランチ")); assertNull(s.find(FAILED))
        // 読めないまま閉じたら、読み直すのは 1 回だけ。その後の知らせでは読まない
        fake.broken = true
        s.touch(s.described("12月24日木曜日")!!.boundsInRoot.center + Offset(step, 0f), 40); s.pass(1500)
        s.left(); s.pass(600)
        val tried = fake.reads
        repeat(3) { fake.changed.tryEmit(Unit); s.pass(400) }
        assertEquals(tried, fake.reads)
        s.right(); s.pass(600); assertNotNull(s.find(FAILED))
        fake.broken = false
        s.left(); s.pass(600); s.right(); s.pass(600)
        assertNotNull("開き直すと、今日から読み直す", s.find("友人とランチ")); assertNull(s.find(FAILED))
        s.left(); assertEquals(false to false, a.open())
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.after"]) fun pastTheFeed() = home(before = false) { s, a ->
        s.right()
        assertEquals(false to true, a.open())
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.15f, 0.4f), s.at(0.72f, 0.4f), atOnce = true) { s.pass(300); s.shot("c7_over_feed") }
        s.pass(900)
        assertEquals("記事の上からでも", true to true, a.open())
        assertEquals("保存はしない", 0, app.feed.cache.value!!.articles.count { it.saved })
        s.left()
        assertEquals(false to true, a.open())
        s.left()
        assertEquals(false to false, a.open())
        // 両方開いているときのホームボタンは、ホームまで戻る
        s.right(); s.right()
        assertEquals(true to true, a.open())
        controller!!.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); s.pass(1200)
        assertEquals(false to false, a.open())
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.cal.glass"]) fun looksOverWallpaper() = home(feed = false, glass = true) { s, a ->
        s.right()
        s.shot("c8_glass_timeline")
        // ダイヤルの隣の日を押す
        fun dial(day: String) = s.described(day)!!.boundsInRoot
        val step = 54 * s.decor.resources.displayMetrics.density
        val rest = dial("12月24日木曜日")
        s.touch(rest.center + Offset(step, 0f), 40); s.pass(1500)
        assertNotNull(s.find("明日")); assertNotNull(s.find("買い物")); assertNull(s.find("友人とランチ"))
        s.shot("c9_tomorrow")
        assertEquals("「今日 ↩」になっても、ダイヤルの幅は変わらない", rest, dial("12月25日金曜日"))
        s.touch(s.described("自分、今日へ戻る")!!.boundsInRoot.center, 40); s.pass(1500)
        assertNotNull("名前の所を押すと今日へ", s.find("友人とランチ"))
        assertTrue("名前はダイヤルの左", s.described("自分")!!.boundsInRoot.right <= rest.left)
        // なぞると日が進み、面は閉じない
        s.drag(android.os.SystemClock.uptimeMillis(), rest.center + Offset(step, 0f), rest.center - Offset(step * 1.2f, 0f)) { s.pass(120); s.shot("c14_dial"); s.pass(200) }
        s.pass(1200)
        assertEquals(true to false, a.open())
        assertNotNull("2 日先", s.described("12月26日土曜日"))
        s.touch(rest.center - Offset(step, 0f), 40); s.pass(1500)
        s.tap("明日"); s.pass(1500)
        assertNotNull("見出しを押しても今日へ", s.find("友人とランチ"))
        s.swipe(s.at(0.5f, 0.75f), s.at(0.5f, 0.25f)); s.pass(1500)
        assertNotNull(s.described("仕事"))
        s.shot("c10_glass_day")
        // 奥に何も無いので、右へ引いても動かない
        s.right()
        assertEquals(true to false, a.open())
        s.left()
        assertEquals(false to false, a.open())
        s.touch(Offset(s.decor.width / 2f, s.decor.height * 0.02f), 20)
        // 次に開くと、今日の予定から。変わっていなければ読み直さない
        val reads = fake.reads
        s.right()
        assertEquals(reads, fake.reads)
        fake.add("急な打ち合わせ", 15.0, 15.5, 2); fake.changed.tryEmit(Unit); s.pass(900)
        assertTrue("変わった知らせで読み直す", s.reads("急な打ち合わせ"))
        s.touch(s.described("カレンダーの設定")!!.boundsInRoot.center, 40)
        assertEquals(SettingsActivity.PAGE_CALENDAR, shadowOf(a).nextStartedActivity.getStringExtra(SettingsActivity.EXTRA_PAGE))
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.edges"]) fun morningNightAndCrowded() {
        time = FakeCalendars.at(6, 40)
        home(feed = false) { s, _ ->
            s.right()
            assertNotNull(s.find("おはようございます"))
            s.shot("c11_morning")
        }
    }

    @Test @Config(qualifiers = SCREEN, fontScale = 1.5f, instrumentedPackages = ["kobito.cal.crowd"]) fun crowdedDayWithLargeText() {
        time = FakeCalendars.at(22, 30)
        repeat(9) { fake.add("用事 $it", 8.0 + it * 1.2, 8.5 + it * 1.2, 1, 0xFF7CB342) }
        home(feed = false) { s, _ ->
            s.right()
            assertNotNull(s.find("おつかれさまでした"))
            s.shot("c12_crowded")
        }
    }

    /** 文字 200% の混んだ日でも、空きのピルが前後の行・終わりのピルに重ならない（文字の拡大は、小さい文字ほど大きい。コードレビュー 2026-12-26）。 */
    @Test @Config(qualifiers = SCREEN, fontScale = 2f, instrumentedPackages = ["kobito.cal.pill"]) fun freePillsKeepClearAtTwiceTheText() {
        time = FakeCalendars.at(8, 10)
        repeat(9) { fake.add("用事 $it", 8.0 + it * 1.2, 8.5 + it * 1.2, 1, 0xFF7CB342) }
        home(feed = false) { s, _ ->
            s.right(); s.pass(1500)
            s.shot("c13_pills")
            fun span(n: androidx.compose.ui.semantics.SemanticsNode) = n.positionInRoot.y to n.positionInRoot.y + n.size.height
            val frees = s.starting("空き ").map(::span).distinct().sortedBy { it.first }
            val others = (listOf("用事", "朝のラン", "歯医者", "友人と", "荷物の", "はじまり", "おわり", "おつかれ").flatMap(s::starting)).map(::span).distinct().sortedBy { it.first }
            assertTrue("空きがいくつもある", frees.size >= 3)
            for (f in frees) for (o in others) assertTrue("空き $f と $o", f.second <= o.first + 0.5f || o.second <= f.first + 0.5f)
            others.zipWithNext().forEach { (a, b) -> assertTrue("行どうし $a と $b", a.second <= b.first + 1.5f) }
            val card = requireNotNull(s.topOf { it.startsWith("用事 0、") }) { "今のカード" }
            assertTrue("今のカードが、前の予定の文字に重ならない", others.filter { it.first < card }.all { it.second <= card + 1.5f })
        }
    }

    /** 重なった日の、カレンダーの名前（マスター指摘 2026-12-25 の並び。名前は架空）。進行中の長い予定の上に、終わった短い予定が重なっている。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.owners"]) fun ownersFindFreeSpace() {
        time = FakeCalendars.at(11, 40)
        fake.events.clear()
        listOf("山田" to 0xFF8E24AA, "田中" to 0xFFD81B60, "佐藤" to 0xFF0B8043, "鈴木" to 0xFF616161).forEachIndexed { i, (n, c) -> fake.list += jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo(10L + i, n, c.toInt(), "me@example.com", "com.google", false, "k-$i") }
        fake.add("予定あり", 8.0, 14.0, 10); fake.add("朝の電話", 10.0, 11.0, 13)
        fake.add("【本校】出勤", 14.0, 18.0, 11); fake.add("請求書作成", 14.0, 16.0, 12); fake.add("【西校】検定4名", 15.0, 16.0, 10); fake.add("プログラミング能力検定", 15.0, 16.0, 10)
        fake.add("【本校】出勤", 16.0, 18.5, 13); fake.add("【西校】初級IIレッスン", 16.75, 18.75, 10)
        views = listOf(CalendarView("work", "仕事", CalendarViewMode.Day, CalendarPick.Chosen, (0..3).mapTo(HashSet()) { "k-$it" }, startHour = 8, endHour = 21, gridHours = 1))
        home(feed = false) { s, _ -> s.right(); s.pass(1800); s.shot("n1_owners"); assertTrue(s.reads("朝の電話")) }
    }

    /** 進行中の短い予定で、今の線をよけた題が、カレンダーの名前に重ならない（絵で確かめる）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.dodge"]) fun ownersStayClearOfTheDodgingTitle() {
        fake.events.clear()
        listOf("山田" to 0xFF8E24AA, "田中" to 0xFFD81B60).forEachIndexed { i, (n, c) -> fake.list += jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo(10L + i, n, c.toInt(), "me@example.com", "com.google", false, "k-$i") }
        fake.add("短い打ち合わせ", 11.0, 12.0, 10); fake.add("会議", 11.0, 11.75, 11); fake.add("長い予定", 13.0, 15.0, 10)
        // 細い列では、題と名前が横に並ばず、名前の分だけ題を詰める
        fake.add("打ち合せ", 16.0, 16.77, 10); fake.add("打ち合せ", 16.0, 16.74, 11); fake.add("打ち合せ", 16.0, 16.71, 10); fake.add("打ち合せ", 16.0, 16.68, 11)
        views = listOf(CalendarView("work", "仕事", CalendarViewMode.Day, CalendarPick.Chosen, setOf("k-0", "k-1"), startHour = 9, endHour = 18, gridHours = 1))
        time = FakeCalendars.at(11, 4)
        home(feed = false) { s, _ -> s.right(); s.pass(1500); for (m in listOf(4, 14, 24, 40)) { time = FakeCalendars.at(11, m); s.left(); s.right(); s.pass(1500); s.shot("n2_dodge$m") }
            for (m in listOf(6, 9, 12)) { time = FakeCalendars.at(16, m); s.left(); s.right(); s.pass(1500); s.shot("n3_tight$m") } }
    }

    /** 許可が無ければ、オンのままでも出さない・読まない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.denied"]) fun staysAwayWithoutPermission() {
        fake.allowed = false
        home { s, a ->
            s.right()
            assertEquals(false to true, a.open())
            assertEquals(0, fake.reads)
        }
    }

    /** 設定のページ: 許可するまで何も変えられない。 */
    @Test @Config(qualifiers = "ja-w411dp-h1500dp-420dpi", instrumentedPackages = ["kobito.cal.settings"]) fun settingsLockedUntilAllowed() {
        ScreenDriver.paced()
        fake.allowed = false
        app.calendarReader = { fake }
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_CALENDAR)).setup()
        val s = ScreenDriver(c.get())
        fun settings() = runBlocking { app.store.settings.first() }
        fun flip(label: String) = s.touch(Offset(s.decor.width * 0.9f, s.find(label)!!.boundsInRoot.bottom + 10f), 40)
        s.pass(1500)
        s.shot("s1_locked")
        flip("カレンダーを表示"); flip("フィードの手前に表示"); s.tap("ビューを追加"); s.tap("カレンダーの色"); s.pass(400)
        assertEquals("許可するまで何も変えられない", LauncherSettings.FRESH_INSTALL, settings())
        assertNotNull("許可するまで進めない", s.find("カレンダーへのアクセス"))
        s.tap("許可する"); s.pass(300)
        assertEquals(android.Manifest.permission.READ_CALENDAR, shadowOf(c.get()).lastRequestedPermission.requestedPermissions.single())
        fake.allowed = true
        app.calendar.check(); s.pass(900)
        assertFalse("許可しただけではオンにしない", settings().calendarEnabled)
        flip("カレンダーを表示"); s.pass(300)
        assertTrue(settings().calendarEnabled)
        flip("フィードの手前に表示"); s.pass(300)
        assertFalse(settings().calendarBeforeFeed)
        s.tap("タイムライン"); s.pass(900)
        assertNull("タイムラインには目盛りが無い", s.find("時間幅"))
        s.shot("s2_view")
        s.touch(s.all("日ビュー").first().boundsInRoot.center, 40); s.pass(400)
        assertEquals(CalendarViewMode.Day, settings().calendarViews.first().mode)
        s.pass(700)
        assertEquals("初めは 2 時間", 2, settings().calendarViews.first().gridHours)
        assertTrue("時刻の範囲の下", s.find("時間幅")!!.boundsInRoot.top > s.find("時刻の範囲")!!.boundsInRoot.bottom)
        s.shot("s4_grid")
        s.tap("1時間"); s.pass(400)
        assertEquals(1, settings().calendarViews.first().gridHours)
        s.tap("教室"); s.pass(400)
        settings().calendarViews.first().let { v -> assertEquals(CalendarPick.Chosen, v.pick); assertEquals("1 つ外すと、残りだけを選んだ形になる", setOf("k-me"), v.calendars) }
        s.touch(s.all("日ビュー").first().boundsInRoot.center, 40); s.pass(900)
        s.tap("ビューを追加"); s.pass(900)
        assertEquals(3, settings().calendarViews.size)
        s.tap("ビュー 3"); s.pass(900)
        s.tap("カレンダーの色"); s.pass(900)
        s.tap("教室"); s.pass(900)
        s.shot("s3_colors")
        c.pause().stop().destroy()
    }

    /** 予定が無い日は、めくりの子が今の時刻の所にいて、一言が出る。予定が 1 件でもあれば出ない（マスター選択 2026-12-26）。 */
    private fun emptyDay(name: String, h: Int, m: Int, words: String) {
        fake.events.clear()
        views = listOf(views[0], views[0].copy(id = "day", mode = CalendarViewMode.Day))
        time = FakeCalendars.at(h, m)
        home(feed = false, glass = h != 7) { s, _ ->
            fun says(t: String) = s.starting(t).any { it.boundsInRoot.width > 1f } || s.reads(t)
            s.right(); s.pass(3500); s.shot("e_${name}_timeline")
            assertTrue("タイムライン", says(words))
            s.swipe(s.at(0.5f, 0.7f), s.at(0.5f, 0.3f)); s.pass(3500); s.shot("e_${name}_day")
            assertTrue("日ビュー", says(words))
            if (name != "noon") return@home
            // 先の日
            s.touch(s.described("12月24日木曜日")!!.boundsInRoot.center + Offset(54 * s.decor.resources.displayMetrics.density, 0f), 40); s.pass(3500); s.shot("e_ahead_day")
            assertTrue(says("まだ何も決まってない日"))
            s.swipe(s.at(0.5f, 0.3f), s.at(0.5f, 0.7f)); s.pass(3500); s.shot("e_ahead_timeline")
            assertTrue(says("まだ何も決まってない日"))
        }
    }
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.cal.emptymorning"]) fun emptyMorning() = emptyDay("morning", 7, 40, "今日はまるごと自由！")
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.cal.emptynoon"]) fun emptyNoonAndTomorrow() = emptyDay("noon", 13, 12, "今日はまるごと自由！")
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.cal.emptynight"]) fun emptyNight() = emptyDay("night", 19, 30, "のんびりできたかな")
    @Test @Config(qualifiers = SCREEN, fontScale = 2f, instrumentedPackages = ["kobito.cal.emptylate"]) fun emptyLateWithLargeText() = emptyDay("late", 21, 30, "のんびりできたかな")
}

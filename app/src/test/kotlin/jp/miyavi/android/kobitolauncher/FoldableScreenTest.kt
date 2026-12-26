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
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FeedEntrance
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** 広い画面（折りたたみの内側）の 2 面を、指で触って確かめる（specs/005-foldable）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FoldableScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private lateinit var c: ActivityController<LauncherActivity>
    private val names = listOf("カメラ", "地図", "天気", "音楽", "メモ", "時計", "写真", "読書", "電話", "動画")
    private fun key(i: Int) = AppKey(FakeApps.packageOf(names[i]), FakeApps.CLASS)

    private fun home(feed: Boolean = true, calendar: Boolean = true, pages: Int = 2, glass: Boolean = true, entrance: FeedEntrance = FeedEntrance.Rows, picture: (() -> Bitmap)? = null, then: (ScreenDriver, LauncherActivity) -> Unit) {
        TimeZone.setDefault(TimeZone.getTimeZone(FakeCalendars.ZONE))
        ScreenDriver.paced()
        FakeApps.install(app, names)
        app.calendarReader = { FakeCalendars().fill() }
        app.calendarClock = { FakeCalendars.at(13, 12) }
        val first = Page(1, listOf(AppItem(1, key(0), Cell(0, 5)), FolderItem(2, "道具", listOf(AppItem(20, key(4), Cell(0, 0)), AppItem(21, key(5), Cell(0, 0)), AppItem(22, key(6), Cell(0, 0))), Cell(2, 4)), AppItem(3, key(1), Cell(3, 5))))
        val second = Page(2, listOf(AppItem(4, key(2), Cell(0, 5)), AppItem(5, key(3), Cell(1, 5))))
        val site = FeedSite("https://a.example/feed", "あさの技術")
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(first, second).take(pages), dock = listOf(AppItem(6, key(8), Cell(0, 0)), AppItem(7, key(9), Cell(0, 0))), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(
                calendarEnabled = calendar, calendarViews = listOf(CalendarView("own", pick = CalendarPick.Primary, startHour = 7, endHour = 22)),
                feedEnabled = feed, feedSites = listOf(site), feedLayout = FeedLayout.List, translucency = glass, feedEntrance = entrance,
            ))
            app.store.setFeedConsent(true)
        }
        val now = System.currentTimeMillis()
        app.filesDir.resolve("feed.json").writeText(LauncherJson.encodeToString(FeedCache.serializer(), FeedCache(List(8) { FeedArticle("https://x.example/$it", site.url, site.name, "記事 $it 折りたたむ太陽電池", "朝の光が差し込む窓辺で。", "https://x.example/$it", now - it * 60_000L, picture = FeedPicture(null)) }, refreshedAt = now)))
        if (glass) {
            // スマホの形の壁紙（内側では、上下を切って広げる）
            val b = picture?.invoke() ?: Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
            if (picture == null) Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 540f, 1200f, intArrayOf(0xFF6F7058.toInt(), 0xFFB8A878.toInt(), 0xFF2A2C14.toInt(), 0xFF8A8A50.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP) })
            val dir = app.filesDir.resolve("wallpaper").apply { mkdirs() }
            dir.resolve("home.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            dir.resolve("system-id").writeText(android.app.WallpaperManager.getInstance(app).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM).toString())
        }
        c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        then(s, c.get())
        c.pause().stop().destroy()
    }

    /** 面の中の場所（[pane] 0 は左、1 は右）。 */
    private fun ScreenDriver.on(pane: Int, x: Float, y: Float) = Offset(decor.width * (pane + x) / 2f, decor.height * y)
    /** 描画の重さで長押しにならないよう、間を置かずに離す。 */
    private fun ScreenDriver.quick(at: Offset) { val down = android.os.SystemClock.uptimeMillis(); press(down, at); lift(down, at) }
    private fun ScreenDriver.half() = decor.width / 2f
    private fun ScreenDriver.xOf(text: String) = requireNotNull(find(text)) { "「$text」が無い" }.let { n -> n.layoutInfo.coordinates.let { it.localToRootX() } }
    private fun androidx.compose.ui.layout.LayoutCoordinates.localToRootX(): Float { var p = this; while (true) p = p.parentLayoutCoordinates ?: break; return p.localPositionOf(this, Offset(size.width / 2f, 0f)).x }
    private fun LauncherActivity.sides() = (calendarPane.progress > 0.99f) to (originalFeed.progress > 0.99f)
    private fun layout() = runBlocking { app.store.layout.first() }

    /** ホームで右へ引いて、手前の面を並べる。 */
    private fun ScreenDriver.pullSide() { swipe(on(0, 0.3f, 0.2f), on(1, 0.2f, 0.2f)); pass(900) }

    private companion object {
        const val INNER = "ja-w852dp-h883dp-160dpi"
        const val WIDE = "ja-w932dp-h704dp-land-160dpi"
    }

    /** 起動するとホーム 1・2。右へ引くとカレンダー、フィードが、1 面ずつ出る。「戻る」は 1 面ずつ、ホームボタンはまとめて閉じる。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.walk"]) fun walksOneFaceAtATime() = home { s, a ->
        assertEquals("ふだんはホームが 2 つ", false to false, a.sides())
        assertTrue("ホーム 1 は左", s.xOf("カメラ") < s.half()); assertTrue("ホーム 2 は右", s.xOf("天気") > s.half())
        s.pullSide()
        assertEquals("カレンダーが並ぶ", true to false, a.sides())
        s.shot("p1_calendar_home")
        assertTrue("予定は左", s.xOf("友人とランチ") < s.half())
        assertTrue("ホーム 1 は右", s.xOf("カメラ") > s.half())
        s.swipe(s.on(1, 0.8f, 0.4f), s.on(1, 0.1f, 0.4f)); s.pass(900)
        assertEquals(false to false, a.sides())
        s.shot("p2_home_home")
        assertTrue("ホーム 1 は左へ", s.xOf("カメラ") < s.half()); assertTrue("ホーム 2 は右", s.xOf("天気") > s.half())
        s.swipe(s.on(0, 0.3f, 0.4f), s.on(1, 0.2f, 0.4f)); s.pass(900)
        assertEquals(true to false, a.sides())
        s.swipe(s.on(1, 0.2f, 0.4f), s.on(1, 0.9f, 0.4f)); s.pass(900)
        assertEquals("フィード＋カレンダー", true to true, a.sides())
        assertTrue("予定は右へ", s.xOf("友人とランチ") > s.half())
        s.shot("p3_feed_calendar")
        // 右のカレンダーを左へ払っても、奥のフィードが先に戻る
        s.swipe(s.on(1, 0.8f, 0.5f), s.on(1, 0.1f, 0.5f)); s.pass(900)
        assertEquals(true to false, a.sides())
        c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); s.pass(600)
        assertEquals("ホームボタンでホーム 1・2", false to false, a.sides())
        s.pullSide(); s.pullSide()
        assertEquals(true to true, a.sides())
        c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); s.pass(900)
        assertEquals("2 つともまとめて閉じる", false to false, a.sides())
        s.pullSide(); s.pullSide()
        a.onBackPressedDispatcher.onBackPressed(); s.pass(900)
        assertEquals("「戻る」は奥のフィードから", true to false, a.sides())
        // 並んだホームの側でアプリ一覧を開いていれば、「戻る」はそちらが先
        s.swipe(s.on(1, 0.5f, 0.7f), s.on(1, 0.5f, 0.2f)); s.pass(900)
        a.onBackPressedDispatcher.onBackPressed(); s.pass(900)
        assertEquals("カレンダーは残る", true to false, a.sides())
        a.onBackPressedDispatcher.onBackPressed(); s.pass(900)
        assertEquals(false to false, a.sides())
        assertTrue(s.xOf("カメラ") < s.half())
    }

    /** 記事は隣の面で開き、一覧は残る。別の記事を押すと入れ替わる。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.read"]) fun readsBesideTheList() = home(calendar = false) { s, a ->
        s.pullSide()
        assertEquals(false to true, a.sides())
        s.shot("p4_feed_home")
        val card = Offset(s.half() / 2, s.decor.height * 0.3f)
        s.touch(card, 40); s.pass(900)
        assertTrue(a.originalFeed.reading)
        s.shot("p5_article")
        s.quick(requireNotNull(s.described("保存")) { "保存のボタン" }.boundsInRoot.center); s.pass(600)
        assertTrue("隣の面に出た記事のボタンも押せる", app.feed.cache.value!!.articles.any { it.saved })
        s.touch(card + Offset(0f, s.decor.height * 0.25f), 40); s.pass(1000)
        assertTrue("別の記事", a.originalFeed.reading)
        s.shot("p6_article2")
        a.onBackPressedDispatcher.onBackPressed(); s.pass(900)
        assertTrue("戻ると閉じる", !a.originalFeed.reading)
        assertEquals("一覧は並んだまま", false to true, a.sides())
    }

    /** アプリ一覧はドックの無い側に出て、折り目を越えてホームへ置ける。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.drawer"]) fun carriesAcrossTheCrease() = home { s, _ ->
        s.pullSide()
        s.swipe(s.on(1, 0.5f, 0.7f), s.on(1, 0.5f, 0.2f)); s.pass(900)
        s.shot("p7_drawer")
        val from = s.all("音楽").first { it.boundsInRoot.width > 1f && it.boundsInRoot.center.x < s.half() }.boundsInRoot.center
        val goal = s.on(1, 0.38f, 0.35f)
        val down = android.os.SystemClock.uptimeMillis()
        s.press(down, from); s.pass(700)
        for (i in 1..20) { s.moveTo(down, from + (goal - from) * (i / 20f)); s.pass(16) }
        s.pass(300); s.shot("p8_carry")
        s.lift(down, goal); s.pass(900)
        assertEquals("ホーム 1 に置けた", 4, layout().pages[0].items.size)
        s.shot("p9_placed")
        s.quick(s.on(1, 0.6f, 0.15f)); s.pass(900); s.shot("p9b_closed")
        assertTrue("何も無い所を押すと閉じる", s.described("ドラッグ ハンドル")?.boundsInRoot?.top.let { it == null || it > s.decor.height * 0.9f })
    }

    /** 隣の面が無ければホームが 2 つ並ぶ。1 ページだけなら、右の空きに置くと 2 ページ目になる。フォルダは折り目をまたがない。 */
    @Test @Config(qualifiers = WIDE, instrumentedPackages = ["kobito.fold.alone"]) fun fillsTheEmptyPage() = home(feed = false, calendar = false, pages = 1) { s, _ ->
        s.shot("q1_alone")
        assertTrue("ホーム 1 は左", s.xOf("カメラ") < s.half())
        val from = requireNotNull(s.find("カメラ")).boundsInRoot.center - Offset(0f, 37f)
        val goal = s.on(1, 0.38f, 0.3f)
        val down = android.os.SystemClock.uptimeMillis()
        s.press(down, from); s.pass(700)
        for (i in 1..24) { s.moveTo(down, from + (goal - from) * (i / 24f)); s.pass(16) }
        s.pass(400); s.shot("q2_carry")
        s.lift(down, goal); s.pass(900)
        assertEquals(listOf(2, 1), layout().pages.map { it.items.size })
        s.shot("q3_second")
    }

    /** 開くとホーム 1・2 が並び、そのまま閉じると元の面へ戻る。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-160dpi", instrumentedPackages = ["kobito.fold.unfold"]) fun unfoldsAndFoldsBack() = home { s, a ->
        assertEquals(false to false, a.sides())
        s.shot("r1_cover")
        resize(s, INNER); s.shot("r2_opening"); s.pass(1500)
        assertEquals(false to false, a.sides()); assertTrue(s.xOf("カメラ") < s.half()); assertTrue(s.xOf("天気") > s.half())
        s.shot("r3_open")
        resize(s, "ja-w411dp-h914dp-160dpi"); s.pass(1200)
        assertEquals("閉じるとホーム 1", false to false, a.sides())
        assertNotNull(s.find("カメラ"))
        // ホーム 2 で開くと、ホーム 1 と並ぶ
        s.swipe(Offset(s.decor.width * 0.9f, s.decor.height * 0.4f), Offset(s.decor.width * 0.1f, s.decor.height * 0.4f)); s.pass(900)
        resize(s, INNER); s.pass(1500)
        assertEquals(false to false, a.sides()); assertTrue("ホーム 2 は右に残る", s.xOf("天気") > s.half())
    }

    /** 隣の面に開いた記事の上を払っても、アプリ一覧は出ない。「戻る」では、並んだ面より先に記事が閉じる（奥にカレンダーがあっても）。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.article"]) fun articleKeepsItsGestures() = home { s, a ->
        runBlocking { app.store.updateSettings { it.copy(calendarBeforeFeed = false) } }; s.pass(600)
        s.pullSide(); assertEquals("手前がフィード", false to true, a.sides())
        s.touch(Offset(s.half() / 2, s.decor.height * 0.3f), 40); s.pass(900); assertTrue(a.originalFeed.reading)
        s.swipe(s.on(1, 0.5f, 0.75f), s.on(1, 0.5f, 0.25f)); s.pass(900); s.shot("w1_scrolled")
        assertTrue("記事のまま", a.originalFeed.reading)
        assertTrue("アプリ一覧は出ない", s.described("ドラッグ ハンドル")?.boundsInRoot?.top.let { it == null || it > s.decor.height * 0.9f })
        a.onBackPressedDispatcher.onBackPressed(); s.pass(900); assertTrue(!a.originalFeed.reading)
        // カレンダーも並べてから
        s.pullSide(); assertEquals(true to true, a.sides())
        s.touch(s.on(1, 0.4f, 0.3f), 40); s.pass(900); assertTrue(a.originalFeed.reading)
        a.onBackPressedDispatcher.onBackPressed(); s.pass(900)
        assertTrue("記事が先に閉じる", !a.originalFeed.reading); assertEquals("面は残る", true to true, a.sides())
    }

    /** 5 ページの 4 枚目で開いても、壁紙は行き過ぎて戻らない（コードレビュー 2026-12-26）。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-160dpi", instrumentedPackages = ["kobito.fold.travel"]) fun unfoldingMovesTheWallpaperOnce() = home(feed = false, calendar = false, picture = {
        // 測る所のあたりだけ、左から右へ急に赤くなる、横に長い壁紙（送る量は画面の幅の 1 割ほどなので、ゆるい色では測れない）
        Bitmap.createBitmap(2400, 900, Bitmap.Config.ARGB_8888).also { Canvas(it).drawPaint(Paint().apply { shader = LinearGradient(950f, 0f, 1250f, 0f, 0xFF004040.toInt(), 0xFFFF4040.toInt(), Shader.TileMode.CLAMP) }) }
    }) { s, _ ->
        runBlocking { app.store.updateLayout { l -> l.copy(pages = l.pages + List(3) { Page(10L + it, listOf(AppItem(30L + it, key(7), Cell(0, 5)))) }) }; app.store.updateSettings { it.copy(wallpaperScroll = true) } }
        app.wallpaper.refresh(force = true); s.pass(1500)
        repeat(3) { s.swipe(Offset(s.decor.width * 0.9f, s.decor.height * 0.4f), Offset(s.decor.width * 0.1f, s.decor.height * 0.4f)); s.pass(900) }
        RuntimeEnvironment.setQualifiers(INNER)
        c.configurationChange(app.resources.configuration)
        val reds = List(90) {
            s.pass(16)
            val b = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888); s.decor.draw(Canvas(b))
            android.graphics.Color.red(b.getPixel(b.width / 4, (b.height * 0.3f).toInt()))
        }
        s.shot("r4_travel")
        assertTrue("0.75 → 0.67 の分だけ動く: $reds", reds.first() - reds.last() in 15..40)
        assertTrue("行き過ぎない: $reds", reds.all { it in reds.last() - 3..reds.first() + 3 })
    }

    /** 開く演出の途中で閉じても、途中の形が残らない。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-160dpi", instrumentedPackages = ["kobito.fold.interrupt"]) fun foldingMidwayLeavesNothing() = home { s, a ->
        s.swipe(Offset(s.decor.width * 0.15f, s.decor.height * 0.2f), Offset(s.decor.width * 0.85f, s.decor.height * 0.2f)); s.pass(900)
        assertEquals(true to false, a.sides())
        resize(s, INNER); assertTrue("出てくる途中", a.calendarPane.stage.reveal() < 1f)
        resize(s, "ja-w411dp-h914dp-160dpi"); s.pass(1200)
        assertEquals(1f, a.calendarPane.stage.reveal(), 0f)
        assertEquals("ずれが残らない", 0f, a.calendarPane.stage.feedShift(100f), 0.5f)
    }

    /** 開いた形で広げたフォルダの列は、閉じたら片付く。閉じた後は、ドックの上からも最後のページへ送れる。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.stale"]) fun foldingDropsWhatWasOpen() = home(feed = false, calendar = false) { s, _ ->
        val at = requireNotNull(s.find("道具")).boundsInRoot.center - Offset(0f, 37f)
        s.touch(at, 700); s.pass(500); assertNotNull("列が残っている", s.inPane("道具", "メモ"))
        resize(s, "ja-w411dp-h914dp-160dpi"); s.pass(600)
        org.junit.Assert.assertNull("前の画面の列は残らない", s.inPane("道具", "メモ"))
        val y = s.decor.height * 0.9f
        s.swipe(Offset(s.decor.width * 0.85f, y), Offset(s.decor.width * 0.15f, y)); s.pass(900); s.shot("w2_last")
        assertTrue("2 ページ目", s.xOf("天気").let { it >= 0f && it < s.decor.width })
    }

    /** スマホの大きさでは、折り目を見張らない。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-160dpi", instrumentedPackages = ["kobito.fold.quiet"]) fun phonesDoNotWatchTheFold() {
        var watched = 0
        app.tabletopFold = { kotlinx.coroutines.flow.flow { watched++; kotlinx.coroutines.awaitCancellation() } }
        home { s, _ -> assertEquals(0, watched); resize(s, INNER); s.pass(600); assertEquals(1, watched) }
    }

    private fun resize(s: ScreenDriver, qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        c.configurationChange(app.resources.configuration)
        s.pass(200)
    }

    /** フォルダと長押しのメニューは、折り目をまたがず、その面の中に出る。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.inside"]) fun staysInsideItsFace() = home(feed = false, calendar = false) { s, _ ->
        fun icon(name: String) = requireNotNull(s.find(name)).boundsInRoot.center - Offset(0f, 37f)
        s.quick(icon("道具")); s.pass(1500); s.shot("q4_folder")
        val inside = s.all("メモ").filter { it.boundsInRoot.width > 1f && it.boundsInRoot.height > 1f }
        assertTrue("フォルダが開いた", inside.isNotEmpty())
        assertTrue("左の面の中", inside.all { it.boundsInRoot.right < s.half() })
        s.touch(s.on(0, 0.5f, 0.05f), 40); s.pass(1200)
        // 折り目のすぐ左の、右端の列
        s.touch(icon("地図"), 900); s.pass(600); s.shot("q5_menu")
        val menu = requireNotNull(s.find("アプリ設定")).boundsInRoot
        assertTrue("メニューも左の面の中 $menu", menu.right < s.half())
    }

    /** カレンダーが並んでいても、右に見えているホーム 1 の物を押せる（見えていない 2 ページ目の枠が指を取っていた。エミュレーターで発見 2026-12-25）。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.touch"]) fun touchesTheHomeBesideTheCalendar() = home { s, a ->
        s.pullSide()
        assertEquals(true to false, a.sides())
        fun icon(name: String) = Offset(s.xOf(name), requireNotNull(s.find(name)).boundsInRoot.center.y - 37f)
        s.touch(icon("地図"), 900); s.pass(600)
        val menu = requireNotNull(s.find("アプリ設定")) { "長押しのメニュー" }.boundsInRoot
        assertTrue("右の面の中 $menu", menu.left >= s.half())
        s.quick(s.on(1, 0.5f, 0.05f)); s.pass(900)
        s.quick(icon("道具")); s.pass(1500)
        assertTrue("フォルダが右の面で開く", s.all("メモ").any { it.boundsInRoot.width > 1f && it.boundsInRoot.left >= s.half() })
    }

    /** 半分開いて置くと、上に時計と今の予定、下にアイコンとドックが出る。広げると元の 2 面に戻る。 */
    @Test @Config(qualifiers = "ja-w883dp-h852dp-land-160dpi", instrumentedPackages = ["kobito.fold.table"]) fun standsOnTheTable() {
        val fold = kotlinx.coroutines.flow.MutableStateFlow<androidx.compose.ui.geometry.Rect?>(null)
        app.tabletopFold = { fold }
        home { s, a ->
            s.pullSide()
            assertEquals(true to false, a.sides())
            fold.value = androidx.compose.ui.geometry.Rect(0f, 426f, 883f, 426f); s.pass(1800)
            s.shot("t1_table")
            assertEquals("見えない面は休む", 0f, a.calendarPane.shown, 0f)
            assertTrue("時計は折り目の上", s.all("13:12").any { it.boundsInRoot.width > 1f && it.boundsInRoot.bottom < 426f })
            assertTrue("今の予定も上", s.all("友人とランチ").any { it.boundsInRoot.width > 1f && it.boundsInRoot.bottom < 426f })
            assertTrue("アイコンは下", s.all("天気").any { it.boundsInRoot.width > 1f && it.boundsInRoot.top > 426f })
            s.quick(Offset(158f, 792f)); s.pass(1200); s.shot("t2_drawer")
            assertTrue("一覧は折り目の下に出る", requireNotNull(s.described("ドラッグ ハンドル")).boundsInRoot.let { it.height > 1f && it.top > 420f })
            a.onBackPressedDispatcher.onBackPressed(); s.pass(900)
            s.quick(s.all("道具").first { it.boundsInRoot.top > 426f }.boundsInRoot.center - Offset(0f, 37f)); s.pass(1500); s.shot("t3_folder")
            a.onBackPressedDispatcher.onBackPressed(); s.pass(1200)
            fold.value = null; s.pass(1500)
            s.shot("t4_flat")
            assertEquals("元の 2 面へ", true to false, a.sides())
            assertEquals("戻ったら再開", 1f, a.calendarPane.shown, 0f)
            assertTrue(s.xOf("カメラ") > s.half())
        }
    }

    /** 「フィード/カレンダーのアニメーション」は 2 面でも効く。指を止めた途中の絵を撮り、開ききる・戻るまで確かめる（マスター指摘 2026-12-25）。 */
    private fun entrance(which: FeedEntrance, glass: Boolean) = home(glass = glass, entrance = which) { s, a ->
        val tag = "u_${which.name}_${if (glass) "glass" else "plain"}"
        assertEquals(which, a.calendarPane.stage.entrance)
        fun pull(name: String, held: () -> Unit) {
            val down = android.os.SystemClock.uptimeMillis()
            s.press(down, s.on(0, 0.1f, 0.4f))
            var x = 0.1f
            for (stop in listOf(0.45f, 0.75f, 1.0f)) {
                while (x < stop) { x += 0.05f; s.moveTo(down, s.on(0, x, 0.4f)); s.pass(16) }
                s.pass(120); s.shot("${tag}_${name}_${(stop * 100).toInt()}")
                if (stop == 0.45f) held()
            }
            s.lift(down, s.on(0, x, 0.4f)); s.pass(1000)
        }
        val stage = a.calendarPane.stage
        pull("near") {
            assertTrue("途中", a.calendarPane.progress in 0.1f..0.9f)
            assertTrue("指の高さのホームの物が押される", stage.push(s.decor.height * 0.4f) > s.half() * 0.2f)
        }
        assertEquals(true to false, a.sides())
        assertEquals("面の幅で止まる", s.half(), stage.push(s.decor.height * 0.9f), 1f)
        // 2 つ目の面は最初の面の続きなので、演出をかけず、どの高さも同じだけ動く（マスター指定 2026-12-25）
        pull("far") {
            val feed = a.originalFeed
            assertTrue("途中", feed.progress in 0.1f..0.9f)
            assertTrue("形で切り抜かない", !feed.stage.masked)
            for (y in listOf(0f, 0.4f, 0.95f)) assertEquals((feed.progress - 1f) * s.half(), feed.stage.feedShift(s.decor.height * y), 1f)
        }
        assertEquals(true to true, a.sides())
        s.shot("${tag}_open")
        c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); s.pass(1000)
        assertEquals(false to false, a.sides())
        assertEquals("元の場所へ戻る", 0f, stage.push(s.decor.height * 0.9f), 1f)
    }
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.rows"]) fun rowsPushPlain() = entrance(FeedEntrance.Rows, glass = false)
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.bloom"]) fun bloomsPlain() = entrance(FeedEntrance.Bloom, glass = false)
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.bloomglass"]) fun bloomsOnGlass() = entrance(FeedEntrance.Bloom, glass = true)
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.edge"]) fun flowsPlain() = entrance(FeedEntrance.Edge, glass = false)
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.edgeglass"]) fun flowsOnGlass() = entrance(FeedEntrance.Edge, glass = true)

    /** 透過効果を切っていても、隣の面だけが塗られる。 */
    @Test @Config(qualifiers = INNER, instrumentedPackages = ["kobito.fold.plain"]) fun plainFaces() = home(glass = false) { s, a ->
        s.pullSide()
        assertEquals(true to false, a.sides())
        s.shot("s1_plain")
        s.swipe(s.on(1, 0.5f, 0.7f), s.on(1, 0.5f, 0.2f)); s.pass(900)
        s.shot("s2_plain_drawer")
    }
}

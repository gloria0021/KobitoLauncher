package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedCache
import jp.miyavi.android.kobitolauncher.core.feed.FeedPicture
import jp.miyavi.android.kobitolauncher.core.feed.FeedSiteStatus
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FeedEntrance
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** オリジナルのフィードを、ホームから指で触って確かめる。記事は用意済みのものを置き、通信はしない。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeedScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private var sites = listOf(FeedSite("https://a.example/feed", "あさの技術"), FeedSite("https://b.example/feed", "まちの電波"))

    /** ホームが場所を譲る様子を見るためのアイコン（入っていないアプリでも、置いた物として描かれる）。 */
    private val icons = List(12) { i -> AppItem(10L + i, AppKey("a$i", "a"), Cell(i % 4, 1 + i / 4)) }

    private fun articles(count: Int): List<FeedArticle> {
        val dir = app.cacheDir.resolve("feed").apply { mkdirs() }
        // Robolectric は、絵を読む部品を画面のスレッドで先に 1 回使っておかないと、裏で使ったときにプロセスごと落ちる
        java.nio.ShortBuffer.allocate(1)
        dir.resolve("warm").let { f -> f.outputStream().use { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }; android.graphics.BitmapFactory.decodeFile(f.path) }
        val now = System.currentTimeMillis()
        return List(count) { i ->
            val key = if (i % 3 != 1) "pic$i" else null
            if (key != null) {
                val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
                Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 960f, 540f, Color.HSVToColor(floatArrayOf(i * 47f % 360, 0.55f, 0.8f)), Color.HSVToColor(floatArrayOf((i * 47f + 70) % 360, 0.5f, 0.45f)), Shader.TileMode.CLAMP) })
                dir.resolve(key).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val s = sites[i % sites.size]
            FeedArticle("https://x.example/$i", s.url, s.name, if (i == 3) "短い見出し" else "記事 $i 折りたたむ太陽電池、ベランダの一枚で冷蔵庫がまる一日動いた", "朝の光が差し込む窓辺で、その試みは静かに始まった。", "https://x.example/$i", now - i * 60_000L, picture = FeedPicture(key))
        }
    }

    /** 片方のサイトだけアイコンがある（もう片方は調べ済みで、取れなかった）。 */
    private fun status(): Map<String, FeedSiteStatus> {
        val b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(0xFFE4572E.toInt()); drawCircle(64f, 64f, 34f, Paint().apply { color = Color.WHITE }) }
        app.cacheDir.resolve("feed").apply { mkdirs() }.resolve("iconc").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val now = System.currentTimeMillis()
        return mapOf(sites[0].url to FeedSiteStatus(icon = "iconc", iconAt = now), sites[1].url to FeedSiteStatus(iconAt = now))
    }

    private fun home(count: Int = 25, consent: Boolean = true, withSites: Boolean = true, layout: FeedLayout = FeedLayout.Magazine, glass: Boolean = false, entrance: FeedEntrance = FeedEntrance.Rows, translate: Boolean = false, title: (Int) -> String? = { null }, siteCount: Int = 2, waiting: Boolean = false, then: (ScreenDriver, LauncherActivity) -> Unit) {
        if (siteCount > 2) sites = sites + List(siteCount - 2) { FeedSite("https://s$it.example/feed", "サイト ${it + 3}") }
        ScreenDriver.paced()
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1, icons)), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedEnabled = true, feedSites = if (withSites) sites else emptyList(), feedLayout = layout, feedEntrance = entrance, feedTranslate = translate, translucency = glass))
            app.store.setFeedConsent(consent)
        }
        // 前の更新は「今」。開いても更新しないので、通信しない
        app.filesDir.resolve("feed.json").writeText(LauncherJson.encodeToString(FeedCache.serializer(), FeedCache(if (count > 0) articles(count).mapIndexed { i, x -> title(i)?.let { x.copy(title = it, summary = "It takes better photos at night.") } ?: x }.mapIndexed { i, x -> if (waiting) x.copy(picture = null, feedImage = "https://img.example/$i.png") else x } else emptyList(), status = status(), refreshedAt = System.currentTimeMillis())))
        if (glass) wallpaper()
        val controller = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val screen = ScreenDriver(controller.get())
        screen.pass(2500)
        then(screen, controller.get())
        controller.pause().stop().destroy()
    }

    /** ランチャーで選んだ壁紙を置く（透ける背景と、その上の文字を絵で確かめる）。 */
    private fun wallpaper() {
        val dir = app.filesDir.resolve("wallpaper").apply { mkdirs() }
        val b = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1200f, intArrayOf(0xFF6F7058.toInt(), 0xFF8E8A5E.toInt(), 0xFF2A2C14.toInt(), 0xFF4A4A20.toInt()), floatArrayOf(0f, 0.14f, 0.24f, 1f), Shader.TileMode.CLAMP) })
        dir.resolve("home.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        dir.resolve("system-id").writeText(android.app.WallpaperManager.getInstance(app).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM).toString())
    }

    private fun ScreenDriver.at(x: Float, y: Float) = Offset(decor.width * x, decor.height * y)
    private fun ScreenDriver.openFeed(a: LauncherActivity) { swipe(at(0.15f, 0.6f), at(0.85f, 0.6f)); pass(700); assertEquals(1f, a.originalFeed.progress, 0.001f) }
    private fun ScreenDriver.titles() = (0 until 40).filter { find("記事 $it 折りたたむ太陽電池、ベランダの一枚で冷蔵庫がまる一日動いた") != null }

    private companion object { const val SCREEN = "ja-w411dp-h914dp-420dpi" }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.read"]) fun readsClosesAndLoadsTenMore() = home { s, a ->
        s.shot("f1_home")
        s.openFeed(a)
        s.shot("f2_feed")
        // 記事を開き、下へ引いて閉じる
        val card = s.at(0.4f, 0.38f)
        s.touch(card, 40); s.pass(700)
        assertNotNull(s.find("サイトで読む"))
        s.shot("f3_article")
        s.swipe(s.at(0.5f, 0.3f), s.at(0.5f, 0.36f)); s.pass(500)
        assertNotNull("引き足りなければ、記事のまま", s.find("サイトで読む"))
        s.swipe(s.at(0.5f, 0.3f), s.at(0.5f, 0.6f)); s.pass(900)
        assertNull(s.find("サイトで読む"))
        // 下へ送っていくと、10 件の次が足され、終わりがある
        repeat(3) { s.swipe(s.at(0.5f, 0.85f), s.at(0.5f, 0.35f)); s.pass(500) }
        s.shot("f4_sink")
        repeat(14) { s.swipe(s.at(0.5f, 0.9f), s.at(0.5f, 0.15f), steps = 6); s.pass(400) }
        val end = requireNotNull(s.find("ここまで読みました")).boundsInRoot
        assertTrue("終わりの一言が、下のピルに隠れない", end.bottom <= s.described("記事のサイト: すべて")!!.boundsInRoot.top)
        s.shot("f5_end")
        // 左へ払うとホームへ
        s.swipe(s.at(0.85f, 0.5f), s.at(0.15f, 0.5f)); s.pass(700)
        assertEquals(0f, a.originalFeed.progress, 0.001f)
    }

    /** 目のボタンをオンにすると、読んだ記事が一覧から消える。開いた記事は、戻ってから抜ける。もう一度押すと全部戻る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.unread"]) fun hidesReadArticles() = home(count = 5, layout = FeedLayout.List) { s, a ->
        fun eye() = s.described("既読の記事を非表示")!!.boundsInRoot
        fun seen() = (0 until 5).filter { n -> s.reads(if (n == 3) "短い見出し" else "記事 $n ") }
        fun read(y: Float) { s.touch(s.at(0.4f, y), 40); s.pass(700); assertNotNull(s.find("サイトで読む")); s.swipe(s.at(0.5f, 0.3f), s.at(0.5f, 0.6f)); s.pass(2600); assertNull(s.find("サイトで読む")) }
        s.openFeed(a); s.shot("r1_all")
        assertTrue("設定ボタンの左", eye().right <= s.described("フィードの設定")!!.boundsInRoot.left)
        read(0.17f)
        assertEquals("オフの間は、読んでも残る", listOf(0, 1, 2, 3, 4), seen())
        // その場で縮み、縮んだ分だけ下の記事が寄る。行き過ぎてから戻って止まる
        fun top(n: Int) = s.topOf { it.startsWith("記事 $n ") }
        val before = top(1)!!; val first = top(0)!!
        s.tapFast(eye().center); val tops = mutableListOf<Float>()
        repeat(70) { i -> s.pass(16); if (i in listOf(4, 8, 12, 18)) s.shot("r2_fold$i"); top(1)?.let { tops += it } }
        assertTrue("途中の高さを通る $tops", tops.any { it < before - 20f && it > first + 60f })
        assertTrue("行き過ぎる ${tops.min()} $first", tops.min() < first - 8f)
        s.pass(500); s.shot("r2_hidden")
        assertEquals("元の先頭の場所で止まる", first, top(1)!!, 2f)
        assertEquals(listOf(1, 2, 3, 4), seen())
        assertTrue(runBlocking { app.store.settings.first() }.feedHideRead)
        read(0.17f); s.shot("r3_next")
        assertEquals("読み終えて戻ると抜ける", listOf(2, 3, 4), seen())
        // 保存した記事だけを見ているときは、読んだ記事も出す
        runBlocking { app.feed.setSaved(app.feed.cache.value!!.articles.first { it.read }, true) }; s.pass(1000); s.shot("r4_three_buttons")
        s.touch(s.described("保存した記事だけを表示")!!.boundsInRoot.center, 40); s.pass(1000); s.shot("r5_saved")
        assertEquals(1, seen().size); assertTrue(seen()[0] in 0..1)
        s.touch(s.described("保存した記事だけを表示")!!.boundsInRoot.center, 40); s.pass(1000)
        repeat(2) { read(0.17f) }
        assertNull("残っている間は出さない", s.find("読みきりました！"))
        // 最後の 1 件が抜けると、読んだ記事が積み上がる
        s.touch(s.at(0.4f, 0.17f), 40); s.pass(700); s.swipe(s.at(0.5f, 0.3f), s.at(0.5f, 0.6f)); repeat(24) { i -> s.pass(96); s.shot("done_${100 + i}") }
        assertEquals(emptyList<Int>(), seen()); assertNotNull(s.find("読みきりました！")); assertNotNull(s.find("新しい記事が届くとここに並びます")); s.shot("r6_empty")
        s.touch(eye().center, 40); s.pass(60); s.shot("r7_opening"); s.pass(1800); s.shot("r7_back")
        assertEquals(listOf(0, 1, 2, 3, 4), seen())
        assertNull("戻った記事を、新しい記事と数えない", s.find("新しい記事 5 件"))
        // 消えていく途中でもう一度押すと、今の大きさから戻る
        s.tapFast(eye().center); s.pass(120); s.tapFast(eye().center); s.pass(1800); s.shot("r8_turned")
        assertEquals(listOf(0, 1, 2, 3, 4), seen()); assertEquals(first, top(0)!!, 2f); assertEquals(before, top(1)!!, 2f)
    }

    private val cache get() = app.feed.cache.value!!.articles
    private fun ScreenDriver.eye() = described("既読の記事を非表示")!!.boundsInRoot.center
    private fun ScreenDriver.top(n: Int) = topOf { it.startsWith("記事 $n ") }
    /** 開いている記事を下へ引いて閉じる。離した後の時間は進めない。 */
    private fun ScreenDriver.pullShut() { val down = android.os.SystemClock.uptimeMillis(); press(down, at(0.5f, 0.3f)); for (i in 1..12) { pass(16); moveTo(down, at(0.5f, 0.3f + 0.3f * i / 12)) }; pass(16); lift(down, at(0.5f, 0.6f)) }

    /** 下まで送った所で読んだ記事を戻しても、見ていた記事は動かない（上に戻る記事が、一度に出す 10 件より多くても）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.stays"]) fun keepsThePlaceWhenReadOnesReturn() = home(layout = FeedLayout.List) { s, a ->
        s.openFeed(a)
        runBlocking { cache.take(12).forEach { app.feed.markRead(it.id) } }; s.pass(500)
        s.touch(s.eye(), 40); s.pass(1500)
        s.swipe(s.at(0.5f, 0.8f), s.at(0.5f, 0.4f), steps = 30); s.pass(1200)
        val n = (12..24).first { i -> s.top(i)?.let { it > s.decor.height * 0.4f } == true }; val was = s.top(n)!!
        s.touch(s.eye(), 40); s.pass(1500)
        assertEquals("記事 $n", was, s.top(n) ?: -1f, 3f)
    }

    /** 上の記事が縮んでいる途中に下の記事を開いても、閉じると、詰まった後のそのカードの場所へ戻る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.return"]) fun returnsToWhereTheCardIsNow() = home(count = 6, layout = FeedLayout.List) { s, a ->
        s.openFeed(a)
        runBlocking { app.feed.markRead(cache[0].id) }; s.pass(300)
        val start = s.top(2)!!
        s.tapFast(s.eye()); s.pass(60); s.touch(Offset(s.decor.width * 0.4f, s.top(2)!! + 90f), 40); s.pass(1500)
        assertNotNull(s.find("サイトで読む"))
        val title = cache[2].title
        s.pullShut()
        // 一覧のカードの見出しと、閉じていく記事の見出しが、最後は重なる
        var last = 9999f; var n = 0
        while (s.find("サイトで読む") != null) { s.all(title).map { it.positionInRoot.y }.let { t -> val inCard = t.minBy { y -> kotlin.math.abs(y - s.top(2)!! - 37f) }; last = (t - inCard).minOf { y -> kotlin.math.abs(y - inCard) } }; assertTrue(n++ < 200); s.pass(16) }
        val card = s.top(2)!!
        assertTrue("詰まっている", card < start - 100f)
        assertTrue("カードの今の場所で終わる $last", last < 40f)
    }

    /** 戻ってきて広がっている途中のカードを開いても、重ねるカードの中身は、一覧と同じ幅で並ぶ（閉じ終わりに折り返しが跳ねない）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.width"]) fun openingWhileGrowingKeepsTheWidth() = home(count = 5, layout = FeedLayout.List) { s, a ->
        s.openFeed(a); runBlocking { app.feed.markRead(cache[0].id) }; s.pass(300)
        val title = cache[0].title; val full = s.all(title).single().size.width
        s.touch(s.eye(), 40); s.pass(1500); assertTrue(s.top(0) == null)
        s.tapFast(s.eye()); var n = 0
        while (s.top(0).let { t -> t == null || s.top(1)!! - t < 120f }) { assertTrue(n++ < 60); s.pass(16) }
        s.tapFast(Offset(s.decor.width * 0.5f, (s.top(0)!! + s.top(1)!!) / 2f)); s.pass(900)
        assertNotNull(s.find("サイトで読む"))
        val widths = s.all(title).map { it.size.width }; assertTrue("広がっている記事を開いた $widths", widths.size >= 3)
        assertTrue("一覧のカードと、重ねたカード: $full $widths", widths.count { it == full } >= 2)
    }

    /** 読み終えた記事が戻った直後に目をオフにしたら、その記事は消えずに残る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.late"]) fun turningOffRightAfterReadingKeepsIt() = home(count = 5, layout = FeedLayout.List) { s, a ->
        s.openFeed(a); s.touch(s.eye(), 40); s.pass(800)
        val next = s.top(1)!!
        s.touch(Offset(s.decor.width * 0.4f, s.top(0)!! + 90f), 40); s.pass(900); assertNotNull(s.find("サイトで読む"))
        s.pullShut(); var n = 0; while (s.find("サイトで読む") != null) { assertTrue(n++ < 200); s.pass(16) }
        s.tapFast(s.eye())
        repeat(60) { s.pass(16); assertEquals("下の記事が動かない", next, s.top(1)!!, 2f) }
        assertNotNull(s.top(0))
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.save"]) fun longPressSavesAndTabsFilter() = home(layout = FeedLayout.List) { s, a ->
        s.openFeed(a)
        s.shot("f6_list")
        val savedOnly = "保存した記事だけを表示"
        assertNull("保存が無ければ、ボタンも無い", s.described(savedOnly))
        s.swipe(s.at(0.15f, 0.4f), s.at(0.6f, 0.4f)); s.pass(700)
        assertEquals("右へ払っても保存しない", 0, app.feed.cache.value!!.articles.count { it.saved })
        assertNull("右へ払っても記事は開かない", s.find("サイトで読む"))
        val hold = s.at(0.4f, 0.4f)
        s.drag(android.os.SystemClock.uptimeMillis(), hold, hold, steps = 1) {
            s.pass(330); s.shot("v1_hold")
            // 決まった直後（色が広がっていく）を続けて撮る
            repeat(6) { s.pass(32); s.shot("u$it") }
            s.pass(64); s.shot("v2_spread")
            assertEquals("指を離す前に決まる", 1, app.feed.cache.value!!.articles.count { it.saved })
            assertNull("印が着くまで、保存ボタンは出さない", s.described(savedOnly))
            s.pass(220); s.shot("v3_gather"); s.pass(150); s.shot("v4_fly"); s.pass(130); s.shot("v5_fly")
        }
        s.pass(900)
        assertEquals(1, app.feed.cache.value!!.articles.count { it.saved })
        assertEquals("長押しでは記事もメニューも開かない", 1f, a.originalFeed.progress, 0.001f)
        assertTrue("設定ボタンの左", s.described(savedOnly)!!.boundsInRoot.right <= s.described("フィードの設定")!!.boundsInRoot.left)
        s.shot("f7_saved")
        fun cards() = (0 until 25).count { n -> s.reads("記事 $n ") }
        s.touch(s.described(savedOnly)!!.boundsInRoot.center, 40); s.pass(800)
        s.shot("f8b_saved_only")
        assertEquals("保存した 1 件だけ", 1, cards())
        assertNull("保存した記事では、終わりを知らせない", s.find("ここまで読みました"))
        s.touch(s.described(savedOnly)!!.boundsInRoot.center, 40); s.pass(800)
        assertTrue("もう一度押すと戻る", cards() > 1)
        // 絞ったまま最後の保存を外すと、ボタンは消えて前のタブへ
        s.touch(s.described(savedOnly)!!.boundsInRoot.center, 40); s.pass(800)
        s.touch(s.at(0.4f, 0.17f), 700); s.pass(1200)
        assertNull(s.described(savedOnly))
        assertTrue(cards() > 1)
        // 閉じるには足りないだけ引いて離すと、開いたまま（6% が境）
        s.swipe(s.at(0.9f, 0.7f), s.at(0.82f, 0.7f), steps = 30); s.pass(700)
        assertEquals(1f, a.originalFeed.progress, 0.001f)
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.invite"]) fun asksBeforeConnecting() = home(count = 0, consent = false, withSites = false) { s, a ->
        s.swipe(s.at(0.15f, 0.6f), s.at(0.85f, 0.6f)); s.pass(700)
        assertEquals("許可するまで引き出せない", 0f, a.originalFeed.progress, 0.001f)
        assertEquals(false, app.feed.consent.value)
        runBlocking { app.feed.setConsent(true) }; s.pass(600)
        s.openFeed(a)
        // その場でサイトを選ぶ
        s.shot("f10_pick")
        assertNotNull("はじめから 2 つ選んである", s.find("2 件ではじめる"))
        s.tap("すまほん!!"); s.pass(400)
        assertNotNull("外せる", s.find("1 件ではじめる"))
        s.tap("ケータイ Watch"); s.pass(400)
        assertNotNull("足せる", s.find("2 件ではじめる"))
        // 選んで始めるところは通信するので、ここまで
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.pull"]) fun halfWayAndCaught() = home { s, a ->
        // 払わずにゆっくり動かす。6% が境（マスター指定 2026-12-27）。試験の画面では、つかむまでの遊びが幅の約 4% ある
        s.swipe(s.at(0.2f, 0.6f), s.at(0.28f, 0.6f), steps = 40); s.pass(700)
        assertEquals("引き足りなければ戻る", 0f, a.originalFeed.progress, 0.001f)
        s.swipe(s.at(0.2f, 0.6f), s.at(0.33f, 0.6f), steps = 40); s.pass(700)
        assertEquals("少し引けば開く", 1f, a.originalFeed.progress, 0.001f)
        s.swipe(s.at(0.8f, 0.6f), s.at(0.72f, 0.6f), steps = 40); s.pass(700)
        assertEquals("戻し足りなければ開いたまま", 1f, a.originalFeed.progress, 0.001f)
        s.swipe(s.at(0.8f, 0.6f), s.at(0.67f, 0.6f), steps = 40); s.pass(700)
        assertEquals("閉じるのも同じ軽さ", 0f, a.originalFeed.progress, 0.001f)
        s.openFeed(a)
        assertTrue(a.originalFeed.ready)
    }

    /** フィード演出の 3 つとも: 指に付いて途中で止まり、離せば戻り、開ききれば記事は置き場所にある。 */
    private fun entrance(which: FeedEntrance) = home(glass = true, entrance = which) { s, a ->
        val feed = a.originalFeed
        val h = s.decor.height.toFloat()
        val name = which.name.lowercase()
        // 6% が境（つかむまでの遊びは別に約 4%）。止めてから離すので、払ったことにはならない
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.15f, 0.6f), s.at(0.23f, 0.6f)) { s.pass(200); s.shot("k1_$name") }
        s.pass(900)
        assertEquals("引き足りなければ、止めて離すと戻る", 0f, feed.progress, 0.001f)
        s.shot("k2_${name}_back")
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.15f, 0.6f), s.at(0.75f, 0.6f)) {
            s.pass(48)
            val p = feed.progress
            assertTrue("$p", p in 0.45f..0.62f)
            s.shot("k3_$name")
            s.pass(600)
            assertEquals("止めている間は変わらない", p, feed.progress, 0.001f)
        }
        s.pass(1200)
        assertEquals(1f, feed.progress, 0.001f)
        listOf(0f, 0.3f, 0.6f, 1f).forEach { assertEquals("記事は置き場所", 0f, feed.stage.feedShift(h * it), 0.5f) }
        s.shot("k4_${name}_open")
        s.drag(android.os.SystemClock.uptimeMillis(), s.at(0.85f, 0.3f), s.at(0.25f, 0.3f), atOnce = true) { s.pass(48); s.shot("k5_${name}_closing") }
        s.pass(1200)
        assertEquals(0f, feed.progress, 0.001f)
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.rows"]) fun rowsTradePlaces() = entrance(FeedEntrance.Rows)
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.bloom"]) fun shapeBlooms() = entrance(FeedEntrance.Bloom)
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.edge"]) fun edgePushes() = entrance(FeedEntrance.Edge)

    /** 端末の中の AI の翻訳: 一覧の見出しと開いた記事が訳になり、原文に戻せる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.words"]) fun translatesOnDevice() {
        val model = FakeModel(answer = { if ("headline" in it) "Pixel 11 のカメラに賢い新モード、今月の大型アップデートで追加" else "夜でもきれいに撮れる。" })
        app.localModel = { model }
        home(count = 6, translate = true, title = { if (it == 0) "Pixel 11 gets a smarter camera mode in this month’s big update" else null }) { s, a ->
            assertTrue("開くまで動かない", model.asked.isEmpty())
            fun until(what: String, done: () -> Boolean) { var n = 0; while (!done()) { assertTrue(what, n++ < 300); s.pass(16) } }
            model.gate.value = false
            s.openFeed(a)
            until("訳し始める") { app.translator.working.value == setOf("https://x.example/0") }
            repeat(4) { s.pass(112); s.shot("t0_a_working$it") }
            model.gate.value = true
            until("訳せる") { app.translator.words.value.isNotEmpty() }
            repeat(8) { s.pass(144); s.shot("t0_b_swap$it") }
            s.pass(1500)
            assertEquals(emptySet<String>(), app.translator.working.value)
            assertEquals("日本語の記事は頼まない", 1, model.asked.size)
            s.shot("t1_list")
            model.gate.value = false
            s.touch(s.at(0.4f, 0.4f), 40); s.pass(900); s.shot("t1b_reading")
            assertTrue(jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator.bodyKey("https://x.example/0") in app.translator.working.value)
            model.gate.value = true
            until("本文も訳せる") { s.find("夜でもきれいに撮れる。") != null }; s.pass(1000)
            assertNotNull(s.find("Pixel 11 のカメラに賢い新モード、今月の大型アップデートで追加")); assertNotNull(s.find("夜でもきれいに撮れる。"))
            s.shot("t2_article")
            s.tap("原文を表示"); s.pass(400)
            assertNotNull(s.find("Pixel 11 gets a smarter camera mode in this month’s big update"))
            s.tap("翻訳を表示"); s.pass(400)
            assertNotNull(s.find("夜でもきれいに撮れる。"))
        }
    }

    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()

    /** 画像のサイトの代わり。[gate] が開くまで答えない（切られたら、待つのをやめる）。 */
    private fun images(gate: java.util.concurrent.CountDownLatch) {
        val image = java.io.ByteArrayOutputStream().also { out ->
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 960f, 540f, 0xFFE4572E.toInt(), 0xFF2E86AB.toInt(), Shader.TileMode.CLAMP) })
            b.compress(Bitmap.CompressFormat.PNG, 100, out)
        }.toByteArray()
        app.feedNet = { allowed ->
            jp.miyavi.android.kobitolauncher.core.feed.FeedNet(allowed) { url ->
                object : java.net.HttpURLConnection(url) {
                    // 2 番の画像だけ、無い
                    private val missing = url.path == "/2.png"
                    private val cut = java.util.concurrent.atomic.AtomicBoolean()
                    override fun getResponseCode(): Int { asked += url.path; while (!gate.await(5, java.util.concurrent.TimeUnit.MILLISECONDS)) if (cut.get()) throw java.io.IOException(); return if (missing) 404 else 200 }
                    override fun getInputStream() = java.io.ByteArrayInputStream(image)
                    override fun getHeaderField(name: String): String? = null
                    override fun getContentType(): String? = null
                    override fun disconnect() { cut.set(true) }
                    override fun usingProxy() = false
                    override fun connect() = Unit
                }
            }
        }
        val manager = app.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        org.robolectric.Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        org.robolectric.Shadows.shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, caps)
    }

    /** 閉じている間は画像を取りに行かず、開いている途中で閉じたら止まる。画像が届かなくても、次の記事の文字は出る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.quiet"]) fun connectsOnlyWhileOpenAndNeverHoldsTheWords() {
        images(java.util.concurrent.CountDownLatch(1))
        home(waiting = true) { s, a ->
            s.pass(1000)
            assertEquals("先に組んだだけでは通信しない", emptyList<String>(), asked.toList())
            s.openFeed(a); s.pass(300)
            assertTrue(asked.isNotEmpty())
            repeat(10) { s.swipe(s.at(0.5f, 0.9f), s.at(0.5f, 0.15f), steps = 6); s.pass(100) }
            assertTrue("画像が 1 枚も届かなくても、続きが読める", (12..24).any { s.reads("記事 $it ") })
            assertTrue(app.feed.cache.value!!.articles.all { it.picture == null })
            s.swipe(s.at(0.85f, 0.5f), s.at(0.15f, 0.5f)); s.pass(900)
            assertEquals(0f, a.originalFeed.progress, 0.001f)
            val n = asked.size
            s.pass(1000)
            assertEquals("閉じたら、新しくは取りに行かない", n, asked.size)
            assertTrue("取れなかったことにはしない", app.feed.cache.value!!.articles.all { it.picture == null })
        }
    }

    /** 画像を待っている間も文字は読め、届いた画像から出る。無かった記事は場所が閉じ、カードの形は変わらない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.arrive"]) fun picturesArriveOneByOne() {
        val gate = java.util.concurrent.CountDownLatch(1)
        images(gate)
        home(count = 6, waiting = true) { s, a ->
            fun until(what: String, done: () -> Boolean) { var n = 0; while (!done()) { assertTrue(what, n++ < 300); s.pass(16) } }
            s.openFeed(a)
            assertTrue("文字は先に読める", (0..3).filter { it != 3 }.all { s.reads("記事 $it ") })
            assertTrue("まだ届いていない", app.feed.cache.value!!.articles.all { it.picture == null })
            repeat(3) { s.pass(160); s.shot("w1_waiting$it") }
            gate.countDown()
            until("届く") { app.feed.cache.value!!.articles.all { it.picture != null } }
            repeat(4) { s.shot("w2_arriving$it"); s.pass(64) }
            s.pass(1500)
            s.shot("w3_done")
            val by = app.feed.cache.value!!.articles.associateBy { it.id }
            assertNull(by["https://x.example/2"]!!.picture!!.key)
            assertNotNull(by["https://x.example/0"]!!.picture!!.key)
        }
    }

    /** 下のピル（案 C）: なぞると次々に切り替わり、離すと閉じる。押すと開いたままで、次に押して選べる。どちらも面は閉じない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.pill"]) fun slidesThroughSources() = home(glass = true, siteCount = 9) { s, a ->
        fun pill(name: String) = s.described("記事のサイト: $name")
        fun names() = sites.map { it.name }
        fun only(site: Int) = (0 until 25).filter { s.reads("記事 $it ") }.let { it.isNotEmpty() && it.all { n -> n % 9 == site } }
        s.openFeed(a)
        s.shot("p1_closed")
        val small = requireNotNull(pill("すべて")).boundsInRoot
        val y = small.center.y
        s.drag(android.os.SystemClock.uptimeMillis(), small.center, Offset(s.decor.width * 0.87f, y), steps = 30, atOnce = true) {
            s.pass(300); s.shot("p2_right")
            assertTrue("右の端は最後のサイト", pill(names().last()) != null)
            assertTrue(only(8))
        }
        s.pass(900)
        s.shot("p3_chosen")
        assertTrue("離すと閉じる", pill(names().last())!!.boundsInRoot.width < s.decor.width * 0.6f)
        assertEquals("面は閉じない", 1f, a.originalFeed.progress, 0.001f)
        // ゆっくり戻すと、途中のサイトを全部通る
        s.drag(android.os.SystemClock.uptimeMillis(), Offset(s.decor.width * 0.5f, y), Offset(s.decor.width * 0.12f, y), steps = 2, atOnce = true) { s.pass(400); s.shot("p4_left"); assertNotNull(pill("すべて")) }
        s.pass(900)
        assertEquals(1f, a.originalFeed.progress, 0.001f)
    }

    /** 押しただけなら少しの間開いたままで、次に押して選べる（待つ時間は実時間なので、描画の軽い画面で確かめる）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.pilltap"]) fun tapKeepsThePillOpen() = home(siteCount = 9) { s, a ->
        s.openFeed(a)
        val small = s.described("記事のサイト: すべて")!!.boundsInRoot
        s.drag(android.os.SystemClock.uptimeMillis(), small.center, small.center, steps = 1, atOnce = true) { }
        assertTrue("開いたまま", s.described("記事のサイト: すべて")!!.boundsInRoot.width > s.decor.width * 0.7f)
        s.touch(small.center, 40); s.pass(900)
        assertNull("押したサイトを選んだ", s.described("記事のサイト: すべて"))
        assertTrue(sites.any { s.described("記事のサイト: ${it.name}") != null })
        assertEquals(1f, a.originalFeed.progress, 0.001f)
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.feed.night"]) fun nightLook() = home(glass = true) { s, a ->
        s.openFeed(a)
        s.shot("j4_night")
        s.touch(s.at(0.5f, 0.6f), 900); s.pass(500); s.shot("j6_menu")
        s.touch(s.at(0.5f, 0.97f), 40); s.pass(500)
        s.flick(s.at(0.5f, 0.85f), s.at(0.5f, 0.45f)); s.pass(500)
        s.shot("j5_night")
    }
}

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
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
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
    private val sites = listOf(FeedSite("https://a.example/feed", "あさの技術"), FeedSite("https://b.example/feed", "まちの電波"))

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
            val s = sites[i % 2]
            FeedArticle("https://x.example/$i", s.url, s.name, "記事 $i 折りたたむ太陽電池、ベランダの一枚で冷蔵庫がまる一日動いた", "朝の光が差し込む窓辺で、その試みは静かに始まった。", "https://x.example/$i", now - i * 60_000L, picture = FeedPicture(key))
        }
    }

    /** 片方のサイトだけアイコンがある（もう片方は調べ済みで、取れなかった）。 */
    private fun status(): Map<String, FeedSiteStatus> {
        val b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(0xFFE4572E.toInt()); drawCircle(64f, 64f, 34f, Paint().apply { color = Color.WHITE }) }
        app.cacheDir.resolve("feed").apply { mkdirs() }.resolve("icon").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val now = System.currentTimeMillis()
        return mapOf(sites[0].url to FeedSiteStatus(icon = "icon", iconAt = now), sites[1].url to FeedSiteStatus(iconAt = now))
    }

    private fun home(count: Int = 25, consent: Boolean = true, withSites: Boolean = true, layout: FeedLayout = FeedLayout.Magazine, glass: Boolean = false, then: (ScreenDriver, LauncherActivity) -> Unit) {
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1))), emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedEnabled = true, feedSites = if (withSites) sites else emptyList(), feedLayout = layout, translucency = glass))
            app.store.setFeedConsent(consent)
        }
        // 前の更新は「今」。開いても更新しないので、通信しない
        app.filesDir.resolve("feed.json").writeText(LauncherJson.encodeToString(FeedCache.serializer(), FeedCache(if (count > 0) articles(count) else emptyList(), status = status(), refreshedAt = System.currentTimeMillis())))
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
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 540f, 1200f, 0xFF2F4A3A.toInt(), 0xFFC98A4B.toInt(), Shader.TileMode.CLAMP) })
        for (i in 0 until 9) c.drawCircle(60f + i * 53f, 120f + i * 120f, 70f, Paint().apply { color = Color.HSVToColor(floatArrayOf(i * 40f, 0.6f, 0.9f)) })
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
        val card = s.at(0.4f, 0.45f)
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
        assertNotNull(s.find("ここまで読みました"))
        s.shot("f5_end")
        // 左へ払うとホームへ
        s.swipe(s.at(0.85f, 0.5f), s.at(0.15f, 0.5f)); s.pass(700)
        assertEquals(0f, a.originalFeed.progress, 0.001f)
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.save"]) fun swipeSavesAndTabsFilter() = home(layout = FeedLayout.List) { s, a ->
        s.openFeed(a)
        s.shot("f6_list")
        s.swipe(s.at(0.15f, 0.4f), s.at(0.6f, 0.4f)); s.pass(700)
        assertEquals(1, app.feed.cache.value!!.articles.count { it.saved })
        assertEquals("払っても面は閉じない", 1f, a.originalFeed.progress, 0.001f)
        assertNotNull(s.find("保存"))
        s.shot("f7_saved")
        s.tap("まちの電波"); s.pass(800)
        s.shot("f8_tab")
        s.tap("保存"); s.pass(800)
        assertEquals("保存のタブには 1 件だけ", 1, app.feed.cache.value!!.articles.count { it.saved })
        // 途中まで引いて戻すと、開いたまま
        s.swipe(s.at(0.9f, 0.7f), s.at(0.7f, 0.7f), steps = 30); s.pass(700)
        assertEquals(1f, a.originalFeed.progress, 0.001f)
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.invite"]) fun asksBeforeConnecting() = home(count = 0, consent = false, withSites = false) { s, a ->
        s.openFeed(a)
        s.shot("f9_invite")
        assertEquals(false, app.feed.consent.value)
        s.tap("接続を許可"); s.pass(900)
        assertEquals(true, app.feed.consent.value)
        // 続けて、その場でサイトを選ぶ
        s.shot("f10_pick")
        s.tap("GIGAZINE"); s.pass(400)
        assertNotNull(s.find("1 件ではじめる"))
        // 選んで始めるところは通信するので、ここまで
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.pull"]) fun halfWayAndCaught() = home { s, a ->
        s.swipe(s.at(0.2f, 0.6f), s.at(0.5f, 0.6f), steps = 30); s.pass(700)
        assertEquals("引き足りなければ戻る", 0f, a.originalFeed.progress, 0.001f)
        s.openFeed(a)
        assertTrue(a.originalFeed.ready)
    }

    /** タブは見出しの日付と同じく、上へ送ると消える（カードが沈む所に重ねない）。一番上へ戻ると、また押せる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.feed.glass"]) fun tabsLeaveWithTheList() = home(glass = true) { s, a ->
        s.openFeed(a)
        s.shot("j1_top")
        repeat(2) { s.flick(s.at(0.5f, 0.85f), s.at(0.5f, 0.4f)); s.pass(500); s.shot("j2_scroll$it") }
        assertNull("記事に重ねて残さない", s.find("まちの電波"))
        repeat(3) { s.flick(s.at(0.5f, 0.35f), s.at(0.5f, 0.85f)); s.pass(700) }
        s.touch(requireNotNull(s.find("まちの電波")).boundsInRoot.center, 40); s.pass(800)
        s.shot("j3_tab")
        val y = s.find("すべて")!!.boundsInRoot.center.y
        s.flick(Offset(s.decor.width * 0.5f, y), Offset(s.decor.width * 0.5f, y + 60f)); s.pass(600)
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

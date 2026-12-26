package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedCache
import jp.miyavi.android.kobitolauncher.core.feed.FeedPicture
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** カレンダーとフィードの後ろ（強くぼかした壁紙と、読むための薄い色。案 C）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SideLookScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private fun ScreenDriver.at(x: Float, y: Float) = Offset(decor.width * x, decor.height * y)
    private fun ScreenDriver.right() { swipe(at(0.15f, 0.62f), at(0.85f, 0.62f)); pass(1500) }

    private fun look(name: String, wallpaper: BundledWallpaper, fake: FakeCalendars = FakeCalendars().fill(), then: (ScreenDriver) -> Unit = {}) {
        ScreenDriver.paced()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(FakeCalendars.ZONE))
        app.calendarReader = { fake }
        app.calendarClock = { FakeCalendars.at(13, 12) }
        val site = FeedSite("https://a.example/feed", "あさの技術")
        val icons = List(4) { i -> AppItem(10L + i, AppKey("a$i", "a"), Cell(i, 5)) }
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1, icons)), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(
                calendarEnabled = true, feedEnabled = true, feedSites = listOf(site), translucency = true, glassKind = GlassKind.Blur,
            ))
            app.store.setFeedConsent(true)
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(wallpaper)))
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(wallpaper), WallpaperTarget.Home))
        }
        val now = System.currentTimeMillis()
        app.filesDir.resolve("feed.json").writeText(LauncherJson.encodeToString(FeedCache.serializer(), FeedCache(List(8) { FeedArticle("https://x.example/$it", site.url, site.name, "記事 $it 折りたたむ太陽電池が駅の屋根に広がる", "朝の光", "https://x.example/$it", now - it * 60_000L, picture = FeedPicture(null)) }, refreshedAt = now)))
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        s.right(); s.shot("side_${name}_calendar"); then(s)
        s.right(); s.shot("side_${name}_feed")
        c.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.side.sage"]) fun sage() = look("sage", BundledWallpaper.Sage)
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.side.glow"]) fun glow() = look("glow", BundledWallpaper.Glow)
    /** 予定が少ない日。長い空きでも、ピルは小さいまま（大きな面は「今」のカードだけ）。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.side.few"]) fun few() =
        look("few", BundledWallpaper.Sage, FakeCalendars().apply { add("歯医者", 9.0, 10.0, 1); add("体験レッスン", 12.5, 14.0, 1); add("森照岩MTG", 19.0, 20.0, 1) }) { s ->
            assertTrue(s.find("14:00〜19:00") != null)
            assertTrue(s.find("空き 5時間")!!.boundsInRoot.height < 80f)
        }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.side.night"]) fun night() = look("night", BundledWallpaper.Sage)
}

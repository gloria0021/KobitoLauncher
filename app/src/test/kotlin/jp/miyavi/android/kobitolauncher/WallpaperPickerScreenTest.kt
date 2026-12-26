package jp.miyavi.android.kobitolauncher

import android.app.WallpaperManager
import androidx.compose.ui.geometry.Offset
import androidx.core.view.WindowCompat
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ホームの長押しから壁紙を選ぶ（specs/006-first-run FR-006b〜e）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperPickerScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val manager get() = WallpaperManager.getInstance(app)
    private fun shown() = runBlocking { app.wallpaper.shown.first() }
    private fun ScreenDriver.at(x: Float, y: Float) = Offset(decor.width * x, decor.height * y)

    private fun home(then: (ScreenDriver, LauncherActivity) -> Unit) {
        ScreenDriver.paced()
        val icons = List(4) { i -> AppItem(10L + i, AppKey("a$i", "a"), Cell(i, 5)) }
        runBlocking { app.store.replaceAll(HomeLayout(pages = listOf(Page(1, icons)), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(translucency = true)) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(1500)
        then(s, c.get())
        c.pause().stop().destroy()
    }

    private fun ScreenDriver.open() { touch(at(0.5f, 0.3f), 700); tap("壁紙"); pass(700) }
    private fun ScreenDriver.choose(name: String) { touch(described(name)!!.boundsInRoot.center, 40); repeat(20) { if (shown() !is WallpaperState.Ready) pass(100) }; pass(1200) }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.trial"]) fun triesOnTheHomeAndGoesBack() = home { s, a ->
        s.open()
        s.shot("wp1_sheet")
        val before = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        s.choose("青と白")
        s.shot("wp2_blue")
        // 後ろのホームには出るが、端末の壁紙はまだ変わらない
        assertTrue(shown() is WallpaperState.Ready)
        assertEquals(before, manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM))
        // 上が白い壁紙では、時計や電池の印が黒くなる
        assertTrue(WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightStatusBars)
        s.tap("閉じる"); s.pass(800)
        assertFalse(shown() is WallpaperState.Ready)
        assertNull(s.find("写真から選ぶ"))
        assertFalse(WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightStatusBars)
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.set"]) fun setsOnlyWhenAsked() = home { s, _ ->
        s.open()
        s.choose("黒に光")
        s.shot("wp3_glow")
        val picture = (shown() as WallpaperState.Ready).bitmap
        runBlocking { assertTrue(app.wallpaper.commit(jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget.Home)) }
        // 見えていた絵をそのまま引き継ぐ（もう一度広がる演出を出さない）
        assertTrue((shown() as WallpaperState.Ready).bitmap === picture)
        assertTrue(app.filesDir.resolve("wallpaper/home.jpg").exists())
        assertEquals(manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM).toString(), app.filesDir.resolve("wallpaper/system-id").readText())
    }

    private companion object { const val SCREEN = "ja-w411dp-h914dp-night-420dpi" }
}

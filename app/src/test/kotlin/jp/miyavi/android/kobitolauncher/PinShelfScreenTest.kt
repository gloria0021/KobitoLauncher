package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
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

/** アプリ一覧のピン留めの棚の色（マスター選択 2026-12-27）。ライトは白、ダークは黒をうっすら重ねる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PinShelfScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication

    private val names = List(20) { "アプリ${'あ' + it}" }

    /** 7 個ピン留めした一覧で、2 段目の途中で終わる棚の右の縁の、すぐ内側とすぐ外側の明るさ。 */
    private fun look(name: String, then: (inside: Int, outside: Int) -> Unit) {
        ScreenDriver.paced()
        FakeApps.install(app, names)
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1, emptyList())), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(translucency = true, drawerPins = names.take(7).map { "${FakeApps.packageOf(it)}/${FakeApps.CLASS}" }))
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(BundledWallpaper.Sage)))
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Sage), WallpaperTarget.Home))
        }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        s.swipe(Offset(s.decor.width * 0.5f, s.decor.height * 0.7f), Offset(s.decor.width * 0.5f, s.decor.height * 0.2f)); s.pass(1500)
        s.shot("pins_$name")
        val y = s.find(names[6])!!.boundsInRoot.center.y.toInt()
        val b = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888)
        s.decor.draw(Canvas(b))
        fun light(x: Float) = Color.green(b.getPixel((b.width * x).toInt(), y))
        then(light(0.697f), light(0.716f))
        c.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.pins.light"]) fun lightensOnLight() =
        look("light") { inside, outside -> assertTrue("棚は白を重ねて明るい（$inside / $outside）", inside > outside + 5) }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.pins.night"]) fun darkensOnDark() =
        look("night") { inside, outside -> assertTrue("棚は黒を重ねて暗い（$inside / $outside）", inside < outside - 5) }
}

package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.ColorUtils
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** アプリ一覧の検索欄の窓と G が、上が明るく下が暗い壁紙でも沈まない（マスター指摘 2026-12-27）。G の形は使わず、輪の印で代える。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchBarScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication

    /** 窓と周り・印と窓の、明るさの比。 */
    private fun look(name: String, wallpaper: BundledWallpaper, opacity: Int = 15, then: (window: Double, mark: Double) -> Unit) {
        ScreenDriver.paced()
        FakeApps.install(app, List(12) { "アプリ${'あ' + it}" })
        val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(60, android.graphics.Color.WHITE); setSize(300, 300) }
        val google = "com.google.android.googlequicksearchbox"
        shadowOf(app.packageManager).apply {
            installPackage(android.content.pm.PackageInfo().apply { packageName = google; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = google } })
            setApplicationIcon(google, AdaptiveIconDrawable(ColorDrawable(android.graphics.Color.WHITE), ring, ring))
        }
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1, emptyList())), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(translucency = true, glassKind = GlassKind.Blur, blurKindOpacity = opacity, glassKindOpacity = opacity))
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(wallpaper)))
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(wallpaper), WallpaperTarget.Home))
        }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        s.swipe(Offset(s.decor.width * 0.5f, s.decor.height * 0.7f), Offset(s.decor.width * 0.5f, s.decor.height * 0.2f)); s.pass(1500)
        s.shot("search_$name")
        val b = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888)
        s.decor.draw(Canvas(b))
        val dp = s.decor.resources.displayMetrics.density
        val handle = s.described("ドラッグ ハンドル")!!.boundsInRoot
        // 持ち手の下に、高さ 56dp の検索欄がある
        val top = (handle.bottom.toInt()..b.height / 3).first { y -> s.fieldTop()?.let { y >= it } ?: true }
        val mid = top + (28 * dp).toInt()
        fun ratio(a: Int, z: Int) = ColorUtils.calculateContrast(a or (0xFF shl 24), z or (0xFF shl 24))
        val x = (b.width * 0.85f).toInt()
        val window = ratio(b.getPixel(x, mid), b.getPixel(x, top - (6 * dp).toInt()))
        val beside = b.getPixel((24 * dp).toInt(), mid)
        // 印の輪を横切り、窓といちばん差のある所
        val mark = ((33 * dp).toInt()..(56 * dp).toInt()).maxOf { ratio(b.getPixel(it, mid - (9 * dp).toInt()), beside) }
        then(window, mark)
        c.pause().stop().destroy()
    }

    /** 検索欄（入力の欄）の上端。 */
    private fun ScreenDriver.fieldTop(): Float? = editable()?.boundsInRoot?.top

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.search.light"]) fun lightKeepsTheMark() =
        look("light", BundledWallpaper.Sage) { _, mark -> assertTrue("印が見える（$mark）", mark >= 3.0) }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.search.night"]) fun nightKeepsTheWindowAndTheMark() =
        look("night", BundledWallpaper.Sage) { window, mark -> assertTrue("窓が見える（$window）", window >= 1.7); assertTrue("印が見える（$mark）", mark >= 3.0) }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.search.glow"]) fun nightOnABlackWallpaper() =
        look("night_glow", BundledWallpaper.Glow) { _, mark -> assertTrue("印が見える（$mark）", mark >= 3.0) }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.search.olive"]) fun nightOnOlive() =
        look("night_olive", BundledWallpaper.Olive) { _, mark -> assertTrue("印が見える（$mark）", mark >= 3.0) }
}

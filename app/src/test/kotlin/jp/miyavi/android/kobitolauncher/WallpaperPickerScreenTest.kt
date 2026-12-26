package jp.miyavi.android.kobitolauncher

import android.app.WallpaperManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.WindowCompat
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
        runBlocking { assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Glow), jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget.Home)) }
        // 見えていた絵をそのまま引き継ぐ（もう一度広がる演出を出さない）
        assertTrue((shown() as WallpaperState.Ready).bitmap === picture)
        assertTrue(app.filesDir.resolve("wallpaper/home.jpg").exists())
        assertEquals(manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM).toString(), app.filesDir.resolve("wallpaper/system-id").readText())
    }

    /** 読み込みを待たずに決めても、選んだ絵が設定される（前に試した絵や、何も設定されないままにならない）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.fast"]) fun setsWhatWasChosenLast() = home { s, _ ->
        val home = jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget.Home
        runBlocking {
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(BundledWallpaper.Olive)))
            val tried = (shown() as WallpaperState.Ready).bitmap
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Blue), home))
            assertFalse((shown() as WallpaperState.Ready).bitmap === tried)
            assertNull(app.wallpaper.trying)
            // 読めない写真は、成功したことにしない
            assertFalse(app.wallpaper.commit(WallpaperChoice.Photo(android.net.Uri.parse("content://none/1")), home))
        }
    }

    /** 設定している途中に別の絵を試したら、終わってからその絵が出る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.next"]) fun triesTheNextWhileSetting() = home { s, _ ->
        val blue = WallpaperChoice.Bundled(BundledWallpaper.Blue)
        var tried: Boolean? = null
        app.scope.launch { app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Olive), jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget.Home) }
        app.scope.launch { tried = app.wallpaper.preview(blue) }
        repeat(60) { if (tried == null) s.pass(100) }
        assertEquals(true, tried); assertEquals(blue, app.wallpaper.trying)
        assertTrue(app.filesDir.resolve("wallpaper/home.jpg").exists())
    }

    /** 新しい絵が広がる途中で閉じたら、元の絵だけが残る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.half"]) fun halfShownPictureGoesAway() = home { s, _ ->
        runBlocking { assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Olive), jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget.Home)) }
        s.pass(1500)
        s.open()
        s.startBlue()
        s.tapFast(s.find("閉じる")!!.boundsInRoot.center); s.pass(1500)
        s.shot("wp5_back")
        assertTrue("青い絵が残っていない: ${s.blueness()}", s.blueness() < 20)
    }

    /** 新しい絵が広がる途中でぼかしを変えても、前の絵から広がり直さない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.blur"]) fun blurDoesNotRestartTheReveal() = home { s, _ ->
        runBlocking { assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Olive), jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget.Home)) }
        s.pass(1500)
        s.open()
        s.startBlue()
        runBlocking { app.store.updateSettings { it.copy(wallpaperBlur = 3) } }
        var least = Int.MAX_VALUE
        repeat(50) { s.pass(16); least = minOf(least, s.blueness()) }
        assertTrue("青いまま広がり続ける: $least", least > 50)
    }

    /** 真ん中あたりの青み（青と白では大きく、オリーブでは無い）。 */
    private fun ScreenDriver.blueness(): Int {
        val b = android.graphics.Bitmap.createBitmap(decor.width, decor.height, android.graphics.Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(b))
        return b.getPixel(b.width / 2, (b.height * 0.42f).toInt()).let { android.graphics.Color.blue(it) - android.graphics.Color.red(it) }
    }

    /** 青と白を選び、真ん中が青くなり始めた所まで進める。 */
    private fun ScreenDriver.startBlue() {
        tapFast(described("青と白")!!.boundsInRoot.center)
        repeat(300) { if (blueness() > 60) return; pass(16) }
        throw AssertionError("広がり始めない")
    }

    /** 透過効果を変えて元に戻してから壁紙だけ決めても、試しの見た目が残らない。閉じかけをつかんでも、必ず閉じる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.wp.trace"]) fun leavesNoTrialBehind() = home { s, _ ->
        s.open()
        s.tap("ガラス"); s.pass(400); s.tap("ぼかし"); s.pass(400)
        s.choose("黒に光")
        s.tap("設定"); s.pass(400)
        // 場所を聞く画面は別の窓なので、そこの指で押す
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val inside = ScreenDriver(dialog.window!!)
        inside.tap("ホーム画面"); s.pass(2500)
        assertNull(s.find("写真から選ぶ"))
        runBlocking { app.store.updateSettings { it.copy(glassKind = jp.miyavi.android.kobitolauncher.core.model.GlassKind.Glass) } }
        s.pass(600)
        s.open()
        s.shot("wp4_reopen")
        // 今の保存（ガラス）が選ばれている
        assertTrue(s.selected("ガラス"))
        s.tapFast(s.find("閉じる")!!.boundsInRoot.center); s.pass(30)
        s.swipe(s.at(0.5f, 0.75f), s.at(0.5f, 0.7f)); s.pass(1500)
        assertNull(s.find("写真から選ぶ"))
    }

    private fun ScreenDriver.selected(text: String): Boolean = generateSequence(find(text)) { it.parent }.any { n ->
        n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState) == androidx.compose.ui.state.ToggleableState.On || n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Selected) == true
    }

    private companion object { const val SCREEN = "ja-w411dp-h914dp-night-420dpi" }
}

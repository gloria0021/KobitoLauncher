package jp.miyavi.android.kobitolauncher

import android.app.WallpaperManager
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.setup.SetupStep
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** はじめての起動の準備を、入れた直後から指で通す（specs/006-first-run）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val step get() = app.setup.step.value
    private fun settings() = runBlocking { app.store.settings.first() }
    private fun ScreenDriver.at(x: Float, y: Float) = Offset(decor.width * x, decor.height * y)
    private fun ScreenDriver.choose(name: String) { touch(described(name)!!.boundsInRoot.center, 40); pass(1500) }

    private fun fresh(then: (ScreenDriver, LauncherActivity) -> Unit) {
        ScreenDriver.paced()
        FakeApps.install(app, listOf("メール", "カメラ", "写真", "地図", "音楽", "時計", "電話", "メモ", "天気", "計算機", "買い物", "録音"))
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(1500)
        then(s, c.get())
        c.pause().stop().destroy()
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.all"]) fun goesThroughAllScreens() = fresh { s, _ ->
        assertEquals(SetupStep.Wallpaper, step)
        s.shot("s1_welcome")
        assertNotNull(s.find("ようこそ。"))
        val before = WallpaperManager.getInstance(app).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        s.choose("青と白")
        s.shot("s2_blue")
        // 壁紙を選んだら、ぼかしがオンになる（FR-005）
        assertTrue(settings().translucency)
        assertEquals(GlassKind.Blur, settings().glassKind)
        s.tap("次へ"); s.pass(600)
        assertEquals(SetupStep.Calendar, step)
        s.shot("s3_calendar0"); s.pass(1500); s.shot("s3_calendar1"); s.pass(1400); s.shot("s3_calendar2"); s.pass(1300); s.shot("s3_calendar3"); s.pass(1500); s.shot("s3_calendar4")
        // 端末の予定は読んでいない・許可も求めていない
        assertFalse(settings().calendarEnabled)
        s.tap("使わない"); s.pass(600)
        assertEquals(SetupStep.Feed, step)
        repeat(9) { s.shot("s4_feed$it"); s.pass(1250) }
        s.tap("接続を許可"); s.pass(900)
        assertTrue(runBlocking { app.store.feedConsent.first() })
        assertTrue(settings().feedEnabled && settings().feedSites.isNotEmpty())
        s.shot("s5_allowed")
        s.tap("次へ"); s.pass(500)
        assertEquals(SetupStep.Tips, step)
        repeat(9) { s.shot("s6_tips$it"); s.pass(750) }
        // まだ端末の壁紙は変わっていない（変わるのは、ホームに着くとき）
        assertEquals(before, WallpaperManager.getInstance(app).getWallpaperId(WallpaperManager.FLAG_SYSTEM))
        s.tap("スキップ"); s.shot("s7_growing"); s.pass(2500)
        assertNull(step)
        s.shot("s8_home")
        assertNull(s.find("便利な機能"))
        assertTrue(app.filesDir.resolve("wallpaper/home.jpg").exists())
    }

    private companion object { const val SCREEN = "ja-w411dp-h914dp-night-420dpi" }
}

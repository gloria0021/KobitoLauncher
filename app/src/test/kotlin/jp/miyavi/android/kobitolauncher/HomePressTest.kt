package jp.miyavi.android.kobitolauncher

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ホームにいるときのホーム（ジェスチャー・ボタン）が、アプリ一覧を閉じる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePressTest {
    private fun home(then: (ScreenDriver, ActivityController<LauncherActivity>) -> Unit) {
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        val pages = List(3) { i -> Page(i + 1L, listOf(AppItem(i + 1L, AppKey("p$i", "c$i"), Cell(1, 2)))) }
        runBlocking { app.store.replaceAll(HomeLayout(pages = pages, nextId = 9), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        then(s, c)
        c.pause().stop().destroy()
    }

    private fun ScreenDriver.at(x: Float, y: Float) = Offset(decor.width * x, decor.height * y)
    private fun ActivityController<LauncherActivity>.pressHome() { newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) }
    private fun ScreenDriver.openDrawer() { swipe(at(0.5f, 0.8f), at(0.5f, 0.1f)); pass(700); assertTrue("一覧が開いた", isDrawerOpen()) }
    private fun ScreenDriver.isDrawerOpen() = drawerTop() < decor.height * 0.3f
    /** アプリ一覧の持ち手の高さ（閉じている間は画面の下にいる）。 */
    private fun ScreenDriver.drawerTop() = described("ドラッグ ハンドル")?.boundsInRoot?.top ?: decor.height.toFloat()

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.plain"]) fun closesTheDrawer() = home { s, c ->
        repeat(2) {
            s.openDrawer()
            c.pressHome(); s.pass(800)
            assertFalse(s.isDrawerOpen())
        }
    }

    /** ページ送りの勢いが残っている間にホームを押すと、それ以後のホームが効かなくなっていた（マスター指摘 2026-12-23）。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.touched"]) fun stillClosesAfterHomeDuringAPageSwipe() = home { s, c ->
        val down = android.os.SystemClock.uptimeMillis()
        // 指を置いたままページを送っている途中でホーム
        s.drag(down, s.at(0.85f, 0.4f), s.at(0.3f, 0.4f)) { c.pressHome(); s.pass(100) }
        s.pass(900)
        s.openDrawer()
        c.pressHome(); s.pass(800)
        assertFalse("一覧が閉じる", s.isDrawerOpen())
    }
}

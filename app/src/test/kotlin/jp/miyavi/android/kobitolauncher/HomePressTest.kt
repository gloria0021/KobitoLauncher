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
import org.junit.Assert.assertEquals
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

    /** 払わずにゆっくり動かしても、6% で開く・閉じる（マスター指定 2026-12-27）。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.light"]) fun aLittleOpensAndClosesTheDrawer() = home { s, _ ->
        // これより遅いと、つかむ前に長押しになってホームのメニューが開く
        fun slowly(from: Offset, up: Float) { s.swipe(from, from - Offset(0f, s.decor.height * up), steps = 40); s.pass(900) }
        slowly(s.at(0.5f, 0.75f), 0.04f); assertFalse("引き足りなければ戻る", s.isDrawerOpen())
        slowly(s.at(0.5f, 0.75f), 0.1f); assertTrue("少し引けば開く", s.isDrawerOpen())
        val handle = s.described("ドラッグ ハンドル")!!.boundsInRoot.center
        slowly(handle, -0.04f); assertTrue("戻し足りなければ開いたまま", s.isDrawerOpen())
        slowly(handle, -0.1f); assertFalse("閉じるのも同じ軽さ", s.isDrawerOpen())
    }

    /** ページの中からも、ドックからも、払わずに少し動かせば次のページへ送る。足りなければ戻る（マスター指定 2026-12-27）。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.pages"]) fun aLittleTurnsThePage() {
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        val names = listOf("ひとつめ", "ふたつめ")
        FakeApps.install(app, names)
        val pages = names.mapIndexed { i, n -> Page(i + 1L, listOf(AppItem(i + 1L, AppKey(FakeApps.packageOf(n), FakeApps.CLASS), Cell(1, 2)))) }
        runBlocking { app.store.replaceAll(HomeLayout(pages = pages, nextId = 9), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        fun page() = names.indexOfFirst { n -> s.find(n)?.boundsInRoot?.center?.x?.let { it > 0f && it < s.decor.width } == true }
        for (y in listOf(0.6f, 0.93f)) {
            fun slowly(by: Float) { s.swipe(s.at(0.5f, y), s.at(0.5f + by, y), steps = 40); s.pass(1200) }
            slowly(-0.08f); assertEquals("足りなければ戻る（$y）", 0, page())
            slowly(-0.13f); assertEquals("少し動かせば次へ（$y）", 1, page())
            slowly(0.08f); assertEquals("足りなければ戻る（$y）", 1, page())
            slowly(0.13f); assertEquals("少し動かせば前へ（$y）", 0, page())
        }
        c.pause().stop().destroy()
    }

    /** 持ち手を素早く下へ払うと閉じる（速さを逆向きに測り、開き直していた）。少し引いて止めて離したら、開いたまま。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.handle"]) fun flickingTheHandleClosesTheDrawer() {
        ScreenDriver.paced()
        home { s, _ ->
            for ((by, steps) in listOf(0.3f to 5, 0.12f to 5, 0.3f to 12)) {
                s.openDrawer(); s.pass(600)
                val handle = s.described("ドラッグ ハンドル")!!.boundsInRoot.center
                s.dash(handle, handle + Offset(0f, s.decor.height * by), steps); s.pass(1200)
                assertFalse("閉じる（$by を $steps 回で）", s.isDrawerOpen())
            }
            s.openDrawer(); s.pass(600)
            val handle = s.described("ドラッグ ハンドル")!!.boundsInRoot.center
            s.drag(android.os.SystemClock.uptimeMillis(), handle, handle + Offset(0f, s.decor.height * 0.05f), steps = 3) { s.pass(200) }
            s.pass(1200)
            assertTrue("止めて離せば、開いたまま", s.isDrawerOpen())
        }
    }

    /** 少し素早く動かしても、止めてから離したら払ったことにしない（コードレビュー 2026-12-27）。ホームから上へ・ドックから横へ。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.rest"]) fun restingBeforeLiftingIsNotAFling() {
        ScreenDriver.paced()
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        FakeApps.install(app, listOf("ひとつめ"))
        val first = AppItem(1, AppKey(FakeApps.packageOf("ひとつめ"), FakeApps.CLASS), Cell(1, 2))
        runBlocking { app.store.replaceAll(HomeLayout(pages = listOf(Page(1, listOf(first)), Page(2, listOf(AppItem(2, AppKey("p2", "c2"), Cell(1, 2))))), nextId = 9), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        fun firstPage() = s.all("ひとつめ").any { it.boundsInRoot.center.x in 1f..s.decor.width - 1f && it.boundsInRoot.center.y in 1f..s.decor.height * 0.8f }
        fun rest(from: Offset, by: Offset, hold: Long) { s.drag(android.os.SystemClock.uptimeMillis(), from, from + by, steps = 4) { if (hold > 0) s.pass(hold) }; s.pass(1200) }
        // つかむまでの遊び（試験の画面では 42px）の後に、6% に届かない量
        val up = Offset(0f, -s.decor.height * 0.045f); val left = Offset(-s.decor.width * 0.08f, 0f)
        rest(s.at(0.5f, 0.75f), up, 200); assertFalse("止めて離せば、一覧は開かない", s.isDrawerOpen())
        rest(s.at(0.7f, 0.93f), left, 200); assertTrue("止めて離せば、ページは送らない", firstPage())
        rest(s.at(0.7f, 0.93f), left, 0); assertFalse("同じ量でも、払えば送る", firstPage())
        rest(s.at(0.5f, 0.75f), up, 0); assertTrue("同じ量でも、払えば開く", s.isDrawerOpen())
        c.pause().stop().destroy()
    }

    /** アプリ一覧が閉じきる前に横へ払っても、次のページへ（マスター指摘 2026-12-27）。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.home.leaving"]) fun turnsThePageWhileTheDrawerCloses() {
        ScreenDriver.paced()
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        FakeApps.install(app, listOf("ふたつめ"))
        val second = AppItem(2, AppKey(FakeApps.packageOf("ふたつめ"), FakeApps.CLASS), Cell(1, 2))
        runBlocking { app.store.replaceAll(HomeLayout(pages = listOf(Page(1, emptyList()), Page(2, listOf(second))), nextId = 9), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        s.openDrawer(); s.pass(600)
        val handle = s.described("ドラッグ ハンドル")!!.boundsInRoot.center
        s.dash(handle, handle + Offset(0f, s.decor.height * 0.3f)); s.pass(48)
        assertTrue("一覧はまだ閉じる途中（${s.drawerTop()}）", s.drawerTop() < s.decor.height)
        s.dash(s.at(0.7f, 0.85f), s.at(0.3f, 0.85f)); s.pass(1500)
        assertFalse("一覧は閉じた", s.isDrawerOpen())
        s.shot("leaving_page")
        assertTrue("2 ページ目のアプリが見える", s.all("ふたつめ").any { it.boundsInRoot.center.x in 1f..s.decor.width - 1f && it.boundsInRoot.center.y in 1f..s.decor.height * 0.8f })
        c.pause().stop().destroy()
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

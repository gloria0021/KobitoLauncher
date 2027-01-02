package jp.miyavi.android.kobitolauncher

import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.feature.split.SplitPickerActivity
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 長押しのメニューの開き方（バブル・画面分割。ホームとアプリ一覧で同じ）と、もう 1 つのアプリを選ぶ画面（マスター指定 2027-01-02）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ja-w411dp-h914dp-420dpi")
class WindowMenuScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val names = List(12) { "アプリ${'あ' + it}" }

    private fun home(): HomeLayout = HomeLayout(pages = listOf(Page(1, listOf(AppItem(1, AppKey(FakeApps.packageOf(names[0]), FakeApps.CLASS), Cell(1, 2))))), nextId = 5)
    private fun stored(): HomeLayout = runBlocking { app.store.layout.first() }

    /** 画面が隠れたら、その隣に選ぶ画面を頼む。 */
    private fun assertPickerAsked(c: org.robolectric.android.controller.ActivityController<LauncherActivity>, s: ScreenDriver) {
        c.pause(); s.pass(1200)
        val sent = generateSequence { shadowOf(app).nextStartedActivity }.toList()
        val picker = sent.lastOrNull { it.component?.className == SplitPickerActivity::class.java.name }
        assertNotNull("選ぶ画面を開く（$sent）", picker)
        assertTrue(picker!!.flags and Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT != 0)
    }

    @Test @Config(instrumentedPackages = ["kobito.window.home"]) fun homeMenuOpensBeside() {
        ScreenDriver.paced()
        FakeApps.install(app, names)
        runBlocking { app.store.replaceAll(home(), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        val before = stored().pages
        val icon = Offset(s.decor.width * 0.375f, s.decor.height * 0.375f)
        // 持ち上げたときの置き場は「ホームから削除」だけ
        val down = SystemClock.uptimeMillis()
        s.press(down, icon); s.pass(800)
        s.moveTo(down, icon + Offset(0f, 120f)); s.pass(900)
        assertNotNull(s.described("ホームから削除"))
        assertNull(s.described("画面分割"))
        s.moveTo(down, icon); s.pass(300); s.lift(down, icon); s.pass(900)
        s.touch(icon, 800); s.pass(600)
        s.shot("menu_home")
        val bubble = s.find("バブル")!!.boundsInRoot
        val split = s.find("画面分割")!!.boundsInRoot
        assertTrue("バブルの右に画面分割", split.left > bubble.right && kotlin.math.abs(split.center.y - bubble.center.y) < 2f)
        assertNotNull(s.find("削除"))
        s.tap("画面分割")
        assertEquals("ホームの配置は変わらない", before, stored().pages)
        assertPickerAsked(c, s)
        c.stop().destroy()
    }

    /** アプリ一覧でも、離せば同じメニュー、動かせばドラッグ。 */
    @Test @Config(instrumentedPackages = ["kobito.window.drawer"]) fun drawerShowsTheSameMenuUntilMoved() {
        ScreenDriver.paced()
        FakeApps.install(app, names)
        runBlocking { app.store.replaceAll(HomeLayout(pages = listOf(Page(1, emptyList())), nextId = 5), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        fun openDrawer() { s.swipe(Offset(s.decor.width * 0.5f, s.decor.height * 0.7f), Offset(s.decor.width * 0.5f, s.decor.height * 0.2f)); s.pass(1500) }
        openDrawer()
        fun icon(name: String) = s.find(name)!!.boundsInRoot.center - Offset(0f, 60f)
        // 動かすとメニューが閉じて、今までどおりの 1 段の置き場
        var at = icon(names[9])
        val down = SystemClock.uptimeMillis()
        s.press(down, at); s.pass(900)
        assertNotNull("置いたままでもメニューが出る", s.find("バブル"))
        s.moveTo(down, at + Offset(0f, 200f)); s.pass(1200)
        s.shot("menu_drawer_drag")
        assertNull("動かしたら閉じる", s.find("バブル"))
        val cancel = s.described("キャンセル")!!.boundsInRoot.center
        assertNotNull(s.described("ピン留め"))
        assertNull("アプリ設定はメニューだけ", s.described("アプリ設定"))
        s.moveTo(down, cancel); s.pass(300); s.lift(down, cancel); s.pass(900)
        assertTrue(stored().pages.all { it.items.isEmpty() })
        // 動かさずに離すとメニューが残る。「削除」は無い
        openDrawer()
        at = icon(names[9])
        s.touch(at, 800); s.pass(600)
        s.shot("menu_drawer")
        assertNotNull(s.find("アプリ設定"))
        assertNull(s.find("削除"))
        // 外を押すとメニューだけ閉じて、一覧は開いたまま
        s.touch(Offset(s.decor.width * 0.5f, s.decor.height * 0.9f), 40); s.pass(600)
        assertNull(s.find("バブル"))
        assertNotNull(s.find(names[9]))
        s.touch(at, 800); s.pass(600)
        s.tap("画面分割")
        assertPickerAsked(c, s)
        c.stop().destroy()
    }

    @Test @Config(instrumentedPackages = ["kobito.window.picker"]) fun pickerOpensTheChosenAppOnItsSide() {
        FakeApps.install(app, names)
        runBlocking { app.store.replaceAll(home(), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val partner = ComponentName(FakeApps.packageOf(names[0]), FakeApps.CLASS)
        val from = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val c = Robolectric.buildActivity(SplitPickerActivity::class.java, SplitPickerActivity.beside(from.get(), partner))
        shadowOf(c.get()).setInMultiWindowMode(true)
        c.setup()
        val s = ScreenDriver(c.get())
        s.pass(1500)
        s.shot("window_picker")
        assertNotNull(s.find("もう 1 つのアプリを選ぶ"))
        assertNull("もう並んでいるアプリは出さない", s.find(names[0]))
        s.tap(names[2])
        // ホームから「隣に開く」と頼む（この画面から普通に開くと、開いたままのアプリは全画面で前に出て分割が解ける）
        val sent = shadowOf(from.get()).nextStartedActivity
        assertEquals(FakeApps.packageOf(names[2]), sent.component?.packageName)
        assertTrue(sent.flags and Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT != 0)
        assertEquals("前から開いていれば、その続き", 0, sent.flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        c.pause().stop()
        assertTrue(c.get().isFinishing)
        c.destroy()
    }

    @Test @Config(instrumentedPackages = ["kobito.window.refused"]) fun triesOnceMoreThenSaysSo() {
        FakeApps.install(app, names)
        runBlocking { app.store.replaceAll(home(), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val partner = ComponentName(FakeApps.packageOf(names[0]), FakeApps.CLASS)
        val c = Robolectric.buildActivity(SplitPickerActivity::class.java, SplitPickerActivity.beside(Robolectric.buildActivity(ComponentActivity::class.java).setup().get(), partner)).setup()
        val s = ScreenDriver(c.get())
        s.pass(1200)
        val again = shadowOf(c.get()).nextStartedActivity
        assertEquals(partner, again.component)
        assertTrue(again.flags and Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT != 0)
        s.pass(1800)
        assertTrue(c.get().isFinishing)
        assertEquals("このアプリは画面分割に対応していません", org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
        c.pause().stop().destroy()
    }
}

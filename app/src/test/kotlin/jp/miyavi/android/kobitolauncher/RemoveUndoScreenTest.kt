package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ホームの画面で、長押しのメニューの「削除」→「元に戻す」を実際に押す（マスター指定 2026-12-23）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ja-w411dp-h914dp-420dpi")
class RemoveUndoScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val before = HomeLayout(pages = listOf(Page(1, listOf(AppItem(1, AppKey("a", "a"), Cell(1, 2)), AppItem(2, AppKey("b", "b"), Cell(2, 2))))), nextId = 5)

    private fun stored(): HomeLayout = runBlocking { app.store.layout.first() }

    @Test @Config(instrumentedPackages = ["kobito.screen.removeFromMenuThenUndo"]) fun removeFromMenuThenUndo() {
        runBlocking { app.store.replaceAll(before, emptySet(), LauncherSettings.FRESH_INSTALL) }
        val controller = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val screen = ScreenDriver(controller.get())
        screen.pass(2500)
        // 4 列 6 行の (1, 2) のあたり
        val icon = Offset(screen.decor.width * 0.375f, screen.decor.height * 0.375f)
        screen.touch(icon, 800)
        screen.shot("1_menu")
        screen.tap("削除")
        screen.pass(300)
        screen.shot("2_removed")
        assertEquals(listOf(2L), stored().pages[0].items.map { it.id })
        screen.tap("元に戻す")
        screen.pass(600)
        assertEquals(before.pages, stored().pages)
        // 押さずに待つと、お知らせは消えて外れたまま
        screen.touch(icon, 800)
        screen.tap("削除")
        screen.pass(8000)
        assertNull(screen.find("元に戻す"))
        assertEquals(listOf(2L), stored().pages[0].items.map { it.id })
        controller.pause().stop().destroy()
    }
}

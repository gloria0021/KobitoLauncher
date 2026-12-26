package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperTarget
import jp.miyavi.android.kobitolauncher.feature.home.WidgetStack
import jp.miyavi.android.kobitolauncher.feature.home.WidgetStacks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ページをまたいで物を動かすとき（マスター指摘 2026-12-26）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageMoveScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication

    /** スタックを別の画面へ移して部品が作り直されても、見せていたウィジェットのまま。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.move.stack"]) fun stackKeepsItsFrontOnAnotherPage() {
        ScreenDriver.paced()
        fun widget(id: Long) = WidgetItem(id, id.toInt() + 100, "p$id/C", Cell(0, 0), Span(2, 2))
        val stack = WidgetItem.stackOf(listOf(widget(1), widget(2), widget(3)), widget(1))!!
        val ids = stack.members.map { it.id }
        var page by mutableIntStateOf(0)
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        c.get().setContent {
            key(page) { Box(Modifier.size(300.dp)) { WidgetStack(stack, 300.dp, 300.dp, translucent = false, opacityPercent = 100, fontName = null, onLongPress = { _, _, _ -> }, onTap = {}) } }
        }
        val s = ScreenDriver(c.get())
        s.pass(500)
        assertEquals(0, WidgetStacks.frontOf(ids))
        s.flick(Offset(300f, 600f), Offset(300f, 200f)); s.pass(1200)
        assertEquals("次のウィジェットへ", 1, WidgetStacks.frontOf(ids))
        page = 1
        s.pass(800)
        assertEquals("移した先でも同じ", 1, WidgetStacks.frontOf(ids))
        // 配置を丸ごと置き換えたら、別のウィジェットの ID なので忘れる
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings()) }
        assertEquals(null, WidgetStacks.frontOf(ids))
        c.pause().stop().destroy()
    }

    /** 2 ページ目で物を持ち上げても、壁紙は動かない（ドラッグの間だけ、空のページが 1 枚増える）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.move.wall"]) fun liftingOnTheSecondPageKeepsTheWallpaper() {
        ScreenDriver.paced()
        fun icon(id: Long) = AppItem(id, AppKey("a$id", "a"), Cell(1, 1))
        runBlocking {
            // 壁紙のぼかしがあるときは、自分で描いた壁紙が見える（試験では端末の壁紙は描かれない）
            app.store.replaceAll(HomeLayout(pages = listOf(Page(1, listOf(icon(10))), Page(2, listOf(icon(11)))), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(wallpaperBlur = 1))
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(BundledWallpaper.Sage)))
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Sage), WallpaperTarget.Home))
        }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        fun at(x: Float, y: Float) = Offset(s.decor.width * x, s.decor.height * y)
        // 物の無い高さの、横 1 列の色
        fun row(): List<Int> {
            val b = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888)
            s.decor.draw(Canvas(b))
            return (0 until b.width step 8).map { Color.green(b.getPixel(it, (b.height * 0.6f).toInt())) }
        }
        val first = row()
        s.swipe(at(0.85f, 0.6f), at(0.15f, 0.6f)); s.pass(1500)
        val before = row()
        fun apart(a: List<Int>, b: List<Int>) = a.indices.maxOf { kotlin.math.abs(a[it] - b[it]) }
        assertTrue("ページ送りでは動く", apart(first, before) > 12)
        val down = SystemClock.uptimeMillis()
        val icon = at(0.38f, 0.26f)
        s.press(down, icon); s.pass(900)
        for (i in 1..10) { s.moveTo(down, icon + Offset(0f, i * 12f)); s.pass(16) }
        s.pass(600)
        s.shot("move_lifted")
        assertTrue("持ち上がっている", s.find("ホームから削除") != null || s.described("ホームから削除") != null)
        val lifted = row()
        s.lift(down, icon + Offset(0f, 120f)); s.pass(1500)
        assertTrue("持ち上げている間も同じ場所: ${apart(before, lifted)}", apart(before, lifted) <= 4)
        assertTrue("離した後も同じ場所: ${apart(before, row())}", apart(before, row()) <= 4)
        c.pause().stop().destroy()
    }

    /** 最後のページが消えても、残ったページの壁紙は動かない（少なくても 4 ページあるとみなす）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.move.fewer"]) fun losingAPageKeepsTheWallpaper() {
        ScreenDriver.paced()
        fun page(id: Long) = Page(id, listOf(AppItem(10 + id, AppKey("a$id", "a"), Cell(1, 1))))
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = listOf(page(1), page(2), page(3)), nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(wallpaperBlur = 1))
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(BundledWallpaper.Sage)))
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Sage), WallpaperTarget.Home))
        }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        s.swipe(Offset(s.decor.width * 0.85f, s.decor.height * 0.6f), Offset(s.decor.width * 0.15f, s.decor.height * 0.6f)); s.pass(1500)
        fun row(): List<Int> {
            val b = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888)
            s.decor.draw(Canvas(b))
            return (0 until b.width step 8).map { Color.green(b.getPixel(it, (b.height * 0.6f).toInt())) }
        }
        val before = row()
        runBlocking { app.store.updateLayout { it.copy(pages = it.pages.take(2)) } }
        s.pass(1500)
        val after = row()
        assertTrue(before.indices.maxOf { kotlin.math.abs(before[it] - after[it]) } <= 4)
        c.pause().stop().destroy()
    }

    /** 5 ページ目を見ているときに消えても、壁紙は途中で飛ばない（4 ページ目へ詰まるだけ）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.move.fifth"]) fun losingTheFifthPageNeverJumps() {
        ScreenDriver.paced()
        fun page(id: Long) = Page(id, listOf(AppItem(10 + id, AppKey("a$id", "a"), Cell(1, 1))))
        runBlocking {
            app.store.replaceAll(HomeLayout(pages = List(5) { page(it + 1L) }, nextId = 40), emptySet(), LauncherSettings.FRESH_INSTALL.copy(wallpaperBlur = 1))
            assertTrue(app.wallpaper.preview(WallpaperChoice.Bundled(BundledWallpaper.Sage)))
            assertTrue(app.wallpaper.commit(WallpaperChoice.Bundled(BundledWallpaper.Sage), WallpaperTarget.Home))
        }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        repeat(4) { s.swipe(Offset(s.decor.width * 0.85f, s.decor.height * 0.6f), Offset(s.decor.width * 0.15f, s.decor.height * 0.6f)); s.pass(1200) }
        fun row(): List<Int> {
            val b = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888)
            s.decor.draw(Canvas(b))
            return (0 until b.width step 8).map { Color.green(b.getPixel(it, (b.height * 0.6f).toInt())) }
        }
        val before = row()
        runBlocking { app.store.updateLayout { it.copy(pages = it.pages.take(4)) } }
        var worst = 0
        repeat(40) { s.pass(16); val now = row(); worst = maxOf(worst, before.indices.maxOf { kotlin.math.abs(before[it] - now[it]) }) }
        assertTrue("途中でも動かない: $worst", worst <= 4)
        c.pause().stop().destroy()
    }

    private companion object { const val SCREEN = "ja-w411dp-h914dp-420dpi" }
}

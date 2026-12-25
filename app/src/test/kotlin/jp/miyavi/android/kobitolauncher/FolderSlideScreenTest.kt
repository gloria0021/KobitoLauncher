package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 小のフォルダの長押し（なぞって開く・やめる・運ぶ）と、開いたフォルダのフォルダ設定。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FolderSlideScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val money = listOf("みなと銀行", "カード", "家計簿", "バーコード決済")
    private val many = List(12) { "アプリ ${it + 1}" }
    private var ids = 100L

    private fun leaf(name: String) = AppItem(ids++, AppKey(FakeApps.packageOf(name), FakeApps.CLASS), Cell(0, 0))
    private fun folder(id: Long, name: String, apps: List<String>, cell: Cell, large: Boolean = false) = FolderItem(id, name, apps.map(::leaf), cell, large = large)

    private fun home(glass: Boolean = false, locked: Boolean = false, shape: IconShape = IconShape.Circle, many12: Cell = Cell(2, 4), then: ScreenDriver.() -> Unit) {
        ScreenDriver.paced()
        FakeApps.install(app, money + many + "メール")
        val items = listOf(folder(1, "おかね", money, Cell(0, 2)), leaf("メール").copy(cell = Cell(1, 2)), folder(3, "ぜんぶ", many, many12), folder(4, "大きい", money, Cell(2, 0), large = true))
        val dock = listOf(null, null, null, folder(5, "ドック", many.take(5), Cell(3, 0)))
        if (glass) {
            val dir = app.filesDir.resolve("wallpaper").apply { mkdirs() }
            val b = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
            Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 540f, 1200f, intArrayOf(0xFFE7A98D.toInt(), 0xFF6B3A3F.toInt(), 0xFF2B2238.toInt()), null, Shader.TileMode.CLAMP) })
            dir.resolve("home.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            dir.resolve("system-id").writeText(android.app.WallpaperManager.getInstance(app).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM).toString())
        }
        runBlocking { app.store.replaceAll(HomeLayout(pages = listOf(Page(1, items)), dock = dock, nextId = 500), emptySet(), LauncherSettings.FRESH_INSTALL.copy(translucency = glass, layoutLocked = locked, iconShape = shape)) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        ScreenDriver(c.get()).run { pass(2500); then() }
        c.pause().stop().destroy()
    }

    private fun stored(): HomeLayout = runBlocking { app.store.layout.first() }
    /** 4 列 6 行の格子の、[x] 列 [y] 行目。 */
    private fun ScreenDriver.cell(x: Int, y: Int) = described(when (x to y) { 0 to 2 -> "おかね"; 2 to 4 -> "ぜんぶ"; else -> "メール" })!!.boundsInRoot.center
    /** 広がっている列の中のアイコン。 */
    private fun ScreenDriver.icon(folder: String, name: String) = inPane(folder, name)
    private fun ScreenDriver.biggest(folder: String, names: List<String>) = names.filter { icon(folder, it) != null }.maxBy { icon(folder, it)!!.boundsInRoot.width }
    private fun ScreenDriver.menuOpen() = find("名前を変更") != null
    private var down = 0L
    private fun ScreenDriver.hold(at: Offset, ms: Long = 1100) { down = SystemClock.uptimeMillis(); press(down, at); pass(ms) }
    private fun ScreenDriver.slide(from: Offset, to: Offset, steps: Int = 12) { for (i in 1..steps) { moveTo(down, from + (to - from) * (i / steps.toFloat())); pass(16) } }

    /** 指を置いた所からの、dp での動き。 */
    private fun ScreenDriver.dp(x: Float, y: Float) = Offset(x, y) * decor.resources.displayMetrics.density

    private companion object { const val SCREEN = "ja-w411dp-h914dp-420dpi" }

    /** 長押しでメニューではなく列が出て、小さく動かした向きのアプリへ替わる。離すと開き、フォルダは元へ戻る。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.pick"]) fun slidesAndOpens() = home {
        shot("s1_home")
        val at = cell(0, 2)
        hold(at, 560); shot("s2_opening"); pass(500); shot("s3_open")
        assertTrue("メニューは出ない", !menuOpen())
        money.forEach { assertNotNull(it, icon("おかね", it)) }
        val right = at + dp(16f, 18f)
        slide(at, right); pass(400); shot("s4_pick")
        // 右下へ動かせば右下。選んだものが、いちばん大きい
        val big = biggest("おかね", money)
        assertEquals("バーコード決済", big)
        assertTrue("指に隠れない", icon("おかね", big)!!.boundsInRoot.bottom < at.y - 60f)
        val up = at + dp(-16f, -18f)
        slide(right, up); pass(400); assertEquals("左上へ動かせば左上", "みなと銀行", biggest("おかね", money))
        // 格子の外まで外すと、やめる
        val away = at + dp(0f, 100f)
        slide(up, away); pass(300); shot("s5_cancel")
        lift(down, away); pass(900); shot("s6_back")
        assertNull("列は片付く", icon("おかね", "カード"))
        assertNotNull(described("おかね"))
        // もう一度なぞって離すと、開く
        hold(at); slide(at, right); lift(down, right); pass(120); shot("s7_launch"); pass(1500)
        assertNull("開いた後、列は残らない", icon("おかね", "カード"))
    }

    /** 一瞬止めれば中のアプリが広がり、軽く押せばフォルダが開き、すぐ動かせばどちらにもならない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.quick"]) fun spreadsSoonerThanALongPress() = home {
        val at = cell(0, 2)
        hold(at, 240); assertNotNull("0.15 秒で広がる", icon("おかね", "カード"))
        slide(at, at + dp(0f, 110f)); lift(down, at + dp(0f, 110f)); pass(1500); assertNull(icon("おかね", "カード"))
        touch(at, 90); pass(900); assertNotNull("軽く押せば開く", described("フォルダを編集"))
        touch(Offset(decor.width * 0.5f, decor.height * 0.95f), 40); pass(1200); assertNull(described("フォルダを編集"))
        // 触ってすぐ上へ: アプリ一覧のスワイプのまま
        down = SystemClock.uptimeMillis(); press(down, at); slide(at, at - dp(0f, 60f), steps = 6); pass(400)
        assertNull("スワイプの途中で広がらない", icon("おかね", "カード"))
        lift(down, at - dp(0f, 60f))
    }

    /** なぞらずに離すと列が残り、外を押すと閉じる。待っても閉じる。たくさん入っていても、端まで届く。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.stay"]) fun staysOpenForATap() = home {
        val at = cell(2, 4)
        hold(at); lift(down, at); pass(500); shot("y1_stay")
        assertNotNull(icon("ぜんぶ", "アプリ 6"))
        touch(Offset(decor.width * 0.5f, decor.height * 0.2f), 40); pass(600)
        assertTrue("外を押すと閉じる", many.none { icon("ぜんぶ", it) != null })
        hold(at); lift(down, at); pass(4200)
        assertTrue("待つと閉じる", many.none { icon("ぜんぶ", it) != null })
        hold(at)
        val first = at + dp(-39f, -28f)
        slide(at, first); pass(500); shot("y3_first")
        assertEquals("アプリ 1", biggest("ぜんぶ", many))
        val last = at + dp(39f, 28f)
        slide(first, last); pass(500); shot("y2_last")
        assertEquals("アプリ 12", biggest("ぜんぶ", many))
        slide(last, at + dp(39f, 110f)); lift(down, at + dp(39f, 110f)); pass(900)
        // 残っている列の中を押すと、その場で選んで開く
        hold(at); lift(down, at); pass(500)
        touch(icon("ぜんぶ", "アプリ 6")!!.boundsInRoot.center, 40); pass(1500)
        assertTrue("開いて片付く", many.none { icon("ぜんぶ", it) != null })
    }

    /** 列から大きく引き出すと、フォルダとして運べる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.carry"]) fun pullsOutToMove() = home {
        val at = cell(0, 2)
        val to = Offset(at.x, cell(2, 4).y)
        hold(at); slide(at, to, steps = 20); shot("m1_lifted"); pass(700); shot("m2_carry")
        lift(down, to); pass(1200); shot("m3_dropped")
        assertEquals(Cell(0, 4), stored().pages[0].items.first { it.id == 1L }.cell)
        assertEquals(4, (stored().pages[0].items.first { it.id == 1L } as FolderItem).contents.size)
    }

    /** ロック中は持ち上がらない。大のフォルダの長押しは、今までのメニュー。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.locked"]) fun lockedStaysPut() = home(locked = true) {
        val at = cell(0, 2)
        hold(at); slide(at, at + Offset(0f, 500f), steps = 20); pass(400); lift(down, at + Offset(0f, 500f)); pass(1000)
        assertEquals(Cell(0, 2), stored().pages[0].items.first { it.id == 1L }.cell)
        assertNull(icon("おかね", "カード"))
        val big = find("大きい")!!.boundsInRoot.center
        touch(big, 900); shot("k1_large_menu")
        assertTrue("大は今のまま", menuOpen())
    }

    /** ドックでも、透過効果でも。 */
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.slide.glass"]) fun dockOnGlass() = home(glass = true) {
        shot("d0_home")
        val at = described("ドック")?.boundsInRoot?.center ?: Offset(decor.width * 0.86f, decor.height * 0.84f)
        val pick = at + dp(-26f, -14f)
        hold(at, 1500); slide(at, pick); pass(500); shot("d1_dock")
        assertTrue(many.take(5).all { icon("ドック", it) != null })
        slide(pick, Offset(decor.width * 0.3f, decor.height * 0.62f), steps = 24); pass(900); shot("d2_carry")
        lift(down, Offset(decor.width * 0.3f, decor.height * 0.62f)); pass(1200); shot("d3_dropped")
        assertNull("ホームへ移った", stored().dock.getOrNull(3))
    }

    /** ライトで暗めの壁紙でも、広がった面は開いたフォルダと同じ透け方・同じ文字の明暗になる（白く濃い面にならない）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.lightglass"]) fun looksLikeTheOpenFolder() = home(glass = true) {
        val at = cell(2, 4)
        hold(at, 60 + 560); shot("g0_opening"); pass(900); shot("g1_slide")
        slide(at, at + dp(-39f, -28f)); pass(500); shot("g2_pick")
        lift(down, at + dp(-39f, -28f)); pass(1800)
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.lightopen"]) fun theOpenFolderOnGlass() = home(glass = true) {
        touch(cell(2, 4), 40); pass(1500); shot("g3_open")
    }

    /** 開いたフォルダの編集ボタンから、名前と大きさを変える。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.settings"]) fun editsFromTheOpenFolder() = home {
        val at = cell(0, 2)
        touch(at, 40); pass(700); shot("e1_open")
        touch(described("フォルダを編集")!!.boundsInRoot.center, 40); pass(700); shot("e2_settings")
        assertNotNull(find("フォルダ設定")); assertNotNull(find("サイズ"))
        touch(described("決定")!!.boundsInRoot.center, 40); pass(700)
        assertNull("戻ると中のアプリ", find("サイズ"))
        touch(described("フォルダを編集")!!.boundsInRoot.center, 40); pass(700)
        // 隣にアプリがあって広げられない: 知らせるだけで、フォルダ設定のまま
        tap("大"); pass(700); shot("e3_no_space")
        assertNotNull(find("スペースがありません")); assertNotNull(find("フォルダ設定"))
        touch(Offset(decor.width * 0.5f, decor.height * 0.92f), 40); pass(900)
        touch(cell(2, 4), 40); pass(700)
        touch(described("フォルダを編集")!!.boundsInRoot.center, 40); pass(700)
        tap("大"); pass(1800); shot("e4_large")
        assertTrue((stored().pages[0].items.first { it.id == 3L } as FolderItem).large)
        assertNull(find("フォルダ設定"))
    }

    /** スクエアのアイコンなら、ふくらみも角丸の四角。端のアプリでも形が崩れない。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.square"]) fun swellsInTheIconShape() = home(shape = IconShape.Square) {
        val at = cell(2, 4)
        val right = at + dp(39f, -28f); val first = at + dp(-39f, -28f); val away = at + dp(0f, 110f)
        hold(at); slide(at, right); pass(500); shot("q1_square")
        slide(right, first); pass(500); shot("q2_square_first")
        slide(first, away); lift(down, away); pass(900)
    }

    /** 上に場所が無い一番上の段でも、選んだものが画面の中に見えて、全部に届く。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.slide.top"]) fun worksInTheTopRow() = home(many12 = Cell(0, 0)) {
        val at = described("ぜんぶ")!!.boundsInRoot.center
        hold(at); shot("u1_top")
        val last = at + dp(39f, 40f); val away = at + dp(39f, 130f)
        slide(at, at + dp(-10f, -20f)); pass(500); shot("u2_top_pick")
        slide(at + dp(-10f, -20f), last); pass(600); shot("u3_top_last")
        assertEquals("アプリ 12", biggest("ぜんぶ", many))
        assertTrue(icon("ぜんぶ", "アプリ 12")!!.boundsInRoot.let { it.top > 0f && it.bottom < decor.height })
        slide(last, away); lift(down, away); pass(900)
    }
}

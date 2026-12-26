package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_TONE_LIGHT
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderBackShape
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.atTone
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ホームのフォルダの色（透過効果がオフなら、テーマの色の明度を下げたベタ塗り）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FolderColorTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication

    private fun show(name: String, glass: Boolean): Bitmap {
        fun apps(from: Int, n: Int) = List(n) { AppItem(100L + from + it, AppKey("p${from + it}", "a"), Cell(0, 0)) }
        val items = listOf(
            FolderItem(1, "Messages", apps(0, 4), Cell(0, 1)), AppItem(2, AppKey("x", "a"), Cell(1, 1)),
            FolderItem(3, "Work", apps(10, 7), Cell(2, 1), large = true),
        )
        val wallpaper = app.filesDir.resolve("wallpaper").apply { mkdirs() }
        val b = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
        Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1200f, intArrayOf(0xFF8E8A5E.toInt(), 0xFF2A2C14.toInt(), 0xFF7A743C.toInt()), null, Shader.TileMode.CLAMP) })
        wallpaper.resolve("home.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        wallpaper.resolve("system-id").writeText(android.app.WallpaperManager.getInstance(app).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM).toString())
        runBlocking { app.store.replaceAll(HomeLayout(pages = listOf(Page(1, items)), nextId = 300), emptySet(), LauncherSettings.FRESH_INSTALL.copy(translucency = glass)) }
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(2500)
        s.shot("folder_$name")
        val out = Bitmap.createBitmap(s.decor.width, s.decor.height, Bitmap.Config.ARGB_8888)
        s.decor.draw(Canvas(out))
        c.pause().stop().destroy()
        return out
    }

    /** 画面にいちばん多く塗られている、[target] に近い色の画素の数。 */
    private fun count(b: Bitmap, target: Int): Int {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return px.count { Color.red(it) == Color.red(target) && Color.green(it) == Color.green(target) && Color.blue(it) == Color.blue(target) }
    }

    /** 後ろの板の左の縁は、前の板の丸い角が左の辺に着く所まで途切れない。前の板の下からは覗かない。 */
    @Test fun shoulderReachesTheFrontPlate() {
        val d = androidx.compose.ui.unit.Density(2f)
        val shape = with(FolderDimens) { FolderBackShape(shoulderWidth, rampWidth, stepHeight, corner) }
        val path = (shape.createOutline(androidx.compose.ui.geometry.Size(400f, 460f), androidx.compose.ui.unit.LayoutDirection.Ltr, d) as androidx.compose.ui.graphics.Outline.Generic).path
        val b = Bitmap.createBitmap(400, 460, Bitmap.Config.ARGB_8888)
        Canvas(b).drawPath(path.asAndroidPath(), Paint().apply { color = Color.RED })
        val step = with(d) { FolderDimens.stepHeight.toPx() }; val r = with(d) { FolderDimens.corner.toPx() }
        for (y in r.toInt()..(step + r * 0.7f).toInt()) assertEquals("左の縁 y=$y", Color.RED, b.getPixel(1, y))
        for ((x, y) in listOf(200 to 40, 60 to 60, 398 to 200, 1 to 200, 200 to 458)) assertEquals("$x,$y", 0, b.getPixel(x, y))
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.folder.light"]) fun lightIsTheDimSecondary() {
        val b = show("light", glass = false)
        val want = dynamicLightColorScheme(app).secondaryFixedDim.atTone(FOLDER_TONE_LIGHT)
        assertEquals("小と大の板が、補助色の明度を下げた色でベタ塗り", true, count(b, want.toArgb()) > 20_000)
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.folder.lightglass"]) fun lightGlass() { show("light_glass", glass = true) }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.folder.dark"]) fun dark() { show("dark", glass = false) }
    @Test @Config(qualifiers = "ja-w411dp-h914dp-night-420dpi", instrumentedPackages = ["kobito.folder.darkglass"]) fun darkGlass() { show("dark_glass", glass = true) }
}

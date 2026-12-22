package jp.miyavi.android.kobitolauncher

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 計測版の初回だけ、実在するアプリでページ送り・フォルダ・ドラッグの対象を用意する。 */
class BenchmarkSetupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(packageName.endsWith(".measure"))
        lifecycleScope.launch {
            // もう配置があれば触らない（本番のバックアップを読み込んで測るとき、設定と壁紙を書き換えない）
            if (launcherApp.store.layout.first().allItems().any()) { finish(); return@launch }
            val apps = launcherApp.apps.apps.filterNotNull().first()
            require(apps.size >= 5)
            // ふだんの使い方に近い重さで測る: 透過効果オン・ガラスの強さ最大・アプリ一覧のピン留めあり
            launcherApp.store.updateSettings { s ->
                s.copy(
                    translucency = true, dockBackground = true, glassStrength = 10,
                    drawerPins = apps.take(7).map { "${it.component.packageName}/${it.component.className}" },
                )
            }
            seedWallpaper()
            launcherApp.store.seedLayout {
                var id = 3L
                val icons = apps.take(20).mapIndexed { i, app ->
                    AppItem(id++, app.key, Cell(i % 4, i % 16 / 4 + 1))
                }
                val folder = FolderItem(id++, "Kobito", icons.take(3), Cell(1, 2))
                // 大のフォルダ（ガラスの面を増やす）
                val large = FolderItem(id++, "Large", apps.take(4).map { AppItem(id++, it.key) }, Cell(0, 3), large = true)
                HomeLayout(
                    pages = listOf(Page(1, listOf(folder, large, icons[3])), Page(2, icons.drop(4).take(16))),
                    nextId = id,
                )
            }
            finish()
        }
    }

    /**
     * ランチャーで選んだ壁紙があるときと同じ描き方（自分で描いて透かす）で測るための絵。システムの壁紙は変えず、
     * 手元の絵を今のシステムの壁紙の ID と組にする。
     */
    private suspend fun seedWallpaper() = withContext(Dispatchers.IO) {
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val w = bounds.width() * 3 / 2
        val h = bounds.height()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFFB9B48A.toInt(), 0xFF3A3D1E.toInt(), 0xFF8A7F45.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = null
        for (i in 0 until 60) {
            paint.color = if (i % 2 == 0) 0x55FFFFFF else 0x55000000
            canvas.drawCircle((i * 197 % w).toFloat(), (i * 331 % h).toFloat(), 40f + i * 3, paint)
        }
        val dir = File(filesDir, "wallpaper").apply { mkdirs() }
        File(dir, "home.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
        File(dir, "system-id").writeText(WallpaperManager.getInstance(this@BenchmarkSetupActivity).getWallpaperId(WallpaperManager.FLAG_SYSTEM).toString())
        withContext(Dispatchers.Main) { launcherApp.wallpaper.refresh(force = true) }
    }
}

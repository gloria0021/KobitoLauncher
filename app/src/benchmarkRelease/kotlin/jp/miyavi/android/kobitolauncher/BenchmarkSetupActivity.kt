package jp.miyavi.android.kobitolauncher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 計測版の初回だけ、実在するアプリでページ送り・フォルダ・ドラッグの対象を用意する。 */
class BenchmarkSetupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(packageName.endsWith(".measure"))
        lifecycleScope.launch {
            val apps = launcherApp.apps.apps.filterNotNull().first()
            require(apps.size >= 5)
            launcherApp.store.updateSettings { it.copy(glassStrength = 10) }
            launcherApp.store.seedLayout {
                var id = 3L
                val icons = apps.take(20).mapIndexed { i, app ->
                    AppItem(id++, app.key, Cell(i % 4, i % 16 / 4 + 1))
                }
                val folder = FolderItem(id++, "Kobito", icons.take(3), Cell(1, 2))
                HomeLayout(
                    pages = listOf(Page(1, listOf(folder, icons[3])), Page(2, icons.drop(4).take(16))),
                    nextId = id,
                )
            }
            finish()
        }
    }
}

package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.feature.home.DefaultLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultLayoutTest {
    private fun k(pkg: String) = AppKey(pkg, "$pkg.Main")
    private val apps = listOf("com.android.chrome", "com.google.android.gm", "com.google.android.apps.photos", "com.android.vending",
        "com.google.android.youtube", "com.oplus.camera", "com.android.settings").map(::k)

    @Test fun placesRolesAndGroupsRemainingGoogleApps() {
        val l = DefaultLayout.arrange(
            apps,
            dockPackages = listOf("missing.dialer", "com.android.chrome", "com.android.chrome", "com.oplus.camera"),
            rowPackages = listOf("com.google.android.apps.photos", "com.android.vending", "com.android.settings"),
            columns = 4, rows = 6, dockSize = 4,
        )
        // 見つからない役割・重複は飛ばして詰める
        assertEquals(listOf("com.android.chrome", "com.oplus.camera"), l.dock.filterNotNull().map { (it as AppItem).app.packageName })
        assertNull(l.dock[2])
        val items = l.pages.single().items
        assertEquals(listOf(0, 1, 2, 3), items.map { it.cell.x })
        assert(items.all { it.cell.y == 5 })
        // 行に置いたフォトは、フォルダに二重に入らない
        val folder = items[3] as FolderItem
        assertEquals(listOf("com.google.android.gm", "com.google.android.youtube"), folder.contents.map { (it as AppItem).app.packageName })
        // 番号は重ならず、nextId はそれより大きい
        val ids = l.dock.filterNotNull().map { it.id } + items.map { it.id } + folder.contents.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assert(ids.all { it < l.nextId })
        assertEquals(Cell(0, 5), items[0].cell)
    }

    @Test fun manyGoogleAppsSplitIntoLargeAndSmallFolders() {
        val google = listOf("gm", "maps", "youtube", "drive", "keep").map { k("com.google.android.$it") }
        val l = DefaultLayout.arrange(google, emptyList(), emptyList(), columns = 4, rows = 6, dockSize = 4)
        val folders = l.pages.single().items.filterIsInstance<FolderItem>()
        val large = folders.single { it.large }
        val small = folders.single { !it.large }
        // 前半 3 つを大（一番下の行の上、左の 2×2）、後半 2 つを小（一番下の行）
        assertEquals(listOf("gm", "maps", "youtube"), large.contents.map { (it as AppItem).app.packageName.substringAfterLast('.') })
        assertEquals(Cell(0, 3), large.cell)
        assertEquals(listOf("drive", "keep"), small.contents.map { (it as AppItem).app.packageName.substringAfterLast('.') })
        assertEquals(Cell(0, 5), small.cell)
    }
}

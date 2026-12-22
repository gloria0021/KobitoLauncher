package jp.miyavi.android.kobitolauncher.feature.home

import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem

/** ドラッグを離したときの配置の変え方（副作用なし。null は拒否）。 */
object DropRules {

    fun apply(layout: HomeLayout, dragged: HomeItem, origin: DragOrigin, target: DropTarget, cols: Int, rows: Int): HomeLayout? {
        if (target == DropTarget.Invalid) return null
        // 持ち上げたあとに変わった中身（長押しのメニューで名前・大きさを変えたフォルダなど）を落とさないよう、置くのは保存されている
        // 今の姿（持ち上げたときの写しを置くと、フォルダの名前が消えていた。マスター指摘 2026-12-19）
        val item = when (origin) {
            is DragOrigin.Page, is DragOrigin.Dock, is DragOrigin.Folder -> GridPlacement.findItem(layout, dragged.id) ?: dragged
            DragOrigin.Drawer, DragOrigin.Menu -> dragged
        }
        if (target is DropTarget.FolderSlot) {
            val folder = GridPlacement.findItem(layout, target.folderId) as? FolderItem ?: return null
            val from = folder.contents.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: return null
            return FolderRules.replace(layout, folder.id, FolderRules.reorder(folder, from, target.index.coerceIn(0, folder.contents.lastIndex)))
        }
        // 元から取り除く（一覧・メニューから来た要素は新しい要素）
        var next = when (origin) {
            is DragOrigin.Page, is DragOrigin.Dock -> GridPlacement.removeItem(layout, item.id)
            is DragOrigin.Folder -> {
                val folder = GridPlacement.findItem(layout, origin.folderId) as? FolderItem ?: return null
                FolderRules.replace(layout, origin.folderId, FolderRules.remove(folder, item.id).first)
            }
            DragOrigin.Drawer, DragOrigin.Menu -> layout.copy(nextId = maxOf(layout.nextId, item.id + 1))
        }
        return when (target) {
            is DropTarget.Grid -> {
                val pages = next.pages.toMutableList()
                while (pages.size <= target.page) pages += Page((pages.maxOfOrNull { it.id } ?: 0) + 1)
                val page = pages[target.page]
                val moved = page.items.map { other -> target.displaced[other.id]?.let { other.moved(it) } ?: other }
                if (!GridPlacement.canPlace(moved, target.cell, item.span, cols, rows, ignoreId = item.id)) return null
                pages[target.page] = page.copy(items = moved + item.moved(target.cell))
                next.copy(pages = pages)
            }
            is DropTarget.DockSlot -> {
                if (item is WidgetItem || item.span != jp.miyavi.android.kobitolauncher.core.model.Span()) return null
                val dock = next.dock.toMutableList()
                if (target.index !in dock.indices) return null
                val occupant = dock[target.index]
                if (occupant != null) {
                    // ドックの中だけ入れ替える
                    val from = (origin as? DragOrigin.Dock)?.index ?: return null
                    dock[from] = occupant
                }
                dock[target.index] = item.moved(Cell(target.index, 0))
                next.copy(dock = dock)
            }
            is DropTarget.Merge -> {
                if (item !is LeafItem && item !is WidgetItem) return null
                // 重ねる前に場所を空けていた要素は、そのままの位置で確定する
                if (target.page != null && target.displaced.isNotEmpty()) {
                    next = next.copy(pages = next.pages.mapIndexed { i, p ->
                        if (i != target.page) p else p.copy(items = p.items.map { o -> target.displaced[o.id]?.let { o.moved(it) } ?: o })
                    })
                }
                // ドックで、ずれて見えていた相手に重ねた: 見えていた場所（持ち上げた側の空いた所）でフォルダにする
                if (target.dockIndex != null) {
                    val at = target.displaced[target.targetId]?.x
                    val now = next.dock.indexOfFirst { it?.id == target.targetId }
                    if (at != null && now >= 0 && at != now && at in next.dock.indices && next.dock[at] == null) {
                        next = next.copy(dock = next.dock.toMutableList().also { it[at] = it[now]?.moved(Cell(at, 0)); it[now] = null })
                    }
                }
                val host = GridPlacement.findItem(next, target.targetId) ?: return null
                // 同じ大きさのウィジェットに重ねるとスタック（重ねた方が後ろに入る。ホームが新しい方を見せる。マスター指定 2026-12-20）
                if (item is WidgetItem) {
                    if (host !is WidgetItem || host.span != item.span) return null
                    return FolderRules.replace(next, host.id, WidgetItem.stackOf(listOf(host, item), host))
                }
                if (item !is LeafItem) return null
                val merged: HomeItem = when (host) {
                    is FolderItem -> FolderRules.add(host, item)
                    is LeafItem -> FolderRules.create(next.nextId, host, item).also { next = next.copy(nextId = next.nextId + 1) }
                    else -> return null
                }
                FolderRules.replace(next, target.targetId, merged)
            }
            // 上端の置き場は配置を変えない（HomeScreen の commit で扱う）
            is DropTarget.FolderSlot, is DropTarget.PinSlot, is DropTarget.Action, DropTarget.Invalid -> null
        }
    }
}

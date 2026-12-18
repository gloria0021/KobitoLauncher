package jp.miyavi.android.genericlauncher.feature.home

import jp.miyavi.android.genericlauncher.core.model.AppItem
import jp.miyavi.android.genericlauncher.core.model.Cell
import jp.miyavi.android.genericlauncher.core.model.FolderItem
import jp.miyavi.android.genericlauncher.core.model.HomeItem
import jp.miyavi.android.genericlauncher.core.model.HomeLayout
import jp.miyavi.android.genericlauncher.core.model.LeafItem
import jp.miyavi.android.genericlauncher.core.model.Page
import jp.miyavi.android.genericlauncher.core.model.ShortcutItem
import jp.miyavi.android.genericlauncher.core.model.Span
import jp.miyavi.android.genericlauncher.core.model.WidgetItem

/**
 * 格子の上の置き方の決まり（data-model.md の検証の決まり）。副作用の無い関数だけを置き、単体テストで確かめる。
 */
object GridPlacement {

    fun fits(cell: Cell, span: Span, cols: Int, rows: Int): Boolean =
        cell.x >= 0 && cell.y >= 0 && cell.x + span.w <= cols && cell.y + span.h <= rows

    private fun overlaps(a: Cell, aSpan: Span, b: Cell, bSpan: Span): Boolean =
        a.x < b.x + bSpan.w && b.x < a.x + aSpan.w && a.y < b.y + bSpan.h && b.y < a.y + aSpan.h

    /** [cell] に [span] の大きさで置けるか（[ignoreId] の要素は無いものとして数える）。 */
    fun canPlace(items: List<HomeItem>, cell: Cell, span: Span, cols: Int, rows: Int, ignoreId: Long? = null): Boolean =
        fits(cell, span, cols, rows) && items.none { it.id != ignoreId && overlaps(it.cell, it.span, cell, span) }

    /** 左上から順に、[span] が入る最初の空き。無ければ null。 */
    fun findEmpty(items: List<HomeItem>, span: Span, cols: Int, rows: Int, ignoreId: Long? = null): Cell? {
        for (y in 0..rows - span.h) for (x in 0..cols - span.w) {
            val c = Cell(x, y)
            if (canPlace(items, c, span, cols, rows, ignoreId)) return c
        }
        return null
    }

    /** [target] から近い順に、[span] が入る空き（場所を空けるときに使う）。 */
    fun nearestEmpty(items: List<HomeItem>, target: Cell, span: Span, cols: Int, rows: Int, ignoreIds: Set<Long>): Cell? {
        val candidates = buildList {
            for (y in 0..rows - span.h) for (x in 0..cols - span.w) add(Cell(x, y))
        }.sortedBy { (it.x - target.x) * (it.x - target.x) + (it.y - target.y) * (it.y - target.y) }
        return candidates.firstOrNull { c ->
            fits(c, span, cols, rows) && items.none { it.id !in ignoreIds && overlaps(it.cell, it.span, c, span) }
        }
    }

    /**
     * ドラッグ中に [target] へ置くとき、どかす要素の行き先（FR-044）。どかせなければ null（置けない）。何も重ならなければ空の Map。
     * 1×1 の要素は Pixel と同じく読む順（左上から右へ、行の終わりで次の行）に詰め直す（[reorder]）。
     * ウィジェットなど大きい要素を動かすときは、重なる 1×1 の要素 1 つを近くの空きへ移す。
     */
    fun makeRoom(
        items: List<HomeItem>,
        draggedId: Long?,
        target: Cell,
        span: Span,
        cols: Int,
        rows: Int,
        origin: Cell?,
    ): Map<Long, Cell>? {
        if (!fits(target, span, cols, rows)) return null
        if (span == Span()) return reorder(items, draggedId, target, cols, rows, origin)
        val hit = items.filter { it.id != draggedId && overlaps(it.cell, it.span, target, span) }
        if (hit.isEmpty()) return emptyMap()
        if (hit.size != 1 || hit[0].span != Span()) return null
        val victim = hit[0]
        val others = items.filter { it.id != draggedId && it.id != victim.id }
        // 元の位置が空いて、置く先と重ならなければそこへ（入れ替え）
        if (origin != null && span == Span() && !overlaps(origin, Span(), target, span) &&
            others.none { overlaps(it.cell, it.span, origin, Span()) }
        ) return mapOf(victim.id to origin)
        val placed = others + listOfNotNull(
            // 置く先の要素を仮に置いて、どかす先がそこと重ならないようにする
            WidgetItem(id = -1, appWidgetId = 0, provider = "", cell = target, span = span),
        )
        val spot = nearestEmpty(placed, victim.cell, Span(), cols, rows, ignoreIds = emptySet()) ?: return null
        return mapOf(victim.id to spot)
    }

    /**
     * 1×1 の並べ替え（Pixel と同じ考え方。マスター指摘 2026-12-18: 入れ替えが直感的でない）。
     * 置く先にいる要素から、空いたセルの方へ向かって、続いて並んでいる要素だけを 1 つずつ読む順にずらす。
     * - 同じページから動かすとき: 元の位置（空く）へ向かってずらす。遠くへ動かしても、間の要素が 1 つずつ詰まるだけ
     * - 別のページ・アプリ一覧から来たとき: 後ろの最初の空きへ向かってずらす。後ろに空きが無ければ前へ
     * ウィジェットなど 1×1 でない要素は動かさず、そのセルは飛ばす。置く先がその上なら置けない。
     */
    fun reorder(items: List<HomeItem>, draggedId: Long?, target: Cell, cols: Int, rows: Int, origin: Cell?): Map<Long, Cell>? {
        val others = items.filter { it.id != draggedId }
        val blocked = others.filter { it.span != Span() }
        fun isBlocked(c: Cell) = blocked.any { overlaps(it.cell, it.span, c, Span()) }
        if (isBlocked(target)) return null
        // 動かせるセルを読む順に並べる
        val slots = buildList { for (y in 0 until rows) for (x in 0 until cols) Cell(x, y).takeUnless(::isBlocked)?.let(::add) }
        val at = slots.associateWith { c -> others.firstOrNull { it.span == Span() && it.cell == c } }
        val t = slots.indexOf(target)
        if (at[target] == null) return emptyMap()
        val o = origin?.let { slots.indexOf(it) }?.takeIf { it >= 0 }
        fun shift(step: Int): Map<Long, Cell>? {
            val moved = mutableMapOf<Long, Cell>()
            var i = t
            while (true) {
                val next = i + step
                if (next !in slots.indices) return null
                val item = at[slots[i]] ?: return moved
                moved[item.id] = slots[next]
                if (at[slots[next]] == null || next == o) return moved
                i = next
            }
        }
        return when {
            o != null -> shift(if (o > t) 1 else -1)
            else -> shift(1) ?: shift(-1)
        }
    }

    /** 要素を [page] の空きへ。無ければ後ろのページ、それでも無ければ新しいページ（FR-040・FR-048）。 */
    fun addToHome(layout: HomeLayout, item: HomeItem, preferredPage: Int, cols: Int, rows: Int): HomeLayout {
        val pages = layout.pages.toMutableList()
        val order = (preferredPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)) until pages.size)
        for (i in order) {
            val spot = findEmpty(pages[i].items, item.span, cols, rows) ?: continue
            pages[i] = pages[i].copy(items = pages[i].items + item.moved(spot))
            return layout.copy(pages = pages)
        }
        val newPage = Page(id = (pages.maxOfOrNull { it.id } ?: 0) + 1, items = listOf(item.moved(Cell(0, 0))))
        return layout.copy(pages = pages + newPage)
    }

    /** 要素をどこからでも取り除く（ページ・ドック。フォルダの中は [FolderRules]）。 */
    fun removeItem(layout: HomeLayout, id: Long): HomeLayout = layout.copy(
        pages = layout.pages.map { p -> p.copy(items = p.items.filterNot { it.id == id }) },
        dock = layout.dock.map { if (it?.id == id) null else it },
    )

    fun findItem(layout: HomeLayout, id: Long): HomeItem? = layout.allItems().firstOrNull { it.id == id }

    /** 先頭以外の空のページを消す（ドラッグを離したとき）。 */
    fun trimEmptyPages(layout: HomeLayout): HomeLayout {
        val kept = layout.pages.filterIndexed { i, p -> i == 0 || p.items.isNotEmpty() }
        return layout.copy(pages = kept.ifEmpty { listOf(Page(1)) })
    }

    /**
     * 格子とドックの数を変えたとき（FR-040）。入らなくなった要素は消さずに、同じページの空き → 後ろのページ → 新しいページへ移す。
     * 幅が入らないウィジェットは、提供元の最小の大きさ（[minSpan]）まで縮めてから探す。ドックからあふれた要素はホームへ。
     */
    fun reflow(layout: HomeLayout, cols: Int, rows: Int, dockSize: Int, minSpan: (WidgetItem) -> Span = { Span() }): HomeLayout {
        var next = layout
        val overflow = mutableListOf<Pair<Int, HomeItem>>()
        next = next.copy(
            pages = next.pages.mapIndexed { index, page ->
                val kept = mutableListOf<HomeItem>()
                // 左上から順に、入るものはそのまま残す
                for (item in page.items.sortedWith(compareBy({ it.cell.y }, { it.cell.x }))) {
                    val shrunk = shrinkToFit(item, cols, rows, minSpan)
                    if (shrunk != null && canPlace(kept, shrunk.cell, shrunk.span, cols, rows)) kept += shrunk
                    else overflow += index to (shrunk ?: item)
                }
                page.copy(items = kept)
            },
        )
        // ドックの数
        val dockItems = next.dock.take(dockSize)
        val dockOverflow = next.dock.drop(dockSize).filterNotNull()
        next = next.copy(dock = dockItems + List((dockSize - dockItems.size).coerceAtLeast(0)) { null })
        for ((page, item) in overflow) {
            val span = (item as? WidgetItem)?.let { clampSpan(minSpan(it), cols, rows) } ?: item.span
            val sized = (item as? WidgetItem)?.copy(span = span) ?: item
            next = addToHome(next, sized, page, cols, rows)
        }
        for (item in dockOverflow) next = addToHome(next, item, 0, cols, rows)
        return next
    }

    private fun clampSpan(span: Span, cols: Int, rows: Int) = Span(span.w.coerceIn(1, cols), span.h.coerceIn(1, rows))

    /** 格子に収まる大きさにする（ウィジェットだけ縮む）。位置が外なら null（あふれ扱い）。 */
    private fun shrinkToFit(item: HomeItem, cols: Int, rows: Int, minSpan: (WidgetItem) -> Span): HomeItem? {
        if (fits(item.cell, item.span, cols, rows)) return item
        if (item !is WidgetItem) return null
        val min = minSpan(item)
        val w = (cols - item.cell.x).coerceAtMost(item.span.w)
        val h = (rows - item.cell.y).coerceAtMost(item.span.h)
        return if (w >= min.w && h >= min.h && w >= 1 && h >= 1) item.copy(span = Span(w, h)) else null
    }

    /** アンインストールされたパッケージの要素を、ページ・ドック・フォルダから取り除く（FR-007・FR-023・FR-051）。 */
    fun removePackage(layout: HomeLayout, packageName: String, widgetPackageOf: (WidgetItem) -> String?): HomeLayout {
        fun HomeItem.belongs(): Boolean = when (this) {
            is AppItem -> app.packageName == packageName
            is ShortcutItem -> this.packageName == packageName
            is WidgetItem -> widgetPackageOf(this) == packageName
            is FolderItem -> false
        }
        fun HomeItem.cleaned(): HomeItem? = when (this) {
            is FolderItem -> FolderRules.normalize(copy(contents = contents.filterNot { it.belongs() }))
            else -> if (belongs()) null else this
        }
        return layout.copy(
            pages = layout.pages.map { p -> p.copy(items = p.items.mapNotNull { it.cleaned() }) },
            dock = layout.dock.map { it?.cleaned() },
        )
    }
}

/** フォルダの決まり（FR-056〜060）。 */
object FolderRules {

    /** 中が 1 つならその要素に、0 なら消す（位置はフォルダの位置）。 */
    fun normalize(folder: FolderItem): HomeItem? = when (folder.contents.size) {
        0 -> null
        1 -> folder.contents[0].moved(folder.cell)
        else -> folder
    }

    /** [target]（アプリかショートカット）に [dragged] を重ねてフォルダを作る。 */
    fun create(id: Long, target: LeafItem, dragged: LeafItem): FolderItem =
        FolderItem(id = id, contents = listOf(target, dragged.moved(Cell(0, 0)) as LeafItem), cell = target.cell)

    fun add(folder: FolderItem, dragged: LeafItem): FolderItem =
        folder.copy(contents = folder.contents.filterNot { it.id == dragged.id } + (dragged.moved(Cell(0, 0)) as LeafItem))

    /** フォルダから取り出す。戻り値はフォルダの後の姿（1 つになれば中の要素、0 なら null）と取り出した要素。 */
    fun remove(folder: FolderItem, leafId: Long): Pair<HomeItem?, LeafItem?> {
        val leaf = folder.contents.firstOrNull { it.id == leafId }
        return normalize(folder.copy(contents = folder.contents.filterNot { it.id == leafId })) to leaf
    }

    fun reorder(folder: FolderItem, from: Int, to: Int): FolderItem {
        if (from !in folder.contents.indices || to !in folder.contents.indices) return folder
        val list = folder.contents.toMutableList()
        list.add(to, list.removeAt(from))
        return folder.copy(contents = list)
    }

    /** フォルダの件数は中のアプリの合計（FR-059）。 */
    fun badgeTotal(folder: FolderItem, countOf: (String) -> Int): Int =
        folder.contents.filterIsInstance<AppItem>().map { it.app.packageName }.distinct().sumOf(countOf)

    /** レイアウトの中のフォルダを差し替える（ページ・ドック）。[replacement] が null なら取り除く。 */
    fun replace(layout: HomeLayout, folderId: Long, replacement: HomeItem?): HomeLayout = layout.copy(
        pages = layout.pages.map { p -> p.copy(items = p.items.mapNotNull { if (it.id == folderId) replacement else it }) },
        dock = layout.dock.map { if (it?.id == folderId) replacement else it },
    )
}

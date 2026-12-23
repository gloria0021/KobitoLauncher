package jp.miyavi.android.kobitolauncher.feature.home

import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem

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
     * ウィジェットなど大きい要素を動かすときは、重なる要素を全部どかす（マスター指摘 2026-12-18: ウィジェット同士を入れ替えられない）。
     * - ウィジェット: 動かしている要素の元の場所へ（重なり方の位置関係を保つ。同じ大きさなら入れ替え）。入らなければ近くの空き
     * - 1×1: 近くの空き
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
        val hitIds = hit.mapTo(HashSet()) { it.id }
        // 置く先の要素と、どかさない要素で埋まっている所
        val occupied = items.filter { it.id != draggedId && it.id !in hitIds }.map { it.cell to it.span }.toMutableList()
        occupied += target to span
        fun free(c: Cell, s: Span) = fits(c, s, cols, rows) && occupied.none { (oc, os) -> overlaps(oc, os, c, s) }
        fun nearestFree(center: Cell, s: Span): Cell? = buildList {
            for (y in 0..rows - s.h) for (x in 0..cols - s.w) add(Cell(x, y))
        }.sortedBy { (it.x - center.x) * (it.x - center.x) + (it.y - center.y) * (it.y - center.y) }.firstOrNull { free(it, s) }
        val moved = mutableMapOf<Long, Cell>()
        // 大きい要素から先に場所を取る（小さい要素は隙間に入る）
        for (victim in hit.sortedWith(compareByDescending<HomeItem> { it.span.w * it.span.h }.thenBy { it.cell.y }.thenBy { it.cell.x })) {
            val preferred = if (victim.span != Span() && origin != null) {
                listOf(Cell(origin.x + victim.cell.x - target.x, origin.y + victim.cell.y - target.y), origin)
            } else emptyList()
            val spot = preferred.firstOrNull { free(it, victim.span) }
                ?: nearestFree(origin?.takeIf { victim.span != Span() } ?: victim.cell, victim.span)
                ?: return null
            moved[victim.id] = spot
            occupied += spot to victim.span
        }
        return moved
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
    /** ページ・ドック・フォルダの中から外す（フォルダの中が 1 つになればアイコンに戻す。× へ落としたとき。マスター指摘 2026-12-18）。 */
    fun removeItem(layout: HomeLayout, id: Long): HomeLayout {
        fun HomeItem.without(): HomeItem? = when {
            this.id == id -> null
            this is FolderItem && contents.any { it.id == id } -> FolderRules.normalize(copy(contents = contents.filterNot { it.id == id }))
            this is WidgetItem && stack.any { it.id == id } -> WidgetItem.stackOf(members.filterNot { it.id == id }, this)
            else -> this
        }
        return layout.copy(
            pages = layout.pages.map { p -> p.copy(items = p.items.mapNotNull { it.without() }) },
            dock = layout.dock.map { it?.without() },
        )
    }

    /**
     * 外した [item] を戻す（「元に戻す」。マスター指定 2026-12-23）。[before] は外す前の配置。外してから何も変わっていなければ
     * [before] そのもの（ほどけたフォルダも消えたページも戻る）。変わっていれば今の配置を保ち、元のフォルダ → 元の場所 → 空きの順に置く。
     */
    fun restoreRemoved(current: HomeLayout, before: HomeLayout, item: HomeItem, cols: Int, rows: Int): HomeLayout {
        if (current == trimEmptyPages(removeItem(before, item.id))) return before
        if (current.allItems().any { it.holds(item.id) }) return current
        val holder = before.allItems().firstOrNull { it.holds(item.id) }
        if (holder is FolderItem && holder.id != item.id && item is LeafItem) {
            val folder = findItem(current, holder.id) as? FolderItem
            if (folder != null) return FolderRules.replace(current, folder.id, FolderRules.add(folder, item))
        }
        val slot = before.dock.indexOfFirst { it?.id == item.id }
        if (slot in current.dock.indices && current.dock[slot] == null) {
            return current.copy(dock = current.dock.mapIndexed { i, it -> if (i == slot) item else it })
        }
        val pageIndex = before.pages.indexOfFirst { p -> p.items.any { it.holds(item.id) } }
        val origin = before.pages.getOrNull(pageIndex)
        val target = current.pages.firstOrNull { it.id == origin?.id }
        val placed = origin?.items?.firstOrNull { it.id == item.id }
        if (target != null && placed != null && canPlace(target.items, placed.cell, placed.span, cols, rows)) {
            return current.copy(pages = current.pages.map { if (it.id == target.id) it.copy(items = it.items + placed) else it })
        }
        return addToHome(current, item, pageIndex.coerceIn(0, current.pages.lastIndex), cols, rows)
    }

    /** この要素か、その中（フォルダの中・スタックの中）に [id] があるか。 */
    private fun HomeItem.holds(id: Long): Boolean = this.id == id ||
        this is FolderItem && contents.any { it.id == id } || this is WidgetItem && stack.any { it.id == id }

    fun findItem(layout: HomeLayout, id: Long): HomeItem? = layout.allItems().firstOrNull { it.id == id }

    /** ページのウィジェット（スタックの中も）の 1 つを差し替える。null なら外す（スタックが 1 つになればただのウィジェットに戻す）。 */
    fun mapWidget(layout: HomeLayout, id: Long, f: (WidgetItem) -> WidgetItem?): HomeLayout = layout.copy(
        pages = layout.pages.map { p ->
            p.copy(items = p.items.mapNotNull { item ->
                if (item !is WidgetItem || item.members.none { it.id == id }) item
                else WidgetItem.stackOf(item.members.mapNotNull { if (it.id == id) f(it) else it }, item)
            })
        },
    )

    /** スタックから [memberId] を外し、同じページの空き（無ければ後ろのページ）へ置く。 */
    fun unstack(layout: HomeLayout, memberId: Long, cols: Int, rows: Int): HomeLayout {
        val pageIndex = layout.pages.indexOfFirst { p -> p.items.any { it is WidgetItem && it.stack.isNotEmpty() && it.members.any { m -> m.id == memberId } } }
        if (pageIndex < 0) return layout
        val stack = layout.pages[pageIndex].items.first { it is WidgetItem && it.members.any { m -> m.id == memberId } } as WidgetItem
        val member = stack.members.first { it.id == memberId }
        return addToHome(mapWidget(layout, memberId) { null }, member.copy(stack = emptyList()), pageIndex, cols, rows)
    }

    /** 先頭以外の空のページを消す（ドラッグを離したとき）。 */
    fun trimEmptyPages(layout: HomeLayout): HomeLayout {
        val kept = layout.pages.filterIndexed { i, p -> i == 0 || p.items.isNotEmpty() }
        return layout.copy(pages = kept.ifEmpty { listOf(Page(1)) })
    }

    /**
     * 格子とドックの数を変えたとき（FR-040）。入らなくなった要素は消さずに、同じページの空き → 後ろのページ → 新しいページへ移す。
     * 幅が入らないウィジェットは、提供元の最小の大きさ（[minSpan]）まで縮めてから探す。ドックからあふれた要素はホームへ。
     */
    fun reflow(layout: HomeLayout, cols: Int, rows: Int, dockSize: Int, minSpan0: (WidgetItem) -> Span = { Span() }): HomeLayout {
        // スタックは中のどれも入る大きさ（一番大きい最小）
        val minSpan: (WidgetItem) -> Span = { w -> w.members.map(minSpan0).let { m -> Span(m.maxOf { it.w }, m.maxOf { it.h }) } }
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
            val sized = (item as? WidgetItem)?.resized(span) ?: item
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
        return if (w >= min.w && h >= min.h && w >= 1 && h >= 1) item.resized(Span(w, h)) else null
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
            is WidgetItem -> WidgetItem.stackOf(members.filterNot { it.belongs() }, this)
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

    /**
     * フォルダの大きさを変える（小 1×1 ⇔ 大 2×2。マスター指定 2026-12-18）。大にするときは今の位置から右下へ広げ
     * （端なら左・上へずらす）、重なる要素は場所を空けてどかす。どかせなければ null（大にできない）。ドックのフォルダは変えない。
     */
    fun resize(layout: HomeLayout, folderId: Long, large: Boolean, cols: Int, rows: Int): HomeLayout? {
        val pageIndex = layout.pages.indexOfFirst { p -> p.items.any { it.id == folderId } }
        if (pageIndex < 0) return null
        val page = layout.pages[pageIndex]
        val folder = page.items.first { it.id == folderId } as? FolderItem ?: return null
        if (folder.large == large) return layout
        val resized = folder.copy(large = large)
        val items = if (!large) {
            page.items.map { if (it.id == folderId) resized else it }
        } else {
            // フォルダのセルを含む 2×2 のうち、空いている所へ広げる（右下 → 左下 → 右上 → 左上の順）。ほかの要素は押し出さない
            // （左上を起点に広げて、隣のフォルダが押し出されて動いていた。マスター指摘 2026-12-22）。どこも空いていなければ null
            val cell = largeCell(page.items, folder, cols, rows) ?: return null
            page.items.map { if (it.id == folderId) resized.moved(cell) else it }
        }
        return layout.copy(pages = layout.pages.mapIndexed { i, p -> if (i == pageIndex) p.copy(items = items) else p })
    }

    /** [folder] を大にするときの左上のセル。フォルダのセルを含む 2×2 で、ほかの要素と重ならない最初の所。無ければ null。 */
    fun largeCell(items: List<HomeItem>, folder: FolderItem, cols: Int, rows: Int): Cell? {
        val span = FolderItem.LARGE_SPAN
        return LARGE_GROW_ORDER.asSequence()
            .map { (dx, dy) -> Cell(folder.cell.x - dx, folder.cell.y - dy) }
            .firstOrNull { GridPlacement.canPlace(items, it, span, cols, rows, ignoreId = folder.id) }
    }

    /** 大にするとき、フォルダのセルから見た 2×2 の左上のずれ（右下へ広がる → 左下 → 右上 → 左上）。 */
    private val LARGE_GROW_ORDER = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)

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

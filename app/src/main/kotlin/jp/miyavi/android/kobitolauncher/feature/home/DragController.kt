package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAG_LIFT_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_HOVER_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.PAGE_FLIP_DELAY_MS
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.hypot

/** ホームの格子とドックの位置（ルートの座標）。描画のたびではなく配置が変わったときだけ書き換わる。 */
@Stable
class HomeGeometry {
    var workspace by mutableStateOf(Rect.Zero)
    var dock by mutableStateOf(Rect.Zero)
    var cols by mutableStateOf(4)
    var rows by mutableStateOf(6)
    var dockSize by mutableStateOf(4)
    /** アプリ一覧から持ち上げたときの上端の置き場（出ていなければ空）。 */
    var actionTargets by mutableStateOf<Map<DragAction, Rect>>(emptyMap())
    /** 開いているフォルダの中の格子（並べ替え用）。閉じていれば null。 */
    var folder by mutableStateOf<FolderGeometry?>(null)
    /** アプリ一覧でピン留めのアプリを並び替えている間の、ピン留めの段（並び替えていなければ null）。 */
    var pins by mutableStateOf<PinGeometry?>(null)
    /** 大のフォルダの前の板の 2×2 の区画の範囲（2×2 のセルの左上から。描いた大のフォルダが知らせる。まだなければ空）。 */
    var largeFolderSlots by mutableStateOf(Rect.Zero)

    val cellSize: Size get() = Size(workspace.width / cols, workspace.height / rows)

    fun cellTopLeft(cell: Cell): Offset = workspace.topLeft + Offset(cell.x * cellSize.width, cell.y * cellSize.height)

    /** 見た目の左上が [topLeft] の要素を置く先の左上のセル。 */
    fun cellFor(topLeft: Offset, span: Span): Cell? {
        if (workspace.isEmpty) return null
        val x = floor((topLeft.x - workspace.left + cellSize.width / 2) / cellSize.width).toInt()
        val y = floor((topLeft.y - workspace.top + cellSize.height / 2) / cellSize.height).toInt()
        return Cell(x.coerceIn(0, cols - span.w), y.coerceIn(0, rows - span.h))
    }

    fun cellUnder(point: Offset): Cell? {
        if (!workspace.contains(point)) return null
        return Cell(
            floor((point.x - workspace.left) / cellSize.width).toInt().coerceIn(0, cols - 1),
            floor((point.y - workspace.top) / cellSize.height).toInt().coerceIn(0, rows - 1),
        )
    }

    /** セルの中心の何割の範囲か（フォルダの台を判定する）。 */
    fun nearCellCenter(point: Offset, cell: Cell, fraction: Float): Boolean {
        val tl = cellTopLeft(cell)
        val c = tl + Offset(cellSize.width / 2, cellSize.height / 2)
        return kotlin.math.abs(point.x - c.x) < cellSize.width * fraction / 2 && kotlin.math.abs(point.y - c.y) < cellSize.height * fraction / 2
    }

    fun dockSlotAt(point: Offset): Int? {
        if (dock.isEmpty || !dock.contains(point)) return null
        return floor((point.x - dock.left) / (dock.width / dockSize)).toInt().coerceIn(0, dockSize - 1)
    }

    fun dockSlotRect(index: Int): Rect {
        val w = dock.width / dockSize
        return Rect(dock.left + w * index, dock.top, dock.left + w * (index + 1), dock.bottom)
    }
}

/** 開いたフォルダの中の格子の位置（ルートの座標）。 */
data class FolderGeometry(
    val folderId: Long,
    val grid: Rect,
    val cols: Int,
    val cell: Size,
    val count: Int,
    /**
     * 今のページの最初の要素の番号（1 ページ [FOLDER_PAGE_SIZE] 個）。ページ送りの途中でも行き先のページで数えるので、
     * その場で読む（送ったあと指を動かさずに離しても、送った先のページで置く。コードレビュー 2026-12-18）。
     */
    val startOf: () -> Int = { 0 },
    /** 隣のページへ送る（-1 / 1）。送れたら true。 */
    val flip: (Int) -> Boolean = { false },
) {
    /** 全体で [index] 番目の要素の場所（今のページの中）。 */
    fun slot(index: Int): Rect {
        val i = (index - startOf()).coerceAtLeast(0)
        return Rect(Offset(grid.left + i % cols * cell.width, grid.top + i / cols * cell.height), cell)
    }

    fun indexAt(point: Offset): Int {
        val x = floor((point.x - grid.left) / cell.width).toInt().coerceIn(0, cols - 1)
        val y = floor((point.y - grid.top) / cell.height).toInt().coerceAtLeast(0)
        return (startOf() + y * cols + x).coerceIn(0, (count - 1).coerceAtLeast(0))
    }
}

/**
 * アプリ一覧の先頭のピン留めの段（ルートの座標）。セルの大きさはそろっているので、持ち上げたタイルの位置 [from]（[fromIndex] 番目）から
 * ほかの位置を数える。指がこの段より下へ [LEAVE_FRACTION] 行出たら、並び替えをやめてホームへ持ち出す。
 */
data class PinGeometry(val key: String, val fromIndex: Int, val count: Int, val columns: Int, val from: Rect) {
    private val first = Offset(from.left - (fromIndex % columns) * from.width, from.top - (fromIndex / columns) * from.height)
    private val rows get() = (count + columns - 1) / columns

    fun slot(index: Int): Rect = Rect(Offset(first.x + (index % columns) * from.width, first.y + (index / columns) * from.height), from.size)

    /** 指の下の位置（段より上は先頭の行、端の外は端の列へ寄せる）。段より下へ出ていたら null。 */
    fun indexAt(point: Offset): Int? {
        if (from.isEmpty) return null
        if (point.y > first.y + (rows + LEAVE_FRACTION) * from.height) return null
        val col = floor((point.x - first.x) / from.width).toInt().coerceIn(0, columns - 1)
        val row = floor((point.y - first.y) / from.height).toInt().coerceIn(0, rows - 1)
        return (row * columns + col).coerceIn(0, count - 1)
    }

    companion object {
        /** 段の下の端からどれだけ出たら持ち出しにするか（行の高さに対する割合）。 */
        const val LEAVE_FRACTION = 0.5f
    }
}

/** フォルダの 1 ページに並べる数（マスター指定 2026-12-18。超えたら横へめくる）。 */
const val FOLDER_PAGE_SIZE = 12

/** ドラッグの元（離したときの戻り先と、配置の変え方を決める）。 */
sealed interface DragOrigin {
    data class Page(val page: Int, val cell: Cell) : DragOrigin
    data class Dock(val index: Int) : DragOrigin
    data object Drawer : DragOrigin
    data class Folder(val folderId: Long) : DragOrigin
    data object Menu : DragOrigin
}

/** 上端の置き場で行うこと。[Remove] はホーム・ドック・フォルダから持ち上げたときの「ホームから外す」（× の置き場）。 */
/** 上端の置き場。[Cancel] はアプリ一覧から持ち出して、何もせずにやめる（マスター指定 2026-12-20）。 */
/** [Pin] はアプリ一覧の先頭へのピン留め（済みなら外す。マスター指定 2026-12-22）。 */
enum class DragAction { Pin, Hide, AppSettings, Uninstall, Remove, Cancel }

sealed interface DropTarget {
    /** 上端の置き場（隠す・アプリ設定・アンインストール）。 */
    data class Action(val action: DragAction) : DropTarget
    data class Grid(val page: Int, val cell: Cell, val displaced: Map<Long, Cell>) : DropTarget
    data class DockSlot(val index: Int) : DropTarget
    /** 重ねてフォルダを作る・入れる。 */
    /** [displaced] は重ねる前に場所を空けていた要素（そのまま残す。台のアイコンが元の場所へ跳ね戻らないように）。 */
    data class Merge(val page: Int?, val dockIndex: Int?, val targetId: Long, val displaced: Map<Long, Cell> = emptyMap()) : DropTarget
    /** 開いたフォルダの中の並べ替え。 */
    data class FolderSlot(val folderId: Long, val index: Int) : DropTarget
    /** アプリ一覧のピン留めの段の中の並び替え（[index] は段の中の位置）。 */
    data class PinSlot(val index: Int) : DropTarget
    data object Invalid : DropTarget
}

/**
 * ドラッグ（FR-006・FR-042〜044、research R11）。指の位置は [offset] へ snapTo で付け、毎フレームの値は
 * graphicsLayer の中で読む。配置は離したときに 1 回だけ確定する。
 */
@Stable
class DragController(
    private val scope: CoroutineScope,
    val geometry: HomeGeometry,
    private val pager: PagerState,
    private val haptics: () -> LauncherHaptics,
    private val layout: () -> HomeLayout,
    private val locked: () -> Boolean,
    private val spatial: () -> FiniteAnimationSpec<Offset>,
    private val fastScale: () -> FiniteAnimationSpec<Float>,
    /** フォルダへ吸い込まれて消えるときの薄れ方。 */
    private val fadeOut: () -> FiniteAnimationSpec<Float>,
    private val animationsRemoved: () -> Boolean,
    /** 離したときに配置を変える。受け付けたら true。 */
    private val commit: (item: HomeItem, origin: DragOrigin, target: DropTarget) -> Boolean,
    /** フォルダの中から外へ出た（フォルダを閉じる）。 */
    private val onLeaveFolder: () -> Unit,
    /** アプリ一覧のピン留めの段から下へ出た（アプリ一覧を閉じて、ホームへ持ち出す）。 */
    private val onLeavePins: () -> Unit = {},
) {
    var item by mutableStateOf<HomeItem?>(null)
        private set
    var origin by mutableStateOf<DragOrigin?>(null)
        private set
    /** 長押ししたが、まだ動かしていない（メニューが出ている）。 */
    var pending by mutableStateOf(false)
        private set
    private val targetState = mutableStateOf<DropTarget>(DropTarget.Invalid)
    var target: DropTarget
        get() = targetState.value
        private set(value) {
            targetState.value = value
            if (value is DropTarget.Grid || value is DropTarget.DockSlot) lastPlace = value
        }
    /** 見た目の大きさ（px）。 */
    var visualSize by mutableStateOf(Size.Zero)
        private set
    /** ドラッグ中だけ、最後に空のページを足して見せる。 */
    var extraPage by mutableStateOf(false)
        private set
    /** 離して吸い込まれている途中。 */
    var settling by mutableStateOf(false)
        private set

    val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    private var pointerUpdates: Channel<Offset>? = null
    val scale = Animatable(1f)
    /** 持ち上げた絵の不透明度（フォルダへ入れたときだけ薄れて消える。フォルダの中の絵と二重に見えないように）。 */
    val alpha = Animatable(1f)

    private var grab = Offset.Zero
    private var pressPoint = Offset.Zero
    private var hoverJob: Job? = null
    private var reorderJob: Job? = null
    /** 待っている並べ替え（待ち時間の間に離したら、これで置く）。 */
    private data class RejectedCell(val items: List<HomeItem>, val page: Int, val cell: Cell, val cols: Int, val rows: Int)
    private var rejectedCell: RejectedCell? = null
    private var pendingTarget: DropTarget? = null
    /** 待っている重ねる相手（ページと相手の要素。大のフォルダの中でセルが変わっても同じ相手として待ち続ける）。 */
    private var hoverKey: Pair<Int, Long>? = null
    /** 最後に置き先にした、重ねる以外の置き場（重ねる相手が変わったとき、前の相手を取り消してここへ戻す）。 */
    private var lastPlace: DropTarget = DropTarget.Invalid
    /** 最後の指の位置（フォルダのページ送りのあと、指を動かさずに置き先を計算し直す）。 */
    private var lastPointer = Offset.Zero
    private var flipJob: Job? = null
    private var folderFlipJob: Job? = null
    private var rejectedWhileLocked = false
    private var onMoveBeyondSlop: (() -> Unit)? = null

    val isActive: Boolean get() = item != null

    /**
     * 長押しで持ち上げる。[visual] は元の見た目の位置（ルートの座標）、[pointer] は指の位置。
     * 少し動かしたら [onLeavePending]（メニューを閉じる）を呼んでドラッグに移る。
     */
    fun start(item: HomeItem, origin: DragOrigin, visual: Rect, pointer: Offset, onLeavePending: () -> Unit) {
        if (settling) return
        rejectedCell = null
        this.item = item
        this.origin = origin
        visualSize = visual.size
        grab = pointer - visual.topLeft
        pressPoint = pointer
        pending = true
        rejectedWhileLocked = false
        onMoveBeyondSlop = onLeavePending
        target = DropTarget.Invalid
        lastPlace = DropTarget.Invalid
        lastPointer = pointer
        val updates = Channel<Offset>(Channel.CONFLATED)
        pointerUpdates?.cancel()
        pointerUpdates = updates
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            offset.snapTo(visual.topLeft)
            for (position in updates) offset.snapTo(position)
        }
        scope.launch { alpha.snapTo(1f) }
        // ウィジェットは長押しではメニューだけ（見た目はそのまま）。動かし始めたら持ち上がる（マスター指摘 2026-12-20）
        scope.launch { if (item is WidgetItem) scale.snapTo(1f) else scale.animateTo(DRAG_LIFT_SCALE, fastScale()) }
    }

    fun move(pointer: Offset, slopPx: Float) {
        val current = item ?: return
        if (pending) {
            if (hypot(pointer.x - pressPoint.x, pointer.y - pressPoint.y) < slopPx) return
            if (locked()) {
                // ロック中は動かさない（FR-052）。1 回だけ拒否の触感
                if (!rejectedWhileLocked) haptics().reject()
                rejectedWhileLocked = true
                return
            }
            pending = false
            extraPage = true
            onMoveBeyondSlop?.invoke()
            if (current is WidgetItem) scope.launch { scale.animateTo(DRAG_LIFT_SCALE, fastScale()) }
        }
        pointerUpdates?.trySend(pointer - grab)
        lastPointer = pointer
        updateTarget(current, pointer)
        // フォルダの中・アプリ一覧の上ではホームのページを送らない（フォルダのページを送る）
        if (target is DropTarget.FolderSlot || geometry.pins != null) { flipJob?.cancel(); flipJob = null } else updateEdgeFlip(pointer)
    }

    private fun updateTarget(current: HomeItem, pointer: Offset) {
        val g = geometry
        g.actionTargets.entries.firstOrNull { it.value.contains(pointer) }?.let {
            cancelHover()
            target = DropTarget.Action(it.key)
            return
        }
        // アプリ一覧のピン留めの段の中: 並び替え。段より下へ出たら一覧を閉じてホームへ（戻っては来ない）
        g.pins?.let { pins ->
            val index = pins.indexAt(pointer)
            if (index != null) {
                val before = (target as? DropTarget.PinSlot)?.index ?: pins.fromIndex
                target = DropTarget.PinSlot(index)
                if (index != before) haptics().detent()
                return
            }
            g.pins = null
            target = DropTarget.Invalid
            onLeavePins()
        }
        val fromFolder = origin as? DragOrigin.Folder
        // 大のフォルダから持ち上げた中のアイコンを、そのフォルダの上で動かす: フォルダの中の並べ替え（マスター指摘 2026-12-19）
        if (fromFolder != null && g.folder == null) {
            largeFolderSlot(fromFolder.folderId, pointer)?.let { (_, index) ->
                cancelHover()
                target = DropTarget.FolderSlot(fromFolder.folderId, index)
                return
            }
        }
        val folder = g.folder
        if (fromFolder != null && folder != null && folder.folderId == fromFolder.folderId) {
            if (folder.grid.inflate(g.cellSize.width / 3).contains(pointer)) {
                target = DropTarget.FolderSlot(folder.folderId, folder.indexAt(pointer))
                updateFolderFlip(folder, pointer)
                return
            }
            folderFlipJob?.cancel(); folderFlipJob = null
            onLeaveFolder()
        }
        g.dockSlotAt(pointer)?.let { slot ->
            val occupant = layout().dock.getOrNull(slot)
            target = when {
                // 大のフォルダ・ウィジェットはドックに入らない
                current.span != Span() -> DropTarget.Invalid
                occupant == null || occupant.id == current.id -> DropTarget.DockSlot(slot)
                current is LeafItem && (occupant is LeafItem || occupant is FolderItem) -> DropTarget.Merge(null, slot, occupant.id)
                origin is DragOrigin.Dock -> DropTarget.DockSlot(slot) // ドックの中の入れ替え
                else -> DropTarget.Invalid
            }
            cancelHover()
            return
        }
        val page = pager.currentPage
        val pageItems = layout().pages.getOrNull(page)?.items.orEmpty()
        // 重ねてフォルダ（1×1 の要素の中心の近くで少し待つ）。指ではなく、持ち上げた絵の中心で見る（端を持っても、絵を重ねれば台になる）。
        // 台は今見えている位置で探す（並べ替えで隣へずれたアイコンにも重ねられる。マスター指摘 2026-12-18: 重ねてもフォルダが作れない）
        val dragCenter = pointer - grab + Offset(visualSize.width / 2, visualSize.height / 2)
        val under = g.cellUnder(dragCenter)
        val shown = displacedFor(page)
        // 同じ大きさのウィジェットの真ん中に、持ち上げた絵の中心を重ねて少し待つと、スタックの台になる（マスター指定 2026-12-20）。
        // 重ねている間は場所を空けない（空けると相手が逃げて、いつまでも重ならなかった。マスター指摘 2026-12-20）
        if (current is WidgetItem) {
            val host = pageItems.firstOrNull { o ->
                if (o !is WidgetItem || o.id == current.id || o.span != current.span) return@firstOrNull false
                val tl = g.cellTopLeft(shown[o.id] ?: o.cell)
                val w = g.cellSize.width * o.span.w
                val h = g.cellSize.height * o.span.h
                Rect(tl.x + w * STACK_EDGE, tl.y + h * STACK_EDGE, tl.x + w * (1 - STACK_EDGE), tl.y + h * (1 - STACK_EDGE)).contains(dragCenter)
            }
            if (host != null) {
                reorderJob?.cancel()
                pendingTarget = null
                hoverMerge(page, host.id, shown)
                return
            }
        }
        if (under != null && current is LeafItem) {
            // 大のフォルダ（2×2）は、どこに重ねても入る（並べ替えでどかせないので、置き場ではなく入れる先）
            val largeFolder = pageItems.firstOrNull { o ->
                o is FolderItem && o.large && (shown[o.id] ?: o.cell).let { c -> under.x in c.x until c.x + o.span.w && under.y in c.y until c.y + o.span.h }
            }
            val occupant = largeFolder ?: pageItems.firstOrNull { (shown[it.id] ?: it.cell) == under && it.span == Span() && it.id != current.id }
            if (occupant != null && (occupant is LeafItem || occupant is FolderItem) && (largeFolder != null || g.nearCellCenter(dragCenter, under, MERGE_ZONE))) {
                hoverMerge(page, occupant.id, shown)
                return
            }
        }
        val cell = g.cellFor(pointer - grab, current.span) ?: run { cancelHover(); target = DropTarget.Invalid; return }
        val current0 = target as? DropTarget.Grid
        if (current0 != null && current0.page == page && current0.cell == cell) { cancelHover(); pendingTarget = null; return }
        // ③: 同じセルへ場所を空けるのを待っている途中なら、指がぶれても待ちと計算をやり直さない（コードレビュー 2026-12-18）
        val waiting = pendingTarget as? DropTarget.Grid
        if (waiting != null && reorderJob?.isActive == true && waiting.page == page && waiting.cell == cell) return
        cancelHover()
        val originCell = (origin as? DragOrigin.Page)?.takeIf { it.page == page }?.cell
        // 置けない場所でも指の微動で同じ空き探索を繰り返さない。
        val rejected = rejectedCell
        val displaced = if (rejected != null && rejected.items === pageItems && rejected.page == page &&
            rejected.cell == cell && rejected.cols == g.cols && rejected.rows == g.rows
        ) null else {
            GridPlacement.makeRoom(pageItems, current.id, cell, current.span, g.cols, g.rows, originCell).also {
                if (it == null) rejectedCell = RejectedCell(pageItems, page, cell, g.cols, g.rows)
            }
        }
        val next = if (displaced == null) DropTarget.Invalid else DropTarget.Grid(page, cell, displaced)
        pendingTarget = null
        if (displaced.isNullOrEmpty()) {
            // 空いたセル（どかす物が無い）・置けない所はすぐ反映する
            target = next
        } else {
            // ほかのアイコンを動かすのは、指が少し止まってから（セルの境を通り過ぎるたびに並びが揺れないように。Pixel と同じ）
            pendingTarget = next
            reorderJob = scope.launch {
                delay(REORDER_DELAY_MS)
                target = next
                pendingTarget = null
            }
        }
    }

    /** 今のページの大のフォルダ [folderId] の上なら、そのフォルダの前の板の区画（左上 0〜右下 3）と、その区画の場所。 */
    private fun largeFolderSlot(folderId: Long, pointer: Offset): Pair<Rect, Int>? {
        val g = geometry
        val page = pager.currentPage
        val f = layout().pages.getOrNull(page)?.items?.firstOrNull { it.id == folderId } as? FolderItem ?: return null
        if (!f.large) return null
        val shown = displacedFor(page)[f.id] ?: f.cell
        val rect = Rect(g.cellTopLeft(shown), Size(g.cellSize.width * f.span.w, g.cellSize.height * f.span.h))
        val center = pointer - grab + Offset(visualSize.width / 2, visualSize.height / 2)
        // 外れたかはフォルダの外枠で、どの区画かは実際に描いている 4 区画（名前の行の下）の真ん中で決める
        // （外枠の真ん中で分けると、上の段の下の方が下の段になっていた。コードレビュー 2026-12-19）
        if (!rect.contains(center)) return null
        val area = g.largeFolderSlots.takeUnless { it.isEmpty }?.translate(rect.topLeft) ?: rect
        val col = if (center.x < area.center.x) 0 else 1
        val row = if (center.y < area.center.y) 0 else 1
        // 「+n」の区画には並べない（5 個以上なら前の 3 つの中で）
        val last = (if (f.contents.size > LARGE_FOLDER_SLOTS) LARGE_FOLDER_SLOTS - 2 else f.contents.size - 1).coerceAtLeast(0)
        val index = (row * 2 + col).coerceAtMost(last)
        val slot = Rect(
            Offset(area.left + area.width / 2 * (index % 2), area.top + area.height / 2 * (index / 2)),
            Size(area.width / 2, area.height / 2),
        )
        return slot to index
    }

    private fun cancelHover() {
        reorderJob?.cancel()
        reorderJob = null
        hoverJob?.cancel()
        hoverJob = null
        hoverKey = null
    }

    /** フォルダの中の端で止まったら、フォルダの隣のページへ送る（ホームの端と同じ待ち時間）。 */
    private fun updateFolderFlip(folder: FolderGeometry, pointer: Offset) {
        val zone = FOLDER_EDGE_ZONE_FRACTION * folder.grid.width
        val direction = when {
            pointer.x < folder.grid.left + zone -> -1
            pointer.x > folder.grid.right - zone -> 1
            else -> 0
        }
        if (direction == 0) {
            folderFlipJob?.cancel(); folderFlipJob = null
            return
        }
        if (folderFlipJob?.isActive == true) return
        folderFlipJob = scope.launch {
            delay(PAGE_FLIP_DELAY_MS)
            if (folder.flip(direction)) {
                haptics().detent()
                // ①: 送った先のページで、指を動かさなくても置き先を計算し直す（送り始めると行き先のページで数える）
                delay(FOLDER_FLIP_SETTLE_MS)
                val g = geometry.folder
                val t = target as? DropTarget.FolderSlot
                if (g != null && t != null && g.folderId == t.folderId) target = DropTarget.FolderSlot(t.folderId, g.indexAt(lastPointer))
            }
            folderFlipJob = null
        }
    }

    private fun updateEdgeFlip(pointer: Offset) {
        val ws = geometry.workspace
        val zone = EDGE_ZONE_FRACTION * ws.width
        val direction = when {
            ws.isEmpty || pointer.y > ws.bottom || pointer.y < ws.top -> 0
            pointer.x < ws.left + zone -> -1
            pointer.x > ws.right - zone -> 1
            else -> 0
        }
        if (direction == 0) {
            flipJob?.cancel(); flipJob = null
            return
        }
        if (flipJob?.isActive == true) return
        flipJob = scope.launch {
            delay(PAGE_FLIP_DELAY_MS)
            val next = pager.currentPage + direction
            if (next in 0 until pager.pageCount) {
                haptics().detent()
                pager.animateScrollToPage(next)
                item?.let { updateTarget(it, pointer) }
            }
            flipJob = null
        }
    }

    /** 指を離した。 */
    fun end() {
        pointerUpdates?.cancel()
        pointerUpdates = null
        val current = item ?: return
        if (reorderJob?.isActive == true) pendingTarget?.let { target = it }
        // ①: フォルダのページ送りの途中で離しても、行き先のページの位置で置く
        (target as? DropTarget.FolderSlot)?.let { t ->
            geometry.folder?.takeIf { it.folderId == t.folderId }?.let { g -> target = DropTarget.FolderSlot(t.folderId, g.indexAt(lastPointer)) }
        }
        pendingTarget = null
        cancelHover(); flipJob?.cancel(); flipJob = null; folderFlipJob?.cancel(); folderFlipJob = null
        val from = origin ?: return clear()
        if (pending) {
            // 動かさずに離した: 元に戻すだけ（メニューは出たまま）
            scope.launch { scale.animateTo(1f, fastScale()) }
            item = null
            pending = false
            geometry.pins = null
            return
        }
        val goal = target
        val accepted = goal != DropTarget.Invalid && commit(current, from, goal)
        val dest: Offset? = when {
            accepted && goal is DropTarget.Grid -> geometry.cellTopLeft(goal.cell)
            accepted && goal is DropTarget.DockSlot -> geometry.dockSlotRect(goal.index).let { slotTopLeft(it) }
            accepted && goal is DropTarget.Merge -> mergeDestination(goal)
            // 大のフォルダの中で並べ替えた: その区画へ吸い込まれる
            accepted && goal is DropTarget.FolderSlot && geometry.folder == null ->
                (origin as? DragOrigin.Folder)?.let { largeFolderSlot(it.folderId, lastPointer) }?.first?.let { slotTopLeft(it) }
            // 開いたフォルダの中で並べ替えた: その場所へ吸い込まれる
            accepted && goal is DropTarget.FolderSlot -> geometry.folder?.slot(goal.index)?.let { slotTopLeft(it) }
            // ピン留めの並び替え: 置いた位置へ吸い込まれる
            accepted && goal is DropTarget.PinSlot -> geometry.pins?.slot(goal.index)?.let { slotTopLeft(it) }
            // 上端の置き場へ落とした: どの置き場でも、その真ん中へ吸い込まれて消える（× とキャンセルだけで、ピン留め・非表示などは
            // その場で消えていた。レビュー 2026-12-22）
            accepted && goal is DropTarget.Action -> geometry.actionTargets[goal.action]?.let { slotTopLeft(it) }
            from is DragOrigin.Page && from.page == pager.currentPage -> geometry.cellTopLeft(from.cell)
            from is DragOrigin.Dock -> slotTopLeft(geometry.dockSlotRect(from.index))
            else -> null
        }
        if (accepted) haptics().drop() else haptics().reject()
        settling = true
        scope.launch {
            if (dest != null && !animationsRemoved()) {
                val shrink = accepted && (goal is DropTarget.Merge || goal is DropTarget.Action)
                // フォルダへ入れた: フォルダの中にはもう入れたアプリの絵が出ているので、吸い込まれながら薄れて消える
                if (accepted && goal is DropTarget.Merge) launch { alpha.animateTo(0f, fadeOut()) }
                launch { scale.animateTo(if (shrink) (if (goal is DropTarget.Merge) 0.4f else 0f) else 1f, fastScale()) }
                offset.snapTo(lastPointer - grab)
                offset.animateTo(dest, spatial())
            } else if (!animationsRemoved()) {
                // 戻る場所が見えていない（一覧・フォルダ・別のページから持ち出して置けなかった）: その場で縮みながら薄れる
                launch { scale.animateTo(REJECT_SHRINK, fastScale()) }
                alpha.animateTo(0f, fadeOut())
            }
            clear()
        }
    }

    private fun slotTopLeft(slot: Rect): Offset = Offset(slot.center.x - visualSize.width / 2, slot.center.y - visualSize.height / 2)

    private fun mergeDestination(goal: DropTarget.Merge): Offset? = when {
        goal.dockIndex != null -> slotTopLeft(geometry.dockSlotRect(goal.dockIndex))
        else -> layout().pages.getOrNull(goal.page ?: return null)?.items?.firstOrNull { it.id == goal.targetId }
            ?.let { geometry.cellTopLeft(goal.displaced[it.id] ?: it.cell) }
    }

    fun cancel() {
        pointerUpdates?.cancel()
        pointerUpdates = null
        cancelHover(); flipJob?.cancel(); folderFlipJob?.cancel()
        clear()
    }

    private fun clear() {
        item = null
        geometry.pins = null
        rejectedCell = null
        origin = null
        pending = false
        settling = false
        extraPage = false
        target = DropTarget.Invalid
        scope.launch { scale.snapTo(1f); alpha.snapTo(1f) }
    }

    /** 置く先の要素の扱い（場所を空けるアイコンの行き先・フォルダの台）。 */
    fun displacedFor(page: Int): Map<Long, Cell> = when (val t = target) {
        is DropTarget.Grid -> t.displaced.takeIf { t.page == page }
        is DropTarget.Merge -> t.displaced.takeIf { t.page == page }
        else -> null
    }.orEmpty()

    /** [targetId] の上で少し待ったら重ねる先にする（フォルダ・スタックの台）。 */
    private fun hoverMerge(page: Int, targetId: Long, shown: Map<Long, Cell>) {
        // ②: 相手が変わったら、前の相手への重ねを取り消す（隣へ移ってすぐ離すと、前のフォルダに入っていた。コードレビュー 2026-12-18）
        val merge = target as? DropTarget.Merge
        if (merge != null && merge.targetId != targetId) target = lastPlace
        if (hoverKey != page to targetId) {
            cancelHover()
            hoverKey = page to targetId
            hoverJob = scope.launch {
                delay(FOLDER_HOVER_MS)
                target = DropTarget.Merge(page, null, targetId, shown)
                haptics().detent()
            }
        }
        // 待っている間は今の置き先のまま（Invalid にすると、ここで離したとき元へ戻されていた）
    }

    fun mergeTargetId(): Long? = (target as? DropTarget.Merge)?.targetId

    companion object {
        /**
         * フォルダの台になる範囲（セルの中心の 40%。持ち上げた絵の中心で見る）。広いと、並べ替えたいのにフォルダ待ちで止まっていた（マスター指摘 2026-12-18）。
         */
        const val MERGE_ZONE = 0.4f
        /** スタックの台になる範囲（相手の各辺からこの割合を除いた真ん中）。 */
        const val STACK_EDGE = 0.25f
        /** 戻る場所が無いとき、薄れながら縮む大きさ。 */
        const val REJECT_SHRINK = 0.6f
        /** 指が止まってから、ほかのアイコンをずらすまでの時間。 */
        const val REORDER_DELAY_MS = 150L
        /** 端でページを送る幅（格子の幅に対する割合）。 */
        const val EDGE_ZONE_FRACTION = 0.07f
        /** フォルダの中でページを送る幅（フォルダの格子の幅に対する割合）。 */
        const val FOLDER_EDGE_ZONE_FRACTION = 0.12f
        /** フォルダのページ送りを始めてから、行き先のページで置き先を数え直すまで。 */
        const val FOLDER_FLIP_SETTLE_MS = 48L
    }
}

/** ウィジェットは格子の外へ出られない（大きさに合わせて置く先を決める）。 */
fun HomeItem.isWidget() = this is WidgetItem

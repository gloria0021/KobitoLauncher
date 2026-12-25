package jp.miyavi.android.kobitolauncher.feature.home

import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_TARGET_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderSlots
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderDimens
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import kotlinx.coroutines.CompletableDeferred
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
    /** 始まりの側の面の格子（1 面なら [workspace] と同じ）。 */
    var base by mutableStateOf(Rect.Zero)
    /** 2 面のとき（[Faces]）の、見えているページ。1 面なら null。 */
    var slots: (() -> List<PageSlot>)? = null
    /** 2 面のとき、[workspace] が指しているページ。 */
    var page by mutableIntStateOf(0)
        private set

    /** 2 面のとき、[point] の面のページを [workspace] にする。ホームのページの上でなければ false。1 面ならいつも true。 */
    fun focusAt(point: Offset): Boolean {
        val shown = slots?.invoke() ?: return true
        return focus(shown.firstOrNull { point.x >= it.from && point.x < it.to })
    }

    /** 2 面のとき、[target] のページを [workspace] にする。見えていなければ false。 */
    fun focusOn(target: Int): Boolean = focus(slots?.invoke()?.firstOrNull { it.page == target })

    private fun focus(slot: PageSlot?): Boolean {
        slot ?: return false
        if (page != slot.page) page = slot.page
        if (workspace != slot.grid) workspace = slot.grid
        return true
    }

    var cols by mutableStateOf(4)
    var rows by mutableStateOf(6)
    var dockSize by mutableStateOf(4)
    /** アプリ一覧から持ち上げたときの上端の置き場（出ていなければ空）。 */
    var actionTargets by mutableStateOf<Map<DragAction, Rect>>(emptyMap())
    /** 開いているフォルダの中の格子（並べ替え用）。閉じていれば null。 */
    var folder by mutableStateOf<FolderGeometry?>(null)
    /** アプリ一覧でピン留めのアプリを並び替えている間の、ピン留めの段（並び替えていなければ null）。 */
    var pins by mutableStateOf<PinGeometry?>(null)
    /** ホームのアイコンの大きさ・ドックのアイコンの大きさと、名前の分だけアイコンがセルの真ん中より上にある量（px）。 */
    var iconPx by mutableStateOf(0f)
    var dockIconPx by mutableStateOf(0f)
    var labelShift by mutableStateOf(0f)
    /** 大のフォルダの中のアイコンの大きさ（LargeFolder と同じ決め方）。 */
    val largeIconPx: Float get() = minOf(largeFolderSlots.width / 2 * FolderDimens.ICON_FILL, dockIconPx)

    /** アイコンの真ん中が [icon] に、大きさが [scale] 倍に見える、ホームの 1 マス分の箱（ドック・フォルダから持ち上げた絵をホームの大きさにそろえる）。 */
    fun homeBox(icon: Offset, scale: Float): Rect =
        Rect(icon + Offset(-cellSize.width / 2, labelShift * scale - cellSize.height / 2), cellSize)

    /** 大のフォルダの前の板の 2×2 の区画の範囲（2×2 のセルの左上から。描いた大のフォルダが知らせる。まだなければ空）。 */
    var largeFolderSlots by mutableStateOf(Rect.Zero)

    /** ページを送る端を見る範囲。2 面なら、見えている面を合わせた範囲（折り目では送らない）。 */
    fun edges(): Rect {
        slots ?: return workspace
        return Rect(0f, workspace.top, screenWidth, workspace.bottom)
    }
    var screenWidth = 0f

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
        // 2 面では、一覧の横にホームがある。横へ出たら持ち出し
        if (point.x < first.x - from.width || point.x > first.x + (columns + 1) * from.width) return null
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
    /** 縮んで消えるときのばね（0 を越えて行き過ぎない、標準のスキーム）。 */
    private val vanish: () -> FiniteAnimationSpec<Float> = { LargeMotionScheme.defaultSpatialSpec() },
    /** 離したときに配置を変える。受け付けたら true。 */
    private val commit: (item: HomeItem, origin: DragOrigin, target: DropTarget) -> Boolean,
    /** フォルダの中から外へ出た（フォルダを閉じる）。 */
    private val onLeaveFolder: () -> Unit,
    /** アプリ一覧のピン留めの段から下へ出た（アプリ一覧を閉じて、ホームへ持ち出す）。 */
    private val onLeavePins: () -> Unit = {},
    /** 次のページがある向き（右が 1。右から左へ書く言語では左なので -1）。 */
    private val forward: () -> Float = { 1f },
    /** 重ねたアプリが、フォルダの中の場所に着いた。 */
    private val onAbsorb: (item: HomeItem) -> Unit = {},
    /** フォルダの中から外へ持ち出した。 */
    private val onTakeOut: (folderId: Long) -> Unit = {},
    /** 2 面のとき、画面の端で隣へ送る（-1 / 1）。送れたら true。 */
    private val turn: suspend (Int) -> Boolean = { false },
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

    /** ピン留めを外したアプリが、段の元の場所で跳ねて消えている途中（置き場は先に引っ込める）。 */
    var warping by mutableStateOf(false)
        private set

    val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    private var pointerUpdates: Channel<Offset>? = null
    val scale = Animatable(1f)
    /** 持ち上げた絵の不透明度（フォルダへ入れたときだけ薄れて消える。フォルダの中の絵と二重に見えないように）。 */
    val alpha = Animatable(1f)
    /** 持ち上げた絵の名前の濃さ（名前を出さない所との間で出し入れする）。 */
    val label = Animatable(1f)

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
    /** かぶっている重ねられる相手（要素と、今見えている場所）と、どちら側から入ってきたか（相手の真ん中から見た向き。[passed]）。 */
    private var approachId: Pair<Long, Cell>? = null
    private var approachFrom = Offset.Zero
    /** 1 つ前の、持ち上げた絵の真ん中（[approachFrom] を決める）。 */
    private var previousCenter = Offset.Zero
    /** ドックの中で、待っている間に離したときの置き先（入れ替え）。 */
    private var dockPending: DropTarget? = null
    /** 最後に置き先にした、重ねる以外の置き場（重ねる相手が変わったとき、前の相手を取り消してここへ戻す）。 */
    private var lastPlace: DropTarget = DropTarget.Invalid
    /** 最後の指の位置（フォルダのページ送りのあと、指を動かさずに置き先を計算し直す）。 */
    private var lastPointer = Offset.Zero
    private var flipJob: Job? = null
    private var folderFlipJob: Job? = null
    private var rejectedWhileLocked = false
    private var onMoveBeyondSlop: (() -> Unit)? = null

    val isActive: Boolean get() = item != null

    /** 今、置き先にしているページ。 */
    private val pageNow: Int get() = if (geometry.slots == null) pager.currentPage else geometry.page

    /**
     * 長押しで持ち上げる。[visual] は元の見た目の位置（ルートの座標）、[pointer] は指の位置。
     * 少し動かしたら [onLeavePending]（メニューを閉じる）を呼んでドラッグに移る。
     */
    fun start(
        item: HomeItem, origin: DragOrigin, visual: Rect, pointer: Offset,
        /** 持ち上げる前の、[visual] に描いたときの大きさに対する倍率と、名前が見えていたか。 */
        fromScale: Float = 1f, fromLabel: Boolean = true,
        onLeavePending: () -> Unit,
    ) {
        if (settling) return
        rejectedCell = null
        approachId = null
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
        scope.launch { 
            if (item is WidgetItem) scale.snapTo(1f) else {
                scale.snapTo(fromScale)
                scale.animateTo(DRAG_LIFT_SCALE, fastScale())
            }
        }
        scope.launch {
            label.snapTo(if (fromLabel) 1f else 0f)
            label.animateTo(1f, fadeOut())
        }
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
        previousCenter = lastPointer - grab + Offset(visualSize.width / 2, visualSize.height / 2)
        lastPointer = pointer
        val inFolder = target is DropTarget.FolderSlot
        updateTarget(current, pointer)
        // フォルダの外へ出た: 持ち上げた絵がぽんと弾み、フォルダも反動で弾む
        val folderFrom = (origin as? DragOrigin.Folder)?.folderId
        if (inFolder && target !is DropTarget.FolderSlot && folderFrom != null && !animationsRemoved()) {
            scope.launch { scale.animateTo(DRAG_LIFT_SCALE, fastScale(), initialVelocity = TAKE_OUT_KICK) }
            onTakeOut(folderFrom)
        }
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
        val onHome = g.focusAt(pointer - grab + Offset(visualSize.width / 2, visualSize.height / 2))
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
        (origin as? DragOrigin.Dock)?.let { from ->
            if (g.dockSlotAt(pointer) != null) {
                updateWithinDock(current, from.index, pointer)
                return
            }
        }
        g.dockSlotAt(pointer)?.let { slot ->
            val occupant = layout().dock.getOrNull(slot)
            target = when {
                // 大のフォルダ・ウィジェットはドックに入らない
                current.span != Span() -> DropTarget.Invalid
                occupant == null || occupant.id == current.id -> DropTarget.DockSlot(slot)
                current is LeafItem && (occupant is LeafItem || occupant is FolderItem) -> DropTarget.Merge(null, slot, occupant.id)
                else -> DropTarget.Invalid
            }
            cancelHover()
            return
        }
        // 2 面で、ホームでない面（カレンダー・フィード・アプリ一覧）の上
        if (!onHome) { cancelHover(); target = DropTarget.Invalid; return }
        val page = pageNow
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
        // 重ねられる相手の手前側では、どれだけゆっくりでも途中で止まっても、相手はよけない。真ん中を通り過ぎたらよける。
        // 時間で決めると（少し止まったらよける）、ゆっくり運ぶほど真ん中に届く前によけられて重ならなかった（マスター指摘 2026-12-22）
        val host = approachHost(current, pageItems, shown, dragCenter)
        val near = if (host != null) !passed(host.first, host.second, dragCenter) else { approachId = null; false }
        // 重ねるのをやめて外へ出た: 前の置き先の見え方へ戻す
        if (target is DropTarget.Merge) target = lastPlace
        // ③: 同じセルへの置き先をもう決めてあれば、指がぶれても計算をやり直さない（コードレビュー 2026-12-18）
        val waiting = pendingTarget as? DropTarget.Grid
        if (waiting != null && waiting.page == page && waiting.cell == cell) {
            if (near) reorderJob?.cancel() else if (reorderJob?.isActive != true) reorderAfterRest(waiting)
            return
        }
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
        // 相手がよける・よけた相手が戻る置き先か
        val movesHost = host != null && displaced != null && (host.first.first in displaced || host.first.first in shown)
        when {
            // 手前側: 見え方は変えない。ここで離したら、この置き先にする
            near && movesHost -> pendingTarget = next
            // 空いたセル（どかす物が無い）・置けない所はすぐ反映する
            displaced.isNullOrEmpty() && !movesHost -> target = next
            // ほかのアイコンを動かすのは、指が少し止まってから（セルの境を通り過ぎるたびに並びが揺れないように。Pixel と同じ）
            else -> reorderAfterRest(next)
        }
    }

    /** 指が少し止まったら [next] に置き先を変える（呼び直すと待ち直す）。 */
    private fun reorderAfterRest(next: DropTarget) {
        reorderJob?.cancel()
        pendingTarget = next
        reorderJob = scope.launch {
            delay(REORDER_DELAY_MS)
            target = next
            pendingTarget = null
        }
    }

    /**
     * ドックの中で動かしている。隣へ運ぶと入れ替わり（相手が元の場所へずれて見える）、相手の真ん中で少し止めるとフォルダになる
     * （ホームの格子と同じ分け方。以前はアプリの上に来た瞬間にフォルダになり、入れ替えられなかった。マスター指摘 2026-12-22）。
     * 相手の手前側ではずれず、真ん中を通り過ぎたらずれる。待っている間・手前側で離したら入れ替える。場所は指ではなく持ち上げた絵の真ん中で、相手は今見えている場所で見る（ずれた相手にも重ねられる）。
     */
    private fun updateWithinDock(current: HomeItem, from: Int, pointer: Offset) {
        val g = geometry
        val width = g.dock.width / g.dockSize
        val centerX = pointer.x - grab.x + visualSize.width / 2
        val slot = floor((centerX - g.dock.left) / width).toInt().coerceIn(0, g.dockSize - 1)
        val dock = layout().dock
        val shift = dockShift()
        val shifted = shift?.let { (id, _) -> dock.indexOfFirst { it?.id == id } } ?: -1
        val occupant = when {
            shift != null && slot == shift.second -> dock.getOrNull(shifted)
            slot == shifted -> null
            else -> dock.getOrNull(slot)?.takeIf { it.id != current.id }
        }
        val swap = DropTarget.DockSlot(slot)
        if (occupant == null) {
            cancelHover()
            approachId = null
            target = swap
            return
        }
        val distance = kotlin.math.abs(centerX - g.dockSlotRect(slot).center.x)
        val canMerge = current is LeafItem && (occupant is LeafItem || occupant is FolderItem)
        val merging = canMerge && distance < width * MERGE_ZONE / 2
        val near = !passed(occupant.id to Cell(slot, 0), g.dockSlotRect(slot).center, Offset(centerX, g.dock.center.y), horizontal = true)
        if (merging && (target as? DropTarget.Merge)?.targetId == occupant.id) return
        // 真ん中に入る前・手前側では、この相手がずれて見えていればそのまま、そうでなければ元の並びに見せる
        val calm = DropTarget.DockSlot(if (shift?.first == occupant.id) shifted else from)
        if (!merging && near) {
            cancelHover()
            target = calm
            dockPending = swap
            return
        }
        if (!merging && target == swap) return
        val key = (if (merging) DOCK_MERGE else DOCK_SWAP) to occupant.id
        if (hoverKey == key) return
        cancelHover()
        hoverKey = key
        target = calm
        dockPending = swap
        hoverJob = scope.launch {
            delay(if (merging) FOLDER_HOVER_MS else REORDER_DELAY_MS)
            dockPending = null
            target = if (merging) DropTarget.Merge(null, slot, occupant.id, mapOf(occupant.id to Cell(slot, 0))) else swap
            if (merging) haptics().detent()
        }
    }

    /** ドックで、入れ替わる相手をずらして見せる場所（要素の id → 番号）。 */
    fun dockShift(): Pair<Long, Int>? {
        val from = (origin as? DragOrigin.Dock)?.index ?: return null
        (target as? DropTarget.Merge)?.let { m ->
            return m.displaced[m.targetId]?.takeIf { m.dockIndex != null && layout().dock.getOrNull(it.x)?.id != m.targetId }?.let { m.targetId to it.x }
        }
        val to = (target as? DropTarget.DockSlot)?.index?.takeIf { it != from } ?: return null
        val occupant = layout().dock.getOrNull(to)?.takeIf { it.id != item?.id } ?: return null
        return occupant.id to from
    }

    /**
     * 重ねられる相手 [host]（要素と、今見えている場所。よけて場所が変われば数え直す）の真ん中 [at] を、入ってきた側から見て通り過ぎたか。
     * 位置だけで決め、速さや止まった時間は見ない。
     */
    private fun passed(host: Pair<Long, Cell>, at: Offset, center: Offset, horizontal: Boolean = false): Boolean {
        if (approachId != host) {
            approachId = host
            approachFrom = previousCenter - at
        }
        val d = center - at
        return d.x * approachFrom.x + (if (horizontal) 0f else d.y * approachFrom.y) < 0f
    }

    /** 持ち上げた絵がかぶっている、重ねられる相手（同じ大きさのウィジェット・アプリ・フォルダ）のうち一番近いものと、その真ん中。 */
    private fun approachHost(current: HomeItem, items: List<HomeItem>, shown: Map<Long, Cell>, center: Offset): Pair<Pair<Long, Cell>, Offset>? {
        val g = geometry
        return items.mapNotNull { o ->
            val can = o.id != current.id && if (current is WidgetItem) o is WidgetItem && o.span == current.span
            else current is LeafItem && (o is LeafItem || o is FolderItem)
            if (!can) return@mapNotNull null
            val size = Size(g.cellSize.width * o.span.w, g.cellSize.height * o.span.h)
            val at = shown[o.id] ?: o.cell
            val middle = Rect(g.cellTopLeft(at), size).center
            val d = middle - center
            if (kotlin.math.abs(d.x) >= size.width || kotlin.math.abs(d.y) >= size.height) null else (o.id to at) to middle
        }.minByOrNull { (it.second - center).getDistance() }
    }

    /** 今のページの大のフォルダ [folderId] の上なら、そのフォルダの前の板の区画（左上 0〜右下 3）と、その区画の場所。 */
    private fun largeFolderSlot(folderId: Long, pointer: Offset): Pair<Rect, Int>? {
        val g = geometry
        val page = pageNow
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
        dockPending = null
        pendingTarget = null
    }

    /** フォルダの中の端で止まったら、フォルダの隣のページへ送る（ホームの端と同じ待ち時間）。 */
    private fun updateFolderFlip(folder: FolderGeometry, pointer: Offset) {
        val zone = FOLDER_EDGE_ZONE_FRACTION * folder.grid.width
        val direction = when {
            pointer.x < folder.grid.left + zone -> -1
            pointer.x > folder.grid.right - zone -> 1
            else -> 0
        } * forward().toInt()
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
        val ws = geometry.edges()
        val zone = EDGE_ZONE_FRACTION * geometry.workspace.width
        val direction = when {
            ws.isEmpty || pointer.y > ws.bottom || pointer.y < ws.top -> 0
            pointer.x < ws.left + zone -> -1
            pointer.x > ws.right - zone -> 1
            else -> 0
        } * forward().toInt()
        if (direction == 0) {
            flipJob?.cancel(); flipJob = null
            return
        }
        if (flipJob?.isActive == true) return
        flipJob = scope.launch {
            delay(PAGE_FLIP_DELAY_MS)
            val next = pager.currentPage + direction
            if (geometry.slots != null) {
                if (turn(direction)) { haptics().detent(); item?.let { updateTarget(it, lastPointer) } }
            } else if (next in 0 until pager.pageCount) {
                haptics().detent()
                pager.animateScrollToPage(next)
                item?.let { updateTarget(it, pointer) }
            }
            flipJob = null
        }
    }

    /** 端末に指を取り上げられた・ホームが隠れた。どこにも置かず、元の場所へ戻す。 */
    fun cancel() {
        if (item == null || settling) return
        cancelHover()
        if (!pending) target = DropTarget.Invalid
        end(quiet = true)
    }

    /** 指を離した。[quiet] なら、置けなかった触感を鳴らさない。 */
    fun end(quiet: Boolean = false) {
        pointerUpdates?.cancel()
        pointerUpdates = null
        val current = item ?: return
        pendingTarget?.let { target = it }
        dockPending?.let { target = it }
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
        val pinned = geometry.pins
        if (goal == DropTarget.Action(DragAction.Pin) && pinned != null && !animationsRemoved()) {
            warpOut(current, from, goal, pinned.from)
            return
        }
        // 入る場所は、入れる前の中身から決める
        val merging = (goal as? DropTarget.Merge)?.let { mergeLanding(it, current) }
        val accepted = goal != DropTarget.Invalid && commit(current, from, goal)
        val landing: Landing? = when {
            accepted && goal is DropTarget.Grid -> cellLanding(goal.cell, current)
            accepted && goal is DropTarget.DockSlot -> dockLanding(goal.index)
            accepted && goal is DropTarget.Merge -> merging
            // 大のフォルダの中で並べ替えた: その区画へ吸い込まれる
            accepted && goal is DropTarget.FolderSlot && geometry.folder == null ->
                (origin as? DragOrigin.Folder)?.let { largeFolderSlot(it.folderId, lastPointer) }?.first?.let { iconLanding(it.center, largeScale(), label = false) }
            // 開いたフォルダの中で並べ替えた: その場所へ吸い込まれる
            accepted && goal is DropTarget.FolderSlot -> geometry.folder?.slot(goal.index)?.let { Landing(slotTopLeft(it)) }
            // ピン留めの並び替え: 置いた位置へ吸い込まれる
            accepted && goal is DropTarget.PinSlot -> geometry.pins?.slot(goal.index)?.let { Landing(slotTopLeft(it)) }
            // 上端の置き場へ落とした: どの置き場でも、その真ん中へ吸い込まれて消える（× とキャンセルだけで、ピン留め・非表示などは
            // その場で消えていた。レビュー 2026-12-22）
            accepted && goal is DropTarget.Action -> geometry.actionTargets[goal.action]?.let { Landing(slotTopLeft(it), scale = 0f) }
            from is DragOrigin.Page && (if (geometry.slots == null) from.page == pager.currentPage else geometry.focusOn(from.page)) -> cellLanding(from.cell, current)
            from is DragOrigin.Dock -> dockLanding(from.index)
            else -> null
        }
        if (accepted) haptics().drop() else if (!quiet) haptics().reject()
        settling = true
        // 小さいものだけ弾ませる（大きいものは弾ませない。AGENTS.md 2.8）
        val small = current.span == Span()
        val absorbed = accepted && goal is DropTarget.Merge && current is LeafItem
        val placed = accepted && small && (goal is DropTarget.Grid || goal is DropTarget.DockSlot)
        scope.launch {
            if (landing != null && !animationsRemoved()) {
                offset.snapTo(lastPointer - grab)
                launch { label.animateTo(if (landing.label) 1f else 0f, fadeOut()) }
                if (landing.vanish) launch { alpha.animateTo(0f, fadeOut()) }
                val near = visualSize.width * LAND_NEAR
                val arrived = CompletableDeferred<Unit>()
                fun check() {
                    val sized = placed || kotlin.math.abs(scale.value - landing.scale) < LAND_SIZED
                    if (sized && (offset.value - landing.topLeft).getDistance() < near) arrived.complete(Unit)
                }
                val glide = launch { offset.animateTo(landing.topLeft, spatial()) { check() } }
                val shrink = if (placed) null else launch { scale.animateTo(landing.scale, fastScale()) { check() } }
                launch { glide.join(); shrink?.join(); arrived.complete(Unit) }
                when {
                    // フォルダへ入れた: 中の場所に着いた瞬間に、中の絵と入れ替わってフォルダが弾む
                    absorbed -> {
                        arrived.await()
                        glide.cancel()
                        shrink?.cancel()
                        onAbsorb(current)
                    }
                    // 置いた: 着いた勢いで少しつぶれ、弾んで元の大きさに落ち着く
                    placed -> {
                        arrived.await()
                        scale.animateTo(1f, fastScale(), initialVelocity = LAND_KICK)
                        glide.join()
                    }
                    else -> glide.join()
                }
            } else if (!animationsRemoved()) {
                // 戻る場所が見えていない（一覧・フォルダ・別のページから持ち出して置けなかった）: その場で縮みながら薄れる
                launch { scale.animateTo(REJECT_SHRINK, fastScale()) }
                alpha.animateTo(0f, fadeOut())
            }
            clear()
        }
    }

    /** 離した絵の行き先（箱の左上）と、そこでの大きさ・名前を出すか・薄れて消えるか。 */
    private class Landing(val topLeft: Offset, val scale: Float = 1f, val label: Boolean = true, val vanish: Boolean = false)

    /** 箱ではなくアイコンの真ん中が [icon] に来る行き先（名前の分、アイコンは箱の真ん中より上にある）。 */
    private fun iconLanding(icon: Offset, scale: Float = 1f, label: Boolean = true, vanish: Boolean = false): Landing =
        Landing(icon + Offset(-visualSize.width / 2, geometry.labelShift * scale - visualSize.height / 2), scale, label, vanish)

    private fun cellLanding(cell: Cell, item: HomeItem): Landing {
        val g = geometry
        // 左上ではなく真ん中を合わせる（持ち上げた絵の箱がセルと違う大きさだと、置いた瞬間に絵が飛んだ）
        return Landing(slotTopLeft(Rect(g.cellTopLeft(cell), Size(g.cellSize.width * item.span.w, g.cellSize.height * item.span.h))))
    }

    private fun dockLanding(index: Int): Landing = iconLanding(geometry.dockSlotRect(index).center, label = false)

    /** ホームのアイコンに対する、大のフォルダの中のアイコンの大きさ。 */
    private fun largeScale(): Float = geometry.let { g -> if (g.iconPx > 0f && g.largeIconPx > 0f) g.largeIconPx / g.iconPx else 1f }

    /** 重ねた相手の中の、入る場所。入りきらないフォルダなら、板の真ん中へ小さくなって消える。 */
    private fun mergeLanding(goal: DropTarget.Merge, item: HomeItem): Landing? {
        val g = geometry
        val dockAt = goal.dockIndex?.let { g.dockSlotRect(it).center }
        val host = if (dockAt != null) layout().dock.firstOrNull { it?.id == goal.targetId }
        else layout().pages.getOrNull(goal.page ?: return null)?.items?.firstOrNull { it.id == goal.targetId }
        host ?: return null
        val cell = goal.displaced[host.id] ?: host.cell
        if (item is WidgetItem || g.iconPx <= 0f) {
            return Landing(if (dockAt != null) slotTopLeft(Rect(dockAt, 0f)) else cellLanding(cell, host).topLeft, scale = 0.4f, vanish = true)
        }
        val inside = (host as? FolderItem)?.contents?.count { it.id != item.id } ?: 1
        if (host is FolderItem && host.large) {
            val area = g.largeFolderSlots.translate(g.cellTopLeft(cell))
            val full = inside >= LARGE_FOLDER_SLOTS
            val slot = inside.coerceAtMost(LARGE_FOLDER_SLOTS - 1)
            val at = Offset(area.left + area.width * (0.25f + 0.5f * (slot % 2)), area.top + area.height * (0.25f + 0.5f * (slot / 2)))
            return iconLanding(at, largeScale() * if (full) SWALLOW else 1f, label = false, vanish = full)
        }
        val icon = dockAt ?: (g.cellTopLeft(cell) + Offset(g.cellSize.width / 2, g.cellSize.height / 2 - g.labelShift))
        // 台として膨らんで見えている大きさに合わせる
        val px = (if (dockAt != null) g.dockIconPx else g.iconPx) * FOLDER_TARGET_SCALE
        val full = inside >= FolderSlots.SHOWN
        return iconLanding(icon + FolderSlots.offset(inside, inside + 1) * px, FolderSlots.TILE * px / g.iconPx * if (full) SWALLOW else 1f, label = false, vanish = full)
    }

    /**
     * ピン留めを外す（マスター指定 2026-12-22）。一覧の元の場所まで飛ばず、段の元の場所 [slot] へ戻ってぴょんと膨らみ、縮んで消える。
     * 消えてから外し、一覧の 50 音順の場所に現れるのはアプリ一覧の側（AppDrawerSheet の arrivingKey）。
     */
    private fun warpOut(current: HomeItem, from: DragOrigin, goal: DropTarget, slot: Rect) {
        haptics().drop()
        settling = true
        warping = true
        scope.launch {
            try {
                offset.snapTo(lastPointer - grab)
                val near = slot.width * WARP_NEAR
                val arrived = CompletableDeferred<Unit>()
                val back = launch {
                    offset.animateTo(slotTopLeft(slot), spatial()) { if ((value - targetValue).getDistance() < near) arrived.complete(Unit) }
                    arrived.complete(Unit)
                }
                arrived.await()
                // 膨らみきった所で、止まるのを待たずにその速さから縮む
                val popped = CompletableDeferred<Unit>()
                val pop = launch {
                    scale.animateTo(WARP_POP, fastScale()) { if (value >= WARP_POP) popped.complete(Unit) }
                    popped.complete(Unit)
                }
                popped.await()
                pop.cancel()
                scale.animateTo(0f, vanish())
                back.cancel()
            } finally {
                // 途中で画面が作り直されても、外すことは必ず行う
                commit(current, from, goal)
            }
            clear()
        }
    }

    private fun slotTopLeft(slot: Rect): Offset = Offset(slot.center.x - visualSize.width / 2, slot.center.y - visualSize.height / 2)

    private fun clear() {
        item = null
        geometry.pins = null
        rejectedCell = null
        origin = null
        pending = false
        settling = false
        warping = false
        extraPage = false
        target = DropTarget.Invalid
        scope.launch { scale.snapTo(1f); alpha.snapTo(1f); label.snapTo(1f) }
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
        /** ドックの中で待っている相手の印（[hoverKey] のページの代わり）。 */
        private const val DOCK_SWAP = -1
        private const val DOCK_MERGE = -2
        /** スタックの台になる範囲（相手の各辺からこの割合を除いた真ん中）。 */
        const val STACK_EDGE = 0.25f
        /** ピン留めを外すとき、段で膨らむ大きさと、段の元の場所に着いたとみなす近さ（タイルの幅に対する割合）。 */
        const val WARP_POP = 1.3f
        const val WARP_NEAR = 0.15f
        /** 着いたとみなす近さ（箱の幅に対する割合）と大きさの差。置いたときにつぶれる勢い・フォルダから出たときに膨らむ勢い（倍/秒）。 */
        const val LAND_NEAR = 0.05f
        const val LAND_SIZED = 0.05f
        const val LAND_KICK = -5f
        const val TAKE_OUT_KICK = 5f
        /** 入りきらないフォルダへ入れるとき、中の小さなアイコンよりさらに縮む割合。 */
        const val SWALLOW = 0.5f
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

package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderSlots
import jp.miyavi.android.kobitolauncher.core.designsystem.SmallFolderRatio
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** ばねの硬さと弾み（M3 の動きのトークンから取る）。 */
class SpringLaw(val stiffness: Float, val damping: Float) {
    companion object {
        fun of(spec: FiniteAnimationSpec<Float>) = (spec as? SpringSpec<Float>)?.let { SpringLaw(it.stiffness, it.dampingRatio) } ?: SpringLaw(380f, 0.8f)
    }
}

/** 1 コマずつ進めるばね。途中で行き先が変わっても、今の速さから続く。 */
internal class SpringValue(var x: Float) {
    var v = 0f
    var to = x

    /** 動いていたら true。 */
    fun step(dt: Float, law: SpringLaw, still: Float = 0.0008f): Boolean {
        if (x == to && v == 0f) return false
        val h = dt / SUBSTEPS
        repeat(SUBSTEPS) {
            v += (law.stiffness * (to - x) - 2f * law.damping * sqrt(law.stiffness) * v) * h
            x += v * h
        }
        if (abs(to - x) < still && abs(v) < still * 12f) { x = to; v = 0f }
        return x != to || v != 0f
    }

    fun snap(value: Float = to) { x = value; to = value; v = 0f }

    private companion object { const val SUBSTEPS = 4 }
}

/**
 * 小のフォルダの長押しで広がる列の、形と動き（specs/004-smart-folder。モック kobitolauncher-smart-folder）。
 * フォルダの前の板が列の面へ伸び、板の小さなアイコンがそのまま列の場所へ飛ぶ。指の割合で選び、選んだ所だけ広がって板ごと持ち上がる。
 *
 * 画面の座標（px）で持つ。右から左へ書く言語では、中では左右を裏返して計算し、出すときに戻す（[flip]）。
 * 値はフレームごとに [step] で進め、描く所で [watch] を呼んで読む（再構成しない）。
 */
class SlideRow(private val m: Metrics, ids: List<Long>, private val laws: Laws) {
    /**
     * [face] はフォルダの絵（アイコンの大きさの正方形）、[top] は列が越えてはいけない上の端、[icon] は列のアイコンの大きさ、
     * [label] は名前の行の高さ、[dp] は 1dp の px、[round] はアイコンの形の角の丸み（大きさに対する割合。0.5 で丸）。
     */
    class Metrics(val width: Float, val top: Float, val face: Rect, val icon: Float, val label: Float, val dp: Float, val rtl: Boolean, val round: Float = 0.5f)
    class Laws(val fast: SpringLaw, val normal: SpringLaw)

    /** 列の 1 つ。[x]〜[size] は、今描くアイコンの真ん中と大きさ。 */
    class Cell internal constructor(val id: Long) {
        internal val fly = SpringValue(0f)
        internal val pick = SpringValue(0f)
        internal val wide = SpringValue(0f)
        internal var delay = 0f
        internal var left = 0f
        /** 列に並んだときのアイコンの真ん中の高さと、板のふくらみまでの半分の幅。 */
        internal var at = 0f
        internal var wrap = 0f
        /** 選んだときに要る名前の幅（px）。 */
        var nameWidth = 0f
        var x = 0f; internal set
        var y = 0f; internal set
        var size = 0f; internal set
        /** 名前の真ん中（列に並んだときの場所）。 */
        var nameX = 0f; internal set
        var nameY = 0f; internal set
        /** 選んでいる度合い（0〜1。弾みで少し越える）と、フォルダから列へ飛んだ割合。 */
        val picked: Float get() = pick.x
        val flown: Float get() = fly.x
    }

    var cells = ids.map(::Cell); private set
    private val open = SpringValue(0f)
    private val near = SpringValue(0f)
    private val carry = SpringValue(0f)
    private var tick by mutableIntStateOf(0)

    private val dp get() = m.dp
    val height = PAD_TOP * dp + m.icon + GAP * dp + m.label + PAD_BOTTOM * dp
    private val cellMin = max(CELL_MIN * dp, m.icon + 11f * dp)
    private val face = flip(m.face)

    /** 開ききったときの列。 */
    var row = place(); private set
    /** 選んでいる番号（無ければ -1）。 */
    var selected = -1; private set
    /** 列から外れている（離しても開かない）度合い。0 なら外れていない。 */
    var away = 0f; private set
    val out: Boolean get() = away > 0f || outside
    private var outside = false
    /** 指の位置（裏返した座標）と、列の中の割合。 */
    private var finger = face.center.x
    private var along = 0f
    private var shown = 0f
    /** 触り直した所（指の割合と、そのときの列の割合）。長押しから続けてなぞる間は無い。 */
    private var hold: Pair<Float, Float>? = null
    /** 運んでいる間の、フォルダの絵の真ん中と大きさ（元の絵に対する倍率）。 */
    private var carryTo = face.center
    private var carryScale = 1f

    /** 列のアイコンの大きさ（px）。 */
    val iconSize: Float get() = m.icon
    /** 今の開き具合（0〜1。弾みで少し越える）。 */
    val progress: Float get() = open.x
    /** 後ろのホームが奥へ引く度合い。 */
    val depth: Float get() = open.x.coerceIn(0f, 1f)

    fun watch() { tick }

    private fun flip(x: Float) = if (m.rtl) m.width - x else x
    private fun flip(r: Rect) = if (m.rtl) Rect(m.width - r.right, r.top, m.width - r.left, r.bottom) else r

    private fun place(): Rect {
        val w = min(cells.size * CELL_WIDE * dp + SIDE * 2 * dp, m.width - EDGE * 2 * dp)
        val left = (face.center.x - w / 2f).coerceIn(EDGE * dp, max(EDGE * dp, m.width - EDGE * dp - w))
        // 指の上に浮かせる。上に場所が無ければ、画面の中に収まる所まで下げる
        val top = max(m.top + HUMP * dp, face.center.y - (FINGER + DRIP) * dp - height)
        return Rect(left, top, left + w, top + height)
    }

    /** 中のアプリが変わった（アンインストール・非表示）。残ったものは今の場所から詰まる。 */
    fun sync(ids: List<Long>) {
        if (ids.size == cells.size && ids.indices.all { ids[it] == cells[it].id }) return
        val was = cells.getOrNull(selected)?.id
        val old = cells.associateBy { it.id }
        cells = ids.map { old[it] ?: Cell(it).apply { fly.to = open.to } }
        row = place()
        choose(ids.indexOf(was))
        tick++
    }

    /** 長押しされた。[at] の近くのアイコンから順に飛び出す。 */
    fun spread(at: Offset) {
        finger = flip(at.x); hold = null; outside = false; away = 0f
        along = fraction(); if (open.x <= 0.01f) shown = along
        open.to = 1f; near.to = 1f; carry.to = 0f
        cells.forEachIndexed { i, c ->
            val far = abs(row.left + row.width * (i + 0.5f) / cells.size - finger) / m.width
            c.delay = if (c.fly.x > 0.05f) 0f else far * STAGGER + if (i >= FolderSlots.SHOWN) LATE else 0f
            c.fly.to = 1f
        }
        layout()
    }

    /** 開いたままの列を触り直した。指の下のアプリを選ぶ。列の外なら false。 */
    fun touch(at: Offset): Boolean {
        val x = flip(at.x)
        if (x < row.left || x > row.right || at.y < row.top - (HUMP + 4f) * dp || at.y > row.bottom + DRIP * dp) return false
        val i = cells.indices.minByOrNull { abs(cells[it].left + cells[it].wide.x / 2f - x) } ?: return false
        finger = x; near.to = 1f; outside = false; away = 0f
        hold = ((x - row.left) / row.width).coerceIn(0.02f, 0.98f) to (i + 0.5f) / cells.size
        along = fraction()
        choose(i)
        return true
    }

    /** 指が動いた。[away] と [out] で、列から外れたかが分かる。[press] は指を置いた高さ。 */
    fun move(at: Offset, press: Float) {
        finger = flip(at.x)
        val up = row.top - OUT_UP * dp - at.y
        val down = at.y - max(press, row.bottom) - OUT_DOWN * dp
        val beyond = if (up > 0f) up / (LIFT_UP * dp) else down / (LIFT_DOWN * dp)
        outside = beyond > 0f
        away = beyond.coerceIn(0f, 1f)
        val to = if (outside) 1f - SHRINK * away else 1f
        open.to = to
        cells.forEach { it.delay = 0f; it.fly.to = to }
        along = fraction()
        choose(if (outside) -1 else (along * cells.size).toInt().coerceIn(0, cells.size - 1))
    }

    private fun fraction(): Float {
        val f = ((finger - row.left) / row.width).coerceIn(0f, 1f)
        val (f0, v0) = hold ?: return f
        return (if (f < f0) v0 * f / f0 else v0 + (1f - v0) * (f - f0) / (1f - f0)).coerceIn(0f, 1f)
    }

    private fun choose(i: Int) {
        if (i == selected) return
        selected = i
    }

    /** 指を離して、列だけが残る。 */
    fun stay() { near.to = 0f }

    /** フォルダへ戻る。 */
    fun fold() {
        selected = -1; outside = false; away = 0f; near.to = 0f; open.to = 0f
        cells.forEach { it.delay = 0f; it.fly.to = 0f }
    }

    /** フォルダへ戻りながら、[center]（絵の真ん中）へ持ち上がる。運んでいる間、毎フレーム呼ぶ。 */
    fun carryTo(center: Offset, scale: Float) {
        carryTo = Offset(flip(center.x), center.y); carryScale = scale; carry.to = 1f
    }

    /** 動きを付けずに、行き先の形にする。 */
    fun snap() {
        open.snap(); near.snap(); carry.snap(); shown = along
        cells.forEachIndexed { i, c -> c.delay = 0f; c.fly.snap(); c.pick.snap(if (i == selected) 1f else 0f); c.wide.snap(0f) }
        layout()
    }

    /** [dt] 秒進める。まだ動いていれば true。 */
    fun step(dt: Float): Boolean {
        var live = open.step(dt, laws.normal)
        live = near.step(dt, laws.normal) or live
        live = carry.step(dt, laws.fast) or live
        shown += (along - shown) * (1f - exp(-dt * FOLLOW))
        if (abs(along - shown) < 0.0005f) shown = along else live = true
        cells.forEachIndexed { i, c ->
            if (c.delay > 0f) { c.delay -= dt; live = true } else live = c.fly.step(dt, laws.normal) or live
            c.pick.to = if (i == selected) 1f else 0f
            live = c.pick.step(dt, laws.fast) or live
            live = c.wide.step(dt, laws.normal, still = 0.05f) or live
        }
        layout()
        return live
    }

    /** フォルダへ戻りきった（ばねが止まるのは待たない。残りの勢いは、フォルダの弾みに渡す）。 */
    val folded: Boolean get() = open.to == 0f && open.x < LANDED && cells.all { it.fly.x < LANDED } && (carry.to == 0f || abs(carry.x - 1f) < LANDED)
    /** 選んでいないときの、1 つの幅。 */
    val cellWidth: Float get() = max(cellMin, (row.width - SIDE * 2 * dp - GAP_CELL * dp * (cells.size - 1) - PICK_EXTRA * dp) / cells.size.coerceAtLeast(1))
    /** 選んだものの名前の幅の上限。 */
    val nameMax: Float get() = (PICK_MAX - NAME_ROOM / 2f) * dp

    /** フォルダの絵の、今の真ん中と倍率（画面の座標）。 */
    fun folder(): Pair<Offset, Float> = Offset(flip(baseX), baseY) to baseScale

    private var baseX = face.center.x
    private var baseY = face.center.y
    private var baseScale = 1f
    /** 今の面（裏返した座標）と角の丸み。 */
    private var plate = Rect.Zero
    private var corner = 0f

    private fun layout() {
        val inner = row.width - SIDE * 2 * dp
        val n = cells.size
        val spare = inner - GAP_CELL * dp * (n - 1) - if (selected >= 0) PICK_EXTRA * dp else 0f
        val base = max(cellMin, spare / n.coerceAtLeast(1))
        cells.forEachIndexed { i, c ->
            c.wide.to = if (i == selected) (c.nameWidth + NAME_ROOM * dp).coerceIn(base + PICK_EXTRA * dp, PICK_MAX * dp) else base
            if (c.wide.x == 0f) c.wide.snap()
        }
        val c = carry.x
        baseX = lerp(face.center.x, carryTo.x, c); baseY = lerp(face.center.y, carryTo.y, c); baseScale = lerp(1f, carryScale, c)
        // 前の板（FolderCover と同じ割合）から、列の面へ
        val side = face.width * baseScale
        val flapH = side * SmallFolderRatio.HEIGHT * (1f - SmallFolderRatio.FLAP_TOP)
        val flapTop = baseY - side * SmallFolderRatio.HEIGHT / 2f + side * SmallFolderRatio.HEIGHT * SmallFolderRatio.FLAP_TOP
        val p = open.x.coerceIn(-0.06f, 1.12f)
        plate = Rect(
            lerp(baseX - side / 2f, row.left, p), lerp(flapTop, row.top, p),
            lerp(baseX + side / 2f, row.right, p), lerp(flapTop + flapH, row.bottom, p),
        )
        corner = lerp(side * SmallFolderRatio.FLAP_CORNER, CORNER * dp, p.coerceIn(0f, 1f))

        var total = GAP_CELL * dp * (n - 1)
        cells.forEach { total += it.wide.x }
        var x = plate.left + SIDE * dp + if (total > inner) (inner - total) * ((shown - 0.07f) / 0.86f).coerceIn(0f, 1f) else (inner - total) / 2f
        cells.forEach { cell -> cell.left = x; x += cell.wide.x + GAP_CELL * dp }
        val top = plate.center.y - height / 2f
        cells.forEachIndexed { i, cell ->
            val s = cell.pick.x.coerceIn(-0.1f, 1.2f); val s1 = s.coerceIn(0f, 1f)
            val cx = cell.left + cell.wide.x / 2f
            val tile = FolderSlots.offset(i, n) * side
            val u = cell.fly.x
            // 狭いセルでは、隣とぶつからない大きさまで
            val size = min(m.icon, (cell.wide.x - PICK_EXTRA * dp * s1) * 0.84f) * (1f + PICK_GROW * s)
            cell.x = flip(lerp(baseX + if (m.rtl) -tile.x else tile.x, cx, u))
            // 選ぶと、アイコンが板の上の縁を押し上げる所まで上がる
            val rest = top + PAD_TOP * dp + m.icon / 2f
            val high = top - (HUMP - RIM) * dp + size / 2f
            cell.at = lerp(rest, high, s)
            cell.wrap = size / 2f + RIM * dp
            cell.y = lerp(baseY + tile.y, cell.at, u)
            cell.size = lerp(if (i < FolderSlots.SHOWN) FolderSlots.TILE * side else 0f, size, u).coerceAtLeast(0f)
            cell.nameX = flip(cx)
            cell.nameY = top + height - PAD_BOTTOM * dp - m.label / 2f - NAME_UP * dp * s
        }
        tick++
    }

    /** 角丸の四角（真ん中 [cx]・[cy]、半分の幅と高さ、角 [r]）の縁までの距離。中は負。 */
    private fun boxAt(x: Float, y: Float, cx: Float, cy: Float, halfW: Float, halfH: Float, r: Float): Float {
        val qx = abs(x - cx) - halfW + r; val qy = abs(y - cy) - halfH + r
        val ox = max(qx, 0f); val oy = max(qy, 0f)
        return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - r
    }

    /**
     * 面の縁までの距離（中は負）。列の板と、選んだアイコンの形を [RIM] だけ外へ広げた形を、[MELT] の幅でなめらかに溶け合わせる。
     * 選び替える間は、前のものの形がしぼみ、次のものの形がふくらむ。下の縁は指へ垂れる。
     */
    private fun edgeAt(x: Float, y: Float): Float {
        val p = plate
        var d = boxAt(x, y, p.center.x, p.center.y, p.width / 2f, p.height / 2f, min(corner, min(p.width, p.height) / 2f))
        val opened = ((open.x - 0.375f) / 0.625f).coerceIn(0f, 1f)
        if (opened == 0f) return d
        val melt = MELT * dp
        cells.forEach { c ->
            if (c.pick.x <= 0f) return@forEach
            val shut = ((1f - c.pick.x).coerceAtLeast(0f) * SHUT_PICK + (1f - opened) * SHUT_OPEN) * dp
            val round = (c.wrap - RIM * dp) * 2f * m.round + RIM * dp
            val icon = boxAt(x, y, c.left + c.wide.x / 2f, c.at, c.wrap, c.wrap, round) + shut
            val h = (melt - abs(d - icon)).coerceAtLeast(0f) / melt
            d = min(d, icon) - h * h * melt / 4f
        }
        val k = near.x.coerceIn(0f, 1f) * opened * (1f - away)
        if (k > 0f && y > p.center.y) {
            val to = finger.coerceIn(row.left + 44f * dp, max(row.left + 44f * dp, row.right - 44f * dp))
            val far = (x - to) / (30f * dp)
            d -= DRIP * dp * k * exp(-far * far) * ((y - p.center.y) / (p.height / 2f)).coerceAtMost(1f)
        }
        return d
    }

    /** 今の面の形を [path] に作る。板の縁の各点から外へ向かって、面の縁を探す（角でも折れない）。 */
    fun outline(path: Path) {
        path.rewind()
        val r = plate
        if (r.width <= 0f || r.height <= 0f) return
        val c = min(corner, min(r.width, r.height) / 2f)
        var first = true
        fun add(x: Float, y: Float, nx: Float, ny: Float) {
            var out = 0f
            for (i in 0 until SEEK) {
                val d = edgeAt(x + nx * out, y + ny * out)
                if (d > -0.05f * dp) break
                out -= d
            }
            val px = flip(x + nx * out); val py = y + ny * out
            if (first) { path.moveTo(px, py); first = false } else path.lineTo(px, py)
        }
        fun arc(cx: Float, cy: Float, from: Float) {
            for (i in 0..ARC) { val a = (from + i * 90f / ARC) / 180f * PI.toFloat(); add(cx + cos(a) * c, cy + sin(a) * c, cos(a), sin(a)) }
        }
        fun side(x: Float, from: Float, to: Float, nx: Float) { for (i in 1 until SIDE_POINTS) add(x, lerp(from, to, i / SIDE_POINTS.toFloat()), nx, 0f) }
        arc(r.left + c, r.top + c, 180f)
        // 上の縁は、ふくらんでいる所だけ細かく刻む
        var px = r.left + c
        while (px < r.right - c) {
            add(px, r.top, 0f, -1f)
            px += if (cells.any { it.pick.x > 0f && abs(px - it.left - it.wide.x / 2f) < it.wrap + MELT * dp + COARSE * dp }) FINE * dp else COARSE * dp
        }
        arc(r.right - c, r.top + c, 270f)
        side(r.right, r.top + c, r.bottom - c, 1f)
        arc(r.right - c, r.bottom - c, 0f)
        for (i in EDGE_POINTS - 1 downTo 1) add(lerp(r.left + c, r.right - c, i / EDGE_POINTS.toFloat()), r.bottom, 0f, 1f)
        arc(r.left + c, r.bottom - c, 90f)
        side(r.left, r.bottom - c, r.top + c, -1f)
        path.close()
    }

    /** 列の縁で切る（端で送られているアイコンが、面の外へはみ出さない）。広がる途中は、飛んでいるアイコンを切らない。 */
    val clips: Boolean get() = open.x > 0.9f && open.to > 0.9f && cells.all { it.fly.x > 0.9f }

    /** 見えている番号の範囲（1 つ余分に）。この外は組まない。 */
    fun visible(): IntRange {
        tick
        val lo = cells.indexOfFirst { it.left + it.wide.x > row.left - cellMin }.coerceAtLeast(0)
        val hi = cells.indexOfLast { it.left < row.right + cellMin }.coerceAtLeast(lo)
        // 板に見えている 4 つは、始めと終わりに要る
        return if (open.x > 0.98f && open.to >= 1f) lo..hi else min(lo, 0)..max(hi, min(FolderSlots.SHOWN, cells.size) - 1)
    }

    companion object {
        /** 列の形（dp）。 */
        private const val PAD_TOP = 12f
        private const val GAP = 6f
        private const val PAD_BOTTOM = 12f
        private const val SIDE = 11f
        private const val EDGE = 10f
        private const val CORNER = 36f
        private const val CELL_MIN = 63f
        private const val CELL_WIDE = 80f
        private const val GAP_CELL = 2f
        /** 選んだものが広がる分・名前の左右・広がる上限と、アイコンが大きくなる割合。 */
        private const val PICK_EXTRA = 20f
        private const val NAME_ROOM = 24f
        private const val PICK_MAX = 150f
        private const val PICK_GROW = 0.2f
        /** ふくらみの高さ、アイコンと板の縁の間、板とふくらみが溶け合う幅、選んだものの名前が上がる量。 */
        private const val HUMP = 30f
        private const val RIM = 9f
        private const val MELT = 24f
        private const val NAME_UP = 10f
        /** ふくらみの形を、選んでいないとき・列が閉じているときにしぼめておく量。 */
        private const val SHUT_PICK = 40f
        private const val SHUT_OPEN = 60f
        /** 指へ垂れる長さ・指の上に空ける長さ。 */
        private const val DRIP = 16f
        private const val FINGER = 34f
        /** 列から外れるまでと、そこから持ち上がるまで。上は列の上の縁から、下は指を置いた高さから。 */
        private const val OUT_UP = 16f
        private const val LIFT_UP = 44f
        private const val OUT_DOWN = 46f
        private const val LIFT_DOWN = 68f
        /** 外れるほど、列がフォルダへ縮む割合。 */
        private const val SHRINK = 0.62f
        /** 列を送る追いつきの速さ、飛び出す遅れ（秒。画面の幅の分・5 つ目から）。 */
        private const val FOLLOW = 24f
        private const val STAGGER = 0.06f
        private const val LATE = 0.012f
        private const val LANDED = 0.015f
        /** 輪郭の細かさ（角・下の縁・横の点の数、上の縁の刻み dp）と、縁を探す回数の上限。 */
        private const val ARC = 28
        private const val SIDE_POINTS = 6
        private const val SEEK = 24
        private const val EDGE_POINTS = 180
        private const val FINE = 1f
        private const val COARSE = 7f
    }
}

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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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
 * 小のフォルダの長押しで広がる面の、形と動き（specs/004-smart-folder。モック kobitolauncher-folder-reach の C）。
 * フォルダの前の板が面へ伸び、板の小さなアイコンがそのまま格子の場所へ飛ぶ。指はフォルダの上で小さく動かすだけで、動かした向きにあるものが選ばれる（タッチパッドのように）。
 *
 * 画面の座標（px）で持つ。右から左へ書く言語では、中では左右を裏返して計算し、出すときに戻す（[flip]）。
 * 値はフレームごとに [step] で進め、描く所で [watch] を呼んで読む（再構成しない）。
 */
class SlideRow(private val m: Metrics, ids: List<Long>, private val laws: Laws) {
    /**
     * [left] から [width] の幅と [height] の高さは、面を出してよい範囲（画面。2 面なら、フォルダのある面。折り目をまたがない）、[face] はフォルダの絵（アイコンの大きさの正方形）、[top] は面が越えてはいけない上の端、[icon] は面のアイコンの大きさ、
     * [label] は名前の行の高さ、[dp] は 1dp の px、[round] はアイコンの形の角の丸み（大きさに対する割合。0.5 で丸）。
     */
    class Metrics(val width: Float, val height: Float, val top: Float, val face: Rect, val icon: Float, val label: Float, val dp: Float, val rtl: Boolean, val round: Float = 0.5f, val left: Float = 0f)
    class Laws(val fast: SpringLaw, val normal: SpringLaw)

    /** 面の 1 つ。[x]〜[size] は、今描くアイコンの真ん中と大きさ。 */
    class Cell internal constructor(val id: Long) {
        internal val fly = SpringValue(0f)
        internal val pick = SpringValue(0f)
        internal var delay = 0f
        var x = 0f; internal set
        var y = 0f; internal set
        var size = 0f; internal set
        /** 名前の真ん中。 */
        var nameX = 0f; internal set
        var nameY = 0f; internal set
        /** 選んでいる度合い（0〜1。弾みで少し越える）と、フォルダから面へ飛んだ割合。 */
        val picked: Float get() = pick.x
        val flown: Float get() = fly.x
    }

    var cells = ids.map(::Cell); private set
    private val open = SpringValue(0f)
    private val near = SpringValue(0f)
    private val carry = SpringValue(0f)
    /** 選んだものの後ろの形の、先を行く端と追いかける端（送る中身の上の場所）と、出ている度合い。選び替えると、先の端が走り、後ろの端が遅れて付いてきて伸びる。 */
    private val leadX = SpringValue(0f)
    private val leadY = SpringValue(0f)
    private val tailX = SpringValue(0f)
    private val tailY = SpringValue(0f)
    private val mark = SpringValue(0f)
    private var tick by mutableIntStateOf(0)

    private val dp get() = m.dp
    private val cellHeight = PAD_TOP * dp + m.icon + GAP * dp + m.label + PAD_BOTTOM * dp
    private val face = flip(m.face)

    /** 横に並べる数・段の数・一度に見える段の数。 */
    var columns = 1; private set
    private var lines = 1
    private var seen = 1
    /** 1 つの幅。 */
    var cellWidth = 0f; private set
    /** 開ききったときの面。 */
    var row = place(); private set
    val height: Float get() = row.height
    /** 選んでいる番号（無ければ -1）。 */
    var selected = -1; private set
    /** 面から外れている（離しても開かない）度合い。0 なら外れていない。 */
    var away = 0f; private set
    val out: Boolean get() = away > 0f || outside
    private var outside = false
    /** 指の横の位置（裏返した座標）。 */
    private var finger = face.center.x
    private var fingerY = face.center.y
    /** 指がここにあれば最初のもの（左上）、という位置。端を越えて動かした分だけ付いてくる。 */
    private var corner0 = Offset.Zero
    /** [corner0] の、置いたときの高さ。外れたかは、付いてきた分を入れずにここから測る。 */
    private var rest = 0f
    /** 見えていない段があるときの、送った長さと行き先。 */
    private var scroll = 0f
    private var scrollTo = 0f
    /** 運んでいる間の、フォルダの絵の真ん中と大きさ（元の絵に対する倍率）。 */
    private var carryTo = face.center
    private var carryScale = 1f

    /** 面のアイコンの大きさ（px）。 */
    val iconSize: Float get() = m.icon
    /** 今の開き具合（0〜1。弾みで少し越える）。 */
    val progress: Float get() = open.x
    /** 後ろのホームが奥へ引く度合い。 */
    val depth: Float get() = open.x.coerceIn(0f, 1f)
    /** 何かを選んでいる度合い。選んでいないものは、この分だけ引く。 */
    var focus = 0f; private set

    /** 隣の列・隣の段へ移るのに動かす指の長さ。5 段からは、全部の段が同じ長さに収まるように縮める。 */
    val padX: Float get() = PAD_X * dp
    val padY: Float get() = max(min(PAD_Y, PAD_ALL / max(1, lines - 1)), PAD_MIN).times(dp).coerceAtMost(m.height * 0.8f / lines)

    fun watch() { tick }

    private fun flip(x: Float) = if (m.rtl) m.left * 2 + m.width - x else x
    private fun flip(r: Rect) = if (m.rtl) Rect(flip(r.right), r.top, flip(r.left), r.bottom) else r
    private fun line(i: Int) = i / columns

    private fun place(): Rect {
        val n = cells.size.coerceAtLeast(1)
        columns = when { n <= 4 -> min(n, 2); n <= 6 -> 3; else -> 4 }
        lines = (n + columns - 1) / columns
        cellWidth = min((if (columns == 4) CELL_NARROW else CELL_WIDE) * dp, (m.width - (EDGE + SIDE) * 2 * dp) / columns)
        val w = columns * cellWidth + SIDE * 2 * dp
        // 指の上に、見えるだけの段を出す。入りきらない段は、選んだ所へ送る
        val room = face.center.y - (FINGER + DRIP) * dp - m.top - HUMP * dp - SIDE * 2 * dp
        seen = if (lines <= LINES_MAX && lines * cellHeight <= room) lines
        else ((room - PEEK * dp) / cellHeight).toInt().coerceIn(min(LINES_MIN, lines), min(LINES_MAX, lines))
        val h = seen * cellHeight + SIDE * 2 * dp + if (seen < lines) PEEK * dp else 0f
        val left = (face.center.x - w / 2f).coerceIn(m.left + EDGE * dp, m.left + max(EDGE * dp, m.width - EDGE * dp - w))
        // 上に場所が無ければ、画面の中に収まる所まで下げる
        val top = max(m.top + HUMP * dp, face.center.y - (FINGER + DRIP) * dp - h)
        return Rect(left, top, left + w, top + h)
    }

    /** [i] 番の段が、前後の段の端と一緒に見えるように送る。 */
    private fun reveal(i: Int) {
        if (seen >= lines) { scrollTo = 0f; return }
        val l = line(i)
        val view = seen * cellHeight + PEEK * dp
        val low = (l + 1) * cellHeight + (if (l < lines - 1) PEEK * dp else 0f) - view
        val high = l * cellHeight - if (l > 0) SIDE * dp else 0f
        scrollTo = scrollTo.coerceIn(min(low, high), high).coerceIn(0f, lines * cellHeight - view)
    }

    /** 中のアプリが変わった（アンインストール・非表示）。残ったものは今の場所から詰まる。 */
    fun sync(ids: List<Long>) {
        if (ids.size == cells.size && ids.indices.all { ids[it] == cells[it].id }) return
        val was = cells.getOrNull(selected)?.id
        val old = cells.associateBy { it.id }
        cells = ids.map { old[it] ?: Cell(it).apply { fly.to = open.to } }
        row = place()
        choose(ids.indexOf(was))
        // 今の指の所から続ける
        if (selected >= 0) { corner0 = Offset(finger - selected % columns * padX, fingerY - line(selected) * padY); rest = corner0.y; reveal(selected) } else reveal(0)
        tick++
    }

    /** 長押しされた。[at] の近くのアイコンから順に飛び出す。押した所が、見えている格子の真ん中にあたる。 */
    fun spread(at: Offset) {
        finger = flip(at.x); fingerY = at.y; outside = false; away = 0f
        // 画面の端に近いフォルダでも、端の列・段まで指が届く所へ寄せる
        corner0 = Offset(m.left + within(finger - m.left - (columns - 1) / 2f * padX, columns, padX, m.width), within(at.y - (seen - 1) / 2f * padY, lines, padY, m.height))
        rest = corner0.y
        reveal(0); if (open.x <= 0.01f) scroll = scrollTo
        open.to = 1f; near.to = 1f; carry.to = 0f
        cells.forEachIndexed { i, c ->
            val home = home(i, row)
            val far = hypot(home.x - finger, home.y - at.y) / m.width
            c.delay = if (c.fly.x > 0.05f) 0f else far * STAGGER + if (i >= FolderSlots.SHOWN) LATE else 0f
            c.fly.to = 1f
        }
        layout()
    }

    /** 最初のものの位置 [v] を、[count] 個のどれも、画面の端から [REST] より内側の指で選べる所に収める。 */
    private fun within(v: Float, count: Int, pitch: Float, size: Float): Float {
        val low = (REST + EASE) * dp - pitch / 2f
        return v.coerceIn(low, max(low, size - (REST + EASE) * dp - (count - 1.5f) * pitch))
    }

    /** 今見えている面の中か。戻りかけの小さな面は、もう触れないものとして扱う（下のホームに任せる）。 */
    fun covers(at: Offset): Boolean = open.x > CATCH && edgeAt(flip(at.x), at.y) <= 0f

    /** 開いたまま・戻りかけの面を触り直した。今見えている指の下のアプリを選び、そこから続ける。アプリの無い所なら、何も変えずに false。 */
    fun touch(at: Offset): Boolean {
        if (!covers(at)) return false
        val range = visible(); val cover = showsCover
        val i = cells.indices.filter { draws(it, range, cover) && (it < FolderSlots.SHOWN || cells[it].fly.x > SEEN) && holds(cells[it], at) }.minByOrNull { hypot(cells[it].x - at.x, cells[it].y - at.y) } ?: return false
        finger = flip(at.x); fingerY = at.y; outside = false; away = 0f
        corner0 = Offset(finger - i % columns * padX, fingerY - line(i) * padY); rest = corner0.y
        open.to = 1f; near.to = 1f; carry.to = 0f
        cells.forEach { it.delay = 0f; it.fly.to = 1f }
        choose(i)
        return true
    }

    /** [i] 番を描くか。[range] は [visible]、[cover] は [showsCover]（組む所では、変わったときだけ組み直すために外で読む）。 */
    fun draws(i: Int, range: IntRange, cover: Boolean): Boolean = i in range || cover && i < FolderSlots.SHOWN

    /** [at] が、今描いている [c] のアイコンと名前の範囲か。 */
    private fun holds(c: Cell, at: Offset): Boolean =
        c.size > 0f && abs(at.x - c.x) <= cellWidth / 2f && at.y >= c.y - c.size / 2f - PAD_TOP * dp && at.y <= c.nameY + m.label / 2f + PAD_BOTTOM * dp

    /** 指が動いた。動かした向きと長さが、そのまま格子の列と段になる。[away] と [out] で、上か下へ外れたかが分かる。横へは、どれだけ動かしても外れない。 */
    fun move(at: Offset) {
        finger = flip(at.x); fingerY = at.y
        val beyond = max(rest - padY / 2f - at.y, at.y - rest - (lines - 0.5f) * padY) / dp - OUT
        outside = beyond > 0f
        away = (beyond / LIFT).coerceIn(0f, 1f)
        val to = if (outside) 1f - SHRINK * away else 1f
        open.to = to
        cells.forEach { it.delay = 0f; it.fly.to = to }
        // 端を越えて動かした分は捨てる（戻し始めたら、すぐ隣へ替わる）
        corner0 = Offset(follow(corner0.x, finger, columns, padX), if (outside) corner0.y else follow(corner0.y, fingerY, lines, padY))
        // まだ選んでいないときは、真ん中の左上寄りから
        val c = nearest((finger - corner0.x) / padX, if (selected >= 0) selected % columns else (columns - 1) / 2, columns, padX)
        val l = nearest((fingerY - corner0.y) / padY, if (selected >= 0) line(selected) else (seen - 1) / 2, lines, padY)
        // 最後の段の空いたマスは、最後のもの
        choose(if (outside) -1 else min(l * columns + c, cells.lastIndex))
    }

    /** 指 [v] が端のマスを越えていたら、最初のものの位置 [first] を付いてこさせる。 */
    private fun follow(first: Float, v: Float, count: Int, pitch: Float): Float {
        val slack = pitch / 2f + SLACK * dp
        return first.coerceIn(v - (count - 1) * pitch - slack, v + slack)
    }

    /** [v] に近い番号。境目で震えないように、今の [now] を少し長く持つ（1 つ分が短いときは、短く持つ）。 */
    private fun nearest(v: Float, now: Int, count: Int, pitch: Float): Int =
        (if (abs(v - now) < 0.5f + min(STICK * dp / pitch, 0.25f)) now else v.roundToInt()).coerceIn(0, count - 1)

    private fun choose(i: Int) {
        if (i == selected) return
        selected = i
        if (i >= 0) reveal(i)
    }

    /** 指を離して、面だけが残る。 */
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

    /** 選んだ [i] 番のアイコンの真ん中（送る中身の左上の真ん中から）。 */
    private fun aim(i: Int): Offset = home(i, row) - Offset(row.center.x, row.top - scroll) + lift(i)

    /** 選んだものが動く量。横は外へ、一番上の段は板の上の縁を押し上げる所まで上がる。 */
    private fun lift(i: Int): Offset = Offset(
        if (columns > 1) when (i % columns) { 0 -> -OUTWARD; columns - 1 -> OUTWARD; else -> 0f } * dp else 0f,
        if (line(i) == 0) min(0f, base * (1f + PICK_GROW) / 2f - (HUMP - RIM) * dp - (SIDE + PAD_TOP) * dp - m.icon / 2f) else 0f,
    )

    /** 選んだものの後ろの形の行き先を合わせる。出ていなければ、その場から出す。 */
    private fun chase() {
        mark.to = if (selected >= 0) 1f else 0f
        if (selected < 0) return
        val a = aim(selected)
        leadX.to = a.x; tailX.to = a.x; leadY.to = a.y; tailY.to = a.y
        if (mark.x < 0.06f) { leadX.snap(); leadY.snap(); tailX.snap(); tailY.snap() }
    }

    /** 動きを付けずに、行き先の形にする。 */
    fun snap() {
        chase(); leadX.snap(); leadY.snap(); tailX.snap(); tailY.snap(); mark.snap()
        open.snap(); near.snap(); carry.snap(); scroll = scrollTo
        cells.forEachIndexed { i, c -> c.delay = 0f; c.fly.snap(); c.pick.snap(if (i == selected) 1f else 0f) }
        layout()
    }

    /** [dt] 秒進める。まだ動いていれば true。 */
    fun step(dt: Float): Boolean {
        var live = open.step(dt, laws.normal)
        live = near.step(dt, laws.normal) or live
        live = carry.step(dt, laws.fast) or live
        chase()
        live = leadX.step(dt, laws.fast, STILL) or live; live = leadY.step(dt, laws.fast, STILL) or live
        live = tailX.step(dt, laws.normal, STILL) or live; live = tailY.step(dt, laws.normal, STILL) or live
        live = mark.step(dt, laws.fast) or live
        scroll += (scrollTo - scroll) * (1f - exp(-dt * FOLLOW))
        if (abs(scrollTo - scroll) < 0.3f) scroll = scrollTo else live = true
        cells.forEachIndexed { i, c ->
            if (c.delay > 0f) { c.delay -= dt; live = true } else live = c.fly.step(dt, laws.normal) or live
            c.pick.to = if (i == selected) 1f else 0f
            live = c.pick.step(dt, laws.fast) or live
        }
        layout()
        return live
    }

    /** フォルダへ戻りきった（ばねが止まるのは待たない。残りの勢いは、フォルダの弾みに渡す）。 */
    val folded: Boolean get() = open.to == 0f && open.x < LANDED && cells.all { it.fly.x < LANDED } && (carry.to == 0f || abs(carry.x - 1f) < LANDED)
    /** 選んだものの名前の幅の上限。 */
    val nameMax: Float get() = NAME_MAX * dp

    /** 幅 [width] の名前の真ん中を、面からはみ出さない所へ寄せる（画面の座標）。 */
    fun keep(x: Float, width: Float): Float {
        val r = flip(row); val half = width / 2f + SIDE * dp
        return if (half * 2f >= r.width) r.center.x else x.coerceIn(r.left + half, r.right - half)
    }

    /** フォルダの絵の、今の真ん中と倍率（画面の座標）。 */
    fun folder(): Pair<Offset, Float> = Offset(flip(baseX), baseY) to baseScale

    private var baseX = face.center.x
    private var baseY = face.center.y
    private var baseScale = 1f
    /** 今の面（裏返した座標）と角の丸み。 */
    private var plate = Rect.Zero
    private var corner = 0f
    /** このコマで動いている（選んでいる・戻りかけの）ものの番号。 */
    private val hot = ArrayList<Int>()
    /** アイコンのふだんの大きさ。 */
    private val base get() = min(m.icon, cellWidth * 0.84f)
    /** 選んだものの後ろの形: 両端の場所（裏返した座標）・半分の幅・角の丸み。輪郭の計算は、これだけを見る。 */
    private var lead = Offset.Zero
    private var tail = Offset.Zero
    private var half = 0f
    private var round = 0f
    /** 形が見えている濃さ（0〜1）。 */
    val markAlpha: Float get() = (mark.x * 1.8f).coerceIn(0f, 1f) * opened
    private val opened: Float get() = ((open.x - 0.375f) / 0.625f).coerceIn(0f, 1f)

    /** 面が [r] のときの、[i] 番のアイコンの真ん中（何も選んでいないとき）。 */
    private fun home(i: Int, r: Rect) = Offset(
        r.center.x + (i % columns - (columns - 1) / 2f) * cellWidth,
        r.center.y - row.height / 2f + SIDE * dp + line(i) * cellHeight - scroll + PAD_TOP * dp + m.icon / 2f,
    )

    private fun layout() {
        val n = cells.size
        val c = carry.x
        baseX = lerp(face.center.x, carryTo.x, c); baseY = lerp(face.center.y, carryTo.y, c); baseScale = lerp(1f, carryScale, c)
        // 前の板（FolderCover と同じ割合）から、面へ
        val side = face.width * baseScale
        val flapH = side * SmallFolderRatio.HEIGHT * (1f - SmallFolderRatio.FLAP_TOP)
        val flapTop = baseY - side * SmallFolderRatio.HEIGHT / 2f + side * SmallFolderRatio.HEIGHT * SmallFolderRatio.FLAP_TOP
        val p = open.x.coerceIn(-0.06f, 1.12f)
        plate = Rect(
            lerp(baseX - side / 2f, row.left, p), lerp(flapTop, row.top, p),
            lerp(baseX + side / 2f, row.right, p), lerp(flapTop + flapH, row.bottom, p),
        )
        corner = lerp(side * SmallFolderRatio.FLAP_CORNER, CORNER * dp, p.coerceIn(0f, 1f))

        val top = plate.center.y - row.height / 2f
        val o = Offset(plate.center.x, top - scroll)
        lead = o + Offset(leadX.x, leadY.x); tail = o + Offset(tailX.x, tailY.x)
        // 伸びるほど、少し細くなる
        val slim = (1f - SLIM * ((lead - tail).getDistance() / (SLIM_AT * dp)).coerceAtMost(1f)) * lerp(0.72f, 1f, mark.x.coerceIn(0f, 1.2f))
        half = (base * (1f + PICK_GROW) / 2f + MARK * dp) * slim
        round = (base * (1f + PICK_GROW) * m.round + MARK * dp) * slim
        hot.clear(); focus = 0f
        cells.forEachIndexed { i, cell ->
            if (abs(cell.pick.x) > 0.001f) { hot += i; focus = max(focus, cell.pick.x.coerceIn(0f, 1f)) }
        }
        val base = base
        cells.forEachIndexed { i, cell ->
            val s = cell.pick.x.coerceIn(-0.1f, 1.2f)
            val home = home(i, plate)
            val size = base * (1f + PICK_GROW * s)
            var x = home.x; var y = home.y
            // 選んだものは外へ出て、隣は少しよける
            val lift = lift(i)
            x += lift.x * s; y += lift.y * s
            for (k in hot) if (k != i) {
                val d = home - home(k, plate); val far = d.getDistance()
                val push = cells[k].pick.x * YIELD * dp * exp(-(far / (YIELD_FAR * dp)).let { it * it }) / far
                x += d.x * push; y += d.y * push * 0.6f
            }
            val tile = FolderSlots.offset(i, n) * side
            val u = cell.fly.x
            cell.x = flip(lerp(baseX + if (m.rtl) -tile.x else tile.x, x, u))
            cell.y = lerp(baseY + tile.y, y, u)
            cell.size = lerp(if (i < FolderSlots.SHOWN) FolderSlots.TILE * side else 0f, size, u).coerceAtLeast(0f)
            // 名前はアイコンについて動く（縮む途中で、アイコンに重ならない）
            cell.nameX = cell.x
            cell.nameY = cell.y + cell.size / 2f + (GAP + NAME_DROP * s) * dp + m.label / 2f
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
     * 面の縁までの距離（中は負）。面の板と、選んだものの後ろの形を少し外へ広げた形を、[MELT] の幅でなめらかに溶け合わせる。
     * 選び替える間は、後ろの形と一緒にふくらみも伸びて走る。下の縁は指へ垂れる。
     */
    private fun edgeAt(x: Float, y: Float): Float {
        val p = plate
        var d = boxAt(x, y, p.center.x, p.center.y, p.width / 2f, p.height / 2f, min(corner, min(p.width, p.height) / 2f))
        val opened = opened
        if (opened == 0f) return d
        val melt = MELT * dp
        if (mark.x > 0f) {
            val shut = ((1f - mark.x).coerceAtLeast(0f) * SHUT_PICK + (1f - opened) * SHUT_OPEN) * dp
            val c = nearest(x, y); val grown = half + SKIN * dp
            val icon = boxAt(x, y, c.x, c.y, grown, grown, round + SKIN * dp) + shut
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

    /** 伸びている形の芯（両端を結ぶ線）の上で、いちばん近い所。 */
    private fun nearest(x: Float, y: Float): Offset {
        val v = lead - tail; val l = v.x * v.x + v.y * v.y
        val t = if (l < 0.01f) 1f else (((x - tail.x) * v.x + (y - tail.y) * v.y) / l).coerceIn(0f, 1f)
        return tail + v * t
    }

    /** 選んだものの後ろの形を [path] に作る。アイコンの形（丸・角丸の四角）を、両端の間へ引き伸ばしたもの。 */
    fun mark(path: Path) {
        path.rewind()
        if (half <= 0f) return
        val v = lead - tail; val flat = half - round.coerceAtMost(half); val r = half - flat
        for (i in 0 until MARK_POINTS) {
            val a = (i + 0.5f) / MARK_POINTS * 2f * PI.toFloat(); val nx = cos(a); val ny = sin(a)
            val c = if (nx * v.x + ny * v.y >= 0f) lead else tail
            val px = flip(c.x + (if (nx >= 0f) flat else -flat) + nx * r); val py = c.y + (if (ny >= 0f) flat else -flat) + ny * r
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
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
        // まっすぐな縁。形が変わっている所だけ細かく刻む
        fun side(from: Offset, to: Offset, nx: Float, ny: Float, dripping: Boolean = false) {
            val length = (to - from).getDistance()
            if (length <= 0f) return
            val way = (to - from) / length
            var at = 0f
            while (true) {
                val o = from + way * at
                val hot = mark.x > 0f && (nearest(o.x, o.y) - o).getDistance() < half * 1.5f + (SKIN * 2f + MELT + COARSE) * dp
                at += (if (hot) FINE else if (dripping) DRIP_FINE else COARSE) * dp
                if (at >= length) break
                val q = from + way * at
                add(q.x, q.y, nx, ny)
            }
        }
        arc(r.left + c, r.top + c, 180f)
        side(Offset(r.left + c, r.top), Offset(r.right - c, r.top), 0f, -1f)
        arc(r.right - c, r.top + c, 270f)
        side(Offset(r.right, r.top + c), Offset(r.right, r.bottom - c), 1f, 0f)
        arc(r.right - c, r.bottom - c, 0f)
        side(Offset(r.right - c, r.bottom), Offset(r.left + c, r.bottom), 0f, 1f, dripping = true)
        arc(r.left + c, r.bottom - c, 90f)
        side(Offset(r.left, r.bottom - c), Offset(r.left, r.top + c), -1f, 0f)
        path.close()
    }

    /** 面の縁で切る（送られて隠れた段が、面の外へはみ出さない）。広がる途中は、飛んでいるアイコンを切らない。 */
    val clips: Boolean get() = open.x > 0.9f && open.to > 0.9f && cells.all { it.fly.x > 0.9f }

    /** フォルダの絵に見えている初めの数個が、始めと終わりに要る。 */
    val showsCover: Boolean get() { tick; return open.x <= 0.98f || open.to < 1f }

    /** 見えている番号の範囲（1 段余分に）。この外は、[showsCover] の数個のほかは組まない。 */
    fun visible(): IntRange {
        tick
        if (seen >= lines) return cells.indices
        val from = ((scroll / cellHeight).toInt() - 1).coerceAtLeast(0) * columns
        return from..min(cells.lastIndex, ((scroll / cellHeight).toInt() + seen + 2) * columns - 1)
    }

    companion object {
        /** 面の形（dp）。1 つの中の余白・面の縁との間・画面の端との間・角。 */
        private const val PAD_TOP = 4f
        private const val GAP = 6f
        private const val PAD_BOTTOM = 8f
        private const val SIDE = 9f
        private const val EDGE = 10f
        private const val CORNER = 36f
        /** 1 つの幅。4 つ並べるときは少し狭い。 */
        private const val CELL_WIDE = 88f
        private const val CELL_NARROW = 82f
        /** 一度に見せる段の数（少なくとも・多くとも）と、次の段を覗かせる高さ。 */
        private const val LINES_MIN = 2
        private const val LINES_MAX = 4
        private const val PEEK = 18f
        /** 隣の列・隣の段へ移る指の長さと、段が多いときの全部の長さ・1 段の下限（モック kobitolauncher-folder-reach の C）。 */
        private const val PAD_X = 26f
        private const val PAD_Y = 28f
        private const val PAD_ALL = 84f
        private const val PAD_MIN = 12f
        /** 指が届かない画面の端・端のマスへ入ってからの余裕・端で余る動き・境目で今のものを持つ長さ。 */
        private const val REST = 12f
        private const val EASE = 7f
        private const val SLACK = 3f
        private const val STICK = 2.5f
        /** 選んだものの大きくなる割合・名前の幅の上限・名前が下がる量・外へ出る量と、隣がよける量・届く距離。 */
        private const val PICK_GROW = 0.13f
        private const val NAME_MAX = 124f
        private const val NAME_DROP = 5f
        private const val OUTWARD = 9f
        private const val YIELD = 7f
        private const val YIELD_FAR = 110f
        /** 選んだものの後ろの形: アイコンの外へ出る幅・板の縁との間・伸びたときに細くなる割合と、その長さ・輪郭の点の数・止まったとみなす動き（px）。 */
        private const val MARK = 8f
        private const val SKIN = 6f
        private const val SLIM = 0.16f
        private const val SLIM_AT = 90f
        private const val MARK_POINTS = 120
        private const val STILL = 0.05f
        /** ふくらみの高さ、アイコンと板の縁の間、板とふくらみが溶け合う幅。 */
        private const val HUMP = 26f
        private const val RIM = MARK + SKIN
        private const val MELT = 24f
        /** ふくらみの形を、選んでいないとき・面が閉じているときにしぼめておく量。 */
        private const val SHUT_PICK = 40f
        private const val SHUT_OPEN = 60f
        /** 指へ垂れる長さ・指の上に空ける長さ。 */
        private const val DRIP = 16f
        private const val FINGER = 34f
        /** 一番上・一番下の段を選ぶ範囲から上か下へ、外れるまでと、そこから持ち上がるまで。 */
        private const val OUT = 48f
        private const val LIFT = 68f
        /** 外れるほど、面がフォルダへ縮む割合。 */
        private const val SHRINK = 0.62f
        /** 段を送る追いつきの速さ、飛び出す遅れ（秒。画面の幅の分・5 つ目から）。 */
        private const val FOLLOW = 18f
        private const val STAGGER = 0.05f
        private const val LATE = 0.012f
        private const val LANDED = 0.015f
        /** 戻りかけの面を、つかみ直せる開き具合の下限。 */
        private const val CATCH = 0.35f
        /** 5 つ目からは飛ぶ途中で薄れて消える。これより手前なら、見えていないものとして押せない。 */
        private const val SEEN = 0.2f
        /** 輪郭の細かさ（角の点の数、縁の刻み dp）と、縁を探す回数の上限。 */
        private const val ARC = 28
        private const val SEEK = 24
        private const val FINE = 1f
        private const val DRIP_FINE = 2f
        private const val COARSE = 7f
    }
}

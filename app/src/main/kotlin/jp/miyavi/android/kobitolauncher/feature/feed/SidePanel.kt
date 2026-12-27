package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.SHEET_OPEN_THRESHOLD
import jp.miyavi.android.kobitolauncher.core.designsystem.paneBorder
import jp.miyavi.android.kobitolauncher.core.feed.FeedSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.sign

/**
 * ホームの隣から引き出す面（フィード・カレンダー）の開き具合。アプリ一覧の DrawerController と同じ考え方の横版で、
 * 指に付けて動かし、離した速さを引き継ぐ。画面（HomeScreen）が [bind] で動かす場を渡す。
 */
open class SidePanel : FeedSurface {
    /** 設定でオンで、許可もある。 */
    var enabled by mutableStateOf(false)
    val open = Animatable(0f)

    override val ready: Boolean get() = enabled
    override val progress: Float get() = open.value
    /** この上に重なって開く面（無ければ null）。 */
    var over by mutableStateOf<SidePanel?>(null)
    /** 重なる面のほかに、覆いきられて見えないか（広い画面の卓上の形・アプリ一覧）。 */
    var covered: () -> Boolean = { false }
    /** 目に見えている開き具合。覆いきられたら 0。通信・翻訳・時計など、見えている間だけの仕事はこれで決める（憲章 V）。 */
    val shown: Float get() = if ((over?.open?.value ?: 0f) >= 1f || open.value > 0f && covered()) 0f else open.value
    val isOpenOrOpening: Boolean get() = open.targetValue > 0f

    private val wave = FeedWave()
    private var waving: Job? = null
    /** 演出。面の物とホームの物が、自分の動きを描く所・置く所で読む。 */
    val stage = FeedStage(wave) { open.value }

    private var scope: CoroutineScope? = null
    private var haptics: () -> LauncherHaptics = { LauncherHaptics.None }
    private var animationsRemoved: () -> Boolean = { false }
    private var start = 0f
    private var at = 0f
    /** 開くか戻るかの境。つかんだときに決める。 */
    private var border = SHEET_OPEN_THRESHOLD
    private var dragging = false
    private var openSide = false
    /** つかむ前に、開く途中だったか・その速さ（面の幅 / 秒）。 */
    var headingOpen = false
        private set
    private var caughtSpeed = 0f

    fun bind(scope: CoroutineScope, haptics: () -> LauncherHaptics, animationsRemoved: () -> Boolean) {
        this.scope = scope; this.haptics = haptics; this.animationsRemoved = animationsRemoved
    }

    /** 画面の高さ [y]（px）をつかんだ。その段が先に動く。[startScroll] の前に呼ぶ。 */
    fun grabAt(y: Float) = wave.grab(y / stage.height, resting = waving?.isActive != true && (open.value <= 0f || open.value >= 1f))
    /** つかんだまま、指が高さ [y]（px）へ動いた。 */
    fun trace(y: Float) = wave.grab(y / stage.height, resting = false)

    /** 今の位置からつかむ（動いている途中でも。FR-030）。 */
    override fun startScroll() {
        dragging = true
        start = open.value
        at = start
        headingOpen = open.targetValue >= SHEET_OPEN_THRESHOLD
        caughtSpeed = open.velocity
        border = paneBorder(start, opened = headingOpen)
        openSide = at >= border
        scope?.launch { open.stop() }
    }

    /** [progress] はつかんだ所からの量（面の幅に対する割合。開く向きが正）。 */
    override fun scrollTo(progress: Float) {
        if (!dragging) return
        // 指を置いている間は閉じきらない（追いかけている段のカードが、途中で消えないように）
        at = (start + progress).coerceIn(HELD, 1f)
        val v = at
        scope?.launch { open.snapTo(v); follow() }
        val side = v >= border
        if (side != openSide) { openSide = side; haptics().threshold(); wave.kick(side) }
    }

    override fun endScroll(velocity: Float) {
        if (!dragging) return
        dragging = false
        val target = when {
            velocity > FLING -> true
            velocity < -FLING -> false
            else -> at >= border
        }
        if (target != openSide) { openSide = target; haptics().threshold(); wave.kick(target) }
        settle(if (target) 1f else 0f, velocity)
    }

    /** つかんだが、指は次の面のものだった。つかむ前の行き先へ、そのときの速さで続ける。 */
    fun letGoOn() {
        dragging = false
        openSide = headingOpen
        settle(if (headingOpen) 1f else 0f, caughtSpeed)
    }

    override fun close(animate: Boolean): Boolean {
        if (open.value <= 0f && open.targetValue <= 0f) return false
        dragging = false
        openSide = false
        if (animate) settle(0f, 0f) else scope?.launch { waving?.cancel(); open.snapTo(0f); wave.snap(0f) }
        return true
    }

    /** 動きを付けずに、[value] の開き具合にする。 */
    fun put(value: Float) {
        dragging = false
        openSide = value >= SHEET_OPEN_THRESHOLD
        scope?.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { waving?.cancel(); open.snapTo(value); wave.snap(value) }
    }

    fun openFully() { openSide = true; settle(1f, 0f) }

    /** 予測型「戻る」の途中。 */
    fun peek(value: Float) { scope?.launch { open.snapTo(value); follow() } }

    private fun settle(target: Float, velocity: Float) {
        scope?.launch {
            follow()
            if (animationsRemoved()) open.snapTo(target)
            // ページやアプリ一覧より速いばね。軽く引いてすぐ次の面へ移れるように（マスター指摘 2026-12-27）
            else open.animateTo(target, LargeMotionScheme.fastSpatialSpec(), initialVelocity = velocity)
        }
    }

    /** 離れた段が追いつくまで、フレームごとに波を進める。落ち着いたら止まる（止まっている間は何も描き直さない）。 */
    private fun follow() {
        if (waving?.isActive == true) return
        waving = scope?.launch {
            var last = 0L
            do {
                val still = withFrameNanos { now ->
                    val dt = if (last == 0L) FIRST_FRAME else ((now - last) / 1e9f).coerceAtMost(LONG_FRAME)
                    last = now
                    if (animationsRemoved()) { wave.snap(open.value); true } else wave.step(dt, open.value)
                }
            } while (!still || open.isRunning)
        }
    }

    private companion object {
        /** これより速く払えば、動かした量によらず払った向きへ（面の幅 / 秒。1.3 でも 0.65 でも重かった。マスター指定 2026-12-27）。 */
        const val FLING = 0.45f
        /** 指を置いている間の、開き具合の下限。 */
        const val HELD = 0.001f
        /** 波を進める 1 コマの長さ（秒）: 最初のコマと、遅れたときの上限。 */
        const val FIRST_FRAME = 1f / 120f
        const val LONG_FRAME = 0.032f
    }
}

/** ホームの左隣に並ぶ面の順番。カレンダーは、フィードの手前（ホームのすぐ隣）か奥に置ける（マスター指定 2026-12-24）。 */
internal object SideOrder {
    /** ホームで右へ引いたときに出る面。どちらも使えなければ null。 */
    fun <T : Any> first(calendar: T?, feed: T?, calendarFirst: Boolean): T? = if (calendarFirst) calendar ?: feed else feed ?: calendar
    /** その面が開いているときに、さらに右へ引くと出る面。 */
    fun <T : Any> second(calendar: T?, feed: T?, calendarFirst: Boolean): T? = if (calendar == null || feed == null) null else if (calendarFirst) feed else calendar
}

/**
 * [panel] を指に付けて引き出す・戻す。[first] は、つかむまでに動いた量（px）、[y] はつかんだ高さ、[side] は開く向き（右が正）。
 * 離した後にどちらへ止まるかは、速さと位置から面が決める。
 *
 * 開く・閉じる途中の面をつかんだときは [onward] を渡す。面が向かっているのと同じ向きへ払ったら、その面は行き先まで続け、指は [onward] が返す
 * 次の面（true なら開く向きの奥、false なら閉じる向きの手前）に渡す。前は動いている面が指を取ったままで、同じ調子で続けて払うと
 * 1 回が無駄になった（マスター指摘 2026-12-27）。
 *
 * [yields] なら、閉じる途中の面をつかんで、上へ払ったとき・次の面が無いのに閉じる向きへ続けて払ったとき、面は閉じるまで続け、指をホームに
 * 返す（アプリ一覧・次のページへ）。そのとき、つかむまでの遊びを除いた量（px。縦か横のどちらかだけ）を返す。それ以外は null。
 */
internal suspend fun AwaitPointerEventScope.pullPanel(panel: FeedSurface, id: PointerId, first: Float, y: Float, side: Float, yields: Boolean = false, onward: ((opening: Boolean) -> FeedSurface?)? = null): Offset? {
    val own = panel as? SidePanel
    // 触った高さの段が先に動く
    own?.grabAt(y)
    val tracker = VelocityTracker()
    // 広い画面では、面は画面の半分
    val width = (own?.stage?.width ?: size.width.toFloat()).coerceAtLeast(1f)
    var x = first * side
    var down = 0f
    var asked = onward == null && !yields
    var next: FeedSurface? = null
    var given: Offset? = null
    panel.startScroll()
    try {
        panel.scrollTo(x / width)
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: break
            change.consume()
            if (change.pressed) change.positionChangeIgnoreConsumed().let { x += it.x * side; down += it.y }
            if (!asked && own != null && maxOf(abs(x), abs(down)) > viewConfiguration.touchSlop) {
                // 向きは、動き始めに 1 回だけ見る
                asked = true
                if (abs(x) > abs(down) && (x > 0f) == own.headingOpen) next = onward?.invoke(own.headingOpen)
                val slop = viewConfiguration.touchSlop
                if (yields && !own.headingOpen && next == null) {
                    if (-down > abs(x)) given = Offset(0f, down + slop) else if (-x > abs(down)) given = Offset((x + slop) * side, 0f)
                }
                if (next != null || given != null) break
            }
            // 速さは動いた量の積み上げで測る。つかんだ面そのものが押し出されて動くので、面の中の位置で測ると逆向きの速さになる。
            // 離した時刻も入れる（止めてから離したら、払ったことにしない）
            tracker.addPosition(change.uptimeMillis, Offset(x, 0f))
            if (!change.pressed) break
            own?.trace(change.position.y)
            panel.scrollTo(x / width)
        }
    } finally {
        if (next != null || given != null) own?.letGoOn() else panel.endScroll(tracker.calculateVelocity().x / width)
    }
    next?.let { pullPanel(it, id, (x - viewConfiguration.touchSlop * sign(x)) * side, y, side) }
    return given
}

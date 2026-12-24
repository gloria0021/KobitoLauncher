package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.SHEET_OPEN_THRESHOLD
import jp.miyavi.android.kobitolauncher.core.feed.FeedSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * オリジナルのフィードの面の開き具合（アプリ一覧の DrawerController と同じ考え方の横版）。指に付けて動かし、離した速さを引き継ぐ。
 * 画面（HomeScreen）が [bind] で動かす場を渡す。
 */
class OriginalFeed : FeedSurface {
    /** 設定でオンで、ソースがオリジナル。 */
    var enabled by mutableStateOf(false)
    val open = Animatable(0f)

    override val ready: Boolean get() = enabled
    override val progress: Float get() = open.value
    val isOpenOrOpening: Boolean get() = open.targetValue > 0f

    /** タブ・設定ボタン・メニュー・お知らせが透かす元（ぼかした壁紙と、フィードの記事）。 */
    val haze = dev.chrisbanes.haze.HazeState()
    /** 記事の上に浮く面（メニュー・お知らせ）の後ろに、今見えている色。 */
    var cardTone by mutableStateOf<jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone?>(null)
    /** 開いている記事の、上の端の色（ステータスバーの印の明暗を決める）。開いていなければ null。 */
    var statusBack by mutableStateOf<androidx.compose.ui.graphics.Color?>(null)

    private val wave = FeedWave()
    private var waving: Job? = null
    /** 演出。フィードの物とホームの物が、自分の動きを描く所・置く所で読む。 */
    val stage = FeedStage(wave) { open.value }

    private var scope: CoroutineScope? = null
    private var haptics: () -> LauncherHaptics = { LauncherHaptics.None }
    private var animationsRemoved: () -> Boolean = { false }
    private var start = 0f
    private var at = 0f
    private var dragging = false
    private var openSide = false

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
        openSide = at >= SHEET_OPEN_THRESHOLD
        scope?.launch { open.stop() }
    }

    /** [progress] はつかんだ所からの量（面の幅に対する割合。開く向きが正）。 */
    override fun scrollTo(progress: Float) {
        if (!dragging) return
        // 指を置いている間は閉じきらない（追いかけている段のカードが、途中で消えないように）
        at = (start + progress).coerceIn(HELD, 1f)
        val v = at
        scope?.launch { open.snapTo(v); follow() }
        val side = v >= SHEET_OPEN_THRESHOLD
        if (side != openSide) { openSide = side; haptics().threshold(); wave.kick(side) }
    }

    override fun endScroll(velocity: Float) {
        if (!dragging) return
        dragging = false
        val target = when {
            velocity > FLING -> true
            velocity < -FLING -> false
            else -> at >= SHEET_OPEN_THRESHOLD
        }
        if (target != openSide) { openSide = target; haptics().threshold(); wave.kick(target) }
        settle(if (target) 1f else 0f, velocity)
    }

    override fun close(animate: Boolean): Boolean {
        if (open.value <= 0f && open.targetValue <= 0f) return false
        dragging = false
        openSide = false
        if (animate) settle(0f, 0f) else scope?.launch { waving?.cancel(); open.snapTo(0f); wave.snap(0f) }
        return true
    }

    fun openFully() { openSide = true; settle(1f, 0f) }

    /** 予測型「戻る」の途中。 */
    fun peek(value: Float) { scope?.launch { open.snapTo(value); follow() } }

    private fun settle(target: Float, velocity: Float) {
        scope?.launch {
            follow()
            if (animationsRemoved()) open.snapTo(target)
            else open.animateTo(target, LargeMotionScheme.defaultSpatialSpec(), initialVelocity = velocity)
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
        /** これより速く払えば、位置によらず払った向きへ（面の幅 / 秒）。 */
        const val FLING = 1.3f
        /** 指を置いている間の、開き具合の下限。 */
        const val HELD = 0.001f
        /** 波を進める 1 コマの長さ（秒）: 最初のコマと、遅れたときの上限。 */
        const val FIRST_FRAME = 1f / 120f
        const val LONG_FRAME = 0.032f
    }
}

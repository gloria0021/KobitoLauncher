package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.SHEET_OPEN_THRESHOLD
import jp.miyavi.android.kobitolauncher.core.feed.FeedSurface
import kotlinx.coroutines.CoroutineScope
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

    /** 面の幅（px）。画面が知らせる。 */
    var width = 1f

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
        at = (start + progress).coerceIn(0f, 1f)
        val v = at
        scope?.launch { open.snapTo(v) }
        val side = v >= SHEET_OPEN_THRESHOLD
        if (side != openSide) { openSide = side; haptics().threshold() }
    }

    override fun endScroll(velocity: Float) {
        if (!dragging) return
        dragging = false
        val target = when {
            velocity > FLING -> true
            velocity < -FLING -> false
            else -> at >= SHEET_OPEN_THRESHOLD
        }
        if (target != openSide) { openSide = target; haptics().threshold() }
        settle(if (target) 1f else 0f, velocity)
    }

    override fun close(animate: Boolean): Boolean {
        if (open.value <= 0f && open.targetValue <= 0f) return false
        dragging = false
        openSide = false
        if (animate) settle(0f, 0f) else scope?.launch { open.snapTo(0f) }
        return true
    }

    fun openFully() { openSide = true; settle(1f, 0f) }

    /** 予測型「戻る」の途中。 */
    fun peek(value: Float) { scope?.launch { open.snapTo(value) } }

    private fun settle(target: Float, velocity: Float) {
        scope?.launch {
            if (animationsRemoved()) open.snapTo(target)
            else open.animateTo(target, LargeMotionScheme.defaultSpatialSpec(), initialVelocity = velocity)
        }
    }

    private companion object {
        /** これより速く払えば、位置によらず払った向きへ（面の幅 / 秒）。 */
        const val FLING = 1.3f
    }
}

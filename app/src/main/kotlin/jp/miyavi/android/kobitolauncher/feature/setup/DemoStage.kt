package jp.miyavi.android.kobitolauncher.feature.setup

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved

/** 見本の時計。並んだ見本で同じものを使うと、どれを押しても一緒に止まる・続く（FR-021）。 */
@Stable
class DemoClock {
    var paused by mutableStateOf(false)
}

/**
 * 見本の指（specs/006-first-run）。[DemoStage] の中身へ本物と同じ指の動きを送るので、押す・なぞる・払うを受けるのも、離した後の
 * 動きも、ふだんの処理そのもの。
 */
@Stable
class DemoHand internal constructor(private val clock: DemoClock, private val view: () -> View?) {
    var at by mutableStateOf(Offset.Zero); private set
    var visible by mutableStateOf(false); private set
    var pressed by mutableStateOf(false); private set
    private var downAt = 0L
    private var sending = false

    val width: Float get() = view()?.width?.toFloat() ?: 0f
    val height: Float get() = view()?.height?.toFloat() ?: 0f

    /** 台本を始めてからの長さ（止めている間は数えない）。 */
    internal var spent = 0f

    /** 始めてから [ms] たつまで待つ（並んだ見本の始まりをそろえる）。 */
    suspend fun until(ms: Int) { if (ms > spent) rest((ms - spent).toInt().coerceAtLeast(1)) }

    /** 見えていて、前に出ている（[DemoStage] が決める）。 */
    internal var awake by mutableStateOf(true)
    private val stopped get() = clock.paused || !awake

    /** 止まっていれば、続くまで眠る（画面の書き換えを頼み続けない）。 */
    private suspend fun going() { if (stopped) snapshotFlow { stopped }.first { !it } }

    /** [ms] の間、[onFrame] に進み具合（0〜1）を渡す。止めている間は進まない。 */
    private suspend fun run(ms: Int, onFrame: (Float) -> Unit) {
        var gone = 0f
        var last = withFrameNanos { it }
        while (gone < ms) {
            if (stopped) { going(); last = withFrameNanos { it } }
            val now = withFrameNanos { it }
            val step = ((now - last) / 1e6f).coerceAtMost(LONG_FRAME_MS)
            gone += step; spent += step
            onFrame((gone / ms).coerceIn(0f, 1f))
            last = now
        }
    }

    /** 何も動かさずに [ms] 待つ。時計だけで待ち、画面は書き換えない。 */
    suspend fun rest(ms: Int) {
        var left = ms.toLong()
        while (left > 0) {
            going()
            val from = System.nanoTime()
            withTimeoutOrNull(left) { snapshotFlow { stopped }.first { it } }
            val passed = ((System.nanoTime() - from) / 1_000_000).coerceIn(1, left)
            left -= passed; spent += passed
        }
    }

    suspend fun appear(to: Offset) { at = to; visible = true; rest(APPEAR_MS) }

    /** 指を置く。[touch] が false なら絵だけ（中身には送らない）。 */
    suspend fun press(touch: Boolean = true) {
        pressed = true
        if (touch) { downAt = SystemClock.uptimeMillis(); sending = true; send(MotionEvent.ACTION_DOWN) }
        withFrameNanos { }
    }

    /** [to] まで動かす。[flick] なら、離すまで速くなり続ける（払う）。 */
    suspend fun move(to: Offset, ms: Int, flick: Boolean = false, onMove: (Offset) -> Unit = {}) {
        val from = at
        run(ms) { t ->
            val u = if (flick) t * t * (1.6f - 0.6f * t) else t * t * (3f - 2f * t)
            at = Offset(lerp(from.x, to.x, u), lerp(from.y, to.y, u))
            if (sending) send(MotionEvent.ACTION_MOVE)
            onMove(at)
        }
    }

    suspend fun release() {
        if (sending) { send(MotionEvent.ACTION_UP); sending = false }
        pressed = false
        withFrameNanos { }
    }

    suspend fun vanish(after: Int = 120) { rest(after); visible = false }

    /** 途中で終わったとき、押したままにしない。 */
    internal fun drop() {
        if (sending) { send(MotionEvent.ACTION_CANCEL); sending = false }
        pressed = false; visible = false
    }

    private fun send(action: Int) {
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        view()?.dispatchTouchEvent(event)
        event.recycle()
    }

    private companion object {
        const val APPEAR_MS = 260
        const val LONG_FRAME_MS = 32f
    }
}

/**
 * 動く見本の台。[content] を入れ子の画面に置き、[script] の指で動かし続ける。端末の指は中へ渡さず、押すと止まる・続く。
 * 触感は鳴らさない。アニメーションを削除しているときは台本を流さず、[still] を 1 回だけ行って、そのまま見せる。
 */
@Composable
fun DemoStage(
    clock: DemoClock,
    description: String,
    modifier: Modifier = Modifier,
    /** 指の丸の半径（見本は縮めて描くので、その分だけ大きくする）。 */
    finger: Dp = 20.dp,
    still: (suspend DemoHand.() -> Unit)? = null,
    /** 送って画面の外へ出たら止める（層だけで動かす面の中では、場所の変化が届かないので使わない）。 */
    scrolls: Boolean = false,
    script: suspend DemoHand.() -> Unit,
    content: @Composable () -> Unit,
) {
    val removed = rememberAnimationsRemoved()
    var host by remember { mutableStateOf<ComposeView?>(null) }
    val hand = remember(clock) { DemoHand(clock) { host } }
    val body by rememberUpdatedState(content)
    val play by rememberUpdatedState(script)
    val pose by rememberUpdatedState(still)
    var seen by remember { mutableStateOf(true) }
    val front by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    // 組み立ての中で読む（SideEffect の中だけで読むと、見えるようになっても伝わらず、眠ったままになる）
    val awake = seen && front.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    androidx.compose.runtime.SideEffect { hand.awake = awake }
    LaunchedEffect(host, hand, removed) {
        val view = host ?: return@LaunchedEffect
        try {
            while (view.width == 0) withFrameNanos { }
            // 途中の形のまま、画面を離れるまで見せる
            if (removed) { pose?.invoke(hand); kotlinx.coroutines.awaitCancellation() }
            while (true) { hand.spent = 0f; play(hand); withFrameNanos { } }
        } finally { hand.drop() }
    }
    val shown = animateFloatAsState(if (hand.visible) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "demoHandShown")
    val down = animateFloatAsState(if (hand.pressed) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "demoHandDown")
    val colors = MaterialTheme.colorScheme
    val face = colors.inverseSurface.takeIf { it.red + it.green + it.blue > 1.5f } ?: colors.inverseOnSurface
    Box(if (scrolls) modifier.onGloballyPositioned { seen = !it.boundsInWindow().isEmpty } else modifier) {
        AndroidView(
            factory = { context ->
                ComposeView(context).apply {
                    // 中身は読み上げない（見本は 1 つの絵として説明を読む）
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setContent { CompositionLocalProvider(LocalLauncherHaptics provides LauncherHaptics.None) { body() } }
                    host = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize()
                .semantics { contentDescription = description }
                .pointerInput(clock) { detectTapGestures { clock.paused = !clock.paused } }
                .drawBehind { drawHand(hand.at, finger.toPx(), shown.value, down.value, face, colors.scrim) },
        )
    }
}

/** 指の丸。押すと少し縮み、まわりに薄い輪が出る。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHand(at: Offset, radius: Float, shown: Float, down: Float, face: Color, shade: Color) {
    if (shown <= 0f) return
    val r = radius * lerp(1.25f, 1f, down)
    drawCircle(shade, r * 1.12f, at + Offset(0f, r * 0.12f), alpha = 0.22f * shown)
    drawCircle(face, r * lerp(1f, 1.45f, down.coerceIn(0f, 1f)), at, alpha = 0.35f * shown)
    drawCircle(face, r, at, alpha = 0.92f * shown)
}

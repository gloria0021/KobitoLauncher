package jp.miyavi.android.kobitolauncher

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration

/**
 * Robolectric で画面を実際に組み立てて、指で触る。環境変数 KOBITO_SHOTS にフォルダを入れると絵も残す。
 *
 * Compose の時計と設定の保存先はプロセスに 1 つで、同じ環境の 2 本目からは前の試験のものが残って動かない。
 * 使う試験は 1 本ごとに `@Config(instrumentedPackages = ["ほかと重ならない名前"])` を付け、別の環境（クラスローダー）で動かす。
 */
class ScreenDriver(window: android.view.Window) {
    constructor(activity: Activity) : this(activity.window)
    val decor: View = window.decorView

    /** 画面の時計を進める。長押しの判定とお知らせの時間切れは実時間で待つので、同じだけ実際にも待つ。 */
    fun pass(ms: Long) = repeat((ms / 16).toInt().coerceAtLeast(1)) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        Snapshot.sendApplyNotifications()
        Thread.sleep(16)
    }

    private fun roots(v: View = decor): List<RootForTest> =
        (if (v is RootForTest) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { roots(g.getChildAt(it)) } } ?: emptyList())

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)

    fun find(text: String): SemanticsNode? = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.firstOrNull { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    /** 文字を入れる欄。 */
    fun editable(): SemanticsNode? = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.firstOrNull { it.config.getOrNull(SemanticsActions.SetText) != null }

    /** 同じ文字のものを全部、上から順に。 */
    fun all(text: String): List<SemanticsNode> = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.filter { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }.sortedBy { it.boundsInRoot.top }

    /** 文字が [start] で始まるものを全部。 */
    fun starting(start: String): List<SemanticsNode> = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.filter { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(start) } == true
    }

    /** 読み上げの名前で探す。 */
    fun described(name: String): SemanticsNode? = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.firstOrNull { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == name } == true
    }

    /** 読み上げの名前が [start] で始まるものがあるか。 */
    fun reads(start: String): Boolean = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.any { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(start) } == true
    }

    /** 読み上げの名前が [match] に合う最初のものの、上の端。 */
    fun topOf(match: (String) -> Boolean): Float? = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }.firstOrNull { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.any(match) == true
    }?.positionInRoot?.y

    /** 押してすぐ離す（その後の時間を進めない）。 */
    fun tapFast(at: Offset) { val down = SystemClock.uptimeMillis(); send(down, MotionEvent.ACTION_DOWN, at); pass(32); send(down, MotionEvent.ACTION_UP, at) }

    /** [title] という名前で開いている面の中の、読み上げの名前が [name] のもの。面が開いていなければ null。 */
    fun inPane(title: String, name: String): SemanticsNode? = roots().flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }
        .filter { it.config.getOrNull(SemanticsProperties.PaneTitle) == title }.flatMap(::all)
        .firstOrNull { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == name } == true }

    fun touch(at: Offset, holdMs: Long) {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, at); pass(holdMs); send(down, MotionEvent.ACTION_UP, at); pass(600)
    }

    fun tap(text: String) = touch(requireNotNull(find(text)) { "「$text」が無い" }.boundsInRoot.center, 40)

    /** [from] から [to] へ [steps] 回に分けて動かして離す。 */
    fun swipe(from: Offset, to: Offset, steps: Int = 12) {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, from)
        for (i in 1..steps) { pass(16); send(down, MotionEvent.ACTION_MOVE, from + (to - from) * (i / steps.toFloat())) }
        pass(16); send(down, MotionEvent.ACTION_UP, to); pass(600)
    }

    /** 置いてすぐ動かす（描画が重い画面で、動かす前に長押しとみなされないように）。 */
    fun flick(from: Offset, to: Offset, steps: Int = 8) {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, from)
        for (i in 1..steps) { send(down, MotionEvent.ACTION_MOVE, from + (to - from) * (i / steps.toFloat())); pass(16) }
        send(down, MotionEvent.ACTION_UP, to); pass(600)
    }

    /** 払ってすぐ離す（離した後の時間を進めない。続けて払う試験に）。 */
    fun dash(from: Offset, to: Offset, steps: Int = 5) {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, from)
        for (i in 1..steps) { pass(16); send(down, MotionEvent.ACTION_MOVE, from + (to - from) * (i / steps.toFloat())) }
        send(down, MotionEvent.ACTION_UP, to)
    }

    /** [from] から [to] へ動かし、指を置いたまま [held] をしてから離す。[atOnce] なら置いてすぐ動かす（[flick] と同じ理由）。 */
    fun drag(down: Long, from: Offset, to: Offset, steps: Int = 12, atOnce: Boolean = false, held: () -> Unit) {
        send(down, MotionEvent.ACTION_DOWN, from)
        for (i in 1..steps) { if (!atOnce || i > 1) pass(16); send(down, MotionEvent.ACTION_MOVE, from + (to - from) * (i / steps.toFloat())) }
        held()
        send(down, MotionEvent.ACTION_UP, to); pass(300)
    }

    /** 指を置く・動かす・離すを、1 つずつ（途中で様子を見る試験）。 */
    fun press(down: Long, at: Offset) = send(down, MotionEvent.ACTION_DOWN, at)
    fun moveTo(down: Long, at: Offset) = send(down, MotionEvent.ACTION_MOVE, at)
    fun lift(down: Long, at: Offset) = send(down, MotionEvent.ACTION_UP, at)

    private fun send(down: Long, action: Int, at: Offset) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        decor.dispatchTouchEvent(event)
        event.recycle()
    }

    fun shot(name: String) {
        val dir = System.getenv("KOBITO_SHOTS") ?: return
        val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp).apply { drawColor(0xFF4A5A6A.toInt()) })
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        /**
         * 動き続ける印（読み込みの印など）が出る画面の試験で、画面を作る前に呼ぶ。ふだんは、動きが止まるまで時計が勝手に進むので、
         * 止まらない動きがあると終わらない。これを呼ぶと、[pass] で進めた分だけ、実機に近い間隔で描く。
         */
        fun paced() {
            org.robolectric.shadows.ShadowChoreographer.setPaused(true)
            org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        }
    }
}

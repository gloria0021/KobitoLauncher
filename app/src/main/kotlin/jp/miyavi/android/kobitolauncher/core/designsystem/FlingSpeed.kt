package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity

/**
 * 指を離したときの、払いの速さ。止めてから離したら、払ったことにしない（specs/001 FR-042a）。
 * 指が止まっている間は動きが届かず、[VelocityTracker] だけでは止める前の速さが残る。
 */
class FlingSpeed {
    private val tracker = VelocityTracker()
    private var last = 0L

    fun reset() = tracker.resetTracking()

    /** 時刻 [time] に [position] へ動いた。つかんだ物そのものが動くときは、中の位置ではなく、動いた量の積み上げを渡す（逆向きの速さになる）。 */
    fun add(time: Long, position: Offset) {
        last = time
        tracker.addPosition(time, position)
    }

    /** 時刻 [time] に離したときの速さ（px/秒）。 */
    fun releasedAt(time: Long): Velocity = if (time - last > RESTED_MS) Velocity.Zero else tracker.calculateVelocity()

    private companion object {
        /** これより長く止まってから離れたら、払ったことにしない。 */
        const val RESTED_MS = 40L
    }
}

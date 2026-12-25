package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_DELAY
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_LENS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_NEAR
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_REACH
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_STIFF_FAR
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WAVE_STIFF_NEAR
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WOBBLE_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WOBBLE_KICK
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_WOBBLE_STIFFNESS
import jp.miyavi.android.kobitolauncher.core.model.FeedEntrance
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 段ごとに入れ替わる動き（案 H。マスター選択 2026-12-24。モック kobitolauncher-feed-entrance）。
 * 画面を高さで [ROWS] 段に分け、段ごとの「入れ替わった割合」を持つ。指の高さは指にぴったり付き、離れた段ほど遅れて、ばねで追いかける。
 * フィードのカードもホームの物も、同じ高さなら同じ値で動くので、記事がその高さのアイコンを右へ送り出したように見える。
 */
@Stable
class FeedWave {
    private val at = FloatArray(ROWS)
    private val speed = FloatArray(ROWS)
    /** 先に動く高さ（0〜1）。つかみ直した所へは、飛ばずに寄っていく。 */
    var lens = 0.5f
        private set
    private var finger = 0.5f
    /** 決まる所を越えたときの弾み（花びらの深さ・縁のふくらみに足す）。 */
    var wobble = 0f
        private set
    private var wobbleSpeed = 0f
    /** 値が変わったことを、描く所・置く所に知らせる。 */
    private var tick by mutableIntStateOf(0)

    /** 高さ [y]（画面の割合）で、入れ替わった割合。[progress] は指の割合。 */
    fun at(y: Float, progress: Float): Float {
        tick
        val row = y.coerceIn(0f, 1f) * (ROWS - 1)
        val i = row.toInt().coerceAtMost(ROWS - 2)
        val near = (abs(y - lens) / FEED_WAVE_NEAR).coerceIn(0f, 1f)
        return lerp(progress, lerp(at[i], at[i + 1], row - i), near * near * (3f - 2f * near))
    }

    /** 値が変わったら描き直してもらう（[lens]・[wobble] を使う所で呼ぶ）。 */
    fun watch() { tick }

    /** 決まる所を越えた（[open] は開く側へ）。 */
    fun kick(open: Boolean) { wobbleSpeed += if (open) FEED_WOBBLE_KICK else -FEED_WOBBLE_KICK }

    /** 高さ [y] をつかんだ。止まっていたなら、そこからすぐ始める。 */
    fun grab(y: Float, resting: Boolean) {
        finger = y.coerceIn(0f, 1f)
        if (resting) lens = finger
    }

    /** [dt] 秒進める。落ち着いたら true（それ以上呼ばなくてよい）。 */
    fun step(dt: Float, progress: Float): Boolean {
        lens += (finger - lens) * (dt * FEED_WAVE_LENS).coerceAtMost(1f)
        if (abs(finger - lens) < 0.002f) lens = finger
        var still = lens == finger
        for (i in 0 until ROWS) {
            val far = (abs(i / (ROWS - 1f) - lens) / FEED_WAVE_REACH).coerceIn(0f, 1f)
            val goal = goal(progress, far)
            val stiffness = lerp(FEED_WAVE_STIFF_NEAR, FEED_WAVE_STIFF_FAR, far)
            val h = dt / SUBSTEPS
            repeat(SUBSTEPS) {
                speed[i] += (stiffness * (goal - at[i]) - 2f * FEED_WAVE_DAMPING * sqrt(stiffness) * speed[i]) * h
                at[i] += speed[i] * h
            }
            if (abs(goal - at[i]) < 0.0008f && abs(speed[i]) < 0.01f) { at[i] = goal; speed[i] = 0f } else still = false
        }
        val h = dt / SUBSTEPS
        repeat(SUBSTEPS) {
            wobbleSpeed += (-FEED_WOBBLE_STIFFNESS * wobble - 2f * FEED_WOBBLE_DAMPING * sqrt(FEED_WOBBLE_STIFFNESS) * wobbleSpeed) * h
            wobble += wobbleSpeed * h
        }
        if (abs(wobble) < 0.002f && abs(wobbleSpeed) < 0.05f) { wobble = 0f; wobbleSpeed = 0f } else still = false
        tick++
        return still
    }

    /** 動きを付けずに [progress] へそろえる。 */
    fun snap(progress: Float) {
        at.fill(progress); speed.fill(0f)
        lens = finger
        wobble = 0f; wobbleSpeed = 0f
        tick++
    }

    private fun goal(progress: Float, far: Float): Float {
        val delay = far * FEED_WAVE_DELAY
        return ((progress - delay) / (1f - delay)).coerceIn(0f, 1f)
    }

    private companion object {
        const val ROWS = 13
        const val SUBSTEPS = 4
    }
}

/** フィードの物が、自分の高さの動きで左から入る（[side] は引き出す向き）。位置は置く段で動かし、ガラスの下の絵とずらさない。 */
internal fun Modifier.ridesIn(feed: SidePanel, side: Float): Modifier = composed {
    val y = remember { FloatArray(1) }
    onPlaced { y[0] = it.positionInRoot().y + it.size.height / 2f }
        .absoluteOffset { IntOffset((feed.stage.feedShift(y[0]) * side).roundToInt(), 0) }
}

/** ホームの物が、フィードに場所を譲る。[move] には、画面での左端と真ん中の高さ（px）を渡す。 */
internal fun Modifier.ridesOut(move: GraphicsLayerScope.(left: Float, y: Float) -> Unit): Modifier = composed {
    val at = remember { FloatArray(2) }
    onPlaced { val p = it.positionInRoot(); at[0] = p.x; at[1] = p.y + it.size.height / 2f }.graphicsLayer { move(at[0], at[1]) }
}

/**
 * 重なって開く面 [over] に、この面が場所を譲る。段ごと・縁では引いた分だけ [side] の向きへ押し出され、花びらではホームと同じく奥へ下がる。
 * 横の位置は置く段で動かし、ガラスの下の絵とずらさない。
 */
internal fun Modifier.yieldsTo(over: SidePanel?, side: Float, keeps: Boolean = false): Modifier =
    if (over == null) this
    // 広い画面では、隠れずに隣の面へずれる
    else if (keeps) absoluteOffset { IntOffset((over.progress * over.stage.width * side).roundToInt(), 0) }
    else absoluteOffset { IntOffset(if (over.stage.entrance == FeedEntrance.Bloom) 0 else (over.progress * over.stage.width * side).roundToInt(), 0) }
        .graphicsLayer { if (over.stage.entrance == FeedEntrance.Bloom) over.stage.moveHome(this, side) else alpha = (1f - over.progress).coerceIn(0f, 1f) }

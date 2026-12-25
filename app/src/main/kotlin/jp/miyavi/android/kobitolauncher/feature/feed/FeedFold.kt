package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_CARD_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_CARD_STIFFNESS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_GAP_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_KICK
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_OPEN_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_STAGGER_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_FOLD_STIFFNESS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 読んだ記事を隠す・戻す動き（普通のばね。マスター選択 2026-12-25。モック kobitolauncher-feed-vanish-spring）。
 * カードは一瞬ふくらんでからその場で縮み、空いた分だけ前後の記事が同時に寄って、少し行き過ぎて押し返される。戻すときは逆。
 * 縮みきるまでは一覧に残す（[ids]）。値は測る所・描く所で読み、一覧を組み直さない。
 */
@Stable
internal class FeedFolds(private val scope: CoroutineScope) {
    @Stable
    internal class Fold(start: Float) {
        private val scaleNow = Animatable(start, 0.002f)
        private val gapNow = Animatable(start, 0.002f)
        /** 消えていく途中か（戻ってくる途中なら false）。 */
        var leaving by mutableStateOf(false)
        var job: Job? = null
        /** 縮んでいないときの高さ（px）。 */
        var height = 0

        /** カードの大きさと、一覧で占める高さの割合。どちらも弾みで少し越える。 */
        val scale: Float get() = scaleNow.value.coerceIn(0f, OVER_MAX)
        val gap: Float get() = gapNow.value.coerceIn(UNDER_MAX, OVER_MAX)

        /** 行き過ぎて、下の記事を引き上げる量（px。0 以下）。高いカードでも、行 1 つ分と同じ弾みにとどめる。 */
        fun pull(density: Density): Float = gap.coerceAtMost(0f) * height.toFloat().coerceAtMost(with(density) { ROW.toPx() })

        suspend fun run(wait: Long) = coroutineScope {
            val out = leaving
            val moving = scaleNow.isRunning || scaleNow.velocity != 0f
            delay(wait)
            launch {
                if (out) scaleNow.animateTo(0f, spring(FEED_FOLD_CARD_DAMPING, FEED_FOLD_CARD_STIFFNESS, 0.002f), if (moving) scaleNow.velocity else FEED_FOLD_KICK)
                else scaleNow.animateTo(1f, spring(FEED_FOLD_OPEN_DAMPING, FEED_FOLD_STIFFNESS, 0.002f))
            }
            launch { gapNow.animateTo(if (out) 0f else 1f, spring(FEED_FOLD_GAP_DAMPING, FEED_FOLD_STIFFNESS, 0.002f)) }
        }
    }

    private var folds by mutableStateOf(emptyMap<String, Fold>())
    /** 動いている記事。 */
    val ids: Set<String> get() = folds.keys
    val busy: Boolean get() = folds.isNotEmpty()
    fun of(id: String): Fold? = folds[id]
    fun leaves(id: String) = folds[id]?.leaving == true

    /** [ids]（上から順）を消す。縮みきったら [gone] を待って、一覧から抜く。 */
    fun shut(ids: List<String>, gone: suspend () -> Unit = {}) = start(ids, leaving = true, gone)

    /** [ids]（上から順）を、隙間を押し広げながら戻す。消えていく途中のものは、今の大きさから戻る。[ids] に無いもの（画面の外へ出た）は、すぐ元の大きさにする。 */
    fun open(ids: List<String>) {
        drop(folds.keys - ids.toSet())
        start(ids, leaving = false) {}
    }

    /** 全部、動きを終わらせる（別の一覧へ替わった）。 */
    fun clear() = drop(folds.keys)

    private fun drop(ids: Set<String>) {
        if (ids.isEmpty()) return
        ids.forEach { folds[it]?.job?.cancel() }
        folds = folds - ids
    }

    private fun start(ids: List<String>, leaving: Boolean, after: suspend () -> Unit) {
        folds = folds + ids.associateWith { folds[it] ?: Fold(if (leaving) 1f else 0f) }
        ids.forEachIndexed { i, id ->
            val fold = folds.getValue(id)
            fold.leaving = leaving
            fold.job?.cancel()
            fold.job = scope.launch {
                fold.run(i * FEED_FOLD_STAGGER_MS)
                after()
                if (folds[id] === fold) folds = folds - id
            }
        }
    }

    /** [rank] 番目の記事より上で行き過ぎている分の合計（px。0 以下）。[rankOf] は記事の並びの番号。 */
    fun pull(rank: Int, density: Density, rankOf: (String) -> Int?): Float {
        var sum = 0f
        for ((id, fold) in folds) if ((rankOf(id) ?: continue) < rank) sum += fold.pull(density)
        return sum
    }

    companion object {
        private const val OVER_MAX = 1.12f
        private const val UNDER_MAX = -0.16f
        private val ROW = 125.dp
    }
}

/** カードの下の間 [below] を足し、縮んでいる間は、その割合の高さだけ場所を取る。カードは場所の真ん中に置く。 */
internal fun Modifier.foldable(fold: FeedFolds.Fold?, below: State<Dp>): Modifier = layout { measurable, constraints ->
    val card = measurable.measure(constraints)
    val full = card.height + below.value.roundToPx()
    fold?.height = full
    val height = if (fold == null) full else (full * fold.gap.coerceAtLeast(0f)).roundToInt()
    layout(card.width, height) { card.place(0, (height - full) / 2) }
}

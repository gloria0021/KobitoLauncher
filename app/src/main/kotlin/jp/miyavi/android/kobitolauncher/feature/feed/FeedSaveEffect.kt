package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as mix
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.cookie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * 記事を保存したときの演出（A の後に C。マスター選択 2026-12-24。モック kobitolauncher-feed-save）。
 * 長押しの間、指の下でクッキー形が育つ → 決まるとカード全体へ色が広がる → 1 つの印にまとまる → 保存ボタンへ飛ぶ。
 * どれもばねで進み、値は描く所で読む。
 */

/** カード 1 枚の側: 育つ・広がる・まとまる。 */
@Stable
internal class SaveBurst {
    private val hold = Animatable(0f)
    private val spread = Animatable(0f)
    private val gather = Animatable(0f)
    private var at = Offset.Zero
    private val path = Path()
    /** 広がってからまとまるまで。その間は、カードの印をまだ出さない。 */
    var running by mutableStateOf(false)
        private set

    /** 指を置いた（[at] はカードの中の位置）。すぐ離したタップでは見せない。離すと [released] で縮む。 */
    suspend fun press(at: Offset, released: suspend () -> Unit) = kotlinx.coroutines.coroutineScope {
        if (running) { released(); return@coroutineScope }
        this@SaveBurst.at = at
        hold.snapTo(0f)
        val grow = launch { delay(HOLD_AFTER_MS); hold.animateTo(1f, spring(1f, 160f)) }
        released()
        grow.cancel()
        if (!running) hold.animateTo(0f, spring(1f, 900f))
    }

    /** 保存した。まとまり終わったら戻る（そこから印が飛ぶ）。 */
    suspend fun play() {
        running = true
        try {
            spread.snapTo(0f); gather.snapTo(0f)
            kotlinx.coroutines.coroutineScope {
                launch { spread.animateTo(1f, spring(1f, 480f, 0.005f)) }
                delay(GATHER_AFTER_MS)
                gather.animateTo(1f, spring(1f, 300f, 0.01f))
            }
        } finally {
            running = false
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { hold.snapTo(0f); spread.snapTo(0f); gather.snapTo(0f) }
        }
    }

    /** 面の色の上、文字の下に描く。写真が面を覆うカードでは、写真の上にも薄く重ねる（[over]）。 */
    fun paint(soft: Color, strong: Color, over: Boolean): Modifier = Modifier.drawWithContent {
        fun shape(alpha: Float) {
            val h = hold.value.coerceIn(0f, 1f)
            val s = spread.value
            val g = gather.value.coerceIn(0f, 1f)
            if (h <= 0f && s <= 0f) return
            val seed = HOLD_RADIUS.toPx() * h
            val cover = hypot(max(at.x, size.width - at.x), max(at.y, size.height - at.y)) * COVER
            val radius = lerp(lerp(seed, cover, s), MARK_SIZE.toPx() / 2f, g)
            val end = markAt(size.width, size.height)
            cookie(path, Offset(lerp(at.x, end.x, g), lerp(at.y, end.y, g)), radius, 60f * h + 110f * s, mix(soft, strong, ((g - 0.4f) / 0.6f).coerceIn(0f, 1f)).copy(alpha = alpha))
        }
        shape(1f)
        drawContent()
        if (over) shape(0.38f)
    }

    companion object {
        /** 印がまとまる場所（カードの中。px）。 */
        fun markAt(width: Float, height: Float) = Offset(width * 0.62f, height / 2f)
        private const val HOLD_AFTER_MS = 90L
        private const val GATHER_AFTER_MS = 270L
        private const val COVER = 1.16f
        private val HOLD_RADIUS = 38.dp
        val MARK_SIZE = 56.dp
    }
}

/** 面の側: 印が保存ボタンへ飛ぶ。続けて保存したら、それぞれに飛ぶ。 */
@Stable
internal class SaveFlights {
    internal class Flight(val id: String, val from: Offset)
    internal val flying = mutableStateListOf<Flight>()
    /** 保存したが、印がまだボタンに着いていない記事。初めての保存では、着いてからボタンが現れる。 */
    internal val incoming = mutableStateListOf<String>()
    /** 保存ボタンの真ん中（ルートの座標。まだ出ていなくても、出る場所）。 */
    var target = Offset.Zero
    /** 着いたときの、ボタンの弾み。 */
    val bump = Animatable(0f)
    /** 決まった瞬間に、隣の記事が少しよける。 */
    val nudge = Animatable(0f)
    var nudged by mutableStateOf<String?>(null)
        private set

    fun begin(id: String, scope: CoroutineScope) {
        if (id !in incoming) incoming += id
        nudged = id
        scope.launch { nudge.snapTo(0f); nudge.animateTo(0f, spring(0.5f, 520f), initialVelocity = 22f) }
    }

    fun launch(id: String, from: Offset) { if (id in incoming) flying += Flight(id, from) }

    /** 途中で画面から外れた・保存を外した。 */
    fun drop(id: String) { incoming -= id; flying.removeAll { it.id == id } }
}

/** 飛んでいる印を描く。[landed] で触感は鳴らさない（鳴らすのは、長押しで決まったときの 1 回だけ）。 */
@Composable
internal fun SaveFlightLayer(flights: SaveFlights, scope: CoroutineScope) {
    val colors = MaterialTheme.colorScheme
    flights.flying.forEach { f ->
        key(f) {
            val go = remember { Animatable(0f) }
            LaunchedEffect(f) {
                try {
                    go.animateTo(1f, spring(1f, 95f, 0.02f))
                } finally {
                    flights.flying.remove(f)
                    flights.incoming -= f.id
                }
                scope.launch { flights.bump.animateTo(0f, spring(0.34f, 420f), initialVelocity = 6f) }
            }
            val path = remember { Path() }
            Box(
                Modifier.offset {
                    val u = go.value
                    val x = lerp(f.from.x, flights.target.x, u) + sin(PI.toFloat() * u.coerceIn(0f, 1f)) * -40.dp.toPx()
                    // 初めはゆっくり、あとから上がる（投げ上げたような弧）
                    val y = lerp(f.from.y, flights.target.y, u * u * 0.45f + u * 0.55f)
                    val half = SaveBurst.MARK_SIZE.toPx() / 2f
                    IntOffset((x - half).roundToInt(), (y - half).roundToInt())
                }.size(SaveBurst.MARK_SIZE).graphicsLayer {
                    val u = go.value.coerceIn(0f, 1f)
                    val s = lerp(1f + 0.18f * sin(PI.toFloat() * (u * 4f).coerceAtMost(1f)), 0.5f, ((u - 0.25f) / 0.75f).coerceIn(0f, 1f))
                    scaleX = s; scaleY = s
                }.drawBehind { cookie(path, center, size.minDimension / 2f / 1.1f, 170f + 200f * go.value, colors.primary) },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_huge_bookmark), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(24.dp).graphicsLayer { alpha = (go.value * 8f).coerceIn(0f, 1f) }) }
        }
    }
}

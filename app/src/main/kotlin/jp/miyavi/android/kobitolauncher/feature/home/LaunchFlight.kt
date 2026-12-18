package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import android.view.RoundedCorner
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_FADE_FROM
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_ICON_GROW
import jp.miyavi.android.kobitolauncher.core.designsystem.LAUNCH_FLIGHT_TARGET
import jp.miyavi.android.kobitolauncher.core.designsystem.SQUARE_CORNER_FRACTION
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * アプリを開くときの、アイコンが画面の中央へ飛び込む動き（案 A。マスター選択 2026-12-18）。
 *
 * Android 17 は、ランチャーの「アイコンから広がる」指定を新しいタスクの窓に効かせず、窓は中央から四角で出る
 * （research R21）。そこでランチャーの側で、押したアイコンを膨らませながら中央（窓が出る所）へ飛ばし、角丸の四角に変える。
 * 面はアイコンの地の色、真ん中にアイコン（アプリの起動画面と同じ並び）なので、OS の窓が重なると「アイコンが画面になった」ように見える。
 * アプリは押した瞬間に開く（待たせない。AGENTS.md 2.8）。毎フレームの値は描画の中で読む。
 */
@Stable
class LaunchFlight {
    internal var flight by mutableStateOf<Flight?>(null)
        private set
    internal val progress = Animatable(0f)

    /** 飛んでいるアイコンのホームの要素（置いた側を隠す）。 */
    val itemId: Long? get() = flight?.itemId

    internal class Flight(val icon: ImageBitmap, val from: Rect, val color: Color, val circle: Boolean, val itemId: Long?)

    fun start(scope: CoroutineScope, icon: ImageBitmap, from: Rect, shape: IconShape, itemId: Long?, spec: androidx.compose.animation.core.FiniteAnimationSpec<Float>, fallback: Color) {
        flight = Flight(icon, from, edgeColor(icon, fallback), shape == IconShape.Circle, itemId)
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, spec)
        }
    }

    /** ホームへ戻った・開けなかったとき。 */
    fun clear(scope: CoroutineScope) {
        flight = null
        scope.launch { progress.snapTo(0f) }
    }

    private companion object {
        /** アイコンの地の色（上の縁の少し内側。アプリの起動画面の地の色に近い）。 */
        fun edgeColor(icon: ImageBitmap, fallback: Color): Color {
            val bmp = icon.asAndroidBitmap()
            val x = bmp.width / 2
            val y = (bmp.height * 0.12f).roundToInt().coerceIn(0, bmp.height - 1)
            val px = runCatching { bmp.getPixel(x, y) }.getOrDefault(0)
            return if (px ushr 24 < 200) fallback else Color(px)
        }
    }
}

/** 飛んでいるアイコンを描く層（ホームのいちばん上）。 */
@Composable
fun LaunchFlightLayer(state: LaunchFlight, modifier: Modifier = Modifier) {
    val f = state.flight ?: return
    // 行き先の角は画面の角の丸み（アプリの窓と同じ形で引き継ぐ）。取れなければ 32dp
    val view = LocalView.current
    val screenCorner = remember(view) {
        view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()
    }
    Box(
        modifier.fillMaxSize().drawBehind {
            val p = state.progress.value
            val t = p.coerceIn(0f, 1.15f)
            // 行き先: 画面の中央の、[LAUNCH_FLIGHT_TARGET] の大きさ（画面いっぱい）
            val tw = size.width * LAUNCH_FLIGHT_TARGET
            val th = size.height * LAUNCH_FLIGHT_TARGET
            val to = Rect(Offset((size.width - tw) / 2f, (size.height - th) / 2f), Size(tw, th))
            val left = lerp(f.from.left, to.left, t)
            val top = lerp(f.from.top, to.top, t)
            val w = lerp(f.from.width, to.width, t).coerceAtLeast(1f)
            val h = lerp(f.from.height, to.height, t).coerceAtLeast(1f)
            val startCorner = if (f.circle) f.from.width / 2f else f.from.width * SQUARE_CORNER_FRACTION
            val endCorner = screenCorner ?: FALLBACK_CORNER.toPx()
            val corner = lerp(startCorner, endCorner, t.coerceIn(0f, 1f)).coerceAtMost(minOf(w, h) / 2f)
            // 最後の少しで消えて、OS の窓に引き継ぐ
            val alpha = if (p <= LAUNCH_FLIGHT_FADE_FROM) 1f else (1f - (p - LAUNCH_FLIGHT_FADE_FROM) / (1f - LAUNCH_FLIGHT_FADE_FROM)).coerceIn(0f, 1f)
            if (alpha <= 0f) return@drawBehind
            val rr = RoundRect(left, top, left + w, top + h, CornerRadius(corner))
            val path = Path().apply { addRoundRect(rr) }
            clipPath(path) {
                drawRect(f.color, Offset(left, top), Size(w, h), alpha = alpha)
                // 真ん中のアイコンは、元の大きさから少しだけ大きくなる
                val iconSize = f.from.width * lerp(1f, LAUNCH_FLIGHT_ICON_GROW, t.coerceIn(0f, 1f))
                val ix = left + (w - iconSize) / 2f
                val iy = top + (h - iconSize) / 2f
                drawImage(
                    f.icon,
                    dstOffset = IntOffset(ix.roundToInt(), iy.roundToInt()),
                    dstSize = IntSize(iconSize.roundToInt(), iconSize.roundToInt()),
                    alpha = alpha,
                )
            }
        },
    )
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** 画面の角の丸みが取れないときの、行き先の角。 */
private val FALLBACK_CORNER = 32.dp

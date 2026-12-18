package jp.miyavi.android.genericlauncher.core.designsystem

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.function.Consumer
import kotlin.math.roundToInt

// 壁紙のぼかし（AGENTS.md 2.7、research R1・R3）。
// ランチャーは壁紙の絵を読まない（読めるのは「すべてのファイルへのアクセス」だけで、その許可があると決済アプリが開かなかった。
// マスター指摘 2026-12-18）。代わりに、ホームの窓の後ろ＝壁紙を OS にぼかしてもらう（FLAG_BLUR_BEHIND。Android 12 から、許可は要らない）。
// ぼけるのは窓の後ろ全体だけ。面ごとに壁紙をぼかすことはできない（それができる API は公開されていない）。

/** 「壁紙をぼかす」の 1 段あたりの半径。 */
val WALLPAPER_BLUR_STEP = 3.dp

/** ぼかしの半径を変える刻み（px）。指の動きで半径を変えるたびに窓の属性を送り直すので、細かすぎる変化は送らない。 */
private const val WINDOW_BLUR_STEP_PX = 2

/**
 * 後ろを深くする（壁紙をぼかす）割合を出すもの。アプリ一覧・フォルダ・ウィジェットの一覧が、開く割合を出す。
 * 窓のぼかしは一番深いものに合わせる。
 */
@Stable
class WindowDepth {
    private val sources = mutableStateListOf<() -> Float>()

    /** 今の深さ（0〜1）。毎フレームの値なので、スナップショットの中で読む。 */
    fun value(): Float {
        var max = 0f
        for (source in sources) max = maxOf(max, source())
        return max.coerceIn(0f, 1f)
    }

    internal fun add(source: () -> Float) { sources += source }
    internal fun remove(source: () -> Float) { sources -= source }
}

val LocalWindowDepth = staticCompositionLocalOf<WindowDepth?> { null }

/** 開く割合 [progress] で、後ろの壁紙をぼかす（ホームの上に出るシート・フォルダから呼ぶ）。 */
@Composable
fun ReportWindowDepth(progress: () -> Float) {
    val depth = LocalWindowDepth.current ?: return
    val current by rememberUpdatedState(progress)
    DisposableEffect(depth) {
        val source = { current() }
        depth.add(source)
        onDispose { depth.remove(source) }
    }
}

/**
 * OS が窓をまたぐぼかしを描けるか。端末が対応していない・省電力モード・映像のトンネル再生のときは OS が切る。
 * 切れたときは、ぼかしの代わりに暗くする（呼び出し側）。
 */
@Composable
fun rememberCrossWindowBlurEnabled(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(WindowManager::class.java) }
    var enabled by remember(manager) { mutableStateOf(manager.isCrossWindowBlurEnabled) }
    DisposableEffect(manager) {
        val listener = Consumer<Boolean> { enabled = it }
        manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose { manager.removeCrossWindowBlurEnabledListener(listener) }
    }
    return enabled
}

/**
 * ホームの窓の後ろ（壁紙）をぼかす。いつもは [base]、[depth] が 1 のとき [max]。
 * 半径は再構成を起こさずに追い、変わったときだけ窓の属性を送る。
 */
@Composable
fun WindowBehindBlur(base: Dp, max: Dp, enabled: Boolean, depth: () -> Float) {
    val window = LocalView.current.context.findActivity()?.window ?: return
    val density = LocalDensity.current
    val basePx = with(density) { base.roundToPx() }
    val maxPx = maxOf(basePx, with(density) { max.roundToPx() })
    val currentDepth by rememberUpdatedState(depth)
    LaunchedEffect(window, basePx, maxPx, enabled) {
        snapshotFlow {
            if (!enabled) 0 else {
                val radius = basePx + (maxPx - basePx) * currentDepth()
                (radius / WINDOW_BLUR_STEP_PX).roundToInt() * WINDOW_BLUR_STEP_PX
            }
        }.distinctUntilChanged().collect { window.setBlurBehind(it) }
    }
    DisposableEffect(window) { onDispose { window.setBlurBehind(0) } }
}

private fun Window.setBlurBehind(radius: Int) {
    val attrs = attributes
    val flagged = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0
    if (radius <= 0) {
        if (!flagged) return
        attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        attrs.blurBehindRadius = 0
    } else {
        if (flagged && attrs.blurBehindRadius == radius) return
        attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        attrs.blurBehindRadius = radius
    }
    attributes = attrs
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

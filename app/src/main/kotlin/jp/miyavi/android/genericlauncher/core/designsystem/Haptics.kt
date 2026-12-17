package jp.miyavi.android.genericlauncher.core.designsystem

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import jp.miyavi.android.genericlauncher.core.model.HapticSettings

/**
 * 触感フィードバック（AGENTS.md 2.11）。指の下で何かが「起きた瞬間」にだけ鳴らす。
 * 画面は `HapticFeedbackType` を直接使わず、ここの意味の名前で呼ぶ。強さと波形は端末の定義に任せる
 * （端末の「タッチ時のバイブレーション」にも従う）。
 */
@Stable
class LauncherHaptics internal constructor(
    private val feedback: HapticFeedback?,
    private val settings: State<HapticSettings>,
) {
    private var lastFrequentAt = 0L

    /** 長押しで持ち上がった・メニューが出た。 */
    fun grab() = play(settings.value.grab, HapticFeedbackType.LongPress)

    /** ドラッグした項目を置いた。 */
    fun drop() = play(settings.value.drop, HapticFeedbackType.GestureEnd)

    /** 置けなかった（ドックがいっぱい・重なり・ロック中）。 */
    fun reject() = play(settings.value.drop, HapticFeedbackType.Reject)

    /** アプリ一覧の開くか戻るかの境を越えた。 */
    fun threshold() = play(settings.value.threshold, HapticFeedbackType.GestureThresholdActivate)

    /** 段が変わった（ページ送り・スライダー・ウィジェットの大きさ・フォルダの台）。 */
    fun detent() = play(settings.value.detent, HapticFeedbackType.SegmentTick)

    /** 細かく続く目盛り（スクロールバーの頭の文字）。続けて鳴りすぎないよう間引く。 */
    fun frequentDetent() {
        val now = SystemClock.uptimeMillis()
        if (now - lastFrequentAt < FREQUENT_TICK_INTERVAL_MS) return
        lastFrequentAt = now
        play(settings.value.detent, HapticFeedbackType.SegmentFrequentTick)
    }

    /** スイッチ・1 つを選ぶ切り替え。 */
    fun toggle(on: Boolean) = play(settings.value.toggle, if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    private fun play(enabled: Boolean, type: HapticFeedbackType) {
        if (enabled) feedback?.performHapticFeedback(type)
    }

    companion object {
        val None = LauncherHaptics(null, mutableStateOf(HapticSettings()))
    }
}

val LocalLauncherHaptics = staticCompositionLocalOf { LauncherHaptics.None }

/** 根で 1 回だけ置く。設定は鳴らすときに読むので、設定が変わっても下を作り直さない。 */
@Composable
fun ProvideLauncherHaptics(settings: HapticSettings, content: @Composable () -> Unit) {
    val feedback = LocalHapticFeedback.current
    val current = rememberUpdatedState(settings)
    val haptics = remember(feedback) { LauncherHaptics(feedback, current) }
    CompositionLocalProvider(LocalLauncherHaptics provides haptics, content = content)
}

/** 段のある値の目盛り。段が変わったときだけ鳴らす。 */
class DetentFeedback internal constructor(private val haptics: LauncherHaptics, private var last: Int) {
    fun onValue(value: Int) {
        if (value == last) return
        last = value
        haptics.detent()
    }
}

@Composable
fun rememberDetentFeedback(initial: Int): DetentFeedback {
    val haptics = LocalLauncherHaptics.current
    return remember(haptics) { DetentFeedback(haptics, initial) }
}

private const val FREQUENT_TICK_INTERVAL_MS = 30L

/** スイッチの切り替えに触感を添える（オン・オフで感触が違う）。 */
@Composable
fun withToggleHaptics(onChange: (Boolean) -> Unit): (Boolean) -> Unit {
    val haptics = LocalLauncherHaptics.current
    val latest = rememberUpdatedState(onChange)
    return remember(haptics) { { on -> haptics.toggle(on); latest.value(on) } }
}

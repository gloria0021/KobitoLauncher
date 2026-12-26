package jp.miyavi.android.kobitolauncher.feature.setup

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarRepository
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.calendar.CalendarPanel
import jp.miyavi.android.kobitolauncher.feature.feed.FeedActions
import jp.miyavi.android.kobitolauncher.feature.feed.FeedPanel
import jp.miyavi.android.kobitolauncher.feature.feed.OriginalFeed
import jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
import jp.miyavi.android.kobitolauncher.feature.home.SideGuest
import kotlinx.coroutines.delay

/** 見本は縮めて描くので、中の物を少し大きく組む。 */
private const val ENLARGE = 1.2f
private val FINGER = 26.dp
/** ホームが見えてから、隣の面が出てくるまで。 */
private const val BEFORE_MS = 320L

/** 縮めて見せる面の中の大きさ（文字の拡大は、見本には掛けない）。 */
@Composable
private fun Enlarged(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * ENLARGE, 1f), content = content)
}

/** [panel] を、ホームの隣から本物と同じ動きで引き出す。 */
@Composable
private fun <T : SidePanel> rememberSample(make: () -> T): T {
    val scope = rememberCoroutineScope()
    val removed = rememberUpdatedState(rememberAnimationsRemoved())
    val panel = remember { make().apply { enabled = true; bind(scope, { LauncherHaptics.None }, { removed.value }) } }
    LaunchedEffect(panel) { delay(BEFORE_MS); panel.openFully() }
    return panel
}

/**
 * カレンダーの見本（FR-021b）。今の線が下りて着く → 上へ払ってタイムラインと日ビューが入れ替わる、を繰り返す。
 */
@Composable
internal fun rememberCalendarGuest(settings: LauncherSettings): SideGuest {
    val res = LocalResources.current
    val panel = rememberSample { SidePanel() }
    val sample = remember(res) { SampleCalendar(res) }
    val repo = remember(sample) { CalendarRepository(sample) }
    val now = rememberUpdatedState(settings)
    return remember(panel, repo) {
        SideGuest(panel) {
            val clock = remember { DemoClock() }
            val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
            Enlarged {
                DemoStage(
                    clock, stringResource(R.string.setup_calendar_demo_cd), Modifier.fillMaxSize(), FINGER,
                    script = {
                        // 面が開き、線が今に着いて、印が落ち着くまで見せる
                        rest(3000)
                        appear(Offset(width * 0.64f, height * 0.72f))
                        press()
                        move(Offset(width * 0.64f, height * 0.36f), 340, flick = true)
                        release()
                        vanish()
                    },
                ) { CalendarPanel(panel, SampleCalendar.settings(now.value), {}, { null }, side, repo) { sample.now } }
            }
        }
    }
}

/** 見本の記事からは、外へ何も出さない。 */
private object NoActions : FeedActions {
    override fun openLink(url: String, bounds: Rect) = Unit
    override fun shareLink(title: String, url: String) = Unit
    override fun openFeedSettings() = Unit
    override fun openAppDetails() = Unit
}

/**
 * フィードの見本（FR-021c）。送るとカードが奥へ沈んで次が重なる → 記事を押すと広がって開く → 下へ引くと元の場所へ縮む、を繰り返す。
 */
@Composable
internal fun rememberFeedGuest(settings: LauncherSettings): SideGuest {
    val context = LocalContext.current
    val panel = rememberSample { OriginalFeed() }
    val sample = remember(context) { SampleFeed(context) }
    val now = rememberUpdatedState(settings)
    return remember(panel, sample) {
        SideGuest(panel) {
            val clock = remember { DemoClock() }
            Enlarged {
                DemoStage(
                    clock, stringResource(R.string.setup_feed_demo_cd), Modifier.fillMaxSize(), FINGER,
                    script = {
                        val x = width * 0.6f
                        suspend fun flick(from: Float, to: Float, ms: Int) {
                            appear(Offset(x, height * from)); press(); move(Offset(x, height * to), ms, flick = true); release(); vanish()
                        }
                        rest(1500)
                        flick(0.74f, 0.42f, 420); rest(700)
                        flick(0.74f, 0.46f, 420); rest(1000)
                        // 上へ戻る
                        flick(0.4f, 0.8f, 360); rest(500)
                        flick(0.4f, 0.7f, 320); rest(1000)
                        // いちばん上の記事を押して開き、少し読んで、下へ引いて閉じる
                        appear(Offset(width * 0.42f, height * 0.32f)); press(); rest(70); release(); vanish()
                        rest(1500)
                        appear(Offset(x, height * 0.7f)); press(); move(Offset(x, height * 0.6f), 700); release(); vanish(); rest(500)
                        appear(Offset(x, height * 0.4f)); press(); move(Offset(x, height * 0.74f), 760); release(); vanish()
                        rest(900)
                    },
                ) { FeedPanel(panel, sample.settings(now.value), NoActions, {}, { _, _ -> }, repo = sample) }
            }
        }
    }
}

package jp.miyavi.android.kobitolauncher.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.CompilationMode
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SC-001（ホームへ戻る時間）と SC-002（遅れたフレーム 1% 未満）を測る（research R13）。
 * `./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest`
 */
@OptIn(androidx.benchmark.macro.ExperimentalMacrobenchmarkApi::class)
@RunWith(AndroidJUnit4::class)
class HomeBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    // インポート済みの計測版をそのまま使い、再インストール・コンパイル状態の初期化をしない。
    private val compilation = CompilationMode.Ignore()

    @Test
    fun returnToHome() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = 10,
        startupMode = StartupMode.WARM,
        compilationMode = compilation,
    ) {
        openHome()
    }

    private fun measureHome(action: MacrobenchmarkScope.() -> Unit) = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        compilationMode = compilation,
        setupBlock = {
            openHome()
            check(device.wait(Until.hasObject(By.pkg(TARGET_PACKAGE).res(Pattern.compile("app|folder|largeFolder|widget|stack"))), 5_000))
            device.waitForIdle()
        },
        measureBlock = action,
    )

    /** 2 面では計測用の 2 ページが両方見えていて送り先が無いので、対象外にする。 */
    @Test fun pages() {
        val device = androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
        org.junit.Assume.assumeFalse("2 面ではページ送りを測らない", device.wide)
        measureHome { swipePages() }
    }

    @Test fun drawer() = measureHome { openAndScrollDrawer() }

    @Test fun folder() = measureHome { openAndCloseFolder() }

    @Test fun drag() = measureHome { dragInPlace("app") }
    @Test fun widgetDrag() = measureHome { dragInPlace("widget") }

    @Test fun stack() = measureHome {
        val b = target("stack").visibleBounds
        val x = b.centerX()
        val delta = b.height() / 3
        for (d in listOf(delta, -delta)) {
            check(device.swipe(x, b.centerY() + d, x, b.centerY() - d, 36))
            device.waitForIdle()
            check(target("stack").visibleBounds == b)
        }
    }

    @Test fun stackEditor() = measureHome {
        target("stack").longClick()
        val edit = By.pkg(TARGET_PACKAGE).text(Pattern.compile("スタックを編集|Edit stack"))
        requireNotNull(device.wait(Until.findObject(edit), 3_000)).click()
        check(device.wait(Until.hasObject(By.pkg(TARGET_PACKAGE).desc(Pattern.compile(".+ を消す|Delete .+"))), 3_000))
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }

    @Test fun sides() = measureHome { walkSides() }

    @Test fun folderSlide() = measureHome { slideInFolder() }

    @Test fun appSettings() = measureHome { openAppSettings() }
}

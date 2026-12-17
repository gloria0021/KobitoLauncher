package jp.miyavi.android.genericlauncher.benchmark

import androidx.benchmark.macro.CompilationMode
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
@RunWith(AndroidJUnit4::class)
class HomeBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun returnToHome() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = 10,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.Partial(),
    ) {
        openHome()
    }

    @Test
    fun pagesAndDrawer() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        compilationMode = CompilationMode.Partial(),
        setupBlock = { openHome() },
    ) {
        swipePages()
        openAndScrollDrawer()
    }
}

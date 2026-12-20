package jp.miyavi.android.kobitolauncher.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Baseline Profile（research R14）。`./gradlew :app:generateBaselineProfile` で作る。 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = LAUNCHER) {
        openHome(LAUNCHER)
        swipePages()
        openAndScrollDrawer()
    }
}

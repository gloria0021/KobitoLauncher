package jp.miyavi.android.kobitolauncher.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Baseline Profile（research R14）。`./gradlew :app:generateBaselineProfile` で作る。
 * 対象は計測用のパッケージ（普段のランチャーを対象にすると、終わりのアンインストールで配置が消える）。
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = TARGET_PACKAGE, maxIterations = 4, stableIterations = 2) {
        // 画面が静まるのを待ちすぎない（ウィジェットが動いていると静まらず、1 操作ごとに 10 秒待っていた）
        androidx.test.uiautomator.Configurator.getInstance().waitForIdleTimeout = 800
        seedHome()
        openHome()
        swipePages()
        openAndScrollDrawer()
        openAndCloseFolder()
        dragInPlace("app")
        openAppSettings()
    }
}

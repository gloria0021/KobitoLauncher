package jp.miyavi.android.kobitolauncher.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Baseline Profile（research R14）。`./gradlew :app:generateBaselineProfile` で作る。
 * 折りたたみ（かそのエミュレーター）で作ると、閉じた 1 面と開いた 2 面の両方を通る。スマホでは 1 面だけ。
 * 対象は計測用のパッケージ（普段のランチャーを対象にすると、終わりのアンインストールで配置が消える）。
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = try { collect() } finally { shell("cmd device_state state reset") }

    /** 閉じた形と開いた形の番号。折りたたみでなければ、今の形だけ。 */
    private fun postures(): List<Int?> = shell("cmd device_state print-states").let { all ->
        fun of(name: String) = Regex("identifier=(\\d+), name='$name'").find(all)?.groupValues?.get(1)?.toInt()
        listOfNotNull(of("CLOSED"), of("OPENED")).takeIf { it.size == 2 } ?: listOf(null)
    }

    private fun shell(command: String): String =
        androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()).executeShellCommand(command)

    /** 閉じると画面が消えてロック画面になることがある。 */
    private fun unlock() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        android.os.SystemClock.sleep(1_000)
    }

    private fun collect() = rule.collect(packageName = TARGET_PACKAGE, maxIterations = 4, stableIterations = 2) {
        // 画面が静まるのを待ちすぎない（ウィジェットが動いていると静まらず、1 操作ごとに 10 秒待っていた）
        androidx.test.uiautomator.Configurator.getInstance().waitForIdleTimeout = 800
        unlock()
        seedHome()
        // 初回は配置が裏で入るので、出るまで待つ
        openHome()
        target("app")
        for (state in postures()) {
            if (state != null) { device.executeShellCommand("cmd device_state state $state"); android.os.SystemClock.sleep(2_500) }
            unlock()
            // 落としてから開く。準備の画面から続けると、ホームの組み立てが「起動」に数えられない
            killProcess()
            openHome()
            target("app")
            try {
                if (!wide) swipePages()
                openAndScrollDrawer()
                openAndCloseFolder()
                slideInFolder()
                dragInPlace("app")
                walkSides()
                openAppSettings()
            } catch (e: Throwable) {
                // 止まった所の画面を残す（失敗すると計測版が閉じ、あとからは見えない）
                @Suppress("DEPRECATION")
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.externalMediaDirs.firstOrNull()?.let { device.takeScreenshot(java.io.File(it, "stopped-$state.png")) }
                throw e
            }
        }
    }
}

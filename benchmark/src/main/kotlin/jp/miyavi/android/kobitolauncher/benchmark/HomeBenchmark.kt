package jp.miyavi.android.kobitolauncher.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.CompilationMode
import androidx.test.uiautomator.UiObject2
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

    @Test fun pages() = measureHome { swipePages() }

    @Test fun drawer() = measureHome { openAndScrollDrawer() }

    private fun MacrobenchmarkScope.target(tag: String): UiObject2 =
        requireNotNull(device.findObject(By.pkg(TARGET_PACKAGE).res(tag))) { "計測ページに $tag がありません" }

    @Test fun folder() = measureHome {
        val small = device.findObject(By.pkg(TARGET_PACKAGE).res("folder"))
        if (small != null) small.click() else {
            val box = target("largeFolder").visibleBounds
            device.click(box.centerX(), box.top + box.height() / 6)
        }
        check(device.wait(Until.hasObject(By.pkg(TARGET_PACKAGE).clazz("android.widget.EditText")), 3_000))
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }

    // 同じセル内で持ち上げて戻す。隣の項目・削除ボタンへ移動させない。
    private fun MacrobenchmarkScope.dragInPlace(tag: String) {
        val b = target(tag).visibleBounds
        val x = b.centerX()
        val y = b.centerY()
        check(device.drag(x, y, x + b.width() / 5, y, 30))
        device.waitForIdle()
        check(target(tag).visibleBounds.contains(x, y))
    }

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

    @Test fun appSettings() = measureHome {
        target("app").longClick()
        val settings = By.pkg(TARGET_PACKAGE).text(Pattern.compile("アプリ設定|App settings"))
        requireNotNull(device.wait(Until.findObject(settings), 3_000)).click()
        check(device.wait(Until.hasObject(By.pkg(TARGET_PACKAGE).text(Pattern.compile("スワイプ|Swipe up to open"))), 3_000))
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }
}

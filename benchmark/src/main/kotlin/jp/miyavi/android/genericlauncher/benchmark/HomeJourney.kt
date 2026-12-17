package jp.miyavi.android.genericlauncher.benchmark

import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

const val TARGET_PACKAGE = "jp.miyavi.android.genericlauncher"

/** ホームを前に出す（既定のホームでなくても直接開く）。 */
fun MacrobenchmarkScope.openHome() {
    startActivityAndWait(
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClassName(TARGET_PACKAGE, "$TARGET_PACKAGE.LauncherActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    device.wait(Until.hasObject(androidx.test.uiautomator.By.pkg(TARGET_PACKAGE)), 3_000)
}

/** ページ送り（左右）。 */
fun MacrobenchmarkScope.swipePages() {
    val w = device.displayWidth
    val h = device.displayHeight
    repeat(2) {
        device.swipe((w * 0.8f).toInt(), h / 2, (w * 0.2f).toInt(), h / 2, 12)
        device.waitForIdle()
        device.swipe((w * 0.2f).toInt(), h / 2, (w * 0.8f).toInt(), h / 2, 12)
        device.waitForIdle()
    }
}

/** アプリ一覧を開いてスクロールし、閉じる。 */
fun MacrobenchmarkScope.openAndScrollDrawer() {
    val w = device.displayWidth
    val h = device.displayHeight
    device.swipe(w / 2, (h * 0.75f).toInt(), w / 2, (h * 0.2f).toInt(), 15)
    device.waitForIdle()
    device.findObject(androidx.test.uiautomator.By.scrollable(true))?.let {
        it.fling(Direction.DOWN)
        device.waitForIdle()
        it.fling(Direction.UP)
        device.waitForIdle()
    }
    device.pressBack()
    device.waitForIdle()
}

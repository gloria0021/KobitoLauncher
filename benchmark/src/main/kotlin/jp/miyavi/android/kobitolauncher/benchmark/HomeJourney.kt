package jp.miyavi.android.kobitolauncher.benchmark

import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

const val LAUNCHER = "jp.miyavi.android.kobitolauncher"
const val TARGET_PACKAGE = "$LAUNCHER.measure"

/** ホームを前に出す（既定のホームでなくても直接開く）。 */
fun MacrobenchmarkScope.openHome(pkg: String = TARGET_PACKAGE) {
    startActivityAndWait(
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClassName(pkg, "$LAUNCHER.LauncherActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    check(device.wait(Until.hasObject(androidx.test.uiautomator.By.pkg(pkg)), 3_000))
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
    val sheet = By.pkg(packageName).clazz("android.widget.EditText")
    check(device.wait(Until.hasObject(sheet), 3_000))
    requireNotNull(device.findObjects(By.pkg(packageName).scrollable(true)).firstOrNull { it.isScrollable && it.visibleBounds.top > h / 10 }).let {
        it.fling(Direction.DOWN)
        device.waitForIdle()
        it.fling(Direction.UP)
        device.waitForIdle()
    }
    device.pressBack()
    device.waitForIdle()
}

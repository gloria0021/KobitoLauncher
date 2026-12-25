package jp.miyavi.android.kobitolauncher.benchmark

import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/** コードの名前空間（クラス名に使う）。操作の対象にはしない。 */
private const val NAMESPACE = "jp.miyavi.android.kobitolauncher"
/** 操作・計測・プロファイルの生成の対象。普段のランチャーは決して対象にしない。 */
const val TARGET_PACKAGE = "$NAMESPACE.measure"

/**
 * 対象が計測版でなければ止める。古い計測アプリが端末に残っていて、普段のランチャーを強制終了・操作したことがある（2026-12-22）。
 */
fun MacrobenchmarkScope.requireMeasureTarget() =
    check(packageName == TARGET_PACKAGE && packageName.endsWith(".measure")) { "普段のランチャーは操作しない: $packageName" }

/** ホームを前に出す（既定のホームでなくても直接開く）。 */
fun MacrobenchmarkScope.openHome() {
    requireMeasureTarget()
    val pkg = TARGET_PACKAGE
    startActivityAndWait(
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setClassName(pkg, "$NAMESPACE.LauncherActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    // GPU を持たないエミュレーターは初めの描画に 5 秒以上かかり、「応答していません」が前に出ることがある。「待つ」を押して続ける
    val until = android.os.SystemClock.uptimeMillis() + 20_000
    while (!device.wait(Until.hasObject(By.pkg(pkg)), 3_000)) {
        check(android.os.SystemClock.uptimeMillis() < until) { "ホームが前に出ていません" }
        device.findObject(By.res("android", "aerr_wait"))?.click()
    }
}

/** 2 面で出る広さか（specs/005-foldable FR-001）。 */
val MacrobenchmarkScope.wide: Boolean get() = device.wide

val androidx.test.uiautomator.UiDevice.wide: Boolean get() = displaySizeDp.let { it.x >= 600 && it.y >= 480 }

/** 横の 1 払い。広い画面では面 1 つ分だけ。[toRight] は指が右へ動く。 */
private fun MacrobenchmarkScope.sideSwipe(toRight: Boolean) {
    val w = device.displayWidth * if (wide) 0.5f else 1f
    val y = device.displayHeight / 2
    val a = (w * 0.15f).toInt(); val b = (w * 0.85f).toInt()
    device.swipe(if (toRight) a else b, y, if (toRight) b else a, y, 14)
    device.waitForIdle()
}

private val CALENDAR = By.pkg(TARGET_PACKAGE).desc(Pattern.compile("カレンダーの設定|Calendar settings"))
private val FEED = By.pkg(TARGET_PACKAGE).desc(Pattern.compile("フィードの設定|Feed settings"))

/** 左の [width] の中に、その面が出ているか。 */
private fun MacrobenchmarkScope.stands(side: androidx.test.uiautomator.BySelector, width: Int) =
    device.findObjects(side).any { o -> runCatching { o.visibleBounds.let { !it.isEmpty && it.centerX() in 0..width } }.getOrDefault(false) }

private fun MacrobenchmarkScope.awaitSide(side: androidx.test.uiautomator.BySelector, width: Int, name: String) {
    val until = android.os.SystemClock.uptimeMillis() + 3_000
    while (!stands(side, width) && android.os.SystemClock.uptimeMillis() < until) android.os.SystemClock.sleep(100)
    check(stands(side, width)) { "$name が開いていません" }
}

/** カレンダーとフィードを順に引き出し、ビューを切り替え、記事を開いて閉じ、ホームへ戻る。ホームの 1 ページ目から始める。 */
fun MacrobenchmarkScope.walkSides() {
    val w = (device.displayWidth * if (wide) 0.5f else 1f).toInt()
    val h = device.displayHeight
    check(!stands(CALENDAR, device.displayWidth) && !stands(FEED, device.displayWidth)) { "ホームから始まっていません" }
    sideSwipe(toRight = true)
    awaitSide(CALENDAR, w, "カレンダー")
    device.swipe(w / 2, (h * 0.7f).toInt(), w / 2, (h * 0.3f).toInt(), 14)
    device.waitForIdle()
    sideSwipe(toRight = true)
    awaitSide(FEED, w, "フィード")
    repeat(3) { device.swipe(w / 2, (h * 0.8f).toInt(), w / 2, (h * 0.3f).toInt(), 10); device.waitForIdle() }
    device.click((w * 0.4f).toInt(), h / 2)
    val share = By.pkg(TARGET_PACKAGE).desc(Pattern.compile("共有|Share"))
    check(device.wait(Until.hasObject(share), 3_000)) { "記事が開いていません" }
    android.os.SystemClock.sleep(600)
    device.pressBack()
    check(device.wait(Until.gone(share), 3_000)) { "記事が閉じていません" }
    android.os.SystemClock.sleep(600)
    repeat(2) { device.swipe(w / 2, (h * 0.35f).toInt(), w / 2, (h * 0.85f).toInt(), 10); device.waitForIdle() }
    // 一覧が戻り切る前の払いは効かないことがあるので、ホームに着くまで払う
    fun out() = stands(CALENDAR, device.displayWidth) || stands(FEED, device.displayWidth)
    var left = 5
    while (out() && left-- > 0) { sideSwipe(toRight = false); android.os.SystemClock.sleep(500) }
    check(!out()) { "ホームへ戻っていません" }
}

/** 小のフォルダに指を置いて広げ、少し動かして選び、外へ出してやめる（アプリは開かない）。 */
fun MacrobenchmarkScope.slideInFolder() {
    val b = target("folder").visibleBounds
    val dp = device.displayWidth / device.displaySizeDp.x.toFloat()
    fun at(x: Float, y: Float) = android.graphics.Point((b.centerX() + x * dp).toInt(), (b.centerY() + y * dp).toInt())
    // 初めの 1 区間は指を止めたまま（待ち時間のぶん）
    check(device.swipe(arrayOf(at(0f, 0f), at(0f, 1f), at(18f, 16f), at(-18f, -16f), at(18f, -16f), at(0f, 100f)), 50))
    device.waitForIdle()
}

/** ページ送り（左右）。2 面では計測用の 2 ページが両方見えていて送り先が無く、右への払いがカレンダーを引き出すので使わない。 */
fun MacrobenchmarkScope.swipePages() {
    check(!wide) { "2 面ではページ送りを測れません" }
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
    // 広い画面では、折り目の上を払わない
    val x = if (wide) w * 3 / 4 else w / 2
    device.swipe(x, (h * 0.75f).toInt(), x, (h * 0.2f).toInt(), 15)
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

/** 計測用の配置・設定・壁紙を入れる（初回だけ配置が入る）。 */
fun MacrobenchmarkScope.seedHome() {
    device.executeShellCommand("am start -W -n $TARGET_PACKAGE/$NAMESPACE.BenchmarkSetupActivity")
    device.waitForIdle()
}

fun MacrobenchmarkScope.target(tag: String): UiObject2 =
    requireNotNull(device.wait(Until.findObject(By.pkg(TARGET_PACKAGE).res(tag)), 3_000)) { "計測ページに $tag がありません" }

/** フォルダを開いて閉じる。 */
fun MacrobenchmarkScope.openAndCloseFolder() {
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

/** 同じセル内で持ち上げて戻す。隣の項目・削除ボタンへ移動させない。 */
fun MacrobenchmarkScope.dragInPlace(tag: String) {
    val b = target(tag).visibleBounds
    val x = b.centerX()
    val y = b.centerY()
    check(device.drag(x, y, x + b.width() / 5, y, 30))
    device.waitForIdle()
    // 元の場所へ吸い込まれるのを待ってから確かめる
    val until = android.os.SystemClock.uptimeMillis() + 3_000
    fun back() = device.findObjects(By.pkg(TARGET_PACKAGE).res(tag)).any { o -> runCatching { o.visibleBounds.contains(x, y) }.getOrDefault(false) }
    while (!back() && android.os.SystemClock.uptimeMillis() < until) android.os.SystemClock.sleep(100)
    check(back()) { "$tag が元の場所に戻っていません" }
}

/** アプリの長押しのメニューからアプリ設定を開いて閉じる。 */
fun MacrobenchmarkScope.openAppSettings() {
    target("app").longClick()
    val settings = By.pkg(TARGET_PACKAGE).text(Pattern.compile("アプリ設定|App settings"))
    requireNotNull(device.wait(Until.findObject(settings), 3_000)).click()
    check(device.wait(Until.hasObject(By.pkg(TARGET_PACKAGE).text(Pattern.compile("スワイプ.*|Swipe up to open"))), 3_000))
    device.waitForIdle()
    device.pressBack()
    device.waitForIdle()
}

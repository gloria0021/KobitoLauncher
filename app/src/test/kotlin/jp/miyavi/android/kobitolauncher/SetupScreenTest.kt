package jp.miyavi.android.kobitolauncher

import android.app.WallpaperManager
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.setup.SetupProgress
import jp.miyavi.android.kobitolauncher.core.setup.SetupStep
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** はじめての起動の準備を、入れた直後から指で通す（specs/006-first-run）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val step get() = app.setup.step.value
    private fun settings() = runBlocking { app.store.settings.first() }
    /** 左右の端に、端末の「戻る」が反応する幅を付ける（試験の画面には無い）。 */
    private fun ScreenDriver.edges() {
        val edge = android.graphics.Insets.of(80, 0, 80, 0)
        decor.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(android.view.WindowInsets.Type.systemGestures(), edge).build())
    }

    /** 端末の「戻る」を出さない場所。 */
    private fun excluded(v: android.view.View): List<android.graphics.Rect> = v.systemGestureExclusionRects + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { excluded(g.getChildAt(it)) } } ?: emptyList())
    private fun shown() = runBlocking { app.wallpaper.shown.first() }
    private fun ScreenDriver.choose(name: String) { touch(described(name)!!.boundsInRoot.center, 40); pass(1500) }

    private fun fresh(then: (ScreenDriver, LauncherActivity) -> Unit) {
        ScreenDriver.paced()
        FakeApps.install(app, listOf("メール", "カメラ", "写真", "地図", "音楽", "時計", "電話", "メモ", "天気", "計算機", "買い物", "録音"))
        val c = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val s = ScreenDriver(c.get())
        s.pass(1500)
        then(s, c.get())
        c.pause().stop().destroy()
    }

    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.all"]) fun goesThroughAllScreens() = fresh { s, _ ->
        assertEquals(SetupStep.Wallpaper, step)
        s.shot("s1_welcome")
        // 並びは、オリーブと白 → 砂丘 → 黒に光。先頭が初めから選んである
        val row = listOf("オリーブと白", "オリーブの砂丘", "黒に光").map { s.described(it)!! }
        assertEquals(row, row.sortedBy { it.boundsInRoot.left })
        assertEquals(listOf(true, false, false), row.map { it.config[androidx.compose.ui.semantics.SemanticsProperties.Selected] })
        assertTrue(shown() is WallpaperState.Ready); assertTrue(settings().translucency)
        assertNotNull(s.find("ようこそ。"))
        val before = WallpaperManager.getInstance(app).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        s.choose("オリーブと白")
        s.shot("s2_blue")
        // 壁紙を選んだら、ぼかしがオンになる（FR-005）
        assertTrue(settings().translucency)
        assertEquals(GlassKind.Blur, settings().glassKind)
        s.tap("次へ"); s.pass(600)
        assertEquals(SetupStep.Calendar, step)
        s.shot("s3_calendar0"); s.pass(1500); s.shot("s3_calendar1"); s.pass(1400); s.shot("s3_calendar2"); s.pass(1300); s.shot("s3_calendar3"); s.pass(1500); s.shot("s3_calendar4")
        // 端末の予定は読んでいない・許可も求めていない
        assertFalse(settings().calendarEnabled)
        s.tap("使わない"); s.pass(600)
        assertEquals(SetupStep.Feed, step)
        repeat(9) { s.shot("s4_feed$it"); s.pass(1250) }
        s.tap("フィードを使う"); s.pass(900)
        assertTrue(runBlocking { app.store.feedConsent.first() })
        assertTrue(settings().feedEnabled && settings().feedSites.isNotEmpty())
        s.shot("s5_allowed")
        // 許可したら、押さなくても次へ進む
        assertEquals(SetupStep.Tips, step)
        repeat(9) { s.shot("s6_tips$it"); s.pass(750) }
        // まだ端末の壁紙は変わっていない（変わるのは、ホームに着くとき）
        assertEquals(before, WallpaperManager.getInstance(app).getWallpaperId(WallpaperManager.FLAG_SYSTEM))
        s.tap("スキップ"); s.shot("s7_growing"); s.pass(2500)
        assertNull(step)
        s.shot("s8_home")
        assertNull(s.find("便利な機能"))
        assertTrue(app.filesDir.resolve("wallpaper/home.jpg").exists())
    }

    /** 戻っても選んだものは残り、「今のまま」で元に戻せる（FR-001a・006・007）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.back"]) fun goesBackAndChangesTheMind() = fresh { s, a ->
        s.choose("黒に光")
        s.tap("ガラス"); s.pass(300)
        s.tap("次へ"); s.pass(700)
        s.touch(s.described("前の画面へ戻る")!!.boundsInRoot.center, 40); s.pass(700)
        assertEquals(SetupStep.Wallpaper, step)
        assertNull("1 画面目に戻る矢印は無い", s.described("前の画面へ戻る"))
        assertTrue(shown() is WallpaperState.Ready)
        // 自分で選んだ透過効果は、壁紙を選び直しても変えない
        s.choose("オリーブの砂丘")
        assertEquals(GlassKind.Glass, settings().glassKind)
        s.tap("今のまま"); s.pass(700)
        assertFalse(shown() is WallpaperState.Ready)
        // 端末の「戻る」も同じ
        s.tap("次へ"); s.pass(500)
        a.onBackPressedDispatcher.onBackPressed(); s.pass(500)
        assertEquals(SetupStep.Wallpaper, step)
        s.tap("スキップ"); s.pass(2500)
        assertFalse("選んでいないので、壁紙は変えない", app.filesDir.resolve("wallpaper/home.jpg").exists())
    }

    /** 使うと決めて許可まで済んだら、そのまま次の画面へ進む。戻ると「次へ」になっている。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.decided"]) fun allowingMovesOn() = fresh { s, _ ->
        s.tap("次へ"); s.pass(700)
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_CALENDAR)
        s.tap("カレンダーを使う"); s.pass(900)
        assertEquals("許可したらフィードへ", SetupStep.Feed, step); assertTrue(settings().calendarEnabled)
        s.touch(s.described("前の画面へ戻る")!!.boundsInRoot.center, 40); s.pass(700)
        assertEquals(SetupStep.Calendar, step); assertNull(s.find("カレンダーを使う"))
        s.tap("次へ"); s.pass(700)
        s.tap("フィードを使う"); s.pass(900)
        assertEquals("許可したら便利な機能へ", SetupStep.Tips, step)
        assertTrue(runBlocking { app.store.feedConsent.first() })
    }

    /** 選んである壁紙のまま「次へ」を押したら、その壁紙になる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.accept"]) fun nextAcceptsTheSuggestedWallpaper() = fresh { s, _ ->
        s.tap("次へ"); s.pass(700)
        assertFalse(app.setupDraft.read().suggested)
        s.tap("スキップ"); s.pass(2500)
        assertNull(step)
        assertTrue(app.filesDir.resolve("wallpaper/home.jpg").exists())
        assertTrue(settings().translucency); assertEquals(GlassKind.Blur, settings().glassKind)
    }

    /** 何も選ばずに飛ばしたら、今までと同じ初めの設定で、通信も許可も無い（FR-004・US2-6）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.skip"]) fun skippingLeavesEverythingOff() = fresh { s, _ ->
        // 準備の間は、左の端の「戻る」で前の画面へ戻れるように、払う場所を取らない
        s.edges(); s.pass(300)
        assertTrue(excluded(s.decor).isEmpty())
        s.tap("スキップ"); s.pass(2500)
        assertNull(step)
        // 初めから選んであっただけの壁紙は使わない
        assertFalse(app.filesDir.resolve("wallpaper/home.jpg").exists()); assertFalse(shown() is WallpaperState.Ready)
        val now = settings()
        assertFalse(now.translucency || now.feedEnabled || now.calendarEnabled)
        assertEquals(GlassKind.Blur, now.glassKind)
        assertFalse(runBlocking { app.store.feedConsent.first() })
        // カレンダーもフィードも無いホームの 1 ページ目でも、左右どちらの端でも「戻る」を出さない
        s.edges(); s.pass(300)
        val tall = excluded(s.decor).filter { it.width() > 0 && it.height() > s.decor.height / 2 }
        assertTrue(tall.any { it.left <= 0 })
        assertTrue(tall.any { it.right >= s.decor.width })
        // もう一度開いても出ない
        assertNull(SetupProgress.of(app).step.value)
    }

    /** ストアの「開く」・アプリ一覧から開いても、準備がまだなら準備へ。終わっていれば、いつもの設定。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.open"]) fun openingFromTheStoreLeadsHere() {
        val open = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        fun settingsOpened() = Robolectric.buildActivity(jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity::class.java, open).create().get()
        val first = settingsOpened()
        assertTrue(first.isFinishing)
        assertEquals(LauncherActivity::class.java.name, org.robolectric.Shadows.shadowOf(first).nextStartedActivity.component?.className)
        app.setup.finish()
        assertFalse(settingsOpened().isFinishing)
    }

    /** 前の版から使っている人・バックアップから戻した人には出ない（FR-011）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.used"]) fun neverComesUpForExistingUsers() {
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings()) }
        fresh { s, _ -> assertNull(step); assertNull(s.find("ようこそ。")); assertNull(s.find("スキップ")) }
    }

    /** 文字を 200% にしても、進むボタンは画面の中にある（FR の Edge Cases）。 */
    @Test @Config(qualifiers = SCREEN, fontScale = 2f, instrumentedPackages = ["kobito.setup.large"]) fun largeTextKeepsTheButtons() = fresh { s, _ ->
        s.shot("l1_welcome")
        for (button in listOf("次へ", "使わない", "使わない")) {
            val b = s.find(button)!!.boundsInRoot
            assertTrue("$button $b", b.bottom <= s.decor.height && b.width > 0f)
            s.tap(button); s.pass(700)
            s.shot("l2_${step}")
        }
        assertEquals(SetupStep.Tips, step)
        assertNotNull(s.find("ホームにする"))
    }

    /** 広い画面では、見本は左、選ぶ所は右の面に収まり、折り目をまたがない。 */
    @Test @Config(qualifiers = "ja-w852dp-h883dp-160dpi", instrumentedPackages = ["kobito.setup.wide"]) fun wideScreenKeepsOffTheCrease() = fresh { s, _ ->
        s.choose("オリーブと白")
        s.shot("w1_welcome")
        assertTrue(s.described("オリーブと白")!!.boundsInRoot.left >= s.decor.width / 2f)
        s.tap("次へ"); s.pass(2500); s.shot("w2_calendar")
        s.tap("使わない"); s.pass(2000); s.shot("w3_feed")
        s.tap("使わない"); s.pass(2000); s.shot("w4_tips")
    }

    /** フィードの短いシートから、背の高い便利な機能へ進んでも、下の見本まで動く（隠れたままと取り違えて眠らない）。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.moving"]) fun bothTricksMoveAfterTheSheetGrows() = fresh { s, _ ->
        s.tap("次へ"); s.pass(700); s.tap("使わない"); s.pass(1500); s.tap("使わない"); s.pass(1500)
        assertEquals(SetupStep.Tips, step)
        for (card in listOf(R.string.trick_folder_cd, R.string.trick_stack_cd)) {
            val at = s.described(app.getString(card))!!.boundsInRoot
            assertTrue("$at", at.height > 0f && at.bottom <= s.decor.height)
            val looks = (0 until 8).map { s.pass(500); s.look(at) }
            assertTrue("$card が動かない", looks.zipWithNext().count { (a, b) -> a != b } >= 2)
        }
    }

    /** [at] に描かれているもの（変わったかどうかを比べる）。 */
    private fun ScreenDriver.look(at: androidx.compose.ui.geometry.Rect): Int {
        val bmp = android.graphics.Bitmap.createBitmap(at.width.toInt(), at.height.toInt(), android.graphics.Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bmp).apply { translate(-at.left, -at.top) })
        return IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }.contentHashCode()
    }

    /** 「アニメーションを削除」では見本を動かさず、途中の形を見せる。 */
    @Test @Config(qualifiers = SCREEN, instrumentedPackages = ["kobito.setup.still"]) fun staysStillWithoutAnimations() {
        android.animation.ValueAnimator::class.java.getMethod("setDurationScale", Float::class.java).invoke(null, 0f)
        app.setup.go(SetupStep.Tips)
        fresh { s, _ ->
            s.pass(1500); s.shot("n1_tips"); s.pass(3000); s.shot("n2_tips")
            s.tap("スキップ"); s.pass(400)
            assertNull(step)
        }
    }

    private companion object { const val SCREEN = "ja-w411dp-h914dp-night-420dpi" }
}

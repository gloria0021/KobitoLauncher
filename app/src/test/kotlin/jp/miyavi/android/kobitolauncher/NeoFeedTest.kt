package jp.miyavi.android.kobitolauncher

import android.content.ComponentName
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.feed.FeedProtocol
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 左端のフィード: ホームを実際にスワイプして、Neo Feed へ送る番号と中身を確かめる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ja-w411dp-h914dp-420dpi")
class NeoFeedTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private val name = ComponentName(FeedProtocol.PACKAGE, "com.saulhdev.feeder.manager.service.OverlayService")

    /** Neo Feed 2.0.0 の LauncherOverlayInterfaceBinder と同じ番号・同じ順で読む代役。 */
    private class FakeFeed : Binder() {
        val codes = mutableListOf<Int>()
        val scrolls = mutableListOf<Float>()
        var args: Bundle? = null
        var callback: IBinder? = null

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code > 0xFFFFFF) return super.onTransact(code, data, reply, flags)
            data.enforceInterface("com.google.android.libraries.launcherclient.ILauncherOverlay")
            codes += code
            when (code) {
                2 -> scrolls += data.readFloat()
                14 -> { args = if (data.readInt() == 0) null else Bundle.CREATOR.createFromParcel(data); callback = data.readStrongBinder(); tell(2) { writeInt(24 or 3) } }
            }
            return true
        }

        fun progress(value: Float) = tell(1) { writeFloat(value) }

        private fun tell(code: Int, write: Parcel.() -> Unit) {
            val data = Parcel.obtain()
            data.writeInterfaceToken("com.google.android.libraries.launcherclient.ILauncherOverlayCallback")
            data.write()
            callback!!.transact(code, data, null, IBinder.FLAG_ONEWAY)
            data.recycle()
        }
    }

    private fun start(enabled: Boolean, feed: FakeFeed, then: (ScreenDriver, ActivityController<LauncherActivity>) -> Unit) {
        LauncherSettings.neoFeedOffered = true
        shadowOf(app).setComponentNameAndServiceForBindService(name, feed)
        val layout = HomeLayout(pages = listOf(Page(1, listOf(AppItem(1, AppKey("a", "a"), Cell(1, 2)))), Page(2, listOf(AppItem(2, AppKey("b", "b"), Cell(2, 2))))), nextId = 5)
        runBlocking { app.store.replaceAll(layout, emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedEnabled = enabled, feedSource = jp.miyavi.android.kobitolauncher.core.model.FeedSource.NeoFeed)) }
        val controller = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val screen = ScreenDriver(controller.get())
        screen.pass(2500)
        then(screen, controller)
        controller.pause().stop().destroy()
    }

    @Test @Config(instrumentedPackages = ["kobito.screen.rightSwipeOnFirstPagePullsTheFeedAndHomeClosesIt"]) fun rightSwipeOnFirstPagePullsTheFeedAndHomeClosesIt() {
        val feed = FakeFeed()
        start(enabled = true, feed) { screen, controller ->
            val activity = controller.get()
            assertTrue(activity.feed.ready)
            val params = feed.args!!.apply { classLoader = javaClass.classLoader }.getParcelable("layout_params", WindowManager.LayoutParams::class.java)
            assertNotNull(params)
            assertEquals(1, feed.args!!.getInt("client_options"))
            assertEquals("後ろを透かせる窓", android.graphics.PixelFormat.TRANSLUCENT, params!!.format)
            val w = screen.decor.width.toFloat(); val y = screen.decor.height * 0.6f
            screen.shot("feed_home")
            feed.codes.clear()
            screen.swipe(Offset(w * 0.2f, y), Offset(w * 0.8f, y))
            assertEquals(1, feed.codes.first())
            assertEquals(3, feed.codes.last())
            assertEquals("続けて増える", feed.scrolls.sorted(), feed.scrolls)
            assertTrue("離した位置 ${feed.scrolls.last()}", feed.scrolls.last() in 0.5f..0.61f)
            feed.progress(1f); screen.pass(50)
            assertEquals(1f, activity.feed.progress)
            screen.shot("feed_open")
            // ホームボタンで閉じる
            feed.codes.clear()
            controller.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); screen.pass(50)
            assertTrue(FeedProtocol.CLOSE in feed.codes)
            feed.progress(0f); screen.pass(50)
            // 開いている間に別の画面へ行って戻ったら、閉じてから窓を作り直す（背景の濃さを読み直させる）
            feed.progress(1f); screen.pass(50); feed.codes.clear()
            controller.pause().stop().start().resume(); screen.pass(100)
            assertFalse("開いている間は作り直さない", FeedProtocol.ATTACH in feed.codes)
            feed.progress(0f); screen.pass(900)
            assertEquals(1, feed.codes.count { it == FeedProtocol.ATTACH })
            // 左へのスワイプは今までどおりページ送り。2 ページ目の右スワイプは 1 ページ目に戻るだけ
            feed.codes.clear()
            screen.swipe(Offset(w * 0.8f, y), Offset(w * 0.2f, y)); screen.pass(600)
            screen.shot("feed_page2")
            screen.swipe(Offset(w * 0.2f, y), Offset(w * 0.8f, y)); screen.pass(600)
            assertEquals(emptyList<Int>(), feed.codes)
            // ドックの高さ（ページの外）からも引き出せる
            screen.swipe(Offset(w * 0.2f, screen.decor.height * 0.9f), Offset(w * 0.8f, screen.decor.height * 0.9f))
            assertEquals(3, feed.codes.last())
        }
    }

    @Test @Config(instrumentedPackages = ["kobito.screen.offMeansNeverConnected"]) fun offMeansNeverConnected() {
        val feed = FakeFeed()
        start(enabled = false, feed) { screen, controller ->
            val activity = controller.get()
            val w = screen.decor.width.toFloat(); val y = screen.decor.height * 0.6f
            screen.swipe(Offset(w * 0.2f, y), Offset(w * 0.8f, y))
            // 保存した設定が読めている（既定の値のまま通っていない）
            assertFalse(runBlocking { app.store.settings.first() }.translucency)
            assertFalse(activity.feed.ready)
            assertEquals(emptyList<Int>(), feed.codes)
            assertEquals(0, shadowOf(app).boundServiceConnections.size)
        }
    }
}

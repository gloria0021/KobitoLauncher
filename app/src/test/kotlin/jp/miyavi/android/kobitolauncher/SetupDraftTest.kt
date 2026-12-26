package jp.miyavi.android.kobitolauncher

import android.net.Uri
import jp.miyavi.android.kobitolauncher.core.setup.SetupDraft
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/** 準備で選んでいる途中の壁紙は、アプリが終わっても残る（specs/006-first-run）。 */
@RunWith(RobolectricTestRunner::class)
class SetupDraftTest {
    @get:Rule val folder = TemporaryFolder()
    private val resolver get() = RuntimeEnvironment.getApplication().contentResolver
    /** 新しい起動。 */
    private fun draft() = SetupDraft(folder.root, resolver)

    @Test fun keepsTheChoiceAcrossRestarts(): Unit = runBlocking {
        assertEquals("初めは、先頭の壁紙が選んである", SetupDraft.START, draft().read())
        assertEquals(WallpaperChoice.Bundled(BundledWallpaper.Sage), SetupDraft.START.choice)
        // 透過効果だけ選んでも、壁紙はまだ勧めているだけ
        draft().keep(SetupDraft.START.copy(touched = true)); assertEquals(SetupDraft.START.copy(touched = true), draft().read())
        val blue = SetupDraft.Kept(WallpaperChoice.Bundled(BundledWallpaper.Sage), touched = true)
        draft().keep(blue)
        assertEquals(blue, draft().read())
        // 写真は写しで残る
        val uri = Uri.parse("content://photos/1")
        shadowOf(resolver).registerInputStream(uri, byteArrayOf(1, 2, 3).inputStream())
        val first = draft()
        first.keep(SetupDraft.Kept(WallpaperChoice.Photo(uri)))
        val copy = File((draft().read().choice as WallpaperChoice.Photo).uri.path!!)
        assertEquals(listOf<Byte>(1, 2, 3), copy.readBytes().toList())
        // 透過効果だけ変えても、同じ写真は写し直さない
        first.keep(SetupDraft.Kept(WallpaperChoice.Photo(uri), touched = true))
        assertTrue(copy.exists()); assertTrue(draft().read().touched)
        // 選び直すと前の写しは消え、終わると全部消える
        first.keep(blue)
        assertTrue(!copy.exists())
        first.clear()
        assertEquals(0, folder.root.list()!!.size)
        assertEquals(SetupDraft.Kept(), first.read())
    }

    /** 写真を写している間に選び直してすぐ離れても、最後に選んだものが残る。 */
    @Test fun leavingKeepsTheLastChoice(): Unit = runBlocking {
        val uri = Uri.parse("content://photos/2")
        val gate = java.util.concurrent.CountDownLatch(1)
        shadowOf(resolver).registerInputStream(uri, object : java.io.InputStream() {
            override fun read(): Int { gate.await(); return -1 }
        })
        val d = draft()
        val olive = SetupDraft.Kept(WallpaperChoice.Bundled(BundledWallpaper.Olive))
        val a = launch { d.keep(SetupDraft.Kept(WallpaperChoice.Photo(uri))) }
        yield()
        val b = launch { d.keep(olive) }
        yield()
        d.leave()
        assertEquals("書き終わる前に開き直しても同じ", olive, d.read())
        d.leave()
        gate.countDown(); a.join(); b.join()
        assertEquals(olive, d.read()); assertEquals(olive, draft().read())
        assertTrue(folder.root.list()!!.none { it.startsWith("first-run-photo") })
    }
}

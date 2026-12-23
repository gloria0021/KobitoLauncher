package jp.miyavi.android.kobitolauncher

import android.content.Intent
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 設定の「フィード」のページ: 許可するまで触れない・サイトの一覧・ミュート。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeedSettingsScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as LauncherApplication
    private fun settings() = runBlocking { app.store.settings.first() }

    /** 行の右端のスイッチを押す。 */
    private fun ScreenDriver.flip(label: String) = touch(androidx.compose.ui.geometry.Offset(decor.width * 0.9f, find(label)!!.boundsInRoot.bottom + 10f), 40)

    @Test @Config(qualifiers = "ja-w411dp-h1500dp-420dpi", instrumentedPackages = ["kobito.feed.settings"]) fun lockedUntilAllowed() {
        val sites = listOf(FeedSite("https://a.example/feed", "あさの技術"), FeedSite("https://b.example/feed", "まちの電波"))
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.INTERNET)
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedSites = sites)); app.store.setFeedConsent(false) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_FEED)).setup().get()
        ScreenDriver(c).run {
            pass(900)
            shot("g1_locked")
            tap("一覧"); pass(300)
            assertEquals("許可するまで変わらない", LauncherSettings().feedLayout, settings().feedLayout)
            flip("フィードを表示"); pass(300)
            assertTrue("表示とソースは、許可なしでも変えられる", settings().feedEnabled)
            tap("接続を許可"); pass(900);
            assertTrue(runBlocking { app.store.feedConsent.first() })
            flip("画像を補完"); pass(300)
            assertFalse(settings().feedFillImages)
            tap("20"); pass(300)
            assertEquals(20, settings().feedPageSize)
            shot("g2_allowed")
            tap("2 件"); pass(800)
            tap("あさの技術"); pass(800)
            shot("g3_sites")
            tap("削除"); pass(600)
            assertEquals(1, settings().feedSites.size)
            tap("元に戻す"); pass(600)
            assertEquals(sites, settings().feedSites)
            c.onBackPressedDispatcher.onBackPressed(); pass(800)
            tap("サイトを追加"); pass(800)
            shot("g4_add")
            tap("Publickey"); pass(500)
            assertEquals(3, settings().feedSites.size)
            c.onBackPressedDispatcher.onBackPressed(); pass(800)
            tap("許可を取り消す"); pass(700)
            assertFalse(runBlocking { app.store.feedConsent.first() })
            tap("Neo Feed"); pass(700)
            shot("g5_neo")
            assertNotNull(find("Neo Feed を入手"))
        }
    }
}

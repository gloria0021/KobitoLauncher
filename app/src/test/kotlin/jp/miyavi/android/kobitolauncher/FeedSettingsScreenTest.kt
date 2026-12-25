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
        val model = FakeModel(jp.miyavi.android.kobitolauncher.core.ai.ModelStatus.Downloadable)
        app.localModel = { model }
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.INTERNET)
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedSites = sites)); app.store.setFeedConsent(false) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_FEED)).setup().get()
        ScreenDriver(c).run {
            pass(900)
            shot("g1_locked")
            tap("サイトを追加"); pass(900)
            assertNotNull("許可するまで進めない", find("表示方法"))
            tap("リスト"); pass(300); flip("フィードを表示"); pass(300); flip("ローカルAIで翻訳"); pass(300)
            settings().let { assertEquals("許可するまで何も変えられない", LauncherSettings.FRESH_INSTALL.copy(feedSites = sites), it) }
            tap("接続を許可"); pass(900)
            assertTrue(runBlocking { app.store.feedConsent.first() })
            assertFalse("許可しただけではオンにしない", settings().feedEnabled)
            flip("フィードを表示"); pass(300)
            assertTrue(settings().feedEnabled)
            assertEquals("自分のサイトがあれば足さない", sites, settings().feedSites)
            tap("リスト"); pass(300)
            assertEquals(jp.miyavi.android.kobitolauncher.core.model.FeedLayout.List, settings().feedLayout)
            assertEquals("アニメーションは「ホーム」へ移した", null, find("クッキー"))
            assertEquals("オンにするまで、取得のカードは出さない", null, find("AIモデルのダウンロードが必要です"))
            flip("ローカルAIで翻訳"); pass(600)
            assertTrue(settings().feedTranslate)
            assertNotNull(find("AIモデルのダウンロードが必要です"))
            shot("g1b_model")
            tap("ダウンロード"); pass(900)
            assertEquals("取得できたらカードは消える", null, find("AIモデルのダウンロードが必要です"))
            flip("画像を補完"); pass(300)
            assertFalse(settings().feedFillImages)
            shot("g2_allowed")
            val rows = listOf("サイトを追加", "ミュート", "データ管理").map { find(it)!!.boundsInRoot.top }
            assertEquals("ミュートは、サイトを追加とデータ管理の間", rows.sorted(), rows)
            assertNotNull(find("インポート")); tap("登録済みのサイト"); pass(800)
            tap("あさの技術"); pass(800)
            shot("g3_sites")
            assertEquals("画像はサイトごとに決めない", null, find("画像を出す"))
            tap("削除"); pass(600)
            assertEquals(1, settings().feedSites.size)
            tap("元に戻す"); pass(600)
            assertEquals(sites, settings().feedSites)
            c.onBackPressedDispatcher.onBackPressed(); pass(800)
            tap("サイトを追加"); pass(800)
            shot("g4_add")
            tap("PC Watch"); pass(500)
            assertEquals(3, settings().feedSites.size)
            c.onBackPressedDispatcher.onBackPressed(); pass(800)
            tap("許可を取り消す"); pass(700)
            assertFalse(runBlocking { app.store.feedConsent.first() })
            assertEquals("ソースは選ばせない", null, find("ソース")); assertEquals(null, find("Neo Feed"))
        }
    }

    /** オンにした時点で、はじめのサイトが登録される。自分で選んだサイトがあれば足さない（lockedUntilAllowed）。 */
    @Test @Config(qualifiers = "ja-w411dp-h1500dp-420dpi", instrumentedPackages = ["kobito.feed.starters"]) fun registersStartersWhenTurnedOn() {
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL); app.store.setFeedConsent(true) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_FEED)).setup().get()
        ScreenDriver(c).run {
            pass(900)
            assertEquals(emptyList<FeedSite>(), settings().feedSites)
            flip("フィードを表示"); pass(300)
            assertEquals(listOf("NHK ニュース", "すまほん!!"), settings().feedSites.map { it.name })
            flip("フィードを表示"); pass(300)
            assertFalse(settings().feedEnabled)
            assertEquals("オフにしても残る", 2, settings().feedSites.size)
        }
    }

    /** フィードとカレンダーに共通のアニメーションは、「ホーム」のページで選ぶ。 */
    @Test @Config(qualifiers = "ja-w411dp-h1500dp-420dpi", instrumentedPackages = ["kobito.side.entrance"]) fun entranceLivesOnTheHomePage() {
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        ScreenDriver(c).run {
            pass(900)
            tap("ホーム"); pass(900)
            assertNotNull(find("フィード/カレンダーのアニメーション"))
            shot("s5_home")
            tap("クッキー"); pass(400)
            assertEquals(jp.miyavi.android.kobitolauncher.core.model.FeedEntrance.Bloom, settings().feedEntrance)
        }
    }

    /** オンにした時点で確かめる。前はモデルがあった端末でも、無くなっていれば、訳してみなくても取得のカードが出る。 */
    @Test @Config(qualifiers = "ja-w411dp-h1500dp-420dpi", instrumentedPackages = ["kobito.feed.recheck"]) fun checksTheModelWhenTurnedOn() {
        ScreenDriver.paced()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.INTERNET)
        val model = FakeModel()
        app.localModel = { model }
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedEnabled = true)); app.store.setFeedConsent(true) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_FEED)).setup().get()
        ScreenDriver(c).run {
            pass(1200)
            model.now = jp.miyavi.android.kobitolauncher.core.ai.ModelStatus.Downloadable; model.slow.value = false
            flip("ローカルAIで翻訳")
            pass(700)
            assertNotNull("答えが遅いときは、確かめていると分かる", find("AIモデルを確認しています"))
            shot("g7_checking")
            model.slow.value = true; pass(500)
            assertNotNull(find("AIモデルのダウンロードが必要です"))
            assertTrue("訳してみてはいない", model.asked.isEmpty())
            shot("g8_needed")
        }
    }

    /** ローカル AI が使えない機種でも、項目は見せる。押すと理由が出て、オンにはならない。 */
    @Test @Config(qualifiers = "ja-w411dp-h1500dp-420dpi", instrumentedPackages = ["kobito.feed.noai"]) fun showsTranslationEvenWhenUnsupported() {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.INTERNET)
        app.localModel = { FakeModel(jp.miyavi.android.kobitolauncher.core.ai.ModelStatus.Unsupported) }
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL.copy(feedEnabled = true)); app.store.setFeedConsent(true) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_FEED)).setup().get()
        ScreenDriver(c).run {
            pass(1200)
            assertNotNull(find("記事タイトルとリード文をローカルAI(MLKit)でシステム言語に翻訳します。"))
            shot("g6_unsupported")
            flip("ローカルAIで翻訳"); pass(600)
            assertFalse(settings().feedTranslate)
            assertNotNull(described("この端末は、ローカルAI（Gemini Nano）に対応していません"))
        }
    }
}

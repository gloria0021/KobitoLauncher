package jp.miyavi.android.kobitolauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import jp.miyavi.android.kobitolauncher.core.feed.FeedNet
import jp.miyavi.android.kobitolauncher.core.feed.FeedRepository
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.store.BackupCodec
import jp.miyavi.android.kobitolauncher.core.store.LauncherStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Collections

/** フィードの通信と保存（許可・補完・見出しだけの画像・取り消し）。通信は差し替え、端末の外へは出ない。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeedRepositoryTest {
    private class Reply(val body: ByteArray = ByteArray(0), val code: Int = 200, val headers: Map<String, String> = emptyMap())

    private val web = HashMap<String, Reply>()
    private val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val sent: MutableList<Map<String, String>> = Collections.synchronizedList(mutableListOf())
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private inner class Fake(url: URL) : HttpURLConnection(url) {
        private val props = HashMap<String, String>()
        private val reply get() = web[url.toString()] ?: Reply(code = 404)
        override fun setRequestProperty(key: String, value: String) { props[key] = value }
        override fun getResponseCode(): Int { asked += url.toString(); sent += props; return reply.code }
        override fun getInputStream(): InputStream = if (reply.code >= 400) throw IOException() else ByteArrayInputStream(reply.body)
        override fun getHeaderField(name: String): String? = reply.headers[name]
        override fun getContentType(): String? = reply.headers["Content-Type"]
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun connect() = Unit
    }

    private lateinit var store: LauncherStore
    private var clock = System.currentTimeMillis()

    @Before fun start() { context.filesDir.resolve("feed.json").delete() }

    private fun repo() = FeedRepository(context, CoroutineScope(SupervisorJob() + Dispatchers.Default), store, { allowed -> FeedNet(allowed) { Fake(it) } }, { clock })

    private fun date(minutesAgo: Int) = DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(clock - minutesAgo * 60_000L).atOffset(ZoneOffset.UTC))
    private fun rss(name: String, vararg items: Pair<Int, String>) = Reply("<rss><channel><title>$name</title>${items.joinToString("") { (n, extra) -> "<item><title>$name $n</title><link>https://$name.example/$n</link><pubDate>${date(n)}</pubDate>$extra</item>" }}</channel></rss>".toByteArray(), headers = mapOf("ETag" to "v1"))
    private fun page(name: String, n: Int, description: String = "$name の記事 $n の、十分に長くて中身のある説明の文です。") = Reply("<html><head><meta property=\"og:image\" content=\"https://img.example/$name$n.png\"><meta property=\"og:description\" content=\"$description\"></head><body>本文は読まない</body></html>".toByteArray(), headers = mapOf("Content-Type" to "text/html; charset=utf-8"))
    private fun png(seed: Int, framed: Boolean): Reply {
        val b = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val colors = if (framed) intArrayOf(0xFF3EA8FF.toInt(), 0xFFB08CFF.toInt()) else intArrayOf(Color.rgb(seed * 80 % 255, 40, 200), Color.rgb(20, seed * 60 % 255, 90))
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 640f, 360f, colors, null, Shader.TileMode.CLAMP) })
        if (framed) c.drawRect(40f, 40f, 600f, 320f, Paint().apply { color = Color.WHITE })
        c.drawRect(60f, 60f + seed * 25, 200f + seed * 90, 100f + seed * 45, Paint().apply { color = Color.BLACK })
        return Reply(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())
    }

    private fun site(name: String) = FeedSite("https://$name.example/feed", name)

    private suspend fun setUp(vararg sites: FeedSite, settings: LauncherSettings = LauncherSettings.FRESH_INSTALL): LauncherSettings {
        store = LauncherStore(context)
        val s = settings.copy(feedSites = sites.toList())
        store.replaceAll(HomeLayout(), emptySet(), s)
        store.setFeedConsent(false)
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, caps)
        return s
    }

    /** 許可するまで、どの入り口からも 1 回もつながない（FR-005・SC-001）。取り消したら、すぐ止まる。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.consent"]) fun nothingConnectsUntilAllowed(): Unit = runBlocking {
        val s = setUp(site("a"))
        web["https://a.example/feed"] = rss("a", 1 to "", 2 to "")
        val r = repo()
        r.ready()
        assertFalse(r.refresh(force = true).ran)
        r.probe("https://a.example/feed")
        assertEquals(emptyList<String>(), asked)
        r.setConsent(true)
        assertTrue(r.refresh(force = true).ran)
        assertEquals(listOf("https://a.example/feed"), asked)
        // 送るものに、利用者を見分ける値が無い
        assertEquals(setOf("User-Agent", "Accept"), sent.first().keys)
        r.setConsent(false)
        asked.clear()
        r.refresh(force = true)
        r.prepare(r.cache.value!!.articles, s)
        r.probe("a.example")
        assertEquals(emptyList<String>(), asked)
        // 取ってある記事は読める
        assertEquals(2, r.cache.value!!.articles.size)
        // バックアップには入らない
        assertFalse(BackupCodec.encode(HomeLayout(), emptySet(), s, 0).contains("onsent"))
    }

    @Test @Config(instrumentedPackages = ["kobito.repo.fill"]) fun fillsPicturesAndWordsFromThePage(): Unit = runBlocking {
        val s = setUp(site("photo"), site("words"), site("has"))
        web["https://photo.example/feed"] = rss("photo", 1 to "", 2 to "", 3 to "<description>フィードの説明</description>")
        web["https://words.example/feed"] = rss("words", 4 to "", 5 to "", 6 to "")
        web["https://has.example/feed"] = rss("has", 7 to "<description>ある</description><enclosure url=\"https://img.example/has.png\" type=\"image/png\"/>")
        (1..3).forEach { web["https://photo.example/$it"] = page("photo", it, if (it == 1) "A Blog post by photo" else "写真の記事 $it の、十分に長くて中身のある説明の文です。どこにも無い話。"); web["https://img.example/photo$it.png"] = png(it, framed = false) }
        (4..6).forEach { web["https://words.example/$it"] = page("words", it); web["https://img.example/words$it.png"] = png(it - 3, framed = true) }
        web["https://img.example/has.png"] = png(2, framed = false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true)
        r.prepare(r.cache.value!!.articles, s)
        val by = r.cache.value!!.articles.associateBy { it.title }
        assertNotNull(by["photo 1"]!!.picture!!.key); assertTrue(by["photo 1"]!!.picture!!.fromPage)
        assertEquals("決まり文句は使わない", "", by["photo 1"]!!.summary)
        assertTrue(by["photo 2"]!!.summary.startsWith("写真の記事 2"))
        assertEquals("フィードの説明がある記事は、そのまま", "フィードの説明", by["photo 3"]!!.summary)
        // 見出しを文字にしただけの画像は使わない
        (4..6).forEach { assertNull(by["words $it"]!!.picture!!.key) }
        assertTrue(r.cache.value!!.status["https://words.example/feed"]!!.template)
        // フィードに画像と説明があれば、記事のページへはつながない
        assertNotNull(by["has 7"]!!.picture!!.key)
        assertFalse(asked.any { it == "https://has.example/7" })
        // 立ち上げ直しても残っている。用意が済んだものは、もう取りに行かない
        asked.clear()
        val again = repo()
        again.ready()
        assertEquals(7, again.cache.value!!.articles.size)
        while (again.consent.value != true) Thread.sleep(5)
        again.prepare(again.cache.value!!.articles, s)
        assertEquals(emptyList<String>(), asked)
    }

    @Test @Config(instrumentedPackages = ["kobito.repo.off"]) fun fillOffStaysAwayFromPages(): Unit = runBlocking {
        val s = setUp(site("a"), settings = LauncherSettings.FRESH_INSTALL.copy(feedFillImages = false))
        web["https://a.example/feed"] = rss("a", 1 to "", 2 to "<enclosure url=\"https://img.example/a.png\" type=\"image/png\"/>")
        web["https://a.example/1"] = page("a", 1); web["https://img.example/a.png"] = png(1, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true); r.prepare(r.cache.value!!.articles, s)
        assertEquals(setOf("https://a.example/feed", "https://img.example/a.png"), asked.toSet())
        assertNull(r.cache.value!!.articles.first { it.title == "a 1" }.picture!!.key)
    }

    @Test @Config(instrumentedPackages = ["kobito.repo.keep"]) fun keepsSavedAndCountsFailures(): Unit = runBlocking {
        setUp(site("a"), site("b"))
        web["https://a.example/feed"] = rss("a", 1 to "", 2 to "")
        val r = repo()
        r.ready(); r.setConsent(true)
        assertEquals(1, r.refresh(force = true).failed)
        assertEquals(1, r.cache.value!!.status["https://b.example/feed"]!!.failures)
        assertFalse("30 分たつまでは、開いただけでは更新しない", r.refresh(force = false).ran)
        r.setSaved(r.cache.value!!.articles.first { it.title == "a 1" }, true)
        r.markRead("https://a.example/2")
        // 変わっていなければ、中身は送られてこない
        web["https://a.example/feed"] = Reply(code = 304)
        clock += FeedRepository.STALE_MS + 1
        asked.clear(); sent.clear()
        assertTrue(r.refresh(force = false).ran)
        assertEquals("v1", sent[asked.indexOf("https://a.example/feed")]["If-None-Match"])
        assertEquals(2, r.cache.value!!.articles.size)
        assertTrue(r.cache.value!!.articles.first { it.title == "a 2" }.read)
        // 8 日後: 保存した記事だけ残る
        clock += 8 * 86_400_000L
        web["https://a.example/feed"] = rss("a", 9 to "")
        r.refresh(force = true)
        assertEquals(setOf("a 1", "a 9"), r.cache.value!!.articles.map { it.title }.toSet())
        // 許可は設定とは別（戻したバックアップでは付かない）
        store.replaceAll(HomeLayout(), emptySet(), LauncherSettings())
        assertTrue(store.feedConsent.first())
    }

    /** 圧縮したことを知らせずに送ってくるサイトも読める。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.gzip"]) fun readsUnannouncedGzip(): Unit = runBlocking {
        setUp(site("a"))
        val packed = ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(rss("a", 1 to "", 2 to "").body) } }.toByteArray()
        web["https://a.example/feed"] = Reply(packed)
        val r = repo()
        r.ready(); r.setConsent(true)
        assertEquals(0, r.refresh(force = true).failed)
        assertEquals(2, r.cache.value!!.articles.size)
    }

    /** アイコンは 1 サイトに 1 回だけ取る。取れないサイトは、しばらく試し直さない。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.icons"]) fun fetchesSiteIconsOnce(): Unit = runBlocking {
        val sites = listOf(site("a").copy(home = "https://a.example/top"), site("b"))
        setUp(*sites.toTypedArray())
        web["https://a.example/feed"] = rss("a", 1 to ""); web["https://b.example/feed"] = rss("b", 2 to "")
        web["https://a.example/top"] = Reply("<html><head><link rel=\"icon\" href=\"/i.svg\"><link rel=\"icon\" sizes=\"16x16\" href=\"/s.png\"><link rel=\"apple-touch-icon\" href=\"/t.png\"></head></html>".toByteArray())
        val b = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(Color.RED) }
        web["https://a.example/t.png"] = Reply(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())
        val r = repo()
        r.ready()
        r.fetchIcons(sites)
        assertEquals("許可するまでつながない", emptyList<String>(), asked)
        r.setConsent(true); r.refresh(force = true); asked.clear()
        r.fetchIcons(sites)
        assertEquals("大きいものを先に", listOf("https://a.example/top", "https://a.example/t.png"), asked.filter { "a.example" in it })
        val key = r.cache.value!!.status["https://a.example/feed"]!!.icon!!
        assertTrue(r.pictures.has(key))
        assertNull(r.cache.value!!.status["https://b.example/feed"]!!.icon)
        // 更新しても残り、もう取りに行かない
        r.refresh(force = true); Thread.sleep(300)
        assertTrue(r.pictures.has(key))
        asked.clear(); r.fetchIcons(sites)
        assertEquals(emptyList<String>(), asked)
        clock += 8 * 86_400_000L
        r.fetchIcons(sites)
        assertTrue(asked.isNotEmpty() && asked.none { "a.example" in it })
    }

    @Test @Config(instrumentedPackages = ["kobito.repo.probe"]) fun findsTheFeedOfAPage(): Unit = runBlocking {
        setUp()
        web["https://a.example"] = Reply(code = 301, headers = mapOf("Location" to "https://www.a.example/"))
        web["https://www.a.example/"] = Reply("<html><head><link rel=\"alternate\" type=\"application/rss+xml\" href=\"/news.xml\"></head></html>".toByteArray())
        web["https://www.a.example/news.xml"] = rss("a", 1 to "", 2 to "")
        web["https://bad.example"] = Reply(code = 302, headers = mapOf("Location" to "http://plain.example/"))
        val r = repo()
        r.ready(); r.setConsent(true)
        val found = r.probe("a.example") as FeedRepository.Probe.Found
        assertEquals("https://www.a.example/news.xml", found.site.url)
        assertEquals(listOf("a 1", "a 2"), found.headlines)
        assertEquals(FeedRepository.Probe.NotFound, r.probe("bad.example"))
        assertTrue("暗号化されていない所へは行かない", asked.none { it.startsWith("http://") })
        assertEquals(FeedRepository.Probe.BadAddress, r.probe("これは アドレスではない"))
    }
}

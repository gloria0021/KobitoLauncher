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
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedNet
import jp.miyavi.android.kobitolauncher.core.feed.FeedRepository
import jp.miyavi.android.kobitolauncher.core.feed.KeptFile
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.store.BackupCodec
import jp.miyavi.android.kobitolauncher.core.store.LauncherStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.serializer
import kotlinx.coroutines.flow.MutableStateFlow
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
        override fun getResponseCode(): Int { asked += url.toString(); sent += props; hold?.await(); holds[url.toString()]?.await(); return reply.code }
        override fun getInputStream(): InputStream = if (reply.code >= 400) throw IOException() else ByteArrayInputStream(reply.body)
        override fun getHeaderField(name: String): String? = reply.headers[name]
        override fun getContentType(): String? = reply.headers["Content-Type"]
        override fun disconnect() { cut += url.toString(); hold?.countDown(); holds[url.toString()]?.countDown() }
        override fun usingProxy() = false
        override fun connect() = Unit
    }

    private lateinit var store: LauncherStore
    private val cut: MutableList<String> = Collections.synchronizedList(mutableListOf())
    /** 相手が答えない間（切られるまで待つ）。 */
    @Volatile private var hold: java.util.concurrent.CountDownLatch? = null
    /** このアドレスだけ、答えない間。 */
    private val holds = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.CountDownLatch>()
    private fun holdOn(url: String) = java.util.concurrent.CountDownLatch(1).also { holds[url] = it }
    private suspend fun until(done: () -> Boolean) = withTimeout(8000) { while (!done()) delay(5) }
    private fun FeedRepository.start(list: List<FeedArticle>, s: LauncherSettings, wanted: MutableStateFlow<List<String>> = MutableStateFlow(list.map { it.id })) =
        CoroutineScope(Dispatchers.Default).launch { prepare(wanted, s) }

    /** [list] の用意が済むまで動かして、閉じる。 */
    private suspend fun FeedRepository.prepare(list: List<FeedArticle>, s: LauncherSettings) {
        val job = start(list, s)
        until { !job.isActive || list.all { a -> cache.value!!.articles.first { it.id == a.id }.picture != null } }
        job.cancelAndJoin()
    }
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

    /** 保存した記事の画像は勝手に消えない場所へ、外したらキャッシュの場所へ戻る。消えた画像は取り直し、7 日を過ぎたら通信なしで片付ける。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.places"]) fun savedPicturesStay(): Unit = runBlocking {
        val s = setUp(site("a"))
        web["https://a.example/feed"] = rss("a", 1 to "<description>説明がある</description><enclosure url=\"https://img.example/1.png\" type=\"image/png\"/>", 2 to "<description>説明がある</description><enclosure url=\"https://img.example/2.png\" type=\"image/png\"/>")
        web["https://img.example/1.png"] = png(1, false); web["https://img.example/2.png"] = png(2, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true); r.prepare(r.cache.value!!.articles, s)
        fun of(n: Int) = r.cache.value!!.articles.first { it.title == "a $n" }
        val one = of(1).picture!!.key!!; val two = of(2).picture!!.key!!
        val cached = context.cacheDir.resolve("feed"); val safe = context.filesDir.resolve("feed-saved")
        assertTrue(cached.resolve(one).exists())
        r.setSaved(of(1), true)
        assertTrue(safe.resolve(one).exists()); assertFalse(cached.resolve(one).exists())
        r.setSaved(of(1), false)
        assertTrue("消さずに戻す", cached.resolve(one).exists()); assertFalse(safe.resolve(one).exists())
        // 端末がキャッシュを消した: 保存した方は残り、もう片方は取り直す
        r.setSaved(of(1), true)
        cached.deleteRecursively()
        r.tend(always = true)
        assertEquals(one, of(1).picture!!.key); assertNull(of(2).picture)
        asked.clear(); r.prepare(r.cache.value!!.articles, s)
        assertEquals(listOf("https://img.example/2.png"), asked)
        assertTrue(cached.resolve(two).exists())
        // 8 日後。通信しなくても、保存していない記事と画像が消える
        clock += 8 * 86_400_000L; asked.clear()
        r.tend()
        assertEquals(listOf("a 1"), r.cache.value!!.articles.map { it.title })
        assertFalse(cached.resolve(two).exists()); assertTrue(safe.resolve(one).exists())
        // 保存を外すと、次の片付けで消える
        r.setSaved(of(1), false); r.tend(always = true)
        assertEquals(0, r.cache.value!!.articles.size)
        assertFalse(cached.resolve(one).exists() || safe.resolve(one).exists())
        assertEquals(emptyList<String>(), asked)
    }

    /** バックアップの保存した記事は、今ある記事に足す。通信せずに入り、許可も付かない。画像は、開いたときに取り直す。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.restore"]) fun restoresSavedArticles(): Unit = runBlocking {
        val s = setUp(site("a"))
        web["https://a.example/feed"] = rss("a", 1 to "<description>説明がある</description>", 2 to "<description>説明がある</description>")
        web["https://img.example/9.png"] = png(9, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true); r.markRead("https://a.example/1"); r.setConsent(false)
        asked.clear()
        val one = r.cache.value!!.articles.first { it.title == "a 1" }
        val far = FeedArticle(id = "https://z.example/9", site = "https://z.example/feed", siteName = "z", title = "z 9", summary = "説明がある", link = "https://z.example/9", time = clock + 99, feedImage = "https://img.example/9.png")
        assertTrue(r.restoreSaved(listOf(one.copy(read = false, picture = null), far)))
        val now = r.cache.value!!.articles
        assertEquals(setOf("a 1", "a 2", "z 9"), now.map { it.title }.toSet())
        assertEquals(setOf("a 1", "z 9"), now.filter { it.saved }.map { it.title }.toSet())
        assertTrue("読んだ印は、今あるほうを残す", now.first { it.title == "a 1" }.read)
        assertEquals("先の日時は今にそろえる", clock, now.first { it.title == "z 9" }.time)
        assertEquals(emptyList<String>(), asked); assertFalse(r.consent.value!!)
        // 8 日たっても残り、別の起動でも読める
        clock += 8 * 86_400_000L
        val again = repo(); again.ready(); again.tend(always = true)
        assertEquals(setOf("a 1", "z 9"), again.cache.value!!.articles.map { it.title }.toSet())
        again.setConsent(true); again.prepare(again.cache.value!!.articles.filter { it.title == "z 9" }, s)
        assertTrue(context.filesDir.resolve("feed-saved").resolve(again.cache.value!!.articles.first { it.title == "z 9" }.picture!!.key!!).exists())
    }

    /** 閉じたら、答えを待っているつながりも切る。取れなかったことにはせず、次に開いたら続きから。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.cut"]) fun closingCutsTheConnection(): Unit = runBlocking {
        val s = setUp(site("a"), site("b"))
        web["https://a.example/feed"] = rss("a", 1 to "<description>説明がある</description><enclosure url=\"https://img.example/1.png\" type=\"image/png\"/>")
        web["https://b.example/feed"] = rss("b", 2 to "")
        web["https://img.example/1.png"] = png(1, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true)
        asked.clear(); cut.clear(); hold = java.util.concurrent.CountDownLatch(1)
        val job = r.start(r.cache.value!!.articles.filter { it.title == "a 1" }, s)
        while (asked.isEmpty()) delay(5)
        withTimeout(3000) { job.cancelAndJoin() }
        assertTrue("https://img.example/1.png" in cut)
        assertNull(r.cache.value!!.articles.first { it.title == "a 1" }.picture)
        // 更新の途中で閉じたら、「更新した」ことにしない
        val before = r.cache.value!!.refreshedAt
        clock += FeedRepository.STALE_MS + 1; asked.clear(); hold = java.util.concurrent.CountDownLatch(1)
        val update = CoroutineScope(Dispatchers.Default).launch { r.refresh(force = false) }
        while (asked.size < 2) delay(5)
        withTimeout(3000) { update.cancelAndJoin() }
        assertEquals(before, r.cache.value!!.refreshedAt)
        assertFalse(r.refreshing.value)
        hold = null
        assertTrue(r.refresh(force = false).ran)
        r.prepare(r.cache.value!!.articles, s)
        assertNotNull(r.cache.value!!.articles.first { it.title == "a 1" }.picture!!.key)
    }

    /** 待っている間に保存した記事の画像は、途中で閉じても、勝手に消えない場所へ入る。届いていた説明も残る。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.late"]) fun closingKeepsWhatArrived(): Unit = runBlocking {
        val s = setUp(site("a"))
        web["https://a.example/feed"] = rss("a", 1 to "", 2 to "")
        // 短い説明にサイトの名前があると決まり文句とみなすので、名前を入れない
        (1..2).forEach { web["https://a.example/$it"] = page("a", it, "写真の記事 $it の、十分に長くて中身のある説明の文です。") }
        web["https://img.example/a1.png"] = png(1, false); web["https://img.example/a2.png"] = png(2, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true)
        fun of(n: Int) = r.cache.value!!.articles.first { it.title == "a $n" }
        val one = holdOn("https://img.example/a1.png"); holdOn("https://img.example/a2.png")
        val job = r.start(r.cache.value!!.articles, s)
        until { asked.containsAll(listOf("https://img.example/a1.png", "https://img.example/a2.png")) }
        r.setSaved(of(1), true)
        one.countDown()
        // 1 が置かれた後、2 を待っている間に閉じる
        until { context.cacheDir.resolve("feed").list().orEmpty().any { !it.startsWith("incoming") } }
        delay(300)
        assertNull("同じサイトの残りを待っている", of(1).picture)
        job.cancelAndJoin()
        assertTrue(context.filesDir.resolve("feed-saved").resolve(of(1).picture!!.key!!).exists())
        assertTrue(of(1).summary.startsWith("写真の記事 1"))
        assertNull(of(2).picture)
        holds.clear(); asked.clear()
        r.prepare(r.cache.value!!.articles, s)
        assertTrue(of(2).summary.startsWith("写真の記事 2"))
        assertTrue("済んだ記事へは、もうつながない", asked.none { it.endsWith("/1") || it.endsWith("a1.png") })
    }

    /** 取っている間に画像の場所が変わったら、古い画像を付けずに取り直す。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.moved"]) fun lateOldPictureIsNotUsed(): Unit = runBlocking {
        val s = setUp(site("a"))
        fun feed(n: Int) = rss("a", 1 to "<description>説明がある</description><enclosure url=\"https://img.example/$n.png\" type=\"image/png\"/>")
        web["https://a.example/feed"] = feed(1)
        web["https://img.example/1.png"] = png(1, false); web["https://img.example/2.png"] = png(2, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true)
        val old = holdOn("https://img.example/1.png")
        val job = r.start(r.cache.value!!.articles, s)
        until { "https://img.example/1.png" in asked }
        web["https://a.example/feed"] = feed(2); r.refresh(force = true)
        old.countDown()
        until { r.cache.value!!.articles.single().picture != null }
        job.cancelAndJoin()
        assertEquals(jp.miyavi.android.kobitolauncher.core.feed.FeedPictures.name("https://img.example/2.png"), r.cache.value!!.articles.single().picture!!.key)
    }

    /** 差し替わった古い画像は、サイトの画像がどれも同じ型かの見分けにも使わない。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.stale"]) fun lateOldPictureDoesNotJudgeTheSite(): Unit = runBlocking {
        val s = setUp(site("a"))
        fun item(n: Int, image: String) = n to "<description>説明 $n</description><enclosure url=\"https://img.example/$image.png\" type=\"image/png\"/>"
        web["https://a.example/feed"] = rss("a", item(1, "1"), item(2, "2"), item(3, "old"))
        web["https://img.example/1.png"] = png(1, true); web["https://img.example/2.png"] = png(2, true); web["https://img.example/old.png"] = png(3, true)
        web["https://img.example/new.png"] = png(1, false)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true)
        val old = holdOn("https://img.example/old.png")
        val job = r.start(r.cache.value!!.articles, s)
        until { "https://img.example/old.png" in asked }
        web["https://a.example/feed"] = rss("a", item(1, "1"), item(2, "2"), item(3, "new")); r.refresh(force = true)
        old.countDown()
        until { r.cache.value!!.articles.all { it.picture != null } }
        job.cancelAndJoin()
        assertFalse(r.cache.value!!.status["https://a.example/feed"]!!.template)
        assertTrue("写真はどれも残る", r.cache.value!!.articles.all { it.picture!!.key != null })
        assertTrue("https://img.example/new.png" in asked)
    }

    /** 決まり文句は、1 件ずつ別々に届いても、サイトごとに見分けて使わない。サイトが自分で配った説明は消さない。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.stock"]) fun stockPhrasesStayAway(): Unit = runBlocking {
        val s = setUp(site("a"), site("b"))
        val words = "毎日のくらしに役立つ、新しい話題と読み物をお届けしています。"
        web["https://a.example/feed"] = rss("a", 1 to "", 2 to "", 3 to ""); web["https://b.example/feed"] = rss("b", 4 to "")
        (1..3).forEach { web["https://a.example/$it"] = page("a", it, words) }; web["https://b.example/4"] = page("b", 4, words)
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true)
        fun of(name: String) = r.cache.value!!.articles.first { it.title == name }
        r.prepare(listOf(of("a 1"), of("b 4")), s)
        assertEquals(words, of("a 1").summary)
        assertEquals("別のサイトの同じ文は数えない", words, of("b 4").summary)
        r.prepare(listOf(of("a 2")), s)
        assertEquals("", of("a 1").summary); assertEquals("", of("a 2").summary)
        r.prepare(listOf(of("a 3")), s)
        assertEquals("消した後の 3 件目にも使わない", "", of("a 3").summary)
        // 補った後にサイトが自分で配った説明は、同じ文がほかにあっても残す
        web["https://b.example/feed"] = rss("b", 4 to "<description>$words</description>", 5 to ""); web["https://b.example/5"] = page("b", 5, words)
        r.refresh(force = true)
        r.prepare(listOf(of("b 5")), s)
        assertEquals("", of("b 5").summary)
        assertEquals(words, of("b 4").summary)
    }

    /** 遅い画像で枠が埋まっていても、空いた枠は、今見えている所から使う。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.order"]) fun freeLanesGoToWhatIsVisibleNow(): Unit = runBlocking {
        val s = setUp(site("a"))
        web["https://a.example/feed"] = rss("a", *Array(20) { it + 1 to "<description>説明がある</description><enclosure url=\"https://img.example/${it + 1}.png\" type=\"image/png\"/>" })
        (1..20).forEach { web["https://img.example/$it.png"] = png(it % 3 + 1, false) }
        val gates = (1..6).map { holdOn("https://img.example/$it.png") }
        val r = repo()
        r.ready(); r.setConsent(true); r.refresh(force = true); asked.clear()
        val list = r.cache.value!!.articles.sortedByDescending { it.time }
        val wanted = MutableStateFlow(list.take(14).map { it.id })
        val job = r.start(list, s, wanted)
        until { asked.size == 6 }
        wanted.value = list.drop(14).map { it.id }
        delay(100)
        gates[0].countDown()
        until { list.drop(14).all { a -> r.cache.value!!.articles.first { it.id == a.id }.picture != null } }
        assertEquals("通り過ぎた 7〜14 は取りに行かない", (1..6).toSet() + (15..20), asked.map { it.substringAfterLast('/').removeSuffix(".png").toInt() }.toSet())
        assertEquals("二重に取らない", asked.size, asked.toSet().size)
        withTimeout(3000) { job.cancelAndJoin() }
    }

    /** 書けなくても落ちず、前の中身が残る。 */
    @Test @Config(instrumentedPackages = ["kobito.repo.full"]) fun failedWritesKeepTheOldFile(): Unit = runBlocking {
        val dir = context.filesDir.resolve("kept").apply { mkdirs() }
        val file = KeptFile(dir.resolve("x.json"), String.serializer())
        assertNull(file.read())
        assertTrue(file.write { "前" })
        // 書く途中のファイルを作れないようにする
        dir.resolve("x.json.new/block").mkdirs()
        assertFalse(file.write { "後" })
        assertTrue(dir.resolve("x.json").readText().contains("前"))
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

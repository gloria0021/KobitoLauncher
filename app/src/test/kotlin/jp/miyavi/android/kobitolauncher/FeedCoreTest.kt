package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedOrder
import jp.miyavi.android.kobitolauncher.core.feed.FeedParser
import jp.miyavi.android.kobitolauncher.core.feed.FeedPictures
import jp.miyavi.android.kobitolauncher.core.feed.FeedText
import jp.miyavi.android.kobitolauncher.core.feed.Opml
import jp.miyavi.android.kobitolauncher.core.feed.PageHead
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import jp.miyavi.android.kobitolauncher.core.designsystem.readableOpacity
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

/** フィードの読み取り・並び・画像の見分け（specs/002-original-feed）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeedCoreTest {
    private fun parse(xml: String) = FeedParser.parse(xml.byteInputStream(), "https://a.example/feed")

    @Test fun readsRss2WithMediaAndHtml() {
        val f = parse("""<?xml version="1.0"?><rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel>
            <title>サイト &amp; 名</title><link>http://a.example/</link><image><title>印</title><link>https://x.example</link></image>
            <item><title><![CDATA[見出し <b>太字</b>&nbsp;1]]></title><link>https://a.example/1?utm_source=rss</link><pubDate>Wed, 23 Dec 2026 18:22:23 +0900</pubDate>
              <description>&lt;p&gt;一段落。&lt;/p&gt;&lt;script&gt;bad()&lt;/script&gt;&lt;p&gt;二段落。&lt;/p&gt;</description><media:content url="https://a.example/1.jpg" medium="image"/></item>
            <item><title>2</title><link>/2</link><pubDate>Tue, 22 Dec 2026 14:02:46 GMT</pubDate><content:encoded><![CDATA[<img src="https://t.example/p.gif" width="1" height="1"><img src="//a.example/2.png">本文]]></content:encoded></item>
            <item><title>音声</title><link>https://a.example/3</link><enclosure url="https://a.example/3.mp3" type="audio/mpeg"/></item></channel></rss>""")!!
        assertEquals("サイト & 名", f.title)
        assertEquals("https://a.example/", f.home)
        val (a, b, c) = f.entries
        assertEquals("見出し 太字 1", a.title)
        assertEquals("一段落。\n二段落。", a.summary)
        assertEquals("https://a.example/1.jpg", a.image)
        assertEquals("https://a.example/1", FeedText.articleId(a.link))
        assertEquals(java.time.Instant.parse("2026-12-23T09:22:23Z").toEpochMilli(), a.time)
        assertEquals("https://a.example/2", b.link)
        assertEquals("追跡用の 1×1 は飛ばす", "https://a.example/2.png", b.image)
        assertNull("音声は画像ではない", c.image)
        assertNull(c.time)
    }

    @Test fun readsAtomAndRdf() {
        val atom = parse("""<feed xmlns="http://www.w3.org/2005/Atom"><title type="html">Pub</title><link rel="self" href="https://a.example/atom.xml"/><link href="https://a.example/"/>
            <entry><title>T1</title><link rel="edit" href="https://a.example/edit"/><link rel="alternate" href="https://a.example/t1"/><source><title>よそ</title></source><updated>2026-12-22T14:28:43Z</updated><published>2026-12-21T00:00:00+09:00</published>
            <content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>中の<b>文</b></p></div></content></entry></feed>""")!!
        assertEquals("https://a.example/", atom.home)
        assertEquals("T1", atom.entries[0].title)
        assertEquals("https://a.example/t1", atom.entries[0].link)
        assertTrue(atom.entries[0].summary.replace(" ", "").contains("中の文"))
        assertEquals(java.time.Instant.parse("2026-12-20T15:00:00Z").toEpochMilli(), atom.entries[0].time)
        val rdf = parse("""<rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:h="http://www.hatena.ne.jp/info/xmlns#"><channel><title>はてな</title><link>https://b.example/</link></channel>
            <item><title>R</title><link>http://c.example/r</link><dc:date>2026-12-23T06:25:16Z</dc:date><h:imageurl>https://i.example/r.png</h:imageurl></item></rdf:RDF>""")!!
        assertEquals("https://c.example/r", rdf.entries[0].link)
        assertEquals("https://i.example/r.png", rdf.entries[0].image)
        assertNotNull(rdf.entries[0].time)
    }

    @Test fun brokenAndForeignInput() {
        assertNull(parse("<html><head><title>x</title></head></html>"))
        assertNull(parse("ただの文"))
        // 途中で切れても、読めた分は使う
        assertEquals(1, parse("<rss><channel><title>a</title><item><title>1</title><link>https://a.example/1</link></item><item><title>2</ti")!!.entries.size)
        // 危ない場所は使わない
        assertEquals(0, parse("<rss><channel><item><title>1</title><link>javascript:alert(1)</link></item></channel></rss>")!!.entries.size)
        assertNull(FeedText.typed("ftp://a.example")); assertNull(FeedText.typed("two words")); assertEquals("https://a.example/x", FeedText.typed("a.example/x"))
    }

    @Test fun readsPageHead() {
        val html = """<head><meta content="説明 &amp; 文" property="og:description"><meta property='og:image' content='/i.png?a=1&amp;b=2'><link rel="alternate" type="application/rss+xml" href="/rss"><link rel="alternate" hreflang="en" href="/en"></head>"""
        assertEquals(PageHead.Card("https://a.example/i.png?a=1&b=2", "説明 & 文"), PageHead.card(html, "https://a.example/p/1"))
        assertEquals(listOf("https://a.example/rss"), PageHead.feeds(html, "https://a.example/p/1"))
    }

    private val now = java.time.Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()
    private fun art(id: String, site: String, hoursAgo: Int, title: String = "記事$id") = FeedArticle(id, site, site, title, link = "https://$site/$id", time = now - hoursAgo * 3_600_000L)

    @Test fun arrangesFreshMixedAndUnique() {
        val list = listOf(art("1", "a", 1), art("2", "a", 2), art("3", "a", 3), art("4", "a", 4), art("5", "b", 5), art("6", "a", 24 * 8), art("7", "b", 6, "記事1"), art("8", "c", 1), art("9", "b", 7, "ゲームの話"))
        val out = FeedOrder.arrange(list, setOf("a", "b"), listOf("ｹﾞｰﾑ"), now, ZoneOffset.UTC).map { it.id }
        // 7 日より前・外したサイト・同じ見出し・ミュートした言葉は出ない。同じサイトは 2 つまで続く
        assertEquals(listOf("1", "2", "5", "3", "4"), out)
    }

    /** 壁紙の上のタブの文字は、どんな明るさの壁紙でも読める。もう読める壁紙なら、面は薄いまま。 */
    @Test fun glassGetsThickerOnlyWhenNeeded() {
        val ink = androidx.compose.ui.graphics.Color(0xFF1D1B16); val paper = androidx.compose.ui.graphics.Color(0xFFFFF8F0)
        for (v in 0..255 step 15) {
            val back = androidx.compose.ui.graphics.Color(v, v, v)
            val a = readableOpacity(0.1f, paper, ink, paper, listOf(back))
            val face = paper.copy(alpha = a).compositeOver(back).toArgb()
            val best = maxOf(androidx.core.graphics.ColorUtils.calculateContrast(ink.toArgb(), face), androidx.core.graphics.ColorUtils.calculateContrast(paper.toArgb(), face))
            assertTrue("$v $a $best", best >= 5.9)
            if (v == 0 || v == 255) assertEquals(0.1f, a, 0.001f)
        }
    }

    @Test fun kindsHaveRhythm() {
        val d = LocalDate.of(2026, 12, 23)
        val k = FeedOrder.kinds(List(9) { true to d })
        assertEquals(listOf(0, 4, 8), k.indices.filter { k[it] == FeedOrder.Kind.Hero })
        val t = FeedOrder.kinds(List(7) { false to d })
        assertEquals(listOf(0, 3, 6), t.indices.filter { t[it] != FeedOrder.Kind.Row })
    }

    private fun card(text: Int, edge: IntArray, scene: Boolean = false): FeedPictures.Look {
        val b = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 640f, 360f, edge, null, Shader.TileMode.CLAMP) })
        if (!scene) c.drawRect(40f, 40f, 600f, 320f, Paint().apply { color = Color.WHITE })
        c.drawRect(60f, 60f + text * 30, 200f + text * 90, 100f + text * 40, Paint().apply { color = Color.BLACK })
        return FeedPictures.look("k$text", b)
    }

    @Test fun findsTitleOnlyPictures() {
        val frame = intArrayOf(0xFF3EA8FF.toInt(), 0xFFB08CFF.toInt())
        val same = List(3) { card(it, frame) }
        assertTrue(FeedPictures.isTemplate(same, emptyList()))
        assertTrue("前の更新の分とも比べる", FeedPictures.isTemplate(listOf(same[0]), same.drop(1).map(FeedPictures::pack)))
        val photos = listOf(intArrayOf(Color.RED, Color.BLUE), intArrayOf(Color.GREEN, Color.BLACK), intArrayOf(Color.YELLOW, Color.CYAN)).mapIndexed { i, e -> card(i, e, scene = true) }
        assertFalse(FeedPictures.isTemplate(photos, emptyList()))
        // 白い背景の図が続くだけでは、型とみなさない
        assertFalse(FeedPictures.isTemplate(List(3) { card(it, intArrayOf(Color.WHITE, Color.WHITE)) }, emptyList()))
        assertTrue(FeedPictures.look("s", Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF0B0F19.toInt()) }).solid)
    }

    @Test fun opmlRoundTrip() {
        val sites = listOf(FeedSite("https://a.example/feed", "A & <B>", "https://a.example/"), FeedSite("https://b.example/rss", "日本語"))
        assertEquals(sites, Opml.read(Opml.write(sites).byteInputStream())!!.sites)
        val nested = """<opml><body><outline text="分類"><outline text="C" xmlUrl="http://c.example/rss"/><outline text="D" xmlUrl="feed:bad"/></outline></body></opml>"""
        val r = Opml.read(nested.byteInputStream())!!
        assertEquals(listOf("https://c.example/rss"), r.sites.map { it.url }); assertEquals(1, r.unreadable)
        assertNull(Opml.read("<rss/>".byteInputStream()))
    }

    /** 手元に落とした本物のフィードを全部読む（KOBITO_FEEDS にフォルダを入れたときだけ）。 */
    @Test fun readsRealFeeds() {
        val dir = System.getenv("KOBITO_FEEDS")?.let(::File) ?: return
        dir.listFiles()!!.sorted().forEach { f ->
            val p = FeedParser.parse(f.inputStream(), "https://example.com/")
            println("REAL ${f.name}: ${p?.title} / ${p?.entries?.size} 件 / 日時なし ${p?.entries?.count { it.time == null }} / 画像 ${p?.entries?.count { it.image != null }} / ${p?.entries?.firstOrNull()?.let { it.title.take(30) + " | " + it.summary.take(40).replace('\n', '¶') }}")
            assertTrue(f.name, p!!.entries.isNotEmpty() && p.entries.count { it.time == null } == 0)
        }
    }

    /** はじめの 3 つは、おすすめの中にあるサイトで、言葉ごとに違う。 */
    @Test fun startersComeFromTheCatalog() {
        assertEquals(listOf("NHK ニュース", "ITmedia AI＋", "すまほん!!"), jp.miyavi.android.kobitolauncher.core.feed.FeedCatalog.starters("ja").map { it.name })
        assertEquals(listOf("BBC News", "TechCrunch AI", "9to5Google"), jp.miyavi.android.kobitolauncher.core.feed.FeedCatalog.starters("en").map { it.name })
    }

    /** 前に Neo Feed を選んでいた人も、オリジナルになる。 */
    @Test fun sourceIsAlwaysOriginal() {
        val s = jp.miyavi.android.kobitolauncher.core.model.LauncherSettings(feedSource = jp.miyavi.android.kobitolauncher.core.model.FeedSource.NeoFeed)
        assertEquals(jp.miyavi.android.kobitolauncher.core.model.FeedSource.Original, s.sanitized().feedSource)
    }

    /** もう出したカードの形は、画像の結果が違っても変えない。 */
    @Test fun shownKindsStay() {
        val day = java.time.LocalDate.of(2026, 12, 24)
        val kinds = jp.miyavi.android.kobitolauncher.core.feed.FeedOrder.kinds(List(8) { true to day })
        val after = jp.miyavi.android.kobitolauncher.core.feed.FeedOrder.kinds(List(10) { (it != 0 && it != 2) to day }, kinds)
        assertEquals(kinds, after.take(8))
        assertEquals(1, after.drop(5).count { it == jp.miyavi.android.kobitolauncher.core.feed.FeedOrder.Kind.Hero })
    }

    @Test fun sameOrderIgnoresPicturesAndReads() {
        val a = List(3) { jp.miyavi.android.kobitolauncher.core.feed.FeedArticle("$it", "s", "S", "見出し $it", "文", "https://x.example/$it", it.toLong()) }
        val b = a.map { it.copy(read = true, picture = jp.miyavi.android.kobitolauncher.core.feed.FeedPicture("k")) }
        assertTrue(FeedOrder.sameOrder(a, b, words = true))
        assertFalse(FeedOrder.sameOrder(a, a.map { it.copy(saved = true) }, words = false))
        val hid = a.map { if (it.id == "1") it.copy(hidden = true) else it }
        assertFalse(FeedOrder.sameOrder(a, hid, words = false))
        assertEquals("消した記事だけが並びから抜ける", listOf("2", "0"), FeedOrder.arrange(hid, setOf("s"), emptyList(), 10).map { it.id })
        assertTrue(FeedOrder.sameOrder(a, a.map { it.copy(summary = "別") }, words = false))
        assertFalse("ミュートの言葉は説明の文も見る", FeedOrder.sameOrder(a, a.map { it.copy(summary = "別") }, words = true))
        assertFalse(FeedOrder.sameOrder(a, a.drop(1), words = false))
    }
}

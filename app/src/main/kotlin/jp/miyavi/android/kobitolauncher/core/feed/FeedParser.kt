package jp.miyavi.android.kobitolauncher.core.feed

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/** 読み取ったフィード。 */
data class ParsedFeed(val title: String, val home: String?, val entries: List<ParsedEntry>)

data class ParsedEntry(val title: String, val link: String, val summary: String, val time: Long?, val image: String?)

/**
 * RSS 2.0・RSS 1.0（RDF）・Atom を読む。[LIMIT] 件で止めるので、過去の記事を全部配るサイト（1,000 件を超えるものがある）でも
 * 初めの方だけ受け取って済む。途中で壊れていても、そこまでに読めた記事は使う。
 */
object FeedParser {
    const val LIMIT = 60

    /** フィードでなければ null。 */
    fun parse(input: InputStream, url: String, limit: Int = LIMIT): ParsedFeed? {
        val entries = mutableListOf<ParsedEntry>()
        var title = ""
        var home: String? = null
        var known = false
        try {
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            // 決まりにない文字の書き方（&nbsp; など）があっても止まらない
            runCatching { p.setFeature(Xml.FEATURE_RELAXED, true) }
            p.setInput(input, null)
            while (p.next() != XmlPullParser.END_DOCUMENT && entries.size < limit) {
                if (p.eventType != XmlPullParser.START_TAG) continue
                val name = p.name.lowercase()
                if (!known) {
                    known = name == "rss" || name == "feed" || name == "rdf"
                    if (!known) return null
                    continue
                }
                when (name) {
                    "item", "entry" -> entry(p, home ?: url)?.let(entries::add)
                    "title" -> if (title.isEmpty() && p.namespace !in MEDIA) title = FeedText.title(text(p))
                    "link" -> if (home == null) {
                        val href = p.getAttributeValue(null, "href")
                        if (href == null) home = FeedText.resolve(url, text(p)) else if (p.getAttributeValue(null, "rel").let { it == null || it == "alternate" }) home = FeedText.resolve(url, href)
                    }
                    // 見出し画像の中の title・link を、サイトのものと取り違えない
                    "image", "author", "textinput" -> skip(p)
                }
            }
        } catch (_: Exception) {
            if (!known) return null
        }
        return ParsedFeed(title, home, entries)
    }

    private fun entry(p: XmlPullParser, base: String): ParsedEntry? {
        var title = ""
        var link: String? = null
        var guid: String? = null
        var short = ""
        var long = ""
        var time: Long? = null
        var updated: Long? = null
        var image: String? = null
        val depth = p.depth
        while (true) {
            val e = p.next()
            if (e == XmlPullParser.END_DOCUMENT || e == XmlPullParser.END_TAG && p.depth == depth) break
            if (e != XmlPullParser.START_TAG) continue
            val media = p.namespace in MEDIA
            when (p.name.lowercase()) {
                "title" -> if (media) skip(p) else if (title.isEmpty()) title = FeedText.title(text(p))
                "link" -> {
                    val href = p.getAttributeValue(null, "href")
                    val rel = p.getAttributeValue(null, "rel")
                    val value = href ?: text(p)
                    if (link == null && (rel == null || rel == "alternate")) link = FeedText.resolve(base, value)
                }
                "guid", "id" -> guid = text(p)
                "description", "summary" -> if (media) skip(p) else text(p).let { if (it.length > short.length) short = it }
                "encoded" -> text(p).let { if (it.length > long.length) long = it }
                "content" -> if (media || p.getAttributeValue(null, "url") != null) {
                    if (image == null) image = mediaImage(p, base)
                } else text(p).let { if (it.length > long.length) long = it }
                "thumbnail", "enclosure" -> if (image == null) image = mediaImage(p, base)
                "imageurl" -> if (image == null) image = FeedText.resolve(base, text(p)) else skip(p)
                "pubdate", "published", "date" -> text(p).let { if (time == null) time = FeedText.time(it) }
                "updated", "modified" -> text(p).let { if (updated == null) updated = FeedText.time(it) }
                "source", "author", "contributor" -> skip(p)
            }
        }
        val at = link ?: guid?.let(FeedText::https) ?: return null
        val shortText = FeedText.plain(short)
        val longText = if (long.isEmpty()) "" else FeedText.plain(long)
        return ParsedEntry(
            title = title.ifEmpty { (shortText.ifEmpty { longText }).take(UNTITLED_MAX) }.ifEmpty { return null },
            link = at,
            summary = if (longText.length > shortText.length) longText else shortText,
            time = time ?: updated,
            image = image ?: FeedText.firstImage(long, at) ?: FeedText.firstImage(short, at),
        )
    }

    private fun mediaImage(p: XmlPullParser, base: String): String? {
        val url = p.getAttributeValue(null, "url") ?: return null
        val kind = p.getAttributeValue(null, "type") ?: p.getAttributeValue(null, "medium")
        // 種類の書いていない enclosure は音声のことが多い
        if (kind == null && p.name.equals("enclosure", true)) return null
        return if (kind == null || kind.startsWith("image")) FeedText.resolve(base, url) else null
    }

    /** この要素の中の文字の全部（xhtml の中身も）。読み終えると、この要素の終わりにいる。 */
    private fun text(p: XmlPullParser): String {
        val depth = p.depth
        val out = StringBuilder()
        while (true) {
            when (p.next()) {
                XmlPullParser.TEXT -> if (out.length < TEXT_MAX) out.append(p.text)
                XmlPullParser.START_TAG -> out.append(' ')
                XmlPullParser.END_TAG -> if (p.depth == depth) return out.toString().trim() else out.append(' ')
                XmlPullParser.END_DOCUMENT -> return out.toString().trim()
            }
        }
    }

    private fun skip(p: XmlPullParser) { text(p) }

    private val MEDIA = setOf("http://search.yahoo.com/mrss/", "http://search.yahoo.com/mrss")
    private const val TEXT_MAX = 200_000
    private const val UNTITLED_MAX = 60
}

/** ページの頭（HTML）から読むもの。本文は読まない（FR-017）。 */
object PageHead {
    private val META = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val LINK = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)

    data class Card(val image: String?, val description: String?)

    /** 共有したときに出る画像と短い説明。 */
    fun card(html: String, url: String): Card {
        var image: String? = null
        var description: String? = null
        for (m in META.findAll(html)) {
            val key = (FeedText.attribute(m.value, "property") ?: FeedText.attribute(m.value, "name"))?.lowercase() ?: continue
            when (key) {
                "og:image", "og:image:url", "og:image:secure_url", "twitter:image", "twitter:image:src" ->
                    if (image == null) image = FeedText.attribute(m.value, "content")?.let { FeedText.resolve(url, it) }
                "og:description", "description", "twitter:description" ->
                    if (description == null) description = FeedText.attribute(m.value, "content")?.let { FeedText.plain(it, 500) }?.takeIf { it.isNotEmpty() }
            }
        }
        return Card(image, description)
    }

    /** ページが知らせているサイトのアイコンの場所（きれいに出る順）。SVG は端末で読めないので除く。 */
    fun icons(html: String, url: String): List<String> = LINK.findAll(html).mapNotNull { m ->
        val rel = FeedText.attribute(m.value, "rel")?.lowercase()?.split(' ').orEmpty()
        val touch = rel.any { it.startsWith("apple-touch-icon") }
        if (!touch && "icon" !in rel) return@mapNotNull null
        val href = FeedText.attribute(m.value, "href")?.takeIf { !it.substringBefore('?').endsWith(".svg", true) && "svg" !in FeedText.attribute(m.value, "type").orEmpty() } ?: return@mapNotNull null
        val size = FeedText.attribute(m.value, "sizes")?.lowercase()?.split(' ')?.maxOfOrNull { it.substringBefore('x').toIntOrNull() ?: 0 } ?: if (touch) TOUCH_SIZE else 0
        FeedText.resolve(url, href)?.let { it to minOf(size, TOUCH_SIZE) + if (touch) 1 else 0 }
    }.sortedByDescending { it.second }.map { it.first }.distinct().toList()

    /** ホーム画面用のアイコンの、決まりの大きさ。 */
    private const val TOUCH_SIZE = 180

    /** ページが知らせているフィードの場所。 */
    fun feeds(html: String, url: String): List<String> = LINK.findAll(html).mapNotNull { m ->
        val type = FeedText.attribute(m.value, "type")?.lowercase().orEmpty()
        val rel = FeedText.attribute(m.value, "rel")?.lowercase().orEmpty()
        if ("alternate" in rel && ("rss" in type || "atom" in type)) FeedText.attribute(m.value, "href")?.let { FeedText.resolve(url, it) } else null
    }.distinct().toList()
}

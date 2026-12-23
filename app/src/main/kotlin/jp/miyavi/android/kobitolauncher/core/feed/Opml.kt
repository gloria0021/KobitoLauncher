package jp.miyavi.android.kobitolauncher.core.feed

import android.util.Xml
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.StringWriter

/** サイトの一覧の取り込みと書き出し（OPML。FR-043）。 */
object Opml {
    const val MAX_BYTES = 2 * 1024 * 1024

    data class Result(val sites: List<FeedSite>, val unreadable: Int)

    /** OPML でなければ null。 */
    fun read(input: InputStream): Result? = runCatching {
        val p = Xml.newPullParser()
        p.setInput(input, null)
        val sites = mutableListOf<FeedSite>()
        var bad = 0
        var known = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType != XmlPullParser.START_TAG) continue
            if (p.name.equals("opml", true)) known = true
            if (!p.name.equals("outline", true)) continue
            val raw = p.getAttributeValue(null, "xmlUrl") ?: p.getAttributeValue(null, "xmlurl") ?: continue
            val url = FeedText.https(raw)
            if (url == null) { bad++; continue }
            val name = (p.getAttributeValue(null, "title") ?: p.getAttributeValue(null, "text")).orEmpty().trim()
            sites += FeedSite(url, name.ifEmpty { url.substringAfter("://").substringBefore('/') }, p.getAttributeValue(null, "htmlUrl")?.let(FeedText::https))
        }
        if (known) Result(sites.distinctBy { it.url }, bad) else null
    }.getOrNull()

    fun write(sites: List<FeedSite>): String {
        val out = StringWriter()
        Xml.newSerializer().apply {
            setOutput(out)
            startDocument("UTF-8", null)
            startTag(null, "opml").attribute(null, "version", "2.0")
            startTag(null, "head"); startTag(null, "title"); text("KobitoLauncher"); endTag(null, "title"); endTag(null, "head")
            startTag(null, "body")
            sites.forEach { s ->
                startTag(null, "outline").attribute(null, "type", "rss").attribute(null, "text", s.name).attribute(null, "title", s.name).attribute(null, "xmlUrl", s.url)
                s.home?.let { attribute(null, "htmlUrl", it) }
                endTag(null, "outline")
            }
            endTag(null, "body"); endTag(null, "opml"); endDocument()
        }
        return out.toString()
    }
}

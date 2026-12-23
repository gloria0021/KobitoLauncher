package jp.miyavi.android.kobitolauncher.core.feed

import android.text.Html
import java.net.URI
import java.text.Normalizer
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 配られた文・場所・日時を、扱える形にそろえる。 */
object FeedText {
    const val SUMMARY_MAX = 4000
    private const val TITLE_MAX = 300

    private val DROP = Regex("<(script|style|iframe|noscript|svg)\\b.*?</\\1\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val BREAK = Regex("<(br|/p|/div|/li|/h[1-6])\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]*>")
    private val SPACES = Regex("[\\s\\u00A0\\uFFFC]+")

    /** 文字だけにする。動く仕掛け・埋め込み・画像は落とす（FR-016）。段落の区切りだけ残す。 */
    fun plain(html: String, max: Int = SUMMARY_MAX): String {
        val marked = html.take(max * 12).replace(DROP, " ").replace(BREAK, PARAGRAPH).replace(TAG, " ").replace("<", "&lt;")
        val text = Html.fromHtml(marked.replace(PARAGRAPH, "$PARAGRAPH "), Html.FROM_HTML_MODE_COMPACT).toString()
        return text.split(PARAGRAPH).map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n").take(max).trim()
    }

    fun title(html: String): String = plain(html, TITLE_MAX).replace('\n', ' ')

    private val IMG = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TINY = Regex("\\b(width|height)\\s*=\\s*[\"']?1(px)?[\"'\\s>/]", RegexOption.IGNORE_CASE)

    /** 文の中の最初の画像。追跡用の 1×1 の画像は飛ばす。 */
    fun firstImage(html: String, base: String): String? = IMG.findAll(html)
        .filterNot { TINY.containsMatchIn(it.value) }
        .firstNotNullOfOrNull { attribute(it.value, "src")?.let { src -> resolve(base, src) } }

    /** タグの属性の値（引用符のある・なしの両方）。 */
    fun attribute(tag: String, name: String): String? =
        Regex("(?<![\\w-])$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)?.let { m ->
            m.groupValues.drop(2).firstOrNull { it.isNotEmpty() }?.let(::entities)?.trim()
        }

    private fun entities(s: String) = if ('&' in s) Html.fromHtml(s.replace("<", "&lt;"), Html.FROM_HTML_MODE_COMPACT).toString().trim() else s

    /** https の場所にそろえる（http は https で試す。FR の「暗号化されていないサイト」）。使えない場所は null。 */
    fun https(url: String): String? {
        val t = url.trim()
        val full = when {
            t.startsWith("https://", true) -> t
            t.startsWith("http://", true) -> "https://" + t.substring(7)
            t.startsWith("//") -> "https:$t"
            "://" in t || t.startsWith("javascript:", true) || t.startsWith("data:", true) || t.startsWith("mailto:", true) -> return null
            else -> return null
        }
        val clean = full.replace(" ", "%20")
        return clean.takeIf { runCatching { URI(it).host }.getOrNull()?.contains('.') == true }
    }

    fun resolve(base: String, ref: String): String? = https(ref) ?: runCatching { URI(base).resolve(ref.trim().replace(" ", "%20")).toString() }.getOrNull()?.let(::https)

    /** 人が打った・貼ったアドレス（https:// の省略も受ける）。 */
    fun typed(input: String): String? {
        val t = input.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        return https(if ("://" in t) t else "https://$t")
    }

    private val TRACKING = Regex("^(utm_\\w+|fbclid|gclid|ref|cmpid|at_\\w+)=")

    /** 同じ記事かを見る形（追跡用の印・末尾の / を外す）。 */
    fun articleId(link: String): String {
        val noFragment = link.substringBefore('#')
        val query = noFragment.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !TRACKING.containsMatchIn(it) }.joinToString("&")
        return noFragment.substringBefore('?').trimEnd('/') + if (query.isEmpty()) "" else "?$query"
    }

    /** 見出しを比べる形（記号・空白・全角半角の差を落とす）。 */
    fun titleKey(title: String): String = Normalizer.normalize(title, Normalizer.Form.NFKC).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    private val ZONES = mapOf("UT" to "+0000", "UTC" to "+0000", "GMT" to "+0000", "Z" to "+0000", "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500", "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700", "JST" to "+0900", "BST" to "+0100", "CET" to "+0100", "CEST" to "+0200")
    private val RFC = listOf("d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm Z", "d MMM yy HH:mm:ss Z").map { DateTimeFormatter.ofPattern(it, Locale.US) }

    /** フィードの日時（RFC 822・ISO 8601）。読めなければ null。 */
    fun time(raw: String): Long? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        runCatching { return OffsetDateTime.parse(t).toInstant().toEpochMilli() }
        runCatching { return LocalDate.parse(t).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val body = t.substringAfter(',', t).trim().replace(SPACES, " ")
        val zone = body.substringAfterLast(' ')
        val fixed = body.dropLast(zone.length) + (ZONES[zone.uppercase(Locale.ROOT)] ?: zone.replace(":", ""))
        return RFC.firstNotNullOfOrNull { f -> runCatching { OffsetDateTime.parse(fixed, f).toInstant().toEpochMilli() }.getOrNull() }
    }

    private const val PARAGRAPH = "\u2029"
}

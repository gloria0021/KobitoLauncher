package jp.miyavi.android.kobitolauncher.core.feed

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/** 許可していないのに通信しようとした。 */
class FeedNotAllowed : IOException("feed connection is not allowed")

/** 受け取ったもの。[code] が 304 なら中身は無い。 */
class FeedResponse(val url: String, val code: Int, val charset: String?, val etag: String?, val lastModified: String?, val body: InputStream)

/**
 * ランチャーの中で通信する、ただ 1 つの所（憲章 IV）。ほかの所で接続を作らない。
 * [allowed] が false の間は、接続を作る前に止める。利用者を見分けるもの（Cookie・番号）は送らない。
 */
class FeedNet(
    private val allowed: () -> Boolean,
    /** 試験で差し替える。 */
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private val live: MutableSet<HttpURLConnection> = ConcurrentHashMap.newKeySet()

    /** 許可を取り消した: 進んでいる通信も切る（FR-006）。 */
    fun cutAll() = live.forEach { runCatching { it.disconnect() } }

    suspend fun <T> get(url: String, maxBytes: Int, etag: String? = null, lastModified: String? = null, read: (FeedResponse) -> T): T = withContext(Dispatchers.IO) {
        var at = FeedText.https(url) ?: throw IOException("not https")
        repeat(MAX_HOPS) {
            ensureActive()
            if (!allowed()) throw FeedNotAllowed()
            val c = open(URL(at))
            cutWhenCancelled(c) {
                // 作っている間に取り消されたかもしれない
                if (!allowed()) throw FeedNotAllowed()
                c.instanceFollowRedirects = false
                c.connectTimeout = CONNECT_TIMEOUT_MS
                c.readTimeout = READ_TIMEOUT_MS
                c.useCaches = false
                c.setRequestProperty("User-Agent", USER_AGENT)
                c.setRequestProperty("Accept", "*/*")
                etag?.let { v -> c.setRequestProperty("If-None-Match", v) }
                lastModified?.let { v -> c.setRequestProperty("If-Modified-Since", v) }
                val code = c.responseCode
                if (code in 300..399 && code != HttpURLConnection.HTTP_NOT_MODIFIED) {
                    // 行き先を 1 つずつ確かめる（暗号化されていない所へは行かない）
                    at = c.getHeaderField("Location")?.let { l -> FeedText.resolve(at, l) } ?: throw IOException("bad redirect")
                    return@cutWhenCancelled null
                }
                if (code != HttpURLConnection.HTTP_NOT_MODIFIED && code !in 200..299) throw IOException("http $code")
                val charset = c.contentType?.substringAfter("charset=", "")?.trim('"', ' ', ';')?.takeIf { it.isNotEmpty() }
                val body = if (code == HttpURLConnection.HTTP_NOT_MODIFIED) InputStream.nullInputStream() else Capped(unpacked(c.inputStream), maxBytes)
                Answer(read(FeedResponse(at, code, charset, c.getHeaderField("ETag"), c.getHeaderField("Last-Modified"), body)))
            }?.let { return@withContext it.value }
        }
        throw IOException("too many redirects")
    }

    private class Answer<T>(val value: T)

    /** 読むのを待っている間に頼んだ側がやめたら（フィードを閉じた・時間切れ）、つながりごと切る。読む所は止まって待つので、切らないと続いてしまう。 */
    private suspend fun <T> cutWhenCancelled(c: HttpURLConnection, talk: () -> T): T = try {
        live += c
        coroutineScope {
            val watch = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { runCatching { c.disconnect() } } }
            try { talk() } finally { watch.cancel() }
        }
    } catch (e: IOException) {
        // 切ったための失敗は、「取れなかった」にしない
        currentCoroutineContext().ensureActive()
        throw e
    } finally {
        live -= c
    }

    /** 圧縮したのに、そう知らせてこないサイトがある（Google DeepMind。2026-12-23）。中身の頭を見て解く。大きさは解いた後で数える。 */
    private fun unpacked(raw: InputStream): InputStream {
        val input = BufferedInputStream(raw)
        input.mark(2)
        val packed = input.read() == 0x1F && input.read() == 0x8B
        input.reset()
        return if (packed) GZIPInputStream(input) else input
    }

    /** ページの頭だけを読む（`</head>` か [enough] で止める）。 */
    suspend fun head(url: String, enough: (String) -> Boolean = { false }): Pair<String, String> = get(url, HEAD_MAX) { r ->
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = r.body.read(chunk)
            if (n < 0) break
            out.write(chunk, 0, n)
            val seen = out.toString(Charsets.ISO_8859_1.name())
            if (seen.contains("</head", ignoreCase = true) || enough(seen)) break
        }
        val bytes = out.toByteArray()
        val declared = r.charset ?: CHARSET.find(String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1)
        val charset = declared?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
        r.url to String(bytes, charset)
    }

    /** [max] を超えたら、そこで終わりにする。 */
    private class Capped(input: InputStream, private var left: Int) : FilterInputStream(input) {
        override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            return super.read(b, off, minOf(len, left)).also { if (it > 0) left -= it }
        }
    }

    companion object {
        /** どのアプリかだけを名乗る（端末や利用者を見分ける値は入れない）。 */
        private const val USER_AGENT = "Mozilla/5.0 (compatible; KobitoLauncher feed reader)"
        private const val MAX_HOPS = 5
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val HEAD_MAX = 512 * 1024
        const val FEED_MAX = 4 * 1024 * 1024
        const val IMAGE_MAX = 10 * 1024 * 1024
        const val ICON_MAX = 1024 * 1024
        private val CHARSET = Regex("charset\\s*=\\s*[\"']?([\\w-]+)", RegexOption.IGNORE_CASE)
    }
}

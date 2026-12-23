package jp.miyavi.android.kobitolauncher.core.feed

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import jp.miyavi.android.kobitolauncher.core.store.LauncherStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/**
 * フィードの倉庫（specs/002-original-feed）。通信するのは、[refresh]（開いたとき・引いて更新）・[prepare]（画面に出る記事の画像）・
 * [fetchIcons]（まだ持っていないサイトのアイコン）・[probe]（サイトを足すとき）だけ。裏では動かない（憲章 V）。記事は手元の 1 つのファイルに持つ。
 */
class FeedRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: LauncherStore,
    netFactory: (() -> Boolean) -> FeedNet = { FeedNet(it) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val file = File(context.filesDir, "feed.json")
    val pictures = FeedPictures(File(context.cacheDir, "feed"))

    /** 許可。読み終わるまでは null（通信しない）。 */
    private val _consent = MutableStateFlow<Boolean?>(null)
    val consent: StateFlow<Boolean?> = _consent
    private val net = netFactory { _consent.value == true }

    /** 手元の記事。読み終わるまでは null。 */
    private val _cache = MutableStateFlow<FeedCache?>(null)
    val cache: StateFlow<FeedCache?> = _cache

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private val write = Mutex()
    private val refreshLock = Mutex()
    private val lanes = Semaphore(PARALLEL)

    init {
        scope.launch {
            store.feedConsent.collect { allowed ->
                _consent.value = allowed
                if (!allowed) withContext(Dispatchers.IO) { net.cutAll() }
            }
        }
    }

    /** 端末の側で通信を止められている（ネットワークの許可を切れる端末）。 */
    val blockedByDevice: Boolean get() = context.checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED

    suspend fun setConsent(allowed: Boolean) {
        // 取り消しは、保存を待たずに効かせる
        if (!allowed) { _consent.value = false; withContext(Dispatchers.IO) { net.cutAll() } }
        store.setFeedConsent(allowed)
        store.feedConsent.first { it == allowed }
        _consent.value = allowed
    }

    /** 手元の記事を読む（初めて使うときに 1 回）。 */
    suspend fun ready(): FeedCache = _cache.value ?: write.withLock {
        _cache.value ?: withContext(Dispatchers.IO) {
            runCatching { LauncherJson.decodeFromString<FeedCache>(file.readText()) }.getOrDefault(FeedCache())
        }.also { _cache.value = it }
    }

    private suspend fun update(transform: (FeedCache) -> FeedCache) {
        ready()
        write.withLock {
            val next = transform(_cache.value!!)
            if (next == _cache.value) return
            _cache.value = next
            withContext(Dispatchers.IO) {
                val temp = File(file.path + ".new")
                temp.writeText(LauncherJson.encodeToString(FeedCache.serializer(), next))
                temp.renameTo(file)
            }
        }
    }

    data class Refreshed(val ran: Boolean, val offline: Boolean = false, val failed: Int = 0)

    /** 前の更新から時間がたっているか（FR-010）。 */
    fun isStale(): Boolean = (_cache.value?.refreshedAt ?: 0).let { now() - it !in 0 until STALE_MS }

    /** 登録したサイトの新しい記事を受け取る。[force] でなければ、前の更新から [STALE_MS] たっていないときは何もしない。 */
    suspend fun refresh(force: Boolean): Refreshed {
        ready()
        if (_consent.value != true) return Refreshed(false)
        return refreshLock.withLock {
            if (!force && !isStale()) return@withLock Refreshed(false)
            val sites = store.settings.first().feedSites
            if (sites.isEmpty()) return@withLock Refreshed(false)
            if (!online()) return@withLock Refreshed(true, offline = true)
            _refreshing.value = true
            try {
                val got = coroutineScope { sites.map { s -> async { lanes.withPermit { receive(s) } } }.awaitAll() }
                merge(got, sites)
                val failed = got.count { it is Got.Failed }
                Refreshed(true, offline = failed == sites.size && !online(), failed = failed)
            } finally {
                _refreshing.value = false
            }
        }
    }

    private sealed interface Got {
        val site: FeedSite
        class New(override val site: FeedSite, val feed: ParsedFeed, val etag: String?, val lastModified: String?) : Got
        class Same(override val site: FeedSite) : Got
        class Failed(override val site: FeedSite) : Got
    }

    private suspend fun receive(site: FeedSite): Got = try {
        val st = _cache.value?.status?.get(site.url)
        // 中身が手元にあるときだけ「変わっていなければ送らないで」と頼む
        val known = st != null && _cache.value!!.articles.any { it.site == site.url }
        net.get(site.url, FeedNet.FEED_MAX, st?.etag.takeIf { known }, st?.lastModified.takeIf { known }) { r ->
            if (r.code == 304) Got.Same(site)
            else FeedParser.parse(r.body, r.url)?.let { Got.New(site, it, r.etag, r.lastModified) } ?: Got.Failed(site)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        Got.Failed(site)
    }

    private suspend fun merge(got: List<Got>, sites: List<FeedSite>) = update { c ->
        val at = now()
        val old = c.articles.associateBy { it.id }
        val fresh = got.filterIsInstance<Got.New>().flatMap { g ->
            g.feed.entries.map { e ->
                val id = FeedText.articleId(e.link)
                val had = old[id]
                // 日時の無い記事は初めて見た時刻、先の日時は今にそろえる
                val time = minOf(e.time ?: had?.time ?: at, at)
                val image = e.image.takeIf { it != had?.feedImage }
                FeedArticle(
                    id = id, site = had?.site ?: g.site.url, siteName = had?.siteName ?: g.site.name, title = e.title,
                    summary = e.summary.ifEmpty { had?.summary.orEmpty() }, link = e.link, time = time, feedImage = e.image,
                    saved = had?.saved == true, read = had?.read == true,
                    picture = had?.picture?.takeIf { image == null && !it.retry },
                )
            }
        }.filter { FeedOrder.isFresh(it, at) || it.saved }.distinctBy { it.id }
        val ids = fresh.mapTo(HashSet()) { it.id }
        val urls = sites.mapTo(HashSet()) { it.url }
        val kept = c.articles.filter { it.id !in ids && (it.saved || it.site in urls && FeedOrder.isFresh(it, at)) }
            .map { if (it.picture?.retry == true) it.copy(picture = null) else it }
        val status = c.status.filterKeys { it in urls }.toMutableMap()
        got.forEach { g ->
            val st = status[g.site.url] ?: FeedSiteStatus()
            status[g.site.url] = when (g) {
                is Got.New -> st.copy(home = g.feed.home ?: st.home, etag = g.etag, lastModified = g.lastModified, lastOk = at, failures = 0)
                is Got.Same -> st.copy(lastOk = at, failures = 0)
                is Got.Failed -> st.copy(failures = st.failures + 1)
            }
        }
        // 1 つも受け取れなかったときは「更新した」ことにしない（次に開いたら試し直す）
        val next = FeedCache(fresh + kept, status, if (got.all { it is Got.Failed }) c.refreshedAt else at)
        tidy(next.articles.mapNotNullTo(HashSet()) { it.picture?.key }.apply { status.values.mapNotNullTo(this) { it.icon } })
        next
    }

    private fun tidy(used: Set<String>) { scope.launch(Dispatchers.IO) { pictures.prune(used) } }

    /**
     * 画面に出す記事の画像と説明を用意する（FR-017・018）。用意が終わるまで一覧に出さないので、読んでいる途中で形が変わらない。
     * [PREPARE_MS] で打ち切り、間に合わなかった記事は文字のカードにする（次の更新で試し直す）。
     */
    suspend fun prepare(targets: List<FeedArticle>, settings: LauncherSettings) {
        ready()
        val sites = settings.feedSites.associateBy { it.url }
        val todo = targets.filter { a -> a.picture == null || a.picture.key != null && !pictures.has(a.picture.key) }
        if (todo.isEmpty()) return
        val canFetch = _consent.value == true && online()
        val found = java.util.concurrent.ConcurrentHashMap<String, Ready>()
        if (canFetch) withTimeoutOrNull(PREPARE_MS) {
            coroutineScope {
                todo.map { a ->
                    async {
                        val site = sites[a.site]
                        val wants = site?.images != false && _cache.value?.status?.get(a.site)?.template != true
                        lanes.withPermit { found[a.id] = ready(a, wants, settings.feedFillImages) }
                    }
                }.awaitAll()
            }
        }
        // 見出しを文字にしただけの画像を使うサイトを、まとめて見分ける
        val status = _cache.value!!.status
        val looks = todo.mapNotNull { a -> found[a.id]?.look?.let { a.site to it } }.groupBy({ it.first }, { it.second })
        val template = looks.filter { (site, l) -> FeedPictures.isTemplate(l, status[site]?.edges.orEmpty()) }.keys
        val repeated = found.values.mapNotNull { it.description }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        val wanted = todo.mapTo(HashSet()) { it.id }
        update { c ->
            c.copy(
                articles = c.articles.map { a ->
                    if (a.site in template && a.picture?.key != null) return@map a.copy(picture = FeedPicture())
                    if (a.id !in wanted) return@map a
                    val r = found[a.id]
                    val picture = when {
                        r == null -> FeedPicture(retry = true)
                        a.site in template -> FeedPicture()
                        r.look != null && !r.look.solid -> FeedPicture(r.look.key, r.fromPage)
                        else -> FeedPicture(retry = r.retry)
                    }
                    val words = r?.description?.takeIf { a.summary.isEmpty() && it !in repeated && isWorth(it, a) }
                    a.copy(picture = picture, summary = words ?: a.summary)
                },
                status = c.status + looks.mapValues { (site, l) ->
                    val st = c.status[site] ?: FeedSiteStatus()
                    st.copy(template = st.template || site in template, edges = (l.map(FeedPictures::pack) + st.edges).distinct().take(FeedPictures.EDGES_KEPT))
                },
            )
        }
    }

    /**
     * 登録したサイトのアイコンを、まだ持っていないサイトだけ取る（1 サイトに 1 回。取れなかったサイトは [ICON_RETRY_MS] たったら試し直す）。
     * 取れないサイトは、名前だけで出す。
     */
    suspend fun fetchIcons(sites: List<FeedSite>) {
        val status = ready().status
        val todo = sites.filter { s -> status[s.url].let { st -> if (st?.icon != null) !pictures.has(st.icon) || !FeedPictures.isIcon(st.icon) else now() - (st?.iconAt ?: 0) !in 0 until ICON_RETRY_MS } }
        if (todo.isEmpty() || _consent.value != true || !online()) return
        val found = coroutineScope { todo.map { s -> async { lanes.withPermit { s.url to icon(s.home ?: status[s.url]?.home ?: s.url) } } }.awaitAll() }
        update { c -> c.copy(status = c.status + found.map { (url, key) -> url to (c.status[url] ?: FeedSiteStatus()).copy(icon = key, iconAt = now()) }) }
    }

    private suspend fun icon(home: String): String? {
        val page = attempt { net.head(home) }
        val at = page?.first ?: home
        val places = page?.let { (url, html) -> PageHead.icons(html, url) }.orEmpty().take(ICON_TRIES) + listOfNotNull(FeedText.resolve(at, "/apple-touch-icon.png"), FeedText.resolve(at, "/favicon.ico"))
        for (url in places.distinct()) {
            val bytes = attempt { net.get(url, FeedNet.ICON_MAX) { it.body.readBytes() } } ?: continue
            withContext(Dispatchers.Default) { pictures.keepIcon(url, bytes) }?.let { return it }
        }
        return null
    }

    private class Ready(val look: FeedPictures.Look?, val fromPage: Boolean, val description: String?, val retry: Boolean)

    private suspend fun ready(a: FeedArticle, wantsImage: Boolean, fill: Boolean): Ready {
        var retry = false
        var card: PageHead.Card? = null
        // 記事のページへは、画像か説明が足りないときだけつなぐ
        if (fill && (wantsImage && a.feedImage == null || a.summary.isEmpty())) {
            card = attempt { net.head(a.link).let { (at, html) -> PageHead.card(html, at) } }
            if (card == null) retry = true
        }
        var look: FeedPictures.Look? = null
        var fromPage = false
        if (wantsImage) for ((url, page) in listOf(a.feedImage to false, card?.image to true)) {
            if (url == null || look != null) continue
            val bytes = attempt { net.get(url, FeedNet.IMAGE_MAX) { it.body.readBytes() } }
            if (bytes == null) retry = true else { look = withContext(Dispatchers.Default) { pictures.keep(url, bytes) }; fromPage = page }
        }
        return Ready(look, fromPage, card?.description, retry && look == null)
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /** 中身のある説明か（見出しの繰り返し・「A Blog post by …」のような決まり文句は使わない）。 */
    private fun isWorth(text: String, a: FeedArticle): Boolean {
        val key = FeedText.titleKey(text)
        val title = FeedText.titleKey(a.title)
        if (key.isEmpty() || key == title || title.startsWith(key)) return false
        return !(text.length < SHORT_WORDS && FeedText.titleKey(a.siteName).let { it.isNotEmpty() && it in key })
    }

    suspend fun setSaved(article: FeedArticle, saved: Boolean) = update { c ->
        // 7 日を過ぎて片付いた後に「元に戻す」こともあるので、無ければ足す
        val has = c.articles.any { it.id == article.id }
        c.copy(articles = if (has) c.articles.map { if (it.id == article.id) it.copy(saved = saved) else it } else c.articles + article.copy(saved = saved))
    }

    suspend fun markRead(id: String) = update { c -> c.copy(articles = c.articles.map { if (it.id == id && !it.read) it.copy(read = true) else it }) }

    /** 画像の設定が変わった: 調べられなかった記事を試し直す。 */
    suspend fun retryPictures() = update { c -> c.copy(articles = c.articles.map { if (it.picture != null && it.picture.key == null) it.copy(picture = null) else it }) }

    /** サイトの画像の使い方を変えた: そのサイトだけ見分け直す。 */
    suspend fun resetPictures(site: String) = update { c ->
        c.copy(articles = c.articles.map { if (it.site == site) it.copy(picture = null) else it }, status = c.status.mapValues { (k, v) -> if (k == site) v.copy(template = false, edges = emptyList()) else v })
    }

    sealed interface Probe {
        /** 足す前に確かめてもらう（FR-040）。 */
        data class Found(val site: FeedSite, val headlines: List<String>) : Probe
        data object NotFound : Probe
        data object BadAddress : Probe
        data object Offline : Probe
    }

    /** 打った・貼ったアドレスから、フィードを探す。フィードでもページでもよい。 */
    suspend fun probe(input: String): Probe {
        val url = FeedText.typed(input) ?: return Probe.BadAddress
        if (!online()) return Probe.Offline
        asFeed(url)?.let { return it }
        val page = attempt { net.head(url) }
        val listed = page?.let { (at, html) -> PageHead.feeds(html, at) }.orEmpty()
        val base = page?.first ?: url
        val guesses = GUESSES.mapNotNull { FeedText.resolve(base.trimEnd('/') + "/", it) } + GUESSES.mapNotNull { FeedText.resolve(base, "/$it") }
        for (candidate in (listed + guesses.takeIf { listed.isEmpty() }.orEmpty()).distinct().take(MAX_GUESSES)) asFeed(candidate)?.let { return it }
        return Probe.NotFound
    }

    private suspend fun asFeed(url: String): Probe.Found? = attempt {
        net.get(url, FeedNet.FEED_MAX) { r -> FeedParser.parse(r.body, r.url, PROBE_ENTRIES)?.let { r.url to it } }
    }?.let { (at, feed) ->
        val host = at.substringAfter("://").substringBefore('/').removePrefix("www.")
        if (feed.entries.isEmpty() && feed.title.isEmpty()) null
        else Probe.Found(FeedSite(at, feed.title.ifEmpty { host }.take(LauncherSettings.FEED_NAME_MAX), feed.home), feed.entries.take(PROBE_ENTRIES).map { it.title })
    }

    private val connectivity get() = context.getSystemService(ConnectivityManager::class.java)
    private fun online(): Boolean = connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    companion object {
        /** 開いたときに更新する間隔（FR-010）。 */
        const val STALE_MS = 30 * 60_000L
        private const val PARALLEL = 6
        private const val ICON_RETRY_MS = 7 * 86_400_000L
        private const val ICON_TRIES = 3
        private const val PREPARE_MS = 6_000L
        private const val SHORT_WORDS = 80
        private const val PROBE_ENTRIES = 3
        private const val MAX_GUESSES = 6
        private val GUESSES = listOf("feed", "rss.xml", "feed.xml", "atom.xml", "index.xml")
    }
}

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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
 * [fetchIcons]（まだ持っていないサイトのアイコン）・[probe]（サイトを足すとき）だけ。裏では動かない（憲章 V）。どれも、呼んだ側がやめたら
 * つながりごと切り、そこまでに届いたものは残す（FR-010）。記事は手元の 1 つのファイルに持つ。
 */
class FeedRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: LauncherStore,
    netFactory: (() -> Boolean) -> FeedNet = { FeedNet(it) },
    private val now: () -> Long = System::currentTimeMillis,
) : FeedLibrary {
    private val file = KeptFile(File(context.filesDir, FILE), FeedCache.serializer())
    override val pictures = FeedPictures(File(context.cacheDir, "feed"), File(context.filesDir, "feed-saved"))

    /** 許可。読み終わるまでは null（通信しない）。 */
    private val _consent = MutableStateFlow<Boolean?>(null)
    override val consent: StateFlow<Boolean?> = _consent
    private val net = netFactory { _consent.value == true }

    /** 手元の記事。読み終わるまでは null。 */
    private val _cache = MutableStateFlow<FeedCache?>(null)
    override val cache: StateFlow<FeedCache?> = _cache

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private val write = Mutex()
    /** まだファイルに書いていない変化がある。 */
    private var unsaved = false
    private val refreshLock = Mutex()
    private val placing = Mutex()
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
    override suspend fun ready(): FeedCache = _cache.value ?: write.withLock {
        _cache.value ?: withContext(Dispatchers.IO) { mended(file.read() ?: FeedCache()) }.also { _cache.value = it }
    }

    /** 端末が片付けた画像（空きが減った・キャッシュを消した）は、まだ調べていないことにする。次に出すときに取り直す。 */
    private fun mended(c: FeedCache): FeedCache {
        val here = pictures.names()
        return if (c.articles.none { a -> a.picture?.key.let { it != null && it !in here } }) c
        else c.copy(articles = c.articles.map { a -> if (a.picture?.key.let { it != null && it !in here }) a.copy(picture = null) else a })
    }

    /** [save] が false なら画面にだけ出し、次の [update]・[flush] でまとめて書く。 */
    private suspend fun update(save: Boolean = true, transform: (FeedCache) -> FeedCache) {
        ready()
        write.withLock {
            val next = transform(_cache.value!!)
            if (next != _cache.value) { _cache.value = next; unsaved = true }
        }
        if (save) flush()
    }

    /** まだ書いていない変化を書く。書けなければ画面にはそのまま出し、次の機会にまた書く。全部書けていれば true。 */
    private suspend fun flush(): Boolean = withContext(NonCancellable) {
        write.withLock {
            if (unsaved) unsaved = !file.write { _cache.value!! }
            !unsaved
        }
    }

    private var tended = 0L

    /**
     * 片付け: 7 日を過ぎた記事と、外したサイトの記事を捨て、画像の置き場所をそろえる。通信しないので、圏外でも、フィードを
     * 切っていても動く。[always] が false なら 1 日に 1 回だけ（ホームが前に出たとき）。
     */
    override suspend fun tend(always: Boolean) {
        val at = now()
        if (!always && at - tended in 0 until DAY_MS) return
        tended = at
        val urls = store.settings.first().feedSites.mapTo(HashSet()) { it.url }
        ready()
        withContext(Dispatchers.Default) {
            update { c -> mended(c.copy(articles = c.articles.filter { stays(it, urls, at) }, status = c.status.filterKeys { it in urls })) }
        }
        tidy()
    }

    private fun stays(a: FeedArticle, sites: Set<String>, at: Long) = a.saved || a.site in sites && FeedOrder.isFresh(a, at)

    data class Refreshed(val ran: Boolean, val offline: Boolean = false, val failed: Int = 0)

    /** 前の更新から時間がたっているか（FR-010）。 */
    fun isStale(): Boolean = (_cache.value?.refreshedAt ?: 0).let { now() - it !in 0 until STALE_MS }

    /** 登録したサイトの新しい記事を受け取る。[force] でなければ、前の更新から [STALE_MS] たっていないときは何もしない。 */
    override suspend fun refresh(force: Boolean): Refreshed {
        ready()
        if (_consent.value != true) return Refreshed(false)
        return refreshLock.withLock {
            if (!force && !isStale()) return@withLock Refreshed(false)
            val sites = store.settings.first().feedSites
            if (sites.isEmpty()) return@withLock Refreshed(false)
            if (!online()) return@withLock Refreshed(true, offline = true)
            _refreshing.value = true
            try {
                val arrived = java.util.concurrent.ConcurrentHashMap<String, Got>()
                var got = emptyList<Got>()
                try {
                    coroutineScope { sites.forEach { s -> launch { lanes.withPermit { arrived[s.url] = receive(s) } } } }
                } finally {
                    // 途中で閉じても、届いた分は残す
                    got = sites.mapNotNull { arrived[it.url] }
                    if (got.isNotEmpty()) withContext(NonCancellable + Dispatchers.Default) { merge(got, sites) }
                }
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

    private suspend fun merge(got: List<Got>, sites: List<FeedSite>) { update { c -> merged(c, got, sites) }; tidy() }

    private fun merged(c: FeedCache, got: List<Got>, sites: List<FeedSite>): FeedCache {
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
                    summary = e.summary.ifEmpty { had?.summary.orEmpty() }, added = e.summary.isEmpty() && had?.added == true, link = e.link, time = time, feedImage = e.image,
                    saved = had?.saved == true, read = had?.read == true,
                    picture = had?.picture?.takeIf { image == null && !it.retry },
                )
            }
        }.filter { FeedOrder.isFresh(it, at) || it.saved }.distinctBy { it.id }
        val ids = fresh.mapTo(HashSet()) { it.id }
        val urls = sites.mapTo(HashSet()) { it.url }
        val kept = c.articles.filter { it.id !in ids && stays(it, urls, at) }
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
        // 1 つも受け取れなかった・途中で閉じたときは「更新した」ことにしない（次に開いたら試し直す）
        return FeedCache(fresh + kept, status, if (got.size < sites.size || got.all { it is Got.Failed }) c.refreshedAt else at)
    }

    /** 画像の置き場所を、今の記事に合わせる（[FeedPictures.arrange]）。 */
    private suspend fun tidy() = withContext(NonCancellable + Dispatchers.IO) { placing.withLock {
        // 順番が来てから今の記事を見る（古い様子で並べ直すと、保存したばかりの画像を戻してしまう）
        val c = _cache.value ?: return@withLock
        fun keys(of: (FeedArticle) -> Boolean) = c.articles.mapNotNullTo(HashSet()) { a -> a.picture?.key?.takeIf { of(a) } }
        pictures.arrange(used = keys { true }.apply { c.status.values.mapNotNullTo(this) { it.icon } }, saved = keys { it.saved }, now = now())
    } }

    /** 取ってきたもの。[from] は、取りに行ったときの記事。[got] が null は、時間切れ・圏外。 */
    private class Arrived(val from: FeedArticle, val got: Ready?)

    /**
     * 画面に出す記事の画像と説明を用意する（FR-017・018）。取りやめるまで続ける。[wanted] は取りたい順の記事の id で、枠が空くたびに
     * 今の並びの先頭から選ぶので、スクロールすれば見えている所へ移る。画像は届いたものから出す（記事の文字は先に出ている）。
     * 1 つの記事に [PREPARE_MS] までかけ、間に合わなかった記事は文字のカードにする（次の更新で試し直す）。取りやめても、届いた分は残す。
     */
    override suspend fun prepare(wanted: StateFlow<List<String>>, settings: LauncherSettings) {
        ready()
        if (_consent.value != true) return
        val guard = Any()
        val busy = HashMap<String, FeedArticle>()
        val held = LinkedHashMap<String, Arrived>()
        val turn = Mutex()
        val finished = MutableStateFlow(0)
        /** まだ用意していない、取りたい順の記事。[guard] の中で呼ぶ。 */
        fun pending(): Sequence<FeedArticle> {
            val by = _cache.value!!.articles.associateBy { it.id }
            return wanted.value.asSequence().mapNotNull { by[it] }.filter { it.picture == null && it.id !in busy && it.id !in held }
        }
        // 見出しを文字にしただけの画像かは、同じサイトの 3 枚がそろうまで分からない。そろうか、そのサイトの待ちが無くなったら出す
        suspend fun settle(all: Boolean) = withContext(NonCancellable) {
            turn.withLock {
                val sites = _cache.value!!.status
                val out = synchronized(guard) {
                    if (held.isEmpty()) return@withLock
                    val coming = busy.values.mapTo(HashSet()) { it.site }.apply { pending().mapTo(this) { it.site } }
                    held.values.groupBy { it.from.site }.filter { (site, got) ->
                        all || site !in coming || sites[site]?.template == true || got.count { it.got?.look != null } + sites[site]?.edges.orEmpty().size >= FeedPictures.JUDGED_BY
                    }
                }
                if (out.isEmpty()) return@withLock
                put(out)
                synchronized(guard) { out.values.forEach { l -> l.forEach { held -= it.from.id } } }
                val ids = out.values.flatMapTo(HashSet()) { l -> l.map { it.from.id } }
                // 待っている間に保存された記事の画像は、勝手に消えない場所へ
                if (_cache.value!!.articles.any { it.saved && it.id in ids }) tidy()
            }
        }
        try {
            coroutineScope {
                combine(wanted, _cache, finished) { _, _, _ -> }.conflate().collect {
                    while (synchronized(guard) { pending().any() }) {
                        lanes.acquire()
                        // 枠が空くまでに並びが変わっているので、ここで選ぶ
                        val a = synchronized(guard) { pending().firstOrNull()?.also { busy[it.id] = it } }
                        if (a == null) { lanes.release(); break }
                        // 始まる前に取りやめても枠を返すように、すぐ始める
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            try {
                                val wants = _cache.value?.status?.get(a.site)?.template != true
                                val got = if (online()) withTimeoutOrNull(PREPARE_MS) { ready(a, wants, settings.feedFillImages) } else null
                                // 取っている間に画像の場所が変わっていたら捨てる（未取得のままなので、新しいほうを取りに行く）
                                if (_cache.value!!.articles.any { it.id == a.id && it.feedImage == a.feedImage }) synchronized(guard) { held[a.id] = Arrived(a, got) }
                            } finally {
                                synchronized(guard) { busy -= a.id }
                                lanes.release()
                            }
                            settle(all = false)
                            finished.update { it + 1 }
                        }
                    }
                    settle(all = false)
                    if (synchronized(guard) { busy.isEmpty() }) flush()
                }
            }
        } finally {
            settle(all = true)
            flush()
        }
    }

    /**
     * 届いた画像と説明を記事に付ける。取っている間に画像の場所が変わった記事の分は、付けるのにも、サイトの見分けにも使わない
     * （新しいほうを取り直す）。
     */
    private suspend fun put(sites: Map<String, List<Arrived>>) = update(save = false) { c ->
        val now = c.articles.associateBy { it.id }
        val good = sites.mapValues { (site, l) -> l.filter { x -> now[x.from.id]?.let { it.site == site && it.picture == null && it.feedImage == x.from.feedImage } == true } }.filterValues { it.isNotEmpty() }
        val by = good.values.flatten().associateBy { it.from.id }
        val status = c.status + good.mapValues { (site, l) ->
            val st = c.status[site] ?: FeedSiteStatus()
            val looks = l.mapNotNull { it.got?.look }
            // 同じサイトの 2 つ以上の記事にある文は、決まり文句。1 度分かったら、その文の記事が残っていなくても覚えておく
            val said = HashMap<String, HashSet<String>>()
            c.articles.forEach { if (it.site == site && it.summary.isNotEmpty()) said.getOrPut(it.summary) { HashSet() } += it.id }
            l.forEach { x -> x.got?.description?.let { said.getOrPut(it) { HashSet() } += x.from.id } }
            st.copy(
                template = st.template || FeedPictures.isTemplate(looks, st.edges),
                edges = (looks.map(FeedPictures::pack) + st.edges).distinct().take(FeedPictures.EDGES_KEPT),
                stock = (said.filterValues { it.size > 1 }.keys + st.stock).distinct().take(STOCK_KEPT),
            )
        }
        c.copy(
            articles = c.articles.map { a ->
                val st = status[a.site]?.takeIf { a.site in good } ?: return@map a
                val x = by[a.id]
                val picture = if (x != null) pictureOf(x.got, st.template) else if (st.template && a.picture?.key != null) FeedPicture() else a.picture
                val words = x?.got?.description?.takeIf { a.summary.isEmpty() && it !in st.stock && isWorth(it, a) }
                when {
                    words != null -> a.copy(picture = picture, summary = words, added = true)
                    a.added && a.summary in st.stock -> a.copy(picture = picture, summary = "", added = false)
                    else -> a.copy(picture = picture)
                }
            },
            status = status,
        )
    }

    /**
     * 登録したサイトのアイコンを、まだ持っていないサイトだけ取る（1 サイトに 1 回。取れなかったサイトは [ICON_RETRY_MS] たったら試し直す）。
     * 取れないサイトは、名前だけで出す。
     */
    override suspend fun fetchIcons(sites: List<FeedSite>) {
        val status = ready().status
        val todo = sites.filter { s -> status[s.url].let { st -> if (st?.icon != null) !pictures.has(st.icon) || !FeedPictures.isIcon(st.icon) else now() - (st?.iconAt ?: 0) !in 0 until ICON_RETRY_MS } }
        if (todo.isEmpty() || _consent.value != true || !online()) return
        try {
            coroutineScope {
                todo.forEach { s ->
                    launch {
                        val key = lanes.withPermit { icon(s.home ?: status[s.url]?.home ?: s.url) }
                        update(save = false) { c -> c.copy(status = c.status + (s.url to (c.status[s.url] ?: FeedSiteStatus()).copy(icon = key, iconAt = now()))) }
                    }
                }
            }
        } finally {
            flush()
        }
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

    private fun pictureOf(r: Ready?, template: Boolean): FeedPicture = when {
        r == null -> FeedPicture(retry = true)
        template -> FeedPicture()
        r.look != null && !r.look.solid -> FeedPicture(r.look.key, r.fromPage)
        else -> FeedPicture(retry = r.retry)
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

    /** 保存した記事の画像は勝手に消えない場所へ移し、外したらキャッシュの場所へ戻す（FR-018b。マスター指定 2026-12-24）。 */
    override suspend fun setSaved(article: FeedArticle, saved: Boolean) {
        update { c ->
            // 7 日を過ぎて片付いた後に「元に戻す」こともあるので、無ければ足す
            val has = c.articles.any { it.id == article.id }
            c.copy(articles = if (has) c.articles.map { if (it.id == article.id) it.copy(saved = saved) else it } else c.articles + article.copy(saved = saved)).let { if (has) it else mended(it) }
        }
        tidy()
    }

    /** バックアップの保存した記事を、今ある記事に足す（消すことはない）。画像は、次にフィードを開いたときに取り直す。ファイルに書けたかを返す。 */
    suspend fun restoreSaved(articles: List<FeedArticle>): Boolean {
        if (articles.isEmpty()) return true
        val at = now()
        update(save = false) { c ->
            val back = articles.associateBy { it.id }
            val here = c.articles.mapTo(HashSet()) { it.id }
            c.copy(articles = c.articles.map { if (it.id in back) it.copy(saved = true) else it } + articles.filter { it.id !in here }.map { it.copy(saved = true, time = minOf(it.time, at)) })
        }
        return flush().also { tidy() }
    }

    override suspend fun markRead(id: String) = update { c -> c.copy(articles = c.articles.map { if (it.id == id && !it.read) it.copy(read = true) else it }) }

    /** 画像の設定が変わった: 調べられなかった記事を試し直す。 */
    suspend fun retryPictures() = update { c -> c.copy(articles = c.articles.map { if (it.picture != null && it.picture.key == null) it.copy(picture = null) else it }) }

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
        private const val FILE = "feed.json"
        private const val DAY_MS = 86_400_000L

        /** 手元に記事があるか（フィードを使っていない人に、倉庫を作らせない）。 */
        fun hasAny(context: Context): Boolean = File(context.filesDir, FILE).exists()

        /** 開いたときに更新する間隔（FR-010）。 */
        const val STALE_MS = 30 * 60_000L
        private const val PARALLEL = 6
        private const val ICON_RETRY_MS = 7 * 86_400_000L
        private const val ICON_TRIES = 3
        /** 1 つの記事の画像を待つ長さ。文字は先に出ているので、遅い回線でも届くまで待てる長さにする。 */
        private const val PREPARE_MS = 25_000L
        private const val SHORT_WORDS = 80
        private const val PROBE_ENTRIES = 3
        private const val STOCK_KEPT = 20
        private const val MAX_GUESSES = 6
        private val GUESSES = listOf("feed", "rss.xml", "feed.xml", "atom.xml", "index.xml")
    }
}

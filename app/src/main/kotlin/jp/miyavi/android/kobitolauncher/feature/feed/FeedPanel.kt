package jp.miyavi.android.kobitolauncher.feature.feed

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_PAGE
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import jp.miyavi.android.kobitolauncher.core.designsystem.BoundsRef
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_PULL_MAX
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SHIMMER_PER_SECOND
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_PULL_STEP
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_PULL_THRESHOLD
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SINK_DIM
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SINK_MIN
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SINK_RISE
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SINK_SHRINK
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.readable
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperHalo
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperInk
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedOrder
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.exp
import kotlin.math.max

/** フィードから頼む、外へ出る操作。 */
interface FeedActions {
    /** サイト（ブラウザ）で開く。[bounds] から広がる。 */
    fun openLink(url: String, bounds: Rect)
    fun shareLink(title: String, url: String)
    fun openFeedSettings()
    fun openAppDetails()
}

/** 一度に出す件数。一番下まで来たら、この数ずつ足す（10 件に固定。マスター指定 2026-12-23）。 */
private const val PAGE_SIZE = 10

private const val TAB_ALL = "*"
private const val TAB_SAVED = "saved"
private const val KEY_HEAD = "head"
/** 画像を先に取っておく件数（いちばん上に見えている記事から [PAGE_SIZE] 件に、これを足す）。 */
private const val NEAR = 4
/** 少しでも閉じ始めたら止めるもの（翻訳）。 */
private const val FULLY = 0.999f
/** 画像の場所が閉じきるまで。 */
private const val SHUT_MS = 700L
/** 読み終えた記事が元のカードへ戻ってから、一覧から抜けるまで。 */
private const val READ_LEAVES_MS = 180L
/** 一度に広がって戻る記事の数（画面に入る分）。 */
private const val RETURNS_MAX = 8
/** 縮むカードは、この大きさから薄れる。 */
private const val FOLD_FADE = 0.3f
private const val KEY_FOOT = "foot"

/** 一覧に並べる 1 つ。 */
private sealed interface Entry {
    val key: String
    class Day(val label: String, val rank: Int) : Entry { override val key = "day:$label" }
    class Card(val article: FeedArticle, val kind: FeedOrder.Kind, val picture: String?, val waiting: Boolean, val top: Boolean, val bottom: Boolean, val day: String, val rank: Int) : Entry { override val key = article.id }
}

/**
 * オリジナルのフィードの面（specs/002-original-feed）。ぼかした壁紙の上にカードが直接載る（FR-020）。
 * 開き具合・スクロール・引く動きは、どれも描く所（graphicsLayer）で読み、再構成しない。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FeedPanel(
    feed: OriginalFeed,
    settings: LauncherSettings,
    actions: FeedActions,
    updateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    /** お知らせ（2 つ目があれば「元に戻す」）。 */
    notify: (String, (() -> Unit)?) -> Unit,
    /** この左隣にある面（カレンダーをフィードの奥に置いたとき）。無ければ null。 */
    outer: () -> SidePanel? = { null },
    /** 広い画面なら、面 1 つの幅（px）。記事は隣の面で開き、一覧は残る。 */
    pane: Float? = null,
    /** 記事の出どころ。準備の見本では作り物（specs/006-first-run）。 */
    repo: jp.miyavi.android.kobitolauncher.core.feed.FeedLibrary = LocalContext.current.launcherApp.feed,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val haptics = LocalLauncherHaptics.current
    val motion = MaterialTheme.motionScheme
    val removed = rememberAnimationsRemoved()
    val density = LocalDensity.current
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val consent by repo.consent.collectAsStateWithLifecycle()
    val cache by repo.cache.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { repo.ready() }

    var tab by rememberSaveable { mutableStateOf(TAB_ALL) }
    // 保存した記事だけを見る前に見ていたサイト（もう一度押すと戻る）
    var before by rememberSaveable { mutableStateOf(TAB_ALL) }
    val sites = settings.feedSites
    val hasSaved = cache?.articles?.any { it.saved } == true
    val flights = remember { SaveFlights() }
    // 初めての保存では、印が着いてからボタンを出す
    val showsSaved = hasSaved && (flights.incoming.isEmpty() || cache?.articles?.any { it.saved && it.id !in flights.incoming } == true)
    // 見ていたサイトが無くなったら「すべて」へ
    fun known(t: String) = t.takeIf { it == TAB_ALL || sites.any { s -> s.url == it } } ?: TAB_ALL
    LaunchedEffect(sites, hasSaved) { tab = if (tab == TAB_SAVED) (if (hasSaved) tab else known(before)) else known(tab) }
    // 下のピルをなぞっている間（通信と翻訳は、指を離して決まってから）
    var sliding by remember { mutableStateOf(false) }
    // なぞると次々に切り替わるので、サイトごとの並び（記事の id）を先に全部作っておく（切り替えた瞬間に出る）。
    // 画像が 1 枚届いただけでは並びは変わらないので、作り直さない
    val ordered by produceState<Map<String, List<String>>?>(null, sites, settings.feedMutedWords) {
        repo.cache.filterNotNull().distinctUntilChanged { a, b -> FeedOrder.sameOrder(a.articles, b.articles, words = settings.feedMutedWords.isNotEmpty()) }.map { c ->
            val now = System.currentTimeMillis()
            fun ids(of: Set<String>) = FeedOrder.arrange(c.articles, of, settings.feedMutedWords, now).map { it.id }
            buildMap {
                put(TAB_SAVED, c.articles.filter { it.saved }.sortedByDescending { it.time }.map { it.id })
                put(TAB_ALL, ids(sites.mapTo(HashSet()) { it.url }))
                sites.forEach { put(it.url, ids(setOf(it.url))) }
            }
        }.conflate().flowOn(Dispatchers.Default).collect { value = it }
    }
    val articles = remember(cache) { cache?.articles.orEmpty().associateBy { it.id } }
    // 読んだ記事を隠す。今開いている記事は、元のカードへ戻るまで残す
    val hideRead = settings.feedHideRead && tab != TAB_SAVED
    var reading by remember { mutableStateOf<String?>(null) }
    // 縮んで消える・広がって戻る途中の記事は、終わるまで一覧に残す（FeedFold.kt）
    // 別の一覧へは持ち込まない（保存した記事だけの一覧でも縮んでしまう）
    val folds = remember(tab) { FeedFolds(scope) }
    DisposableEffect(folds) { onDispose { folds.clear() } }
    val folding = folds.ids
    val hidesNow = rememberUpdatedState(settings.feedHideRead)
    // 目のボタンで選んだ方。設定に届くまでの少しの間は、こちらが先に変わる
    val wantsHidden = remember(settings.feedHideRead) { mutableStateOf(settings.feedHideRead) }
    val inOrder = ordered?.get(tab)
    val list = remember(inOrder, articles, hideRead, reading, folding) { if (hideRead) inOrder?.filter { it == reading || it in folding || articles[it]?.read != true } else inOrder }
    // 一度に出す件数ずつ増やす（FR-015）。並びが変わっても、見えていた記事は消さない
    var limit by remember(tab) { mutableIntStateOf(PAGE_SIZE) }
    var lastShown by remember(tab) { mutableStateOf<String?>(null) }
    // 上に記事が増えたら、同じ組み直しの中で広げる（1 コマでも一覧から落ちると、見ていた場所を失う）
    val upTo = remember(list, limit) { maxOf(limit, (list?.indexOf(lastShown) ?: -1) + 1) }
    LaunchedEffect(upTo) { if (upTo > limit) limit = upTo }
    val ids = remember(list, upTo) { list?.take(upTo).orEmpty() }
    // 中身（画像・読んだか）は、いつも手元の最新から
    val shown = ids.mapNotNull { articles[it] }
    val onScreen = rememberUpdatedState(shown)
    // 全部読んだ（隠している記事しか無い）。最後の 1 件が縮み始めたら、積み上げを始める（FeedDone.kt）
    val done = hideRead && !inOrder.isNullOrEmpty() && ids.all(folds::leaves) && inOrder.all { it in ids || articles[it]?.read == true }
    val idsNow = rememberUpdatedState(ids)
    val articlesNow = rememberUpdatedState(articles)
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val state = rememberLazyListState()
    // 今いちばん上に見えている記事。スクロールの 1 コマごとに見るのは見えている数枚だけで、記事が替わったときだけ、使う所へ知らせる
    val top by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.firstOrNull { it.key in articlesNow.value }?.key } }
    fun topIndex(): Int = idsNow.value.indexOf(top).coerceAtLeast(0)
    // 開くたびに、7 日を過ぎた記事を片付け、端末が消した画像を見つける
    LaunchedEffect(feed, consent) { if (consent == true) owner.whileOpen(feed) { repo.tend(always = true) } }
    // 画像は、見えている所とその少し先だけを取る（FR-018）。通り過ぎた所は、戻ってきたら取る
    LaunchedEffect(tab, consent, settings.feedFillImages, sliding) {
        if (sliding || consent != true) return@LaunchedEffect
        owner.whileOpen(feed) {
            coroutineScope {
                val wanted = MutableStateFlow(emptyList<String>())
                launch { snapshotFlow { top to idsNow.value }.collect { (_, all) -> wanted.value = topIndex().let { all.subList(it.coerceAtMost(all.size), (it + PAGE_SIZE + NEAR).coerceAtMost(all.size)) } } }
                withContext(Dispatchers.Default) { repo.prepare(wanted, settings) }
            }
        }
    }
    // 画像を待っている場所を流れる光。待っている場所が見えている間だけ動かす
    val light = remember { mutableFloatStateOf(0f) }
    val glowing by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.any { v -> articlesNow.value[v.key]?.let { it.picture == null } == true } } }
    LaunchedEffect(removed) {
        if (removed) return@LaunchedEffect
        snapshotFlow { feed.shown > 0f && glowing }.distinctUntilChanged().collectLatest { seen ->
            if (!seen) return@collectLatest
            var last = androidx.compose.runtime.withFrameNanos { it }
            while (true) androidx.compose.runtime.withFrameNanos { light.floatValue = (light.floatValue + (it - last) / 1e9f * FEED_SHIMMER_PER_SECOND) % 1f; last = it }
        }
    }
    LaunchedEffect(shown.lastOrNull()?.id) { lastShown = shown.lastOrNull()?.id ?: lastShown }
    val more = list != null && list.size > upTo
    // 一度出したカードの形は、画像の結果で変えない。上に新しい記事が入ったら、並びごと決め直す
    val kept = remember(tab, settings.feedLayout) { HashMap<String, FeedOrder.Kind>() }
    // 一番上が抜けただけ（次の記事はもう出ていた）なら、ほかのカードの形は変えない
    if (shown.firstOrNull()?.id.let { it != null && it !in kept }) kept.clear()
    val templates = remember(cache?.status) { cache?.status.orEmpty().filterValues { it.template }.keys }
    val leaving = folding.filterTo(HashSet()) { folds.leaves(it) }
    val entries = remember(shown, settings.feedLayout, settings.feedFillImages, sites, templates, kept, leaving) { entriesOf(context, shown, settings, templates, kept, leaving) }
    val ranks = rememberUpdatedState(remember(entries) { entries.filterIsInstance<Entry.Card>().associate { it.key to it.rank } })
    fun pulled(rank: Int) = if (folds.busy) folds.pull(rank, density) { ranks.value[it] } else 0f
    // 画像が無かった場所が閉じる間は、下のカードをその動きにぴったり付ける（別のばねで追わせると、間が空いて見える）
    val waited = remember(tab) { HashSet<String>() }
    val shut = remember(entries) {
        val cards = entries.filterIsInstance<Entry.Card>()
        cards.any { it.key in waited && !it.waiting && it.picture == null }.also { waited.clear(); cards.filter { it.waiting }.mapTo(waited) { it.key } }
    }
    var shutting by remember { mutableStateOf(false) }
    LaunchedEffect(entries) {
        if (shut) shutting = true
        if (shutting) { kotlinx.coroutines.delay(SHUT_MS); shutting = false }
    }

    // 端末の言語でない記事を、端末の中の AI で訳す。開ききっていて、ホームが前にある間だけ動く（憲章 V）
    val translator = if (settings.feedTranslate) context.launcherApp.translator else null
    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].toLanguageTag()
    val translations by (translator?.words ?: NoWords).collectAsStateWithLifecycle()
    fun wordsOf(a: FeedArticle) = if (translations.isEmpty()) null else translator?.usable(a, language)
    val working by (translator?.working ?: NobodyWorks).collectAsStateWithLifecycle()
    LaunchedEffect(translator) { translator?.load() }
    LaunchedEffect(translator, language, sliding) {
        if (translator == null || sliding) return@LaunchedEffect
        // 見えている所から下へ、その後に上の分
        fun queue(): List<FeedArticle> = topIndex().let { onScreen.value.drop(it) + onScreen.value.take(it) }
        owner.whileOpen(feed, until = FULLY) {
            coroutineScope {
                val watch = launch { translator.watch() }
                // モデルの取得を待っている間に開いていることもある
                translator.state.first { it == jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator.State.Ready }
                // 記事が増える・スクロールするたびに続ける。今は使えなくなったら、次に開いたときに続きから
                snapshotFlow { top to idsNow.value }.conflate().first { !withContext(Dispatchers.Default) { translator.titles(language, ::queue) } }
                watch.cancel()
            }
        }
    }

    LaunchedEffect(tab) { state.scrollToItem(0) }
    // 一番下まで来たら、続きの文字をすぐ出す（画像は待たない。FR-012）
    val atEnd by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.lastOrNull()?.key == KEY_FOOT } }
    LaunchedEffect(atEnd, more, shown.size) {
        if (!atEnd || !more || shown.isEmpty()) return@LaunchedEffect
        // 足した分が並び終わってから確かめる（並ぶ前に見ると、続けて足してしまう）
        androidx.compose.runtime.withFrameNanos { }
        if (atEnd) limit += PAGE_SIZE
    }

    val updateNow = rememberUpdatedState(suspend {
        val r = owner.unlessClosed(feed) { repo.refresh(force = true) }
        when {
            r == null -> Unit
            r.offline -> notify(resources.getString(R.string.feed_offline), null)
            r.failed > 0 -> notify(resources.getString(R.string.feed_some_failed, r.failed), null)
        }
    })
    // 開ききったら、時間がたっていれば更新する（FR-010）。手元の記事はもう出ている（FR-012）
    LaunchedEffect(feed, consent, sites.isEmpty()) {
        if (consent == true) owner.whileOpen(feed) { repo.refresh(force = false) }
    }

    // サイトのアイコンは、開いている間に、持っていないものだけ取る
    LaunchedEffect(feed, consent, sites, cache?.refreshedAt) {
        if (consent == true && sites.isNotEmpty()) owner.whileOpen(feed) { repo.fetchIcons(sites) }
    }

    // 引いて新しい記事が入った・上に積まれた数
    var fresh by remember { mutableStateOf(emptySet<String>()) }
    var known by remember(tab) { mutableStateOf<Set<String>?>(null) }
    var above by remember(tab) { mutableIntStateOf(0) }
    LaunchedEffect(shown) {
        val ids = shown.mapTo(LinkedHashSet()) { it.id }
        val before = known
        if (ids.isEmpty()) return@LaunchedEffect
        known = ids
        if (before == null) return@LaunchedEffect
        val news = shown.takeWhile { it.id !in before && !it.read }.map { it.id }
        if (news.isEmpty()) return@LaunchedEffect
        if (state.firstVisibleItemIndex > 0) above += news.size else { fresh = news.toSet() }
    }
    LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex == 0 }.distinctUntilChanged().filter { it }.collect { above = 0 } }

    var open by remember { mutableStateOf<OpenArticle?>(null) }
    // 広い画面で別の記事を押したとき、前の記事は新しい記事が覆うまで下に残す
    var under by remember { mutableStateOf<OpenArticle?>(null) }
    LaunchedEffect(open == null) { feed.reading = open != null }
    // 読み終えて元のカードへ戻ってから、一覧から抜く
    // 待っている間に目のボタンを押した・一覧を替えたら、新しい様子で決め直す
    LaunchedEffect(open == null, hideRead, folds) {
        val id = reading
        if (open != null || id == null) return@LaunchedEffect
        kotlinx.coroutines.delay(READ_LEAVES_MS)
        // オフにしたばかりなら、設定が変わるまで残す（変わったら、ここからやり直す）
        if (hideRead && !wantsHidden.value) return@LaunchedEffect
        if (hideRead && !removed && id in idsNow.value && !folds.leaves(id)) folds.shut(listOf(id))
        reading = null
    }
    /** 目のボタン。見えている読んだ記事だけを動かし、外のものはそのまま抜く・戻す。 */
    fun showRead(show: Boolean) {
        wantsHidden.value = !show
        val seen = state.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key }
        val order = ordered?.get(tab).orEmpty()
        fun read(id: String) = articlesNow.value[id]?.read == true
        if (!removed && !show) folds.shut(order.filter { it in seen && read(it) }) { snapshotFlow { hidesNow.value }.first { it } }
        if (!removed && show) {
            val from = if (KEY_HEAD in seen) 0 else order.indexOfFirst { it in seen }.coerceAtLeast(0)
            val to = if (KEY_FOOT in seen) order.lastIndex else order.indexOfLast { it in seen }
            // もう出ているもの（読み終えて戻ったばかり）は、そのまま
            folds.open(order.filterIndexed { i, id -> i in from..to && read(id) && (id !in idsNow.value || folds.leaves(id)) }.take(RETURNS_MAX))
        }
        updateSettings { it.copy(feedHideRead = !show) }
    }

    // ステータスバーの印の明暗は、開いている記事の写真に合わせる
    val colors = MaterialTheme.colorScheme
    val openBack = open?.takeIf { !it.closing }?.let { o -> o.picture?.let(repo.pictures::peek)?.let { Color(it.top) } ?: colors.surfaceContainer }
    LaunchedEffect(openBack) { feed.statusBack = openBack }
    // 面が閉じたら、開いていた記事も片付ける
    LaunchedEffect(feed) { snapshotFlow { feed.open.value <= 0f }.distinctUntilChanged().filter { it }.collect { open = null } }

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bar = statusTop + Dimens.feedBar
    val pull = remember { FeedPull() }
    val connection = remember {
        FeedScroll(pull, with(density) { FEED_PULL_THRESHOLD.toPx() }, with(density) { FEED_PULL_STEP.toPx() }, with(density) { FEED_PULL_MAX.toPx() }, haptics, scope, { removed }, motion.defaultSpatialSpec()) {
            pull.busy = true
            try {
                updateNow.value()
                haptics.drop()
            } finally {
                pull.busy = false
                if (removed) pull.shown.snapTo(0f) else pull.shown.animateTo(0f, motion.defaultSpatialSpec())
            }
        }
    }

    /** 保存が決まったカードの隣ほど、離れる向きへ大きくよける。 */
    fun nudgeOf(id: String): Float {
        val hit = flights.nudged ?: return 0f
        if (hit == id) return 0f
        val seen = state.layoutInfo.visibleItemsInfo
        val a = seen.firstOrNull { it.key == hit } ?: return 0f
        val b = seen.firstOrNull { it.key == id } ?: return 0f
        return when (b.index - a.index) { 1 -> 1f; -1 -> -1f; 2 -> 0.4f; -2 -> -0.4f; else -> 0f }
    }
    fun save(a: FeedArticle, on: Boolean) { scope.launch { repo.setSaved(a, on) } }
    fun openArticle(card: Entry.Card, from: BoundsRef) {
        val id = card.article.id
        if (folds.leaves(id)) return
        // 前に読んだ記事が抜けるのを待っていたら、先に抜き始める
        reading?.let { if (it != id && hideRead && !removed && it in ids) folds.shut(listOf(it)) }
        reading = id
        scope.launch { repo.markRead(card.article.id) }
        under = open?.takeIf { pane != null && !it.closing }
        open = OpenArticle(card.article, card.kind, card.picture, card.waiting, from.value, from.laidWidth) { if (state.layoutInfo.visibleItemsInfo.any { it.key == id }) from.value else Rect.Zero }
    }
    val plain = LocalGlass.current.plain
    val ground = feedGround()
    val paneTitle = stringResource(R.string.feed_panel_cd)
    val closeLabel = stringResource(R.string.feed_close_cd)
    val refreshLabel = stringResource(R.string.feed_refresh_cd)
    val icons = remember(cache?.status) { cache?.status.orEmpty().mapNotNull { (url, st) -> st.icon?.let { url to it } }.toMap() }
    // 切り替えると、選んだ向きから入ってくる
    val order = remember(sites) { listOf(TAB_ALL) + sites.map { it.url } }
    val turns = remember { arrayOf<Pair<String, Float>?>(null) }
    val turn = remember(tab) { Animatable(if (turns[0] == null || removed) 1f else 0f) }
    val way = remember(tab) { (if (order.indexOf(tab) >= order.indexOf(turns[0]?.first)) 1f else -1f).also { turns[0] = tab to it } }
    LaunchedEffect(turn) { turn.animateTo(1f, motion.defaultEffectsSpec()) }
    val moving = remember(state, feed, pull, turn) { { state.layoutInfo; pull.shown.value; turn.value; feed.stage.feedShift(0f); Unit } }
    FeedGlass(feed) { CompositionLocalProvider(jp.miyavi.android.kobitolauncher.core.feed.LocalFeedPhotos provides repo.pictures, LocalFeedIcons provides icons, LocalFeedMoving provides moving, LocalFeedLight provides { light.floatValue }, LocalFeedTranslating provides (translator != null), LocalFeedWorking provides working) { Box(
        Modifier
            .fillMaxSize()
            // 面そのものは動かさず、中の物が自分の高さの波に乗って入る（案 H。FeedWave.kt）。閉じている間だけ、指を取らないように左の外に置く
            .absoluteOffset { IntOffset(if (feed.progress > 0f) 0 else (-feed.stage.width * side).roundToInt(), 0) }
            .drawWithContent { if (feed.progress > 0f) drawContent() }
            // 背景はぼかした壁紙（アプリ一覧と同じ）。透過効果を切っていればベタ塗り（マスター指定 2026-12-23）
            // 形が開く・弾む縁では、面をその形に切り抜く（FeedStage.kt）
            .then(feed.stage.mask(LocalCardBackdrop.current, plain, colors.surfaceContainer, colors.scrim, colors.primary, side))
            // 段ごとの入れ替わりでは、面が動かないので引き出した割合で濃くする
            .then(if (plain) Modifier.drawBehind { feed.stage.sheet(this, ground, side, under = (outer()?.progress ?: 0f) > 0f) } else Modifier)
            .semantics {
                this.paneTitle = paneTitle
                customActions = listOf(CustomAccessibilityAction(closeLabel) { feed.close(!removed) }, CustomAccessibilityAction(refreshLabel) { scope.launch { updateNow.value() }; true })
            }
            // 左へ払えば、どこからでも閉じる（FR-034）。カードが取らなかった横の動きだけが、ここへ来る
            .pointerInput(feed, side) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (open != null) return@awaitEachGesture
                    var x = 0f
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over -> change.consume(); x = over } ?: return@awaitEachGesture
                    // 右へ引いたら、この左隣の面（カレンダー）を引き出す。無ければ何もしないが、動きは取る
                    // （取らないと、カードが「押した」「長押しした」とみなし、払っただけで記事が開いた・保存された）
                    val next = outer()
                    if (x * side > 0f) {
                        if (next != null) pullPanel(next, first.id, x, down.position.y, side) else horizontalDrag(first.id) { it.consume() }
                        return@awaitEachGesture
                    }
                    // 広い画面で奥の面が出ていれば、先にそちらが戻る
                    if (pane != null && next != null && next.progress > 0f) { pullPanel(next, first.id, x, down.position.y, side); return@awaitEachGesture }
                    val tracker = VelocityTracker()
                    feed.grabAt(down.position.y)
                    feed.startScroll()
                    feed.scrollTo(x * side / size.width)
                    horizontalDrag(first.id) { change ->
                        tracker.addPointerInputChange(change)
                        x += change.position.x - change.previousPosition.x
                        change.consume()
                        feed.trace(change.position.y)
                        feed.scrollTo(x * side / size.width)
                    }
                    // 止めてから離したら、払ったことにしない（離した時刻を見せると、止まっていた分を忘れる）
                    currentEvent.changes.firstOrNull { it.id == first.id }?.let(tracker::addPointerInputChange)
                    feed.endScroll(tracker.calculateVelocity().x * side / size.width)
                }
            },
    ) {
        when {
            consent != true || cache == null -> Unit
            sites.isEmpty() && !hasSaved -> FeedPicker(bar, Modifier.ridesIn(feed, side)) { picked -> updateSettings { s -> s.copy(feedSites = (s.feedSites + picked).distinctBy { it.url }) }; scope.launch { owner.unlessClosed(feed) { repo.refresh(force = true) } } }
            else -> Box(Modifier.fillMaxSize().nestedScroll(connection)) {
                LazyColumn(
                    state = state,
                    // メニューとお知らせのガラスが透かす元
                    modifier = Modifier.fillMaxSize().glassSource(feed.haze, HAZE_KEY_PAGE, 1f).graphicsLayer {
                        translationY = pull.shown.value
                        translationX = way * side * (1f - turn.value) * 18.dp.toPx()
                        alpha = 0.35f + 0.65f * turn.value
                    },
                    contentPadding = PaddingValues(top = bar, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Spacing.xl + if (sites.size > 1) FEED_PILL_ROOM else 0.dp),
                    overscrollEffect = null,
                ) {
                    item(key = KEY_HEAD) {
                        // 日付の下を空ける（サイトの切り替えは下のピル。FeedSources.kt）
                        androidx.compose.foundation.layout.Spacer(Modifier.height(Spacing.xl + Spacing.s))
                    }
                    items(entries, key = { it.key }, contentType = { if (it is Entry.Card) it.kind else 0 }) { e ->
                        // サイトを切り替えたときは、前の記事と重ねずに入れ替える
                        val place = if (sliding) Modifier else Modifier.animateItem(motion.defaultEffectsSpec(), if (shut || shutting || folds.busy) null else motion.defaultSpatialSpec(), null)
                        when (e) {
                            is Entry.Day -> FeedDay(e.label, state, e.key, place.ridesIn(feed, side).graphicsLayer { translationY = pulled(e.rank) })
                            is Entry.Card -> {
                            val fold = folds.of(e.key)
                            val below = animateDpAsState(if (e.bottom) Spacing.m else 3.dp, motion.defaultSpatialSpec(), label = "feedBelow")
                            FeedCard(
                                article = e.article.translated(wordsOf(e.article)), kind = e.kind, picture = e.picture, waiting = e.waiting,
                                sink = Modifier.feedSink(state, e, feed, pull, fresh, { fresh = fresh - e.key }, removed, side, with(density) { bar.toPx() }, fold, chosen = pane != null && open?.let { it.article.id == e.key && !it.closing } == true),
                                onOpen = { openArticle(e, it) },
                                onSave = { save(e.article, !e.article.saved) }, flights = flights,
                                extraActions = listOf(stringResource(R.string.feed_share) to { actions.shareLink(e.article.title, e.article.link) }, stringResource(R.string.feed_open_site) to { actions.openLink(e.article.link, Rect.Zero) }),
                                modifier = place.foldable(fold, below).padding(horizontal = Dimens.feedSide)
                                    // 一覧と本文が並ぶときは、読んでいる記事を縁で示す
                                    .then(if (pane != null && open?.let { it.article.id == e.key && !it.closing } == true) Modifier.border(3.dp, colors.primary, androidx.compose.foundation.shape.RoundedCornerShape(FEED_CORNER)) else Modifier)
                                    // 開いた記事は、開いた面がそのカード自身なので、元の場所には出さない
                                    .graphicsLayer {
                                        val s = fold?.scale ?: 1f
                                        alpha = if (open?.article?.id == e.key && pane == null) 0f else (s / FOLD_FADE).coerceIn(0f, 1f)
                                        scaleX = s; scaleY = s
                                        translationY = flights.nudge.value * nudgeOf(e.key) * Spacing.s.toPx() + pulled(e.rank)
                                    },
                            )
                            }
                        }
                    }
                    item(key = KEY_FOOT) {
                        if (!done) FeedFoot(loading = more || list == null || shown.isEmpty() && pull.busy, empty = shown.isEmpty(), saved = tab == TAB_SAVED, modifier = Modifier.ridesIn(feed, side).graphicsLayer { translationY = pulled(Int.MAX_VALUE) }.fillMaxWidth().padding(vertical = Spacing.xl))
                    }
                }
                key(tab) {
                    AnimatedVisibility(
                        done, Modifier.ridesIn(feed, side).graphicsLayer { translationY = pull.shown.value },
                        enter = fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec(), 0.8f) + fadeOut(motion.fastEffectsSpec()), label = "feedDone",
                    ) {
                        // 目のボタンでまとめて隠したときは、動かさずに出す
                        val celebrate = remember { !removed && ids.size == 1 }
                        FeedDone(celebrate, with(density) { (bar + Spacing.xl + Spacing.s + 60.dp).toPx() }, Modifier.fillMaxSize().padding(top = bar, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + FEED_PILL_ROOM))
                    }
                }
                val tone = rememberCardTone(entries, state, bar)
                LaunchedEffect(tone) { feed.cardTone = tone }
                SaveFlightLayer(flights, scope)
                PullMark(pull, bar, with(density) { FEED_PULL_THRESHOLD.toPx() }, Modifier.ridesIn(feed, side))
                FeedHeader(entries, state, pull, statusTop, feed, saved = (tab == TAB_SAVED).takeIf { showsSaved }, flights = flights, onSaved = { on -> haptics.toggle(on); if (on) { before = tab; tab = TAB_SAVED } else tab = known(before) },
                    hideRead = settings.feedHideRead, onHideRead = { on -> haptics.toggle(on); showRead(!on) }, actions::openFeedSettings, Modifier.ridesIn(feed, side))
                if (sites.size > 1) {
                    val all = stringResource(R.string.feed_tab_all)
                    val sources = remember(sites, icons, all) { listOf(FeedSource(all, null, R.drawable.ic_huge_layers)) + sites.map { FeedSource(it.name, icons[it.url], R.drawable.ic_huge_news) } }
                    FeedGlass(feed, tone) {
                        FeedSourcePill(
                            sources, order.indexOf(tab), state.isScrollInProgress, onSelect = { i -> order.getOrNull(i)?.let { tab = it } }, onTouch = { sliding = it },
                            Modifier.align(Alignment.BottomCenter).ridesIn(feed, side).navigationBarsPadding().padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.m),
                        )
                    }
                }
                // 上に積まれた新しい記事
                AnimatedVisibility(
                    above > 0, Modifier.align(Alignment.TopCenter).ridesIn(feed, side).padding(top = bar + Spacing.s),
                    enter = slideInVertically(motion.defaultSpatialSpec()) { -it * 2 } + scaleIn(motion.defaultSpatialSpec(), 0.6f) + fadeIn(motion.defaultEffectsSpec()),
                    exit = slideOutVertically(motion.defaultSpatialSpec()) { -it * 2 } + scaleOut(motion.fastSpatialSpec(), 0.6f) + fadeOut(motion.fastEffectsSpec()),
                    label = "feedNews",
                ) {
                    Button(onClick = { above = 0; scope.launch { if (removed) state.scrollToItem(0) else state.animateScrollToItem(0) } }) { Text(stringResource(R.string.feed_new_count, above)) }
                }
            }
        }

        // 記事は 1 枚の面なので、開いたままホームボタンで閉じるときは丸ごと動く
        listOfNotNull(under, open).forEach { o -> androidx.compose.runtime.key(o) { Box(
            if (pane == null) Modifier.fillMaxSize().ridesIn(feed, side)
            // 広い画面では、一覧の隣の面に浮かべる（一覧が右にあるときは左）
            else Modifier.fillMaxSize().absoluteOffset { IntOffset((if ((outer()?.progress ?: 0f) > 0.5f) -pane * side else pane * side).roundToInt(), 0) }
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).navigationBarsPadding().padding(horizontal = Dimens.feedSide).padding(bottom = Spacing.s),
        ) {
            // 開いた後に届いた画像と説明を、開いたまま入れる
            LaunchedEffect(o, entries) {
                val now = entries.firstOrNull { it.key == o.article.id } as? Entry.Card ?: return@LaunchedEffect
                o.picture = now.picture; o.waiting = now.waiting
                if (o.article.summary != now.article.summary) o.article = o.article.copy(summary = now.article.summary)
            }
            val words = wordsOf(o.article)
            var body by remember(o) { mutableStateOf<String?>(null) }
            var original by remember(o) { mutableStateOf(false) }
            LaunchedEffect(o, translator, language, o.article.summary) {
                if (translator == null) return@LaunchedEffect
                translator.load()
                translator.usable(o.article, language)?.body?.let { body = it; return@LaunchedEffect }
                owner.whileOpen(feed, until = FULLY) { translator.body(o.article, language) { body = it } }
            }
            val has = words?.title != null || body != null
            FeedReader(
                o,
                article = if (original) o.article else o.article.translated(words).let { a -> body?.let { a.copy(summary = it) } ?: a },
                translated = if (has) !original else null,
                onTranslated = { original = !it },
                saved = cache?.articles?.firstOrNull { it.id == o.article.id }?.saved == true,
                onSite = { actions.openLink(o.article.link, it) },
                onShare = { actions.shareLink(o.article.title, o.article.link) },
                onSave = { save(o.article, cache?.articles?.firstOrNull { it.id == o.article.id }?.saved != true) },
                onClosed = { if (open === o) { open = null; under = null } },
                floating = pane != null,
                onOpened = { if (open === o) under = null },
            )
        } } }
    } } }
}

private val NobodyWorks = kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())
private val NoWords = kotlinx.coroutines.flow.MutableStateFlow(emptyMap<String, jp.miyavi.android.kobitolauncher.core.feed.FeedTranslation>())

/** 記事の並びを、日の区切りとカードにする。 */
private fun entriesOf(context: Context, shown: List<FeedArticle>, settings: LauncherSettings, templates: Set<String>, kept: HashMap<String, FeedOrder.Kind>, leaving: Set<String>): List<Entry> {
    // 画像が届くはずの記事（画像の場所を取って待つ）
    fun waits(a: FeedArticle) = a.picture == null && a.site !in templates && (a.feedImage != null || settings.feedFillImages)
    fun picture(a: FeedArticle) = a.picture?.takeIf { it.key != null && (settings.feedFillImages || !it.fromPage) }?.key
    val days = shown.map { FeedOrder.day(it.time) }
    val kinds = if (settings.feedLayout == FeedLayout.List) shown.map { FeedOrder.Kind.Row } else FeedOrder.kinds(shown.mapIndexed { i, a -> (picture(a) != null || waits(a)) to days[i] }, shown.map { kept[it.id] })
    shown.forEachIndexed { i, a -> kept[a.id] = kinds[i] }
    val today = FeedOrder.day(System.currentTimeMillis())
    return buildList {
        shown.forEachIndexed { i, a ->
            val label = when (days[i]) {
                today -> context.getString(R.string.feed_today)
                today.minusDays(1) -> context.getString(R.string.feed_yesterday)
                else -> DateUtils.formatDateTime(context, a.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
            }
            if (days[i] != today && (i == 0 || days[i - 1] != days[i])) add(Entry.Day(label, i))
            // 続く小さい行だけを 1 つのまとまりに見せる（外の角は大きく、中の角は小さく）。大きいカードと色の面は離して見せ場にする
            // （つなげるとマガジンらしさが薄れた。マスター指摘 2026-12-23）
            fun joined(j: Int) = j in shown.indices && days[j] == days[i] && kinds[j] == FeedOrder.Kind.Row && kinds[i] == FeedOrder.Kind.Row
            // 消えていく記事は飛ばして、その向こうの記事とつなぐ
            fun next(step: Int): Int { var j = i + step; if (a.id !in leaving) while (j in shown.indices && shown[j].id in leaving) j += step; return j }
            add(Entry.Card(a, kinds[i], picture(a), waits(a), top = !joined(next(-1)), bottom = !joined(next(1)), day = label, rank = i))
        }
    }
}

/** 一番上の項目（タブ）が、どれだけ上へ流れたか（px）。見えていなければ、とても大きい値。 */
private fun LazyListState.headShift(): Float = layoutInfo.visibleItemsInfo.firstOrNull()?.takeIf { it.key == KEY_HEAD }?.let { -it.offset.toFloat() } ?: if (layoutInfo.totalItemsCount == 0) 0f else 100_000f

/**
 * 上へ来たカードが、見出しの下で止まって奥へ沈む（FR-037）。沈む量はスクロールの位置だけで決まる。
 * 重なる側のカードは、前のカードが沈むほど上の角が丸く育ち、影が落ちる。引き出すとき・下へ引くときの間の開きもここで付ける。
 */
@Composable
private fun Modifier.feedSink(list: LazyListState, card: Entry.Card, feed: OriginalFeed, pull: FeedPull, fresh: Set<String>, onArrived: () -> Unit, removed: Boolean, side: Float, bar: Float, fold: FeedFolds.Fold?, chosen: Boolean = false): Modifier {
    val scrim = MaterialTheme.colorScheme.scrim
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val isFresh = card.key in fresh
    // 新しい記事は、小さい所から弾んで入る
    val pop = remember(card.key) { Animatable(if (isFresh && !removed) 0.6f else 1f) }
    LaunchedEffect(isFresh) { if (isFresh) { pop.animateTo(1f, spec); onArrived() } }
    var depth by remember { mutableFloatStateOf(0f) }
    // つながりが変わったら、角もばねで変わる
    val topEnd by animateFloatAsState(if (card.top) 1f else 0f, spec, label = "feedTopCorner")
    val round by animateFloatAsState(if (chosen) 1f else 0f, spec, label = "feedChosen")
    val bottomEnd by animateFloatAsState(if (card.bottom) 1f else 0f, spec, label = "feedBottomCorner")
    return this
        .graphicsLayer {
            val items = list.layoutInfo.visibleItemsInfo
            val i = items.indexOfFirst { it.key == card.key }
            val y = if (i < 0) 0f else items[i].offset.toFloat()
            val h = size.height
            val d = (-y / max(FEED_SINK_MIN.toPx(), h)).coerceIn(0f, 1f)
            depth = d
            val prev = if (i > 0) items[i - 1].takeIf { it.key != KEY_HEAD } else null
            // 前のカードが、どれだけ沈んだか
            val cover = if (prev == null) 0f else (-prev.offset / max(1f, prev.size * 0.6f)).coerceIn(0f, 1f)
            val outer = FEED_CORNER.toPx(); val inner = FEED_CORNER_INNER.toPx()
            val sunk = (d * 3f).coerceAtMost(1f)
            // 縮むほど、角が丸く育つ
            val small = maxOf(round, ((1f - (fold?.scale ?: 1f)) / 0.45f).coerceIn(0f, 1f))
            val topCorner = lerp(lerp(inner, outer, topEnd).coerceAtLeast(0f), outer, maxOf(cover, sunk, small))
            val bottomCorner = lerp(lerp(inner, outer, bottomEnd).coerceAtLeast(0f), outer, max(sunk, small))
            // 次のカードより下は切る（背の高いカードの裾が、下から覗かない）
            val next = if (d > 0f) items.getOrNull(i + 1)?.offset?.toFloat()?.coerceAtLeast(0f) else null
            val cut = if (next == null) h else (next + 40.dp.toPx()).coerceIn(1f, h)
            shape = CardShape(topCorner, bottomCorner, cut)
            clip = true
            shadowElevation = if (d < 1f) cover * 14.dp.toPx() else 0f
            transformOrigin = TransformOrigin(0.5f, if (d > 0f) 0f else 0.5f)
            val s = (1f - FEED_SINK_SHRINK * d) * pop.value
            scaleX = s; scaleY = s
            alpha = (1f - (d - 0.5f).coerceAtLeast(0f) * 2f) * ((pop.value - 0.6f) * 5f).coerceIn(0f, 1f)
            // 下へ引くと、間が少しずつ開く
            val spread = (pull.shown.value / 160.dp.toPx()).coerceIn(0f, 1f) * (y / 800.dp.toPx()).coerceIn(0f, 1f) * 46.dp.toPx()
            translationY = (if (y < 0f) -y - d * FEED_SINK_RISE.toPx() else 0f) + spread
            // 引き出す・閉じる途中は、選んだ演出で入る（FR-031）
            feed.stage.moveCard(this, i.coerceAtLeast(1) - 1, bar + max(0f, y) + h / 2f, Dimens.feedSide.toPx(), side)
        }
        .drawWithContent {
            drawContent()
            if (depth > 0f) drawRect(scrim, alpha = depth * FEED_SINK_DIM)
        }
}

/** 上と下で角の丸みが違い、[height] で切るカードの形。 */
private class CardShape(private val top: Float, private val bottom: Float, private val height: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = CornerRadius(top.coerceAtMost(height / 2)); val b = CornerRadius(bottom.coerceAtMost(height / 2))
        return Outline.Rounded(RoundRect(0f, 0f, size.width, height, t, t, b, b))
    }
}

/** 日の区切り。上へ来たら薄れて、大きな見出しに引き継ぐ（FR-023）。 */
@Composable
private fun FeedDay(label: String, list: LazyListState, key: String, modifier: Modifier) {
    val band = rememberGlassBand()
    val ink = wallpaperInk(band)
    Text(
        label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, shadow = if (LocalGlass.current.plain) null else wallpaperHalo(ink)), color = ink,
        modifier = modifier.padding(start = Spacing.xl, top = Spacing.m, bottom = Spacing.s).glassBand(band).semantics { heading() }.graphicsLayer {
            val y = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset ?: 0
            alpha = ((y + 6.dp.toPx()) / 26.dp.toPx()).coerceIn(0f, 1f)
        },
    )
}

/**
 * 上の大きな見出し。スクロールすると小さくなって残り、日の区切りを越えたら入れ替わる。
 * [saved] は、保存した記事だけに絞っているか（保存が 1 つも無ければ null で、ボタンを出さない）。
 */
@Composable
private fun FeedHeader(entries: List<Entry>, list: LazyListState, pull: FeedPull, statusTop: androidx.compose.ui.unit.Dp, feed: OriginalFeed, saved: Boolean?, flights: SaveFlights, onSaved: (Boolean) -> Unit, hideRead: Boolean, onHideRead: (Boolean) -> Unit, onSettings: () -> Unit, modifier: Modifier) {
    val haptics = LocalLauncherHaptics.current
    val motion = MaterialTheme.motionScheme
    val days = rememberUpdatedState(remember(entries) { entries.filterIsInstance<Entry.Card>().associate { it.key to it.day } })
    val fallback = stringResource(R.string.feed_today)
    val label by remember { derivedStateOf {
        val items = list.layoutInfo.visibleItemsInfo
        // 半分より沈んだカードは数えない
        items.firstOrNull { days.value[it.key] != null && it.offset + it.size * 0.5f > 0f }?.let { days.value[it.key] } ?: entries.firstNotNullOfOrNull { (it as? Entry.Card)?.day } ?: fallback
    } }
    LaunchedEffect(Unit) {
        var last: String? = null
        snapshotFlow { label }.collect { if (last != null && last != it && list.isScrollInProgress && feed.progress >= 1f) haptics.detent(); last = it }
    }
    val band = rememberGlassBand()
    val ink = wallpaperInk(band)
    val halo = if (LocalGlass.current.plain) null else wallpaperHalo(ink)
    val context = LocalContext.current
    val date = remember(label) { DateUtils.formatDateTime(context, System.currentTimeMillis(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_WEEKDAY) }
    Box(modifier.fillMaxWidth().padding(top = statusTop).glassBand(band)) {
        Column(Modifier.padding(start = Spacing.xl, top = Spacing.xs, end = Spacing.l + (Dimens.minTouchTarget + Spacing.xs) * if (saved != null) 3 else 2)) {
            AnimatedContent(
                label,
                Modifier.graphicsLayer {
                    val u = (list.headShift() / 70.dp.toPx()).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    val s = 1f - 0.45f * u
                    scaleX = s; scaleY = s
                    translationY = pull.shown.value * 0.28f - u * 2.dp.toPx()
                },
                transitionSpec = {
                    (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.defaultEffectsSpec())) togetherWith (slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + fadeOut(motion.fastEffectsSpec()))
                },
                label = "feedDay",
            ) { Text(it, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, shadow = halo), color = ink, maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.titleLarge.fontSize, maxFontSize = MaterialTheme.typography.displaySmall.fontSize), modifier = Modifier.semantics { heading() }) }
            Text(date, style = MaterialTheme.typography.bodyMedium.copy(shadow = halo), color = ink, modifier = Modifier.graphicsLayer {
                alpha = (1f - list.headShift() / 32.dp.toPx()).coerceIn(0f, 1f)
                translationY = pull.shown.value * 0.28f
            })
        }
        val spec = onBackdrop()
        val gearBand = rememberGlassBand()
        val density = LocalDensity.current
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Row(Modifier.align(Alignment.TopEnd).padding(end = Spacing.l), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        // 保存した記事だけを見ている間は効かないので、薄くして触れない
        FeedToggle(hideRead, if (hideRead) R.drawable.ic_huge_view_off else R.drawable.ic_huge_view, stringResource(R.string.feed_hide_read), enabled = saved != true, onHideRead)
        AnimatedVisibility(
            saved != null, enter = scaleIn(motion.defaultSpatialSpec(), 0.4f) + fadeIn(motion.defaultEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec(), 0.4f) + fadeOut(motion.fastEffectsSpec()), label = "feedSavedButton",
        ) { Box(Modifier.graphicsLayer { val s = 1f + 0.9f * flights.bump.value; scaleX = s; scaleY = s; rotationZ = flights.bump.value * 60f }) { FeedToggle(saved == true, R.drawable.ic_huge_bookmark, stringResource(R.string.feed_tab_saved), enabled = true, onSaved) } }
        Box(
            Modifier.size(Dimens.minTouchTarget).onGloballyPositioned { c ->
                // 保存ボタンは、設定の隣（読む向きの手前）に出る
                val step = c.size.width + with(density) { Spacing.xs.toPx() }
                flights.target = c.boundsInRoot().center - Offset(if (rtl) -step else step, 0f)
            }.glassPanel(spec, CircleShape, gearBand).clip(CircleShape).clickable(role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) { GlassInk(spec, gearBand) { Icon(painterResource(R.drawable.ic_huge_settings), contentDescription = stringResource(R.string.feed_settings_cd), modifier = Modifier.size(22.dp)) } }
        }
    }
}

/**
 * 見出しの右の切り替えボタン: 読んだ記事を隠す（目。マスター指定 2026-12-25）・保存した記事だけに絞る（カードの保存の印と同じ絵。マスター指定 2026-12-24）。
 * オンの間はテーマの強い色の角丸の四角になる（色だけでなく形でも分かる。M3 Expressive のトグルと同じ）。
 */
@Composable
private fun FeedToggle(on: Boolean, image: Int, label: String, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val corner by animateDpAsState(if (on || pressed) SAVED_ON_CORNER else Dimens.minTouchTarget / 2, MaterialTheme.motionScheme.fastSpatialSpec(), label = "feedToggleCorner")
    val shown by animateFloatAsState(if (enabled) 1f else DISABLED, MaterialTheme.motionScheme.fastEffectsSpec(), label = "feedToggleShown")
    val shape = RoundedCornerShape(corner.coerceIn(0.dp, Dimens.minTouchTarget / 2))
    val spec = onBackdrop()
    val band = rememberGlassBand()
    val icon = @Composable { tint: Color -> Icon(painterResource(image), contentDescription = label, tint = tint, modifier = Modifier.size(22.dp)) }
    Box(
        Modifier.size(Dimens.minTouchTarget).graphicsLayer { alpha = shown }
            .then(if (on) Modifier.background(colors.primary, shape).glassBand(band) else Modifier.glassPanel(spec, shape, band))
            .clip(shape)
            .toggleable(on, touch, LocalIndication.current, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        contentAlignment = Alignment.Center,
    ) { if (on) icon(colors.onPrimary) else GlassInk(spec, band) { icon(androidx.compose.material3.LocalContentColor.current) } }
}

private val SAVED_ON_CORNER = 14.dp
private const val DISABLED = 0.38f

/** 保存と設定のボタンのガラス。壁紙だけを映す。 */
@Composable
internal fun onBackdrop() = menuSpec().copy(source = GlassSource.WallpaperOnly).readable(0f, HEADER_BAND).let { if (LocalGlass.current.plain) it.copy(tint = feedButtonFace()) else it }

/** 見出しとボタンが通る高さ（画面の割合）。 */
private const val HEADER_BAND = 0.25f

/** その高さに今ある物の色: 記事の写真・カードの面・背景。描く所ではなく、明暗が替わったときだけ組み直す。 */
@Composable
private fun rememberCardTone(entries: List<Entry>, list: LazyListState, bar: androidx.compose.ui.unit.Dp): WallpaperTone {
    val colors = MaterialTheme.colorScheme
    val pictures = jp.miyavi.android.kobitolauncher.core.feed.LocalFeedPhotos.current ?: LocalContext.current.launcherApp.feed.pictures
    val barPx = with(LocalDensity.current) { bar.toPx() }
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val height = window.height.toFloat()
    val photo = with(LocalDensity.current) { (window.width - Dimens.feedSide.toPx() * 2) / FEED_HERO_RATIO }
    val behind = LocalWallpaperTone.current
    val ground = feedGround()
    val faces = FeedOrder.Kind.entries.associateWith { feedGlass(it) ?: feedColors(it).first }
    val cards = remember(entries) { entries.filterIsInstance<Entry.Card>().associateBy { it.key } }
    return remember(cards, colors, barPx, height, behind, faces, ground) {
        WallpaperTone { top, bottom ->
            val y = (top + bottom) / 2f * height - barPx
            // 重なっているときは、後のカードが上
            val item = list.layoutInfo.visibleItemsInfo.lastOrNull { cards[it.key] != null && y >= it.offset && y < it.offset + it.size }
            val card = item?.let { cards[it.key] }
            when {
                card == null -> behind?.at(top, bottom) ?: ground
                card.kind == FeedOrder.Kind.Hero && (card.picture != null || card.waiting) && y - item.offset < photo -> card.picture?.let(pictures::peek)?.let { Color(it.mean) } ?: colors.surfaceContainerHigh
                else -> faces.getValue(card.kind).compositeOver(behind?.at(top, bottom) ?: ground)
            }
        }
    }
}

/**
 * フィードの中のガラスと文字の色の環境。透かす元は、ぼかした壁紙とフィードの記事。文字の明暗は、壁紙か、[tone]（記事の上に浮く面）で決める。
 */
@Composable
internal fun FeedGlass(feed: OriginalFeed, tone: WallpaperTone? = null, content: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    val env = LocalGlass.current
    CompositionLocalProvider(
        LocalGlass provides env.copy(hazeState = feed.haze),
        LocalWallpaperTone provides (tone ?: if (env.plain) remember(surface) { WallpaperTone { _, _ -> surface } } else LocalWallpaperTone.current),
        content = content,
    )
}

/**
 * 一番下: 続きを読み込んでいる印か、終わりを知らせる一言。保存した記事だけを見ているときは、終わりを知らせない
 * （大きな丸の印を置いていたが、何なのか分からなかったのでやめた。マスター指摘 2026-12-24）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FeedFoot(loading: Boolean, empty: Boolean, saved: Boolean, modifier: Modifier) {
    val band = rememberGlassBand()
    val more = stringResource(R.string.feed_more_cd)
    val text = if (empty) stringResource(if (saved) R.string.feed_empty_saved else R.string.feed_empty) else if (saved) null else stringResource(R.string.feed_end)
    Box(modifier.glassBand(band), contentAlignment = Alignment.Center) {
        if (loading) LoadingIndicator(Modifier.size(Dimens.feedLoader).semantics { contentDescription = more })
        else if (text != null) {
            val ink = wallpaperInk(band)
            Text(text, style = MaterialTheme.typography.bodyMedium.copy(shadow = if (LocalGlass.current.plain) null else wallpaperHalo(ink)), color = ink)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val PullShapes = listOf(MaterialShapes.Circle, MaterialShapes.Cookie4Sided, MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst)

/** 引いた量に応じて形が変わる印。更新中は回りながら形を変え続ける（FR-032）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PullMark(pull: FeedPull, bar: androidx.compose.ui.unit.Dp, threshold: Float, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val refresh = stringResource(R.string.feed_refresh_cd)
    Box(
        modifier.fillMaxWidth().padding(top = bar - Dimens.feedLoader / 2).graphicsLayer {
            val p = pull.shown.value / threshold
            alpha = (p * 2f).coerceIn(0f, 1f)
            val s = (0.3f + p * 0.75f).coerceIn(0f, 1.1f)
            scaleX = s; scaleY = s
            translationY = pull.shown.value * 0.55f
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (pull.busy) LoadingIndicator(Modifier.size(Dimens.feedLoader).semantics { contentDescription = refresh }, color = colors.primary)
        else LoadingIndicator(progress = { (pull.shown.value / threshold).coerceIn(0f, 1f) }, polygons = PullShapes, modifier = Modifier.size(Dimens.feedLoader).clearAndSetSemantics { }, color = if (pull.armed) colors.primary else colors.secondaryContainer)
    }
}

/** 引いた量と、更新中か。 */
private class FeedPull {
    val shown = Animatable(0f)
    var armed by mutableStateOf(false)
    var busy by mutableStateOf(false)
}

/** 一覧の一番上で下へ引く動き（更新）を受ける。 */
private class FeedScroll(
    private val pull: FeedPull,
    private val threshold: Float,
    private val step: Float,
    private val maxPull: Float,
    private val haptics: jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val removed: () -> Boolean,
    private val spec: androidx.compose.animation.core.FiniteAnimationSpec<Float>,
    private val refresh: suspend () -> Unit,
) : NestedScrollConnection {
    private var raw = 0f
    private var level = 0

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (raw > 0f && available.y < 0f) {
            val use = minOf(raw, -available.y)
            raw -= use
            show()
            return Offset(0f, -use)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y > 0f && !pull.busy) {
            raw += available.y
            show()
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (raw <= 0f) return Velocity.Zero
        raw = 0f
        level = 0
        if (pull.armed) {
            pull.armed = false
            scope.launch { if (removed()) pull.shown.snapTo(threshold) else pull.shown.animateTo(threshold, spec) }
            scope.launch { refresh() }
        } else scope.launch { if (removed()) pull.shown.snapTo(0f) else pull.shown.animateTo(0f, spec, initialVelocity = available.y * 0.3f) }
        return available
    }

    private fun show() {
        // 引くほど重くなる
        val v = maxPull * (1f - exp(-raw * 0.62f / maxPull))
        scope.launch { pull.shown.snapTo(v) }
        val now = v >= threshold
        val at = (v / step).toInt()
        if (now != pull.armed) { pull.armed = now; haptics.threshold() } else if (at > level && !now) haptics.detent()
        level = at
    }
}

/** サイトがまだ無い: その場でおすすめから選んで始める（FR-041）。 */
@Composable
private fun FeedPicker(bar: androidx.compose.ui.unit.Dp, modifier: Modifier, onStart: (List<FeedSite>) -> Unit) {
    // サイトを全部外した後に出る。はじめのサイトを選んだ状態から始める（オンにしたときは、設定が自動で登録する）
    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    var picked by remember(language) { mutableStateOf(jp.miyavi.android.kobitolauncher.core.feed.FeedCatalog.starters(language)) }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxSize().padding(top = bar, start = Dimens.feedSide, end = Dimens.feedSide).navigationBarsPadding(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
        Column(Modifier.padding(horizontal = Spacing.xl - Spacing.xs, vertical = Spacing.l)) {
            Text(stringResource(R.string.feed_start_title), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.feed_start_summary), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
            FeedSuggestions(picked.mapTo(HashSet()) { it.url }, { site, on -> picked = if (on) picked + site else picked.filterNot { it.url == site.url } }, Modifier.weight(1f).verticalScroll(rememberScrollState(), overscrollEffect = null))
            Button(onClick = { onStart(picked) }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = Spacing.m).heightIn(min = 56.dp)) {
                Text(if (picked.isEmpty()) stringResource(R.string.feed_start_none) else stringResource(R.string.feed_start_go, picked.size), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

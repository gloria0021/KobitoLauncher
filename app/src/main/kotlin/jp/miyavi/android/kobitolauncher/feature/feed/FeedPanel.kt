package jp.miyavi.android.kobitolauncher.feature.feed

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.HAZE_KEY_PAGE
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalWallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_LAG
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_LAG_STEPS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_PULL_MAX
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
import jp.miyavi.android.kobitolauncher.feature.home.GlassMenu
import jp.miyavi.android.kobitolauncher.feature.home.MenuAction
import jp.miyavi.android.kobitolauncher.feature.home.rememberMenuVisibility
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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
private const val KEY_FOOT = "foot"

/** 一覧に並べる 1 つ。 */
private sealed interface Entry {
    val key: String
    class Day(val label: String) : Entry { override val key = "day:$label" }
    class Card(val article: FeedArticle, val kind: FeedOrder.Kind, val picture: String?, val top: Boolean, val bottom: Boolean, val day: String) : Entry { override val key = article.id }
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
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val repo = context.launcherApp.feed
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
    val sites = settings.feedSites
    val hasSaved = cache?.articles?.any { it.saved } == true
    // 見ていたタブが無くなったら「すべて」へ
    LaunchedEffect(sites, hasSaved) { if (tab != TAB_ALL && !(tab == TAB_SAVED && hasSaved) && sites.none { it.url == tab }) tab = TAB_ALL }
    val ordered by produceState<Pair<String, List<FeedArticle>>?>(null, cache, sites, settings.feedMutedWords, tab) {
        val c = cache ?: return@produceState
        value = tab to withContext(Dispatchers.Default) {
            if (tab == TAB_SAVED) c.articles.filter { it.saved }.sortedByDescending { it.time }
            else FeedOrder.arrange(c.articles, sites.filter { tab == TAB_ALL || it.url == tab }.mapTo(HashSet()) { it.url }, settings.feedMutedWords, System.currentTimeMillis())
        }
    }
    val list = ordered?.takeIf { it.first == tab }?.second
    // 一度に出す件数ずつ増やす（FR-015）。並びが変わっても、見えていた記事は消さない
    var limit by remember(tab) { mutableIntStateOf(PAGE_SIZE) }
    var lastShown by remember(tab) { mutableStateOf<String?>(null) }
    LaunchedEffect(list) { lastShown?.let { id -> list?.indexOfFirst { it.id == id }?.let { if (it >= limit) limit = it + 1 } } }
    val window = list?.take(limit).orEmpty()
    val waiting = window.filter { it.picture == null }
    LaunchedEffect(waiting.map { it.id }, consent, settings.feedFillImages) { if (waiting.isNotEmpty()) repo.prepare(waiting, settings) }
    val shown = remember(window) { window.filter { it.picture != null } }
    LaunchedEffect(shown.lastOrNull()?.id) { lastShown = shown.lastOrNull()?.id ?: lastShown }
    val more = list != null && list.size > limit
    val entries = remember(shown, settings.feedLayout, settings.feedFillImages, sites) { entriesOf(context, shown, settings) }

    val state = rememberLazyListState()
    LaunchedEffect(tab) { state.scrollToItem(0) }
    // 一番下まで来たら、続きを出す
    val atEnd by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.lastOrNull()?.key == KEY_FOOT } }
    LaunchedEffect(atEnd, more, waiting.isEmpty(), shown.size) { if (atEnd && more && waiting.isEmpty() && shown.isNotEmpty()) limit += PAGE_SIZE }

    val updateNow = rememberUpdatedState(suspend {
        val r = repo.refresh(force = true)
        when {
            r.offline -> notify(resources.getString(R.string.feed_offline), null)
            r.failed > 0 -> notify(resources.getString(R.string.feed_some_failed, r.failed), null)
        }
    })
    // 開ききったら、時間がたっていれば更新する（FR-010）。手元の記事はもう出ている（FR-012）
    LaunchedEffect(feed, consent, sites.isEmpty()) {
        snapshotFlow { feed.open.value >= 1f }.distinctUntilChanged().filter { it }.collect { if (consent == true) repo.refresh(force = false) }
    }

    // サイトのアイコンは、開いている間に、持っていないものだけ取る
    LaunchedEffect(feed, consent, sites, cache?.refreshedAt) {
        if (consent != true || sites.isEmpty()) return@LaunchedEffect
        snapshotFlow { feed.open.value >= 1f }.filter { it }.first()
        repo.fetchIcons(sites)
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
        val news = shown.takeWhile { it.id !in before }.map { it.id }
        if (news.isEmpty()) return@LaunchedEffect
        if (state.firstVisibleItemIndex > 0) above += news.size else { fresh = news.toSet() }
    }
    LaunchedEffect(state) { snapshotFlow { state.firstVisibleItemIndex == 0 }.distinctUntilChanged().filter { it }.collect { above = 0 } }

    var open by remember { mutableStateOf<OpenArticle?>(null) }
    var menu by remember { mutableStateOf<Pair<Entry.Card, Rect>?>(null) }
    val menuVisible = rememberMenuVisibility(menu) { menu = null }
    // ステータスバーの印の明暗は、開いている記事の写真に合わせる
    val colors = MaterialTheme.colorScheme
    val openBack = open?.takeIf { !it.closing }?.let { o -> o.picture?.let(repo.pictures::peek)?.let { Color(it.top) } ?: colors.surfaceContainer }
    LaunchedEffect(openBack) { feed.statusBack = openBack }
    // 面が閉じたら、開いていた記事とメニューも片付ける
    LaunchedEffect(feed) { snapshotFlow { feed.open.value <= 0f }.distinctUntilChanged().filter { it }.collect { open = null; menu = null } }

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bar = statusTop + Dimens.feedBar
    val pull = remember { FeedPull() }
    val connection = remember(side) {
        FeedScroll(pull, feed, side, with(density) { FEED_PULL_THRESHOLD.toPx() }, with(density) { FEED_PULL_STEP.toPx() }, with(density) { FEED_PULL_MAX.toPx() }, haptics, scope, { removed }, motion.defaultSpatialSpec()) {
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

    fun save(a: FeedArticle, on: Boolean) { scope.launch { repo.setSaved(a, on) } }
    fun openArticle(card: Entry.Card, from: Rect) {
        scope.launch { repo.markRead(card.article.id) }
        open = OpenArticle(card.article, card.kind, card.picture, from)
    }
    fun removeSite(url: String) {
        val at = sites.indexOfFirst { it.url == url }
        val site = sites.getOrNull(at) ?: return
        updateSettings { s -> s.copy(feedSites = s.feedSites.filterNot { it.url == url }) }
        notify(resources.getString(R.string.feed_site_removed, site.name)) {
            updateSettings { s -> if (s.feedSites.any { it.url == url }) s else s.copy(feedSites = s.feedSites.toMutableList().apply { add(at.coerceAtMost(size), site) }) }
        }
    }

    val plain = LocalGlass.current.plain
    val paneTitle = stringResource(R.string.feed_panel_cd)
    val closeLabel = stringResource(R.string.feed_close_cd)
    val refreshLabel = stringResource(R.string.feed_refresh_cd)
    val icons = remember(cache?.status) { cache?.status.orEmpty().mapNotNull { (url, st) -> st.icon?.let { url to it } }.toMap() }
    val moving = remember(state, feed, pull) { { state.layoutInfo; pull.shown.value; feed.progress; Unit } }
    FeedGlass(feed) { CompositionLocalProvider(LocalFeedIcons provides icons, LocalFeedMoving provides moving) { Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { feed.width = it.width.toFloat().coerceAtLeast(1f) }
            // 位置は layout の段で動かす（ガラスの下の絵とずれない。アプリ一覧と同じ）
            .absoluteOffset { IntOffset(((feed.progress - 1f) * feed.width * side).roundToInt(), 0) }
            .drawWithContent { if (feed.progress > 0f) drawContent() }
            // 背景はぼかした壁紙（アプリ一覧と同じ）。透過効果を切っていればベタ塗り（マスター指定 2026-12-23）
            .then(if (plain) Modifier.background(colors.surface) else Modifier)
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
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over -> if (over * side < 0f) { change.consume(); x = over } } ?: return@awaitEachGesture
                    val tracker = VelocityTracker()
                    feed.startScroll()
                    feed.scrollTo(x * side / size.width)
                    horizontalDrag(first.id) { change ->
                        tracker.addPointerInputChange(change)
                        x += change.position.x - change.previousPosition.x
                        change.consume()
                        feed.scrollTo(x * side / size.width)
                    }
                    feed.endScroll(tracker.calculateVelocity().x * side / size.width)
                }
            },
    ) {
        when {
            consent == null || cache == null -> Unit
            consent == false && cache!!.articles.none { it.site in sites.map { s -> s.url } } -> FeedInvite(bar) {
                FeedConsentCard(false, repo.blockedByDevice, onAllow = { haptics.toggle(true); scope.launch { repo.setConsent(true) } }, onRevoke = {}, onOpenDevice = actions::openAppDetails)
            }
            sites.isEmpty() && !hasSaved -> FeedPicker(bar) { picked -> updateSettings { s -> s.copy(feedSites = (s.feedSites + picked).distinctBy { it.url }) }; scope.launch { repo.refresh(force = true) } }
            else -> Box(Modifier.fillMaxSize().nestedScroll(connection)) {
                LazyColumn(
                    state = state,
                    // メニューとお知らせのガラスが透かす元
                    modifier = Modifier.fillMaxSize().glassSource(feed.haze, HAZE_KEY_PAGE, 1f).graphicsLayer { translationY = pull.shown.value },
                    contentPadding = PaddingValues(top = bar, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Spacing.xl),
                    overscrollEffect = null,
                ) {
                    item(key = KEY_HEAD) {
                        // 見出しの日付と同じく、上へ送ると薄れて消える。カードが沈む所には重ねない（マスター指摘 2026-12-23）
                        FeedTabs(tab, sites, hasSaved, Modifier.padding(top = Spacing.xl, bottom = Spacing.m).graphicsLayer {
                            alpha = 1f - (state.headShift() / 40.dp.toPx()).coerceIn(0f, 1f)
                        }) { haptics.toggle(true); tab = it }
                    }
                    items(entries, key = { it.key }, contentType = { if (it is Entry.Card) it.kind else 0 }) { e ->
                        val place = Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.fastEffectsSpec())
                        when (e) {
                            is Entry.Day -> FeedDay(e.label, state, e.key, place)
                            is Entry.Card -> FeedCard(
                                article = e.article, kind = e.kind, picture = e.picture,
                                sink = Modifier.feedSink(state, e, feed, pull, fresh, { fresh = fresh - e.key }, removed, side),
                                onOpen = { openArticle(e, it) },
                                onSave = { save(e.article, !e.article.saved) },
                                onMenu = { menu = e to it },
                                extraActions = listOf(stringResource(R.string.feed_share) to { actions.shareLink(e.article.title, e.article.link) }, stringResource(R.string.feed_open_site) to { actions.openLink(e.article.link, Rect.Zero) }),
                                modifier = place.padding(horizontal = Dimens.feedSide).padding(bottom = if (e.bottom) Spacing.m else 3.dp)
                                    // 開いた記事は、開いた面がそのカード自身なので、元の場所には出さない
                                    .graphicsLayer { alpha = if (open?.article?.id == e.key) 0f else 1f },
                            )
                        }
                    }
                    item(key = KEY_FOOT) {
                        FeedFoot(loading = waiting.isNotEmpty() || more || list == null || shown.isEmpty() && pull.busy, empty = shown.isEmpty(), saved = tab == TAB_SAVED, modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xl))
                    }
                }
                val tone = rememberCardTone(entries, state, bar)
                LaunchedEffect(tone) { feed.cardTone = tone }
                PullMark(pull, bar, with(density) { FEED_PULL_THRESHOLD.toPx() })
                FeedHeader(entries, state, pull, statusTop, feed, actions::openFeedSettings)
                // 上に積まれた新しい記事
                AnimatedVisibility(
                    above > 0, Modifier.align(Alignment.TopCenter).padding(top = bar + Spacing.s),
                    enter = slideInVertically(motion.defaultSpatialSpec()) { -it * 2 } + scaleIn(motion.defaultSpatialSpec(), 0.6f) + fadeIn(motion.defaultEffectsSpec()),
                    exit = slideOutVertically(motion.defaultSpatialSpec()) { -it * 2 } + scaleOut(motion.fastSpatialSpec(), 0.6f) + fadeOut(motion.fastEffectsSpec()),
                    label = "feedNews",
                ) {
                    Button(onClick = { above = 0; scope.launch { if (removed) state.scrollToItem(0) else state.animateScrollToItem(0) } }) { Text(stringResource(R.string.feed_new_count, above)) }
                }
            }
        }

        menu?.let { (card, anchor) ->
            val a = card.article
            fun done(run: () -> Unit): () -> Unit = { menuVisible.targetState = false; run() }
            FeedGlass(feed, feed.cardTone) { GlassMenu(
                anchor = anchor, visible = menuVisible, onDismiss = { menuVisible.targetState = false },
                actions = listOf(
                    MenuAction(R.drawable.ic_huge_bookmark, stringResource(if (a.saved) R.string.feed_unsave else R.string.feed_save), onClick = done { haptics.toggle(!a.saved); save(a, !a.saved) }),
                    MenuAction(R.drawable.ic_huge_share, stringResource(R.string.feed_share), onClick = done { actions.shareLink(a.title, a.link) }),
                    MenuAction(R.drawable.ic_huge_arrow_up_right, stringResource(R.string.feed_open_site), onClick = done { actions.openLink(a.link, anchor) }),
                ) + if (sites.any { it.url == a.site }) listOf(MenuAction(R.drawable.ic_huge_view_off, stringResource(R.string.feed_remove_site), onClick = done { removeSite(a.site) })) else emptyList(),
            ) }
        }

        open?.let { o ->
            FeedReader(
                o,
                saved = cache?.articles?.firstOrNull { it.id == o.article.id }?.saved == true,
                onSite = { actions.openLink(o.article.link, it) },
                onShare = { actions.shareLink(o.article.title, o.article.link) },
                onSave = { save(o.article, cache?.articles?.firstOrNull { it.id == o.article.id }?.saved != true) },
                onClosed = { if (open === o) open = null },
            )
        }
    } } }
}

/** 記事の並びを、日の区切りとカードにする。 */
private fun entriesOf(context: Context, shown: List<FeedArticle>, settings: LauncherSettings): List<Entry> {
    fun picture(a: FeedArticle) = a.picture?.takeIf { it.key != null && (settings.feedFillImages || !it.fromPage) }?.key
    val days = shown.map { FeedOrder.day(it.time) }
    val kinds = if (settings.feedLayout == FeedLayout.List) shown.map { FeedOrder.Kind.Row } else FeedOrder.kinds(shown.mapIndexed { i, a -> (picture(a) != null) to days[i] })
    val today = FeedOrder.day(System.currentTimeMillis())
    return buildList {
        shown.forEachIndexed { i, a ->
            val label = when (days[i]) {
                today -> context.getString(R.string.feed_today)
                today.minusDays(1) -> context.getString(R.string.feed_yesterday)
                else -> DateUtils.formatDateTime(context, a.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
            }
            if (days[i] != today && (i == 0 || days[i - 1] != days[i])) add(Entry.Day(label))
            // 続く小さい行だけを 1 つのまとまりに見せる（外の角は大きく、中の角は小さく）。大きいカードと色の面は離して見せ場にする
            // （つなげるとマガジンらしさが薄れた。マスター指摘 2026-12-23）
            fun joined(j: Int) = j in shown.indices && days[j] == days[i] && kinds[j] == FeedOrder.Kind.Row && kinds[i] == FeedOrder.Kind.Row
            add(Entry.Card(a, kinds[i], picture(a), top = !joined(i - 1), bottom = !joined(i + 1), day = label))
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
private fun Modifier.feedSink(list: LazyListState, card: Entry.Card, feed: OriginalFeed, pull: FeedPull, fresh: Set<String>, onArrived: () -> Unit, removed: Boolean, side: Float): Modifier {
    val scrim = MaterialTheme.colorScheme.scrim
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val isFresh = card.key in fresh
    // 新しい記事は、小さい所から弾んで入る
    val pop = remember(card.key) { Animatable(if (isFresh && !removed) 0.6f else 1f) }
    LaunchedEffect(isFresh) { if (isFresh) { pop.animateTo(1f, spec); onArrived() } }
    var depth by remember { mutableFloatStateOf(0f) }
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
            val topCorner = lerp(if (card.top) outer else inner, outer, max(cover, sunk))
            val bottomCorner = lerp(if (card.bottom) outer else inner, outer, sunk)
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
            // 引き出す途中は、下のカードほど遅れて並びに加わる（引いた量だけで決まる。FR-031）
            val lag = (1f - feed.progress) * (y / 90.dp.toPx()).coerceIn(0f, FEED_LAG_STEPS) * FEED_LAG.toPx()
            translationX = -lag * side
            // 下へ引くと、間が少しずつ開く
            val spread = (pull.shown.value / 160.dp.toPx()).coerceIn(0f, 1f) * (y / 800.dp.toPx()).coerceIn(0f, 1f) * 46.dp.toPx()
            translationY = (if (y < 0f) -y - d * FEED_SINK_RISE.toPx() else 0f) + spread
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

/** 上の大きな見出し。スクロールすると小さくなって残り、日の区切りを越えたら入れ替わる。 */
@Composable
private fun FeedHeader(entries: List<Entry>, list: LazyListState, pull: FeedPull, statusTop: androidx.compose.ui.unit.Dp, feed: OriginalFeed, onSettings: () -> Unit) {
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
    Box(Modifier.fillMaxWidth().padding(top = statusTop).glassBand(band)) {
        Column(Modifier.padding(start = Spacing.xl, top = Spacing.xs)) {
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
            ) { Text(it, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, shadow = halo), color = ink, maxLines = 1, modifier = Modifier.semantics { heading() }) }
            Text(date, style = MaterialTheme.typography.bodyMedium.copy(shadow = halo), color = ink, modifier = Modifier.graphicsLayer {
                alpha = (1f - list.headShift() / 32.dp.toPx()).coerceIn(0f, 1f)
                translationY = pull.shown.value * 0.28f
            })
        }
        val spec = onBackdrop()
        val gearBand = rememberGlassBand()
        Box(
            Modifier.align(Alignment.TopEnd).padding(end = Spacing.l).size(Dimens.minTouchTarget).glassPanel(spec, CircleShape, gearBand).clip(CircleShape).clickable(role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) { GlassInk(spec, gearBand) { Icon(painterResource(R.drawable.ic_huge_settings), contentDescription = stringResource(R.string.feed_settings_cd), modifier = Modifier.size(22.dp)) } }
    }
}

/** サイトのタブ（透過効果のつながったボタン）。横に送れて、端まで来たら閉じる動きに渡る（FR-034）。見えている分だけ作る。 */
@Composable
private fun FeedTabs(tab: String, sites: List<FeedSite>, hasSaved: Boolean, modifier: Modifier, onPick: (String) -> Unit) {
    val tabs = listOf(TAB_ALL to stringResource(R.string.feed_tab_all)) + (if (hasSaved) listOf(TAB_SAVED to stringResource(R.string.feed_tab_saved)) else emptyList()) + sites.map { it.url to it.name }
    LazyRow(modifier.fillMaxWidth().selectableGroup(), contentPadding = PaddingValues(horizontal = Dimens.feedSide), horizontalArrangement = Arrangement.spacedBy(TAB_GAP), overscrollEffect = null) {
        itemsIndexed(tabs, key = { _, t -> t.first }) { i, (id, name) -> FeedTab(name, id == tab, i == 0, i == tabs.lastIndex) { if (id != tab) onPick(id) } }
    }
}

/** 選んでいるタブはテーマの強い色で丸く、ほかはガラス。押している間も丸くなる（M3 Expressive）。 */
@Composable
private fun FeedTab(name: String, selected: Boolean, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val outer = Dimens.minTouchTarget / 2
    val inner by animateDpAsState(if (selected || pressed) outer else FEED_CORNER_INNER, MaterialTheme.motionScheme.fastSpatialSpec(), label = "feedTab")
    val i = inner.coerceIn(0.dp, outer)
    val shape = RoundedCornerShape(topStart = if (first) outer else i, bottomStart = if (first) outer else i, topEnd = if (last) outer else i, bottomEnd = if (last) outer else i)
    val spec = onBackdrop()
    val band = rememberGlassBand()
    Box(
        (if (selected) Modifier.background(colors.primary, shape).glassBand(band) else Modifier.glassPanel(spec, shape, band))
            .clip(shape)
            .selectable(selected, touch, LocalIndication.current, role = Role.Tab, onClick = onClick)
            .heightIn(min = Dimens.minTouchTarget)
            .padding(horizontal = Spacing.l),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Text(name, style = MaterialTheme.typography.labelLarge, color = colors.onPrimary, maxLines = 1)
        else GlassInk(spec, band) { Text(name, style = MaterialTheme.typography.labelLarge.onGlass(), maxLines = 1) }
    }
}

/** タブと設定ボタンのガラス。壁紙だけを映す（タブは記事と同じ並びの中にあるので、記事は映せない）。 */
@Composable
private fun onBackdrop() = menuSpec().copy(source = GlassSource.WallpaperOnly).readable(0f, HEADER_BAND)

/** 見出し・タブ・設定ボタンが通る高さ（画面の割合）。 */
private const val HEADER_BAND = 0.25f

private val TAB_GAP = 3.dp

/** その高さに今ある物の色: 記事の写真・カードの面・背景。描く所ではなく、明暗が替わったときだけ組み直す。 */
@Composable
private fun rememberCardTone(entries: List<Entry>, list: LazyListState, bar: androidx.compose.ui.unit.Dp): WallpaperTone {
    val colors = MaterialTheme.colorScheme
    val pictures = LocalContext.current.launcherApp.feed.pictures
    val barPx = with(LocalDensity.current) { bar.toPx() }
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val height = window.height.toFloat()
    val photo = with(LocalDensity.current) { (window.width - Dimens.feedSide.toPx() * 2) / FEED_HERO_RATIO }
    val behind = LocalWallpaperTone.current
    val faces = FeedOrder.Kind.entries.associateWith { feedGlass(it) ?: feedColors(it).first }
    val cards = remember(entries) { entries.filterIsInstance<Entry.Card>().associateBy { it.key } }
    return remember(cards, colors, barPx, height, behind, faces) {
        WallpaperTone { top, bottom ->
            val y = (top + bottom) / 2f * height - barPx
            // 重なっているときは、後のカードが上
            val item = list.layoutInfo.visibleItemsInfo.lastOrNull { cards[it.key] != null && y >= it.offset && y < it.offset + it.size }
            val card = item?.let { cards[it.key] }
            when {
                card == null -> behind?.at(top, bottom) ?: colors.surface
                card.kind == FeedOrder.Kind.Hero && card.picture != null && y - item.offset < photo -> pictures.peek(card.picture)?.let { Color(it.mean) } ?: colors.surfaceContainerHigh
                else -> faces.getValue(card.kind).compositeOver(behind?.at(top, bottom) ?: colors.surface)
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

/** 一番下: 続きを読み込んでいる印か、終わりの形（押すと弾んで次の形に変わる。FR-035）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FeedFoot(loading: Boolean, empty: Boolean, saved: Boolean, modifier: Modifier) {
    val haptics = LocalLauncherHaptics.current
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val shape = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    val band = rememberGlassBand()
    val more = stringResource(R.string.feed_more_cd)
    val text = stringResource(if (!empty) R.string.feed_end else if (saved) R.string.feed_empty_saved else R.string.feed_empty)
    Column(modifier.glassBand(band), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (loading) LoadingIndicator(Modifier.size(Dimens.feedLoader).semantics { contentDescription = more })
        else {
            LoadingIndicator(
                progress = { shape.value },
                polygons = EndShapes,
                modifier = Modifier.size(Dimens.feedEndMark).graphicsLayer { scaleX = squash.value; scaleY = squash.value }.clearAndSetSemantics { }.pointerInput(Unit) {
                    detectTapGestures {
                        haptics.detent()
                        // 端まで行ったら折り返す
                        val step = 1f / (EndShapes.size - 1)
                        val to = if (shape.targetValue >= 1f - step / 2) 0f else shape.targetValue + step
                        scope.launch { shape.animateTo(to, motion.slowSpatialSpec()) }
                        scope.launch { squash.snapTo(0.84f); squash.animateTo(1f, motion.fastSpatialSpec()) }
                    }
                },
            )
            val ink = wallpaperInk(band)
            Text(text, style = MaterialTheme.typography.bodyMedium.copy(shadow = if (LocalGlass.current.plain) null else wallpaperHalo(ink)), color = ink)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val EndShapes = listOf(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.SoftBurst, MaterialShapes.Pentagon, MaterialShapes.Cookie4Sided)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val PullShapes = listOf(MaterialShapes.Circle, MaterialShapes.Cookie4Sided, MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst)

/** 引いた量に応じて形が変わる印。更新中は回りながら形を変え続ける（FR-032）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PullMark(pull: FeedPull, bar: androidx.compose.ui.unit.Dp, threshold: Float) {
    val colors = MaterialTheme.colorScheme
    val refresh = stringResource(R.string.feed_refresh_cd)
    Box(
        Modifier.fillMaxWidth().padding(top = bar - Dimens.feedLoader / 2).graphicsLayer {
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

/** 一覧の一番上で下へ引く動き（更新）と、タブの端からの横の動き（閉じる）を受ける。 */
private class FeedScroll(
    private val pull: FeedPull,
    private val feed: OriginalFeed,
    private val side: Float,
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
    private var sideways = 0f
    private var closing = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (closing) { slide(available.x); return Offset(available.x, 0f) }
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
        if (available.x * side < 0f && available.y == 0f) {
            if (!closing) { closing = true; sideways = 0f; feed.startScroll() }
            slide(available.x)
            return Offset(available.x, 0f)
        }
        if (available.y > 0f && !pull.busy) {
            raw += available.y
            show()
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (closing) {
            closing = false
            feed.endScroll(available.x * side / feed.width)
            return available
        }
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

    private fun slide(x: Float) { sideways += x; feed.scrollTo(sideways * side / feed.width) }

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

/** 許可する前の面: 許可のカードだけを出す（右へ引いても何も無い、にしない）。 */
@Composable
private fun FeedInvite(bar: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = bar), verticalArrangement = Arrangement.Center) { content() }
}

/** サイトがまだ無い: その場でおすすめから選んで始める（FR-041）。 */
@Composable
private fun FeedPicker(bar: androidx.compose.ui.unit.Dp, onStart: (List<FeedSite>) -> Unit) {
    var picked by remember { mutableStateOf(emptyList<FeedSite>()) }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize().padding(top = bar, start = Dimens.feedSide, end = Dimens.feedSide).navigationBarsPadding(), shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer) {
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

package jp.miyavi.android.kobitolauncher.feature.feed

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalCardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.cardGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.cardGlassFace
import jp.miyavi.android.kobitolauncher.core.designsystem.PRESS_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberBoundsRef
import jp.miyavi.android.kobitolauncher.core.designsystem.trackBounds
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedOrder
import jp.miyavi.android.kobitolauncher.core.feed.FeedPictures
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.launch

/** カードの面と文字の色。文字だけのカードはテーマの色の面にする（FR-022）。重なるので、面はどれも透けない色。 */
@Composable
internal fun feedColors(kind: FeedOrder.Kind): Pair<Color, Color> = MaterialTheme.colorScheme.let {
    when (kind) {
        FeedOrder.Kind.Word -> it.primaryContainer to it.onPrimaryContainer
        FeedOrder.Kind.WordAlt -> it.tertiaryContainer to it.onTertiaryContainer
        else -> (if (tinted()) it.surfaceContainerHighest else it.surfaceContainerHigh) to it.onSurface
    }
}

/** 透過効果がオフのライトでは、面の色を一段ずつ濃くする（元の段では背景がほぼ白に見えた。マスター指摘 2026-12-24）。 */
@Composable
private fun tinted() = LocalGlass.current.plain && MaterialTheme.colorScheme.surface.luminance() >= 0.5f

/** 透過効果がオフのときの、フィードの背景。 */
@Composable
internal fun feedGround(): Color = MaterialTheme.colorScheme.let { if (tinted()) it.surfaceContainerLow else it.surface }

/** 透過効果がオフのときの、背景に直接載るボタン（保存・設定）の面。背景より濃くする。 */
@Composable
internal fun feedButtonFace(): Color = MaterialTheme.colorScheme.let { if (tinted()) it.surfaceContainerHigh else it.surfaceContainer }

/** カードの面。ぼかした壁紙を映す透過効果（マスター指定 2026-12-23）。使えないときはベタ塗り。 */
@Composable
internal fun Modifier.feedFace(kind: FeedOrder.Kind, moving: () -> Unit): Modifier {
    val (container, _) = feedColors(kind)
    val face = feedGlass(kind)
    val backdrop = LocalCardBackdrop.current
    return if (face == null || backdrop == null) background(container) else cardGlass(backdrop, face, moving)
}

/** 透過効果の面の色。ベタ塗りのときと同じ役の色を薄くする。 */
@Composable
internal fun feedGlass(kind: FeedOrder.Kind): Color? {
    val (container, ink) = feedColors(kind)
    return cardGlassFace(container, ink)
}

/** 見出しが訳に入れ替わることがある（[TranslatingText]）。 */
internal val LocalFeedTranslating = staticCompositionLocalOf { false }

/** 訳があれば、見出しを訳にした記事。 */
internal fun FeedArticle.translated(words: jp.miyavi.android.kobitolauncher.core.feed.FeedTranslation?): FeedArticle = words?.title?.let { copy(title = it) } ?: this

/** 一覧が描く所で動く量（奥へ沈む・引く・引き出す）を読む。カードの面が壁紙の場所を合わせ直す。 */
internal val LocalFeedMoving = staticCompositionLocalOf<() -> Unit> { {} }

/** 手元の画像。読めるまで null（一覧に出す前に用意してあるので、ふつうは最初から読める）。 */
@Composable
internal fun rememberFeedPicture(key: String?): FeedPictures.Photo? {
    val pictures = LocalContext.current.launcherApp.feed.pictures
    val image by produceState(key?.let(pictures::peek), key) { value = key?.let { pictures.load(it) } }
    return image
}

/** 画像を待っている間の光の位置（0〜1）。画面全体を 1 本の光が横切るように、全部のカードで同じ値を読む。 */
internal val LocalFeedLight = staticCompositionLocalOf<() -> Float> { { 0f } }

/**
 * 記事の画像。[key] が null の間は、まだ届いていない（案 A。マスター選択 2026-12-24。モック kobitolauncher-feed-loading）。
 * 待っている間は柔らかい光が流れ、届くと、少し大きい所からばねで収まりながら現れる。手元にあった画像は、演出なしですぐ出す。
 */
@Composable
internal fun FeedImage(key: String?, modifier: Modifier) {
    val image = rememberFeedPicture(key)
    val removed = rememberAnimationsRemoved()
    val spring = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val arrive = remember { Animatable(if (key == null) 0f else 1f) }
    // 手元の絵が無くなっていて取り直すときは、また待つ所から
    LaunchedEffect(key == null) { if (key == null) arrive.snapTo(0f) }
    LaunchedEffect(image != null) { if (image != null && arrive.value < 1f) { if (removed) arrive.snapTo(1f) else arrive.animateTo(1f, spring) } }
    val waiting by remember { derivedStateOf { arrive.value < 1f } }
    // カードの面と同じ色だと、画像を待つ場所の形が見えない
    val base = MaterialTheme.colorScheme.let { if (tinted()) it.surfaceDim else it.surfaceContainerHighest }
    val glint = feedGlint(dark = base.luminance() < 0.5f, GLINT_ON_DARK, GLINT_ON_LIGHT)
    val light = LocalFeedLight.current
    // 画面での左端と、画面の幅
    val place = remember { FloatArray(2) }
    Box(
        modifier.clipToBounds().onPlaced { place[0] = it.positionInRoot().x; place[1] = it.findRootCoordinates().size.width.toFloat() }.drawBehind {
            drawRect(base)
            if (!waiting) return@drawBehind
            val reach = GLINT_REACH.toPx()
            val x = lerp(-reach, place[1] + reach, light()) - place[0]
            if (x + reach > 0f && x - reach < size.width) drawRect(Brush.linearGradient(listOf(Color.Transparent, glint, Color.Transparent), Offset(x - reach, 0f), Offset(x + reach, reach * GLINT_SLANT)))
        },
    ) {
        if (image != null) Image(
            image.image, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val v = arrive.value
                alpha = (v * 2.5f).coerceIn(0f, 1f)
                // 収まった後に縮みすぎて、縁の下地を見せない
                val s = lerp(ARRIVE_SCALE, 1f, v).coerceAtLeast(1f)
                scaleX = s; scaleY = s
            },
        )
    }
}

/** 流れる光の色（訳の帯と、画像を待つ場所）。 */
@Composable
internal fun feedGlint(dark: Boolean, onDark: Float, onLight: Float): Color {
    val c = MaterialTheme.colorScheme
    val bright = listOf(c.surfaceContainerLowest, c.inverseSurface, c.onSurface).maxBy { it.luminance() }
    return bright.copy(alpha = if (dark) onDark else onLight)
}

private const val GLINT_ON_DARK = 0.2f
private const val GLINT_ON_LIGHT = 0.75f
private const val GLINT_SLANT = 0.27f
private val GLINT_REACH = 90.dp
/** 届いた画像が現れ始める大きさ。 */
private const val ARRIVE_SCALE = 1.14f

/** 「23 分前」のような時刻。 */
internal fun feedAge(context: Context, time: Long): String {
    val now = System.currentTimeMillis()
    return if (now - time < DateUtils.MINUTE_IN_MILLIS) context.getString(R.string.feed_now)
    else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

/** サイト（フィードの場所）→ 手元のアイコン。取れなかったサイトは入っていない。 */
internal val LocalFeedIcons = compositionLocalOf { emptyMap<String, String>() }

/** サイトのアイコン。読めるまでは場所だけ取る。 */
@Composable
internal fun FeedSiteIcon(key: String, modifier: Modifier) {
    val icon = rememberFeedPicture(key)
    Box(modifier) { if (icon != null) Image(icon.image, contentDescription = null, modifier = Modifier.fillMaxSize()) }
}

/**
 * サイトの名前と時刻。アイコンがあれば左に添える。取れなかったサイトは名前だけを右へ寄せる
 * （頭文字の丸で代えない。マスター指摘 2026-12-23）。[badge] は、右下に保存の印が重なるカード。
 */
@Composable
internal fun FeedMeta(article: FeedArticle, color: Color, modifier: Modifier = Modifier, badge: Boolean = false) {
    val context = LocalContext.current
    val icon = LocalFeedIcons.current[article.site]
    Row(
        modifier.fillMaxWidth().padding(end = if (badge && article.saved) Dimens.feedSavedBadge else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s, if (icon != null) Alignment.Start else Alignment.End),
    ) {
        if (icon != null) FeedSiteIcon(icon, Modifier.size(Dimens.feedSiteMark).clip(CircleShape))
        Text(
            article.siteName + " ・ " + feedAge(context, article.time), style = MaterialTheme.typography.bodySmall,
            color = color.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** カードの中身。記事を開くときも同じものを重ねて、そのまま広がったように見せる。 */
@Composable
internal fun FeedCardFace(article: FeedArticle, kind: FeedOrder.Kind, picture: String?, waiting: Boolean, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    // 待ったのに画像が無かったら、その場所を閉じる
    val pictured = picture != null || waiting
    val (_, ink) = feedColors(kind)
    // 見出しの文字の大きさは、どのカードも同じ（マスター指定 2026-12-23）
    val title = @Composable { least: Int ->
        TranslatingText(
            article.title, article.id in LocalFeedWorking.current, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            ink.copy(alpha = if (article.read) 0.7f else 1f), minLines = least, maxLines = FEED_TITLE_LINES,
        )
    }
    if (kind == FeedOrder.Kind.Hero) Column(modifier) {
        AnimatedVisibility(pictured, exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()), label = "feedHero") {
            FeedImage(picture, Modifier.fillMaxWidth().aspectRatio(FEED_HERO_RATIO))
        }
        Column(Modifier.padding(horizontal = Spacing.l + Spacing.xxs, vertical = Spacing.m + Spacing.xxs)) {
            title(1)
            FeedMeta(article, ink, Modifier.padding(top = Spacing.s))
        }
    } else Row(
        // 行の高さは見出しの長さで変えない: いつも 3 行ぶん取り、名前は下、画像は上下の真ん中（マスター指摘 2026-12-23）
        modifier.padding(Spacing.m + Spacing.xxs), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = Spacing.xs)) {
            title(FEED_TITLE_LINES)
            FeedMeta(article, ink, Modifier.padding(top = Spacing.s), badge = !pictured)
        }
        AnimatedVisibility(pictured, exit = shrinkHorizontally(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()), label = "feedThumb") {
            FeedImage(picture, Modifier.padding(start = Spacing.m).size(Dimens.feedThumbWidth, Dimens.feedThumbHeight).clip(MaterialTheme.shapes.large))
        }
    }
}

/**
 * 一覧の 1 枚。押すと開き、長押しで浮く。そのまま離すか右で保存する・外す、左で一覧から消す（[FeedSwipe]。マスター選択 2026-12-25）。
 * 浮く前の横の動きは取らずに面へ渡す（FR-034）。[sink] は奥へ沈む動き（FeedPanel）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedCard(
    article: FeedArticle,
    kind: FeedOrder.Kind,
    picture: String?,
    /** 画像がまだ届いていない。 */
    waiting: Boolean,
    sink: Modifier,
    onOpen: (Rect) -> Unit,
    onSave: () -> Unit,
    /** 左へ払い出した。 */
    onHide: () -> Unit,
    /** 保存の印を、保存ボタンへ飛ばす所。 */
    flights: SaveFlights,
    extraActions: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLauncherHaptics.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val bounds = rememberBoundsRef()
    var pressed by remember { mutableStateOf(false) }
    val side = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
    val density = androidx.compose.ui.platform.LocalDensity.current
    val swipe = remember(article.id, density, side) { with(density) { FeedSwipe(FeedSwipe.GO.toPx(), FeedSwipe.STILL.toPx(), side) } }
    val swiping by remember(swipe) { derivedStateOf { swipe.lifted || swipe.x != 0f } }
    val press by animateFloatAsState(if (swipe.lifted) LIFT_SCALE else if (pressed) PRESS_SCALE + (1f - PRESS_SCALE) / 2 else 1f, motion.fastSpatialSpec(), label = "feedPress")
    val burst = remember(article.id) { SaveBurst() }
    val scope = rememberCoroutineScope()
    val removed = rememberAnimationsRemoved()
    val badge by animateFloatAsState(if (article.saved && !burst.running) 1f else 0f, motion.defaultSpatialSpec(), label = "feedSaved")
    val save by rememberUpdatedState(onSave)
    val hide by rememberUpdatedState(onHide)
    val open by rememberUpdatedState(onOpen)
    val saved by rememberUpdatedState(article.saved)
    // 演出はカードと一緒に終わる。途中で画面の外へ出ても、保存は済んでいる
    fun celebrate() {
        if (removed) return
        scope.launch {
            var flown = false
            try {
                flights.begin(article.id, scope)
                burst.play()
                val b = bounds.value
                if (!b.isEmpty) { flights.launch(article.id, b.topLeft + SaveBurst.markAt(b.width, b.height)); flown = true }
            } finally { if (!flown) flights.drop(article.id) }
        }
    }
    fun toggleSave() { haptics.toggle(!saved); if (saved) flights.drop(article.id) else celebrate(); save() }
    val back = motion.defaultSpatialSpec<Float>()
    val listMoving = LocalFeedMoving.current
    val context = LocalContext.current
    val hideLabel = stringResource(R.string.feed_hide)
    val saveLabel = stringResource(if (article.saved) R.string.feed_unsave else R.string.feed_save)
    val spoken = listOfNotNull(article.title, article.siteName, feedAge(context, article.time), if (article.saved) stringResource(R.string.feed_saved_cd) else null).joinToString("、")
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = press; scaleY = press }
                .then(sink)
                .trackBounds(bounds)
                .pointerInput(article.id, swipe) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        if (swipe.leaving) return@awaitEachGesture
                        pressed = true
                        val up = kotlinx.coroutines.CompletableDeferred<Unit>()
                        if (!removed && !saved) scope.launch { burst.press(down.position) { up.await() } }
                        try {
                            var tap: PointerInputChange? = null
                            // 決まる前に動いたら、スクロールか面の出し入れが取る（ここでは何もしない）
                            val long = try { withTimeout(viewConfiguration.longPressTimeoutMillis) { tap = waitForUpOrCancellation() }; false } catch (_: PointerEventTimeoutCancellationException) { true }
                            if (!long) { tap?.let { it.consume(); open(bounds.value) }; return@awaitEachGesture }
                            pressed = false
                            swipe.grab(); haptics.grab()
                            var done = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val c = event.changes.firstOrNull { it.id == down.id }
                                // 指が増えた・ほかに取られたら、何もせずに戻す
                                if (c == null || c.isConsumed || event.changes.count { it.pressed } > 1) break
                                if (c.changedToUpIgnoreConsumed()) { c.consume(); done = true; break }
                                val d = c.position - down.position
                                if (swipe.move(d.x, d.y)) haptics.threshold()
                                if (swipe.hasMoved) up.complete(Unit)
                                c.consume()
                            }
                            when (if (done) swipe.verdict() else FeedSwipe.Verdict.Nothing) {
                                FeedSwipe.Verdict.Hide -> scope.launch { try { swipe.leave(bounds.value.width, removed) } finally { hide() } }
                                FeedSwipe.Verdict.Save -> { toggleSave(); scope.launch { swipe.back(back, removed) } }
                                FeedSwipe.Verdict.Nothing -> scope.launch { swipe.back(back, removed) }
                            }
                        } finally { up.complete(Unit); pressed = false }
                    }
                }
                .clearAndSetSemantics {
                    contentDescription = spoken
                    onClick { open(bounds.value); true }
                    onLongClick(saveLabel) { save(); true }
                    customActions = listOf(CustomAccessibilityAction(hideLabel) { hide(); true }) + extraActions.map { (label, run) -> CustomAccessibilityAction(label) { run(); true } }
                },
        ) {
            if (swiping) FeedSwipeUnder(swipe, side) { bounds.value.width }
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val x = swipe.x
                        translationX = x
                        // ずれるほど、カードの角が丸く育つ
                        clip = x != 0f
                        if (x != 0f) shape = androidx.compose.foundation.shape.RoundedCornerShape(FEED_CORNER * (kotlin.math.abs(x) / 40.dp.toPx()).coerceAtMost(1f))
                    }
                    .feedFace(kind) { listMoving(); press; swipe.x }
                    .then(burst.paint(colors.primaryContainer, colors.primary, over = kind == FeedOrder.Kind.Hero && picture != null)),
            ) {
            FeedCardFace(article, kind, picture, waiting)
            // 保存した記事の印
            Box(
                Modifier
                    .align(if (kind == FeedOrder.Kind.Hero && (picture != null || waiting)) Alignment.TopEnd else Alignment.BottomEnd)
                    .padding(Spacing.s)
                    .size(Dimens.feedSavedBadge)
                    .graphicsLayer { scaleX = badge.coerceAtLeast(0f); scaleY = scaleX; rotationZ = (1f - badge) * -90f; alpha = if (badge > 0.01f) 1f else 0f }
                    .background(colors.primary, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_huge_bookmark), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(Dimens.smallIcon)) }
            }
        }
    }
}

/** 長押しで浮いたカードの大きさ。 */
private const val LIFT_SCALE = 1.02f

/** 見出しの行の数。 */
private const val FEED_TITLE_LINES = 3

/** 大きい写真の縦横の比（共有用の画像の決まりの 1.91:1 に近く、文字が切れにくい）。 */
internal const val FEED_HERO_RATIO = 1.78f

/** 角の丸み（まとまりの外と中）。 */
internal val FEED_CORNER = 28.dp
internal val FEED_CORNER_INNER = 8.dp


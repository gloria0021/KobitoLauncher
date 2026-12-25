package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_READER_CLOSE
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_READER_LIFT
import jp.miyavi.android.kobitolauncher.core.designsystem.FLING_VELOCITY_DP
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedOrder
import jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 開いている記事と、広がり始めたカードの場所（フィードの面の座標）。 */
internal class OpenArticle(article: FeedArticle, val kind: FeedOrder.Kind, picture: String?, waiting: Boolean, from: Rect, /** カードを並べたときの幅。広がっている途中（縮んで見えている）で押しても、文字の折り返しはこの幅のまま。 */ val faceWidth: Int, private val now: () -> Rect) {
    private var last = from
    /** 元のカードが、もう画面に無い。 */
    var lost = false
        private set

    /** 元のカードの今の場所。読んでいる間に一覧が動いても、そこへ戻る（描く所で読む）。無くなっていたら、最後にあった場所。 */
    fun place(): Rect {
        val r = now()
        lost = r.isEmpty
        if (!lost) last = r
        return last
    }

    /** 開いてから届いた画像と説明も、ここに入る。 */
    var article by mutableStateOf(article)
    var picture by mutableStateOf(picture)
    var waiting by mutableStateOf(waiting)
    var closing by mutableStateOf(false)
}

/**
 * 記事の面（FR-033・044）。押したカードそのものが画面いっぱいに広がり、閉じると元の場所へ縮む。
 * 一番上で下へ引くと閉じ、終わりでさらに上へ引くとサイトの続きを開く。中身は 1 回だけ並べ、描く所で縮めて切り抜く。
 */
@Composable
internal fun FeedReader(
    open: OpenArticle,
    /** 見せる文（訳か、元の文）。 */
    article: FeedArticle,
    /** 訳を見せているか。訳が無ければ null（切り替えを出さない）。 */
    translated: Boolean?,
    onTranslated: (Boolean) -> Unit,
    saved: Boolean,
    onSite: (Rect) -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onClosed: () -> Unit,
    /** 広い画面で、一覧の隣の面に浮かべている（角を丸く残し、後ろの一覧は触れるまま）。 */
    floating: Boolean = false,
    /** 広がりきった。 */
    onOpened: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalLauncherHaptics.current
    val removed = rememberAnimationsRemoved()
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val t = remember(open) { Animatable(if (removed) 1f else 0f) }
    val drop = remember(open) { Animatable(0f) }
    val lift = remember(open) { Animatable(0f) }
    var size by remember { mutableStateOf(Size.Zero) }
    val spec = LargeMotionScheme.defaultSpatialSpec<Float>()
    val closed by rememberUpdatedState(onClosed)
    val site by rememberUpdatedState(onSite)
    LaunchedEffect(open) { if (!removed) t.animateTo(1f, spec); onOpened() }
    val origin = remember { arrayOf(Offset.Zero) }

    fun close(velocity: Float = 0f) {
        if (open.closing) return
        open.closing = true
        haptics.drop()
        scope.launch { if (!removed) drop.animateTo(0f, spec) }
        scope.launch {
            if (!removed) t.animateTo(0f, spec, initialVelocity = velocity)
            closed()
        }
    }
    // 端末の「戻る」の途中も、同じ動きが指に付いてくる
    PredictiveBackHandler(enabled = !open.closing) { events ->
        try {
            events.collect { e -> t.snapTo(1f - e.progress * BACK_PEEK) }
            close()
        } catch (e: CancellationException) {
            scope.launch { t.animateTo(1f, spec) }
            throw e
        }
    }

    val scroll = rememberScrollState()
    val closeAt = with(density) { FEED_READER_CLOSE.toPx() }
    val liftAt = with(density) { FEED_READER_LIFT.toPx() }
    val flingAt = with(density) { FLING_VELOCITY_DP.dp.toPx() }
    val pull = remember(open, closeAt) {
        object : NestedScrollConnection {
            private var down = 0f
            private var up = 0f
            private var pastDown = false
            private var pastUp = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // 引いた分を戻すときは、先にそれを使い切る
                if (down > 0f && available.y < 0f) return Offset(0f, -take(down, -available.y) { down -= it; show() })
                if (up > 0f && available.y > 0f) return Offset(0f, take(up, available.y) { up -= it; show() })
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f || open.closing) return Offset.Zero
                if (available.y > 0f) down += available.y else up -= available.y
                show()
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (down <= 0f && up <= 0f) return Velocity.Zero
                val shut = pastDown || down > closeAt * 0.2f && available.y > flingAt
                val go = pastUp
                down = 0f; up = 0f; pastDown = false; pastUp = false
                scope.launch { lift.animateTo(0f, spec) }
                when {
                    shut -> close()
                    else -> scope.launch { drop.animateTo(0f, spec) }
                }
                if (go) site(Rect(Offset.Zero, size))
                return available
            }

            private fun take(have: Float, want: Float, use: (Float) -> Unit): Float = minOf(have, want).also(use)

            private fun show() {
                val d = down; val u = up
                scope.launch { drop.snapTo(d) }
                scope.launch { lift.snapTo(u) }
                val nowDown = d > closeAt
                val nowUp = u > liftAt
                if (nowDown != pastDown || nowUp != pastUp) { pastDown = nowDown; pastUp = nowUp; haptics.threshold() }
            }
        }
    }

    // 後ろの一覧は触れない
    if (!floating) Box(Modifier.fillMaxSize().graphicsLayer { alpha = t.value.coerceIn(0f, 1f) * BACKDROP }.background(colors.scrim).pointerInput(Unit) { detectTapGestures { } })
    Box(
        Modifier
            .fillMaxSize()
            // カードの場所は画面の座標なので、この面の置き場所からに直す
            .onPlaced { origin[0] = if (floating) it.positionInRoot() else Offset.Zero }
            .graphicsLayer {
                size = this.size
                val v = t.value
                val from = open.place().translate(-origin[0])
                val rest = if (floating) FEED_CORNER.toPx() else 0f
                // 戻る先のカードが無ければ、縮みながら薄れる
                alpha = if (open.lost && open.closing) (v * 2.5f).coerceIn(0f, 1f) else 1f
                val back = (drop.value / (closeAt * 3.5f)).coerceIn(0f, 1f)
                val w = lerp(from.width, this.size.width, v) - this.size.width * 0.14f * back
                val s = (w / this.size.width).coerceAtLeast(0.01f)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = s; scaleY = s
                translationX = lerp(from.left, 0f, v) + this.size.width * 0.07f * back
                translationY = lerp(from.top, 0f, v) + drop.value * 0.62f
                val h = lerp(from.height, this.size.height, v) - this.size.height * 0.12f * back
                shape = CutShape((h / s).coerceAtLeast(1f), (lerp(FEED_CORNER.toPx(), rest, v) + 44.dp.toPx() * back) / s)
                clip = true
            }
            .background(colors.surfaceContainer)
            .nestedScroll(pull),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = ((t.value - 0.05f) / 0.28f).coerceIn(0f, 1f); translationY = -lift.value * 0.45f }
                .verticalScroll(scroll, overscrollEffect = null),
        ) {
            if (open.picture != null || open.waiting) FeedImage(open.picture, Modifier.fillMaxWidth().aspectRatio(FEED_HERO_RATIO))
            else Spacer(Modifier.statusBarsPadding().height(Spacing.xxl))
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xl)) {
                // 原文に戻しているときは、帯を重ねない
                val working = LocalFeedWorking.current.takeIf { translated != false }.orEmpty()
                val untouched = remember(open.article.summary) { open.article.summary.split('\n').toSet() }
                TranslatingText(article.title, article.id in working, MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), colors.onSurface, Modifier.semantics { heading() })
                FeedMeta(article, colors.onSurface, Modifier.padding(top = Spacing.l))
                // 機械の訳だと分かるようにし、いつでも元の文に戻せる
                val motion = MaterialTheme.motionScheme
                androidx.compose.animation.AnimatedVisibility(
                    translated != null, enter = androidx.compose.animation.expandVertically(motion.defaultSpatialSpec()) + androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()),
                    exit = androidx.compose.animation.shrinkVertically(motion.fastSpatialSpec()) + androidx.compose.animation.fadeOut(motion.fastEffectsSpec()), label = "feedTranslated",
                ) { Row(Modifier.padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (translated != false) R.string.feed_translated else R.string.feed_original), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    androidx.compose.material3.TextButton(onClick = { haptics.toggle(translated == false); onTranslated(translated == false) }) {
                        Text(stringResource(if (translated != false) R.string.feed_show_original else R.string.feed_show_translation))
                    }
                } }
                article.summary.split('\n').filter { it.isNotBlank() }.forEach {
                    TranslatingText(it, FeedTranslator.bodyKey(article.id) in working && it in untouched, MaterialTheme.typography.bodyLarge.copy(lineHeight = MaterialTheme.typography.bodyLarge.fontSize * 1.8f), colors.onSurface, Modifier.padding(top = Spacing.l))
                }
                Text(
                    stringResource(if (article.summary.isBlank()) R.string.feed_only_title else R.string.feed_ends_here) + "\n" + stringResource(R.string.feed_pull_up),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xl),
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(READER_BAR_SPACE))
        }
        // 広がり始めは、押したカードの中身のまま
        Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer {
            alpha = (1f - t.value * 4f).coerceIn(0f, 1f)
            val k = if (open.faceWidth > 0) this.size.width / open.faceWidth else 1f
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = k; scaleY = k
        }.feedFace(open.kind) { t.value; drop.value }) {
            Box(Modifier.width(with(density) { open.faceWidth.toDp() })) { FeedCardFace(article, open.kind, open.picture, open.waiting) }
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = Spacing.l)
                .graphicsLayer {
                    val back = (drop.value / closeAt).coerceIn(0f, 1f)
                    val up = (lift.value / liftAt).coerceIn(0f, 1f)
                    translationY = ((1f - t.value).coerceIn(0f, 1f) + back) * 120.dp.toPx() - up * 26.dp.toPx()
                    scaleX = 1f + up * 0.08f; scaleY = scaleX
                },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            ReaderButton(R.drawable.ic_huge_arrow_up_right, stringResource(R.string.feed_read_site), colors.primary, colors.onPrimary, first = true, label = true) { onSite(Rect(Offset.Zero, size)) }
            ReaderButton(R.drawable.ic_huge_bookmark, stringResource(if (saved) R.string.feed_unsave else R.string.feed_save), if (saved) colors.tertiary else colors.secondaryContainer, if (saved) colors.onTertiary else colors.onSecondaryContainer) { haptics.toggle(!saved); onSave() }
            ReaderButton(R.drawable.ic_huge_share, stringResource(R.string.feed_share), colors.secondaryContainer, colors.onSecondaryContainer, last = true) { onShare() }
        }
    }
}

/** 下のつながったボタンの 1 つ（押している間は丸くなる。M3 Expressive）。 */
@Composable
private fun ReaderButton(icon: Int, text: String, container: Color, content: Color, first: Boolean = false, last: Boolean = false, label: Boolean = false, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val inner: Dp by animateDpAsState(if (pressed) READER_BUTTON / 2 else 10.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "feedReaderButton")
    val outer = READER_BUTTON / 2
    val i = inner.coerceAtLeast(0.dp)
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics { if (!label) contentDescription = text },
        shape = RoundedCornerShape(topStart = if (first) outer else i, bottomStart = if (first) outer else i, topEnd = if (last) outer else i, bottomEnd = if (last) outer else i),
        color = container, contentColor = content, interactionSource = touch,
    ) {
        Row(Modifier.heightIn(min = READER_BUTTON).padding(horizontal = if (label) Spacing.xl else Spacing.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            if (label) Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** 上から [height] までを、丸い角で切り抜く。 */
internal class CutShape(private val height: Float, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, height, androidx.compose.ui.geometry.CornerRadius(corner.coerceAtMost(size.width / 2))))
}

private val READER_BUTTON = 56.dp
private val READER_BAR_SPACE = 112.dp
private const val BACKDROP = 0.4f
/** 端末の「戻る」の途中で縮む量。 */
private const val BACK_PEEK = 0.14f

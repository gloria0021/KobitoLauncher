package jp.miyavi.android.kobitolauncher.feature.feed

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.PHOTO_INK_FADED
import jp.miyavi.android.kobitolauncher.core.designsystem.PhotoInk
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.photoGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.photoInk
import jp.miyavi.android.kobitolauncher.core.feed.FeedPictures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SAVE_THRESHOLD
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.PRESS_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberBoundsRef
import jp.miyavi.android.kobitolauncher.core.designsystem.trackBounds
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedOrder
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.launch

/** カードの面と文字の色。文字だけのカードはテーマの色の面にする（FR-022）。重なるので、面はどれも透けない色。 */
@Composable
internal fun feedColors(kind: FeedOrder.Kind): Pair<Color, Color> = MaterialTheme.colorScheme.let {
    when (kind) {
        FeedOrder.Kind.Word -> it.primaryContainer to it.onPrimaryContainer
        FeedOrder.Kind.WordAlt -> it.tertiaryContainer to it.onTertiaryContainer
        else -> it.surfaceContainerHigh to it.onSurface
    }
}

/** 手元の画像。読めるまで null（一覧に出す前に用意してあるので、ふつうは最初から読める）。 */
@Composable
internal fun rememberFeedPicture(key: String?): FeedPictures.Photo? {
    val pictures = LocalContext.current.launcherApp.feed.pictures
    val image by produceState(key?.let(pictures::peek), key) { value = key?.let { pictures.load(it) } }
    return image
}

@Composable
internal fun FeedImage(key: String, modifier: Modifier) {
    val image = rememberFeedPicture(key)
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (image != null) Image(image.image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** 「23 分前」のような時刻。 */
internal fun feedAge(context: Context, time: Long): String {
    val now = System.currentTimeMillis()
    return if (now - time < DateUtils.MINUTE_IN_MILLIS) context.getString(R.string.feed_now)
    else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

@Composable
internal fun FeedMeta(article: FeedArticle, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(Modifier.size(Dimens.feedSiteMark).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(article.siteName.take(1).uppercase(), color = colors.onPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            article.siteName + " ・ " + feedAge(context, article.time), style = MaterialTheme.typography.bodySmall,
            color = color.copy(alpha = PHOTO_INK_FADED), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** カードの中身。記事を開くときも同じものを重ねて、そのまま広がったように見せる。 */
@Composable
internal fun FeedCardFace(article: FeedArticle, kind: FeedOrder.Kind, picture: String?, modifier: Modifier = Modifier) {
    val photo = rememberFeedPicture(picture)
    // 透過効果を切っていれば、写真を映さずベタ塗り
    val plain = LocalGlass.current.plain
    val glass = if (photo == null || plain || kind == FeedOrder.Kind.Word || kind == FeedOrder.Kind.WordAlt) null else rememberPhotoInk(photo, if (kind == FeedOrder.Kind.Hero) 0f else FEED_ROW_VEIL)
    val ink = glass?.ink ?: feedColors(kind).second
    val type = MaterialTheme.typography
    var photoHeight by remember { mutableIntStateOf(0) }
    val title = @Composable { style: androidx.compose.ui.text.TextStyle, lines: Int ->
        Text(article.title, style = style, color = ink.copy(alpha = if (article.read) PHOTO_INK_FADED else 1f), maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
    when (kind) {
        FeedOrder.Kind.Hero -> Column(modifier) {
            if (picture != null) FeedImage(picture, Modifier.fillMaxWidth().aspectRatio(FEED_HERO_RATIO).onSizeChanged { photoHeight = it.height })
            Column((if (glass != null) Modifier.fillMaxWidth().photoGlass(photo!!.frost, glass, SquareShape, mirror = true) { photoHeight.toFloat() } else Modifier).padding(horizontal = Spacing.xl - Spacing.xs, vertical = Spacing.l)) {
                title(type.titleLarge.copy(fontWeight = FontWeight.SemiBold), 4)
                FeedMeta(article, ink, Modifier.padding(top = Spacing.s))
            }
        }
        FeedOrder.Kind.Row -> Row((if (glass != null) modifier.fillMaxWidth().photoGlass(photo!!.frost, glass, SquareShape, mirror = false) else modifier).padding(Spacing.m + Spacing.xxs), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Column(Modifier.weight(1f).padding(start = Spacing.xs, top = Spacing.xxs)) {
                title(type.titleMedium.copy(fontWeight = FontWeight.SemiBold), 4)
                FeedMeta(article, ink, Modifier.padding(top = Spacing.s))
            }
            if (picture != null) FeedImage(picture, Modifier.size(Dimens.feedThumbWidth, Dimens.feedThumbHeight).clip(MaterialTheme.shapes.large))
        }
        else -> Column(modifier.padding(horizontal = Spacing.xl - Spacing.xxs, vertical = Spacing.l + Spacing.xs)) {
            title(type.titleLarge.copy(fontWeight = FontWeight.SemiBold), 5)
            FeedMeta(article, ink, Modifier.padding(top = Spacing.m))
        }
    }
}

/**
 * 一覧の 1 枚。押すと開き、右へ払うと保存（FR-034）。左へは何もせず、面を閉じる動きに渡す。[sink] は奥へ沈む動き（FeedPanel）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedCard(
    article: FeedArticle,
    kind: FeedOrder.Kind,
    picture: String?,
    sink: Modifier,
    onOpen: (Rect) -> Unit,
    onSave: () -> Unit,
    onMenu: (Rect) -> Unit,
    extraActions: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLauncherHaptics.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val bounds = rememberBoundsRef()
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) PRESS_SCALE + (1f - PRESS_SCALE) / 2 else 1f, motion.fastSpatialSpec(), label = "feedPress")
    val badge by animateFloatAsState(if (article.saved) 1f else 0f, motion.defaultSpatialSpec(), label = "feedSaved")
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val save by rememberUpdatedState(onSave)
    val open by rememberUpdatedState(onOpen)
    val menu by rememberUpdatedState(onMenu)
    val (container, _) = feedColors(kind)
    val context = LocalContext.current
    val saveLabel = stringResource(if (article.saved) R.string.feed_unsave else R.string.feed_save)
    val spoken = listOfNotNull(article.title, article.siteName, feedAge(context, article.time), if (article.saved) stringResource(R.string.feed_saved_cd) else null).joinToString("、")
    Box(modifier.fillMaxWidth()) {
        // 払った後ろから育つ、保存の印
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = Spacing.l).size(Dimens.feedSaveMark).graphicsLayer {
                val q = (shift.value * side / FEED_SAVE_THRESHOLD.toPx()).coerceIn(0f, 1f)
                alpha = q
                val s = 0.4f + 0.6f * q + if (q >= 1f) 0.12f else 0f
                scaleX = s; scaleY = s
                rotationZ = q * 80f
            }.background(colors.tertiaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (article.saved) R.drawable.ic_huge_close else R.drawable.ic_huge_bookmark), contentDescription = null, tint = colors.onTertiaryContainer,
                modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = -(shift.value * side / FEED_SAVE_THRESHOLD.toPx()).coerceIn(0f, 1f) * 80f },
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = shift.value; scaleX = press; scaleY = press }
                .then(sink)
                .background(container)
                .trackBounds(bounds)
                .pointerInput(article.id, side) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var from = 0f
                        // 閉じる向き（左）は取らずに、面へ渡す
                        val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            if (over * side > 0f) { change.consume(); from = over }
                        } ?: return@awaitEachGesture
                        pressed = false
                        val limit = FEED_SAVE_THRESHOLD.toPx()
                        var raw = from
                        var past = false
                        fun move(d: Float) {
                            raw += d
                            val x = (raw * side).coerceAtLeast(0f)
                            // 決まった先は重くなる
                            val shown = if (x < limit) x else limit + (x - limit) * 0.28f
                            scope.launch { shift.snapTo(shown * side) }
                            val now = x >= limit
                            if (now != past) { past = now; haptics.threshold() }
                        }
                        move(0f)
                        val ended = horizontalDrag(first.id) { change -> move(change.position.x - change.previousPosition.x); change.consume() }
                        if (ended && past) { haptics.toggle(true); save() }
                        scope.launch { shift.animateTo(0f, motion.defaultSpatialSpec()) }
                    }
                }
                .pointerInput(article.id) {
                    detectTapGestures(
                        onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                        onTap = { open(bounds.value) },
                        onLongPress = { pressed = false; haptics.grab(); menu(bounds.value) },
                    )
                }
                .clearAndSetSemantics {
                    contentDescription = spoken
                    onClick { open(bounds.value); true }
                    onLongClick { menu(bounds.value); true }
                    customActions = listOf(CustomAccessibilityAction(saveLabel) { save(); true }) + extraActions.map { (label, run) -> CustomAccessibilityAction(label) { run(); true } }
                },
        ) {
            FeedCardFace(article, kind, picture)
            // 保存した記事の印
            Box(
                Modifier
                    .align(if (kind == FeedOrder.Kind.Hero && picture != null) Alignment.TopEnd else Alignment.BottomEnd)
                    .padding(Spacing.s)
                    .size(Dimens.feedSavedBadge)
                    .graphicsLayer { scaleX = badge.coerceAtLeast(0f); scaleY = scaleX; rotationZ = (1f - badge) * -90f; alpha = if (badge > 0.01f) 1f else 0f }
                    .background(colors.primary, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_huge_bookmark), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(Dimens.smallIcon)) }
        }
    }
}

/** 写真の上の文字と、覆う濃さ。濃さの下限は、設定の透過効果の不透明度。 */
@Composable
private fun rememberPhotoInk(photo: FeedPictures.Photo, least: Float): PhotoInk {
    val colors = MaterialTheme.colorScheme
    val floor = maxOf(least, menuSpec().opacity)
    return remember(photo, colors, floor) {
        val themeDark = colors.surface.luminance() < 0.5f
        photoInk(Color(photo.dark), Color(photo.light), inkOnDark = if (themeDark) colors.onSurface else colors.surface, inkOnLight = if (themeDark) colors.surface else colors.onSurface, themeDark, floor)
    }
}

/** 角はカードの形で切るので、面は四角でよい。 */
private val SquareShape = RoundedCornerShape(0.dp)

/** 小さい行は続けて並ぶので、写真の色はうっすらに留める。 */
private const val FEED_ROW_VEIL = 0.55f

/** 大きい写真の縦横の比（共有用の画像の決まりの 1.91:1 に近く、文字が切れにくい）。 */
internal const val FEED_HERO_RATIO = 1.78f

/** 角の丸み（まとまりの外と中）。 */
internal val FEED_CORNER = 28.dp
internal val FEED_CORNER_INNER = 8.dp


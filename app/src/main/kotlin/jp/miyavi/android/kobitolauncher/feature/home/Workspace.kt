package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.animate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Stable
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperRect
import androidx.compose.ui.graphics.drawscope.clipRect
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import kotlin.math.roundToInt

/**
 * ランチャーで選んだ壁紙を自分で描く（research R1・R2。Haze の透かす元）。位置はページ送りの割合だけから決め、ガラスの下の絵と
 * 面の外の絵がずれない（SC-005）。毎フレームの値は描画の中で読む。
 */
@Composable
fun WallpaperLayer(image: ImageBitmap, at: () -> Float, dim: Float, modifier: Modifier = Modifier, revealKey: Any? = null) {
    val scrim = MaterialTheme.colorScheme.scrim
    val removed = rememberAnimationsRemoved()
    // 壁紙が変わったら（壁紙の ID が変わったとき。ぼかしの段を変えただけでは出さない）、新しい壁紙が画面の真ん中から
    // 円く広がりながら、ふわっと濃くなって入れ替わる（マスター指定 2026-12-19）。大きい面なので弾ませない（AGENTS.md 2.8）
    var base by remember { mutableStateOf(image) }
    var incoming by remember { mutableStateOf<ImageBitmap?>(null) }
    var shownKey by remember { mutableStateOf(revealKey) }
    val reveal = remember { Animatable(1f) }
    LaunchedEffect(image, revealKey) {
        // 絵と ID は一組で届く。広がる途中で元の絵に戻ったら、途中の絵を片付ける（閉じた後も、円の中に残った。コードレビュー 2026-12-26）
        if (revealKey == shownKey && incoming == null || image === base || removed) {
            shownKey = revealKey; base = image; incoming = null
            return@LaunchedEffect
        }
        // 広がっている途中で、同じ壁紙のぼかしの段だけ変わった・絵のまま ID だけ変わった（決めた）なら、続きから広げる
        // （ぼかしを動かすたびに、前の壁紙から広がり直した。コードレビュー 2026-12-26）
        val going = incoming != null && (revealKey == shownKey || image === incoming)
        shownKey = revealKey
        incoming = image
        if (!going) reveal.snapTo(0f)
        reveal.animateTo(1f, LargeMotionScheme.slowSpatialSpec())
        base = image
        incoming = null
    }
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val maxRadius = kotlin.math.hypot(size.width, size.height) / 2f
            val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            val layerPaint = androidx.compose.ui.graphics.Paint()
            onDrawBehind {
                val fraction = at()
                fun drawWallpaper(img: ImageBitmap, alpha: Float = 1f) {
                    val r = wallpaperRect(img.width, img.height, size, fraction)
                    drawImage(img, dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()), dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()), alpha = alpha)
                }
                drawWallpaper(base)
                val next = incoming
                if (next != null) {
                    val p = reveal.value.coerceIn(0f, 1f)
                    // 広がる円の縁はぼかして柔らかく（くっきりした輪にしない）。円の中だけを残す
                    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), layerPaint)
                    drawWallpaper(next, alpha = (p * REVEAL_FADE_SPEED).coerceAtMost(1f))
                    val r = (maxRadius * p * REVEAL_OVERSHOOT).coerceAtLeast(1f)
                    drawCircle(
                        brush = androidx.compose.ui.graphics.Brush.radialGradient(
                            0f to androidx.compose.ui.graphics.Color.Black,
                            REVEAL_SOFT_EDGE to androidx.compose.ui.graphics.Color.Black,
                            1f to androidx.compose.ui.graphics.Color.Transparent,
                            center = center, radius = r,
                        ),
                        radius = r, center = center,
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                    drawContext.canvas.restore()
                }
                if (dim > 0f) drawRect(scrim.copy(alpha = dim))
            }
        },
    )
}

/** 広い画面で、壁紙がぼけている所（横の範囲・濃さ）。[soft] は折り目の側の端（-1 は左、1 は右、0 は無し）で、そこへ向かって晴れる。 */
class DepthZone(val from: Float, val to: Float, val alpha: Float, val soft: Int)

/** 広い画面の、面ごとのぼけた壁紙（[WallpaperDepthLayer] の、画面の一部だけの版）。[image] が無ければ [scrimAlpha] の濃さで暗くする。 */
@Composable
fun PaneDepthLayer(image: ImageBitmap?, at: () -> Float, dim: Float, scrimAlpha: Float, zones: () -> List<DepthZone>, modifier: Modifier = Modifier, veil: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent) {
    val scrim = MaterialTheme.colorScheme.scrim
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val paint = androidx.compose.ui.graphics.Paint()
            val fade = CREASE_FADE.toPx()
            onDrawBehind {
                for (z in zones()) {
                    if (z.alpha <= 0f || z.to - z.from < 1f) continue
                    val area = androidx.compose.ui.geometry.Rect(z.from, 0f, z.to, size.height)
                    paint.alpha = z.alpha.coerceIn(0f, 1f)
                    drawContext.canvas.saveLayer(area, paint)
                    clipRect(area.left, area.top, area.right, area.bottom) {
                        if (image != null) {
                            val r = wallpaperRect(image.width, image.height, size, at())
                            drawImage(image, dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()), dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()))
                            if (dim > 0f) drawRect(scrim.copy(alpha = dim))
                            if (veil.alpha > 0f) drawRect(veil)
                        } else drawRect(scrim.copy(alpha = scrimAlpha))
                        // 折り目へ向かって晴れていく（面の境目に、まっすぐな線を出さない）
                        if (z.soft != 0) {
                            val edge = if (z.soft > 0) area.right else area.left
                            val inner = edge - z.soft * fade.coerceAtMost(area.width)
                            drawRect(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(0f to androidx.compose.ui.graphics.Color.Black, 0.5f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f), 1f to androidx.compose.ui.graphics.Color.Transparent, startX = inner, endX = edge),
                                topLeft = area.topLeft, size = area.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        }
                    }
                    drawContext.canvas.restore()
                }
            }
        },
    )
}

/** ぼけた面が、折り目へ向かって晴れる幅。 */
private val CREASE_FADE = 72.dp

/** 新しい壁紙が濃くなる速さ（広がる割合に対する倍率）と、円の縁の柔らかい所・広げきる大きさ（縁のぼけの分だけ大きく）。 */
private const val REVEAL_FADE_SPEED = 1.6f
private const val REVEAL_SOFT_EDGE = 0.8f
private const val REVEAL_OVERSHOOT = 1.25f

/**
 * アプリ一覧の後ろのぼけた壁紙。ぼかし済みの絵を開く割合 [progress] の濃さで重ねるだけ（毎フレームぼかさない）。
 * 透かす元（haze）には入れない（ドックや検索欄のガラスを毎フレーム描き直さない）。
 */
@Composable
fun WallpaperDepthLayer(image: ImageBitmap, at: () -> Float, dim: Float, progress: () -> Float, modifier: Modifier = Modifier, veil: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent) {
    val scrim = MaterialTheme.colorScheme.scrim
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            onDrawBehind {
                val p = progress()
                if (p <= 0f) return@onDrawBehind
                val r = wallpaperRect(image.width, image.height, size, at())
                drawImage(
                    image,
                    dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
                    dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()),
                    alpha = p,
                )
                // 下の壁紙と同じ暗さを保つ
                if (dim > 0f) drawRect(scrim.copy(alpha = dim * p))
                if (veil.alpha > 0f) drawRect(veil, alpha = p.coerceIn(0f, 1f))
            }
        },
    )
}

/** システムの壁紙の横の位置（0〜1。setWallpaperOffsets）。「ページに合わせて壁紙を動かす」がオフなら真ん中で止める。 */
fun wallpaperFraction(travel: WallpaperTravel, scroll: Boolean): Float = if (scroll) travel.at() else WALLPAPER_CENTER

/** 壁紙を動かさないときの位置。 */
const val WALLPAPER_CENTER = 0.5f

/**
 * 壁紙の端から端までを、何回のページ送りで動かすか。少なくても 4 ページあるとみなす（Pixel のホームと同じ）。実際の数で割ると、ページが増えた・
 * 減っただけで、残ったページの壁紙の位置が動いた（マスター指摘 2026-12-26）。[pages] は実際にあるページの数で、ドラッグの間だけ足す空のページは
 * 数えない（2 ページ目より後で物を持ち上げている間だけずれた。同日）。[shown] は一度に見えるページの数。
 */
fun wallpaperSpan(pages: Int, shown: Int): Int = (pages - shown).coerceAtLeast(WALLPAPER_LEAST_PAGES - 1)
private const val WALLPAPER_LEAST_PAGES = 4

/**
 * 壁紙の横の位置（0〜1）。ページの数が変わって位置の決まりが替わったら、見えていた位置から滑らかに寄せる。分母だけを動かすと、最後のページを
 * 消したとき、ページが詰まった瞬間に一度逆へ飛んで戻った（コードレビュー 2026-12-26）。ページ送りの動きは、そのまま足される。
 * 1 面と 2 面の切り替えでは、見せるページが決まる（[release]）まで動かさない。前のページのまま差を取ると、行き過ぎて戻った（同上）。
 * [page] は今のページ（途中の値も）、[span] は [wallpaperSpan]、[last] はいちばん後ろのページ。
 */
@Stable
class WallpaperTravel(private val page: () -> Float, span: Float, last: Float, private var two: Boolean) {
    private var span by mutableFloatStateOf(span)
    private var last by mutableFloatStateOf(last)
    private var slack by mutableFloatStateOf(0f)
    /** 止めている位置。止めていなければ null。 */
    private var held by mutableStateOf<Float?>(null)
    val holding: Boolean get() = held != null
    /** [release] で放した回数。止めて放すまでが 1 コマの中で終わっても、寄せ始められるように数える。 */
    var releases by mutableIntStateOf(0)
        private set

    /** ページが詰まる前でも後でも同じ値になるように、いちばん後ろのページで止める。 */
    private fun raw(span: Float, last: Float) = (page().coerceIn(0f, last) / span).coerceIn(0f, 1f)
    fun at(): Float = held ?: (raw(span, last) + slack).coerceIn(0f, 1f)

    /** 決まりを替える。見えている位置は、この時点では動かない。 */
    fun change(span: Float, last: Float, two: Boolean) {
        if (span == this.span && last == this.last && two == this.two) return
        Snapshot.withoutReadObservation {
            if (two != this.two) held = at()
            else if (held == null) slack = at() - raw(span, last)
        }
        this.span = span
        this.last = last
        this.two = two
    }

    /** 見せるページが決まった。止めていた位置との差を、[settle] が寄せる。 */
    fun release() = Snapshot.withoutReadObservation { held?.let { slack = it - raw(span, last); held = null; releases++ }; Unit }

    /** 残った差を 0 へ寄せる。 */
    suspend fun settle(animate: Boolean) {
        if (holding) return
        if (!animate) slack = 0f
        else if (slack != 0f) animate(slack, 0f, animationSpec = LargeMotionScheme.defaultSpatialSpec()) { v, _ -> slack = v }
    }
}

/**
 * 格子（FR-002）。各要素の位置は Animatable で持ち、場所を空ける・置いたときの移動はばねで動かす（FR-044）。
 * 位置は offset のラムダで読むので、動きの間に再構成しない。
 */
@Composable
fun HomeGrid(
    items: List<HomeItem>,
    cols: Int,
    rows: Int,
    displaced: Map<Long, Cell>,
    modifier: Modifier = Modifier,
    /** 同じ要素とみなす番号。編集中のスタックは、先頭が変わって id が変わっても同じ要素として扱う。 */
    keyOf: (HomeItem) -> Long = { it.id },
    /** ほどけて、このアプリだけが残った大のフォルダ（その姿から縮みながら変わる）。 */
    meltedFrom: (HomeItem) -> FolderItem? = { null },
    /** 格子の中の、左端と真ん中の高さ（px）にある物を動かす（フィードに場所を譲る）。描く所で呼ぶ。 */
    move: androidx.compose.ui.graphics.GraphicsLayerScope.(left: Float, y: Float) -> Unit = { _, _ -> },
    content: @Composable (item: HomeItem, cellWidth: Dp, cellHeight: Dp) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val removed = rememberAnimationsRemoved()
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val cellW = maxWidth / cols
        val cellH = maxHeight / rows
        val cellWpx = with(density) { cellW.toPx() }
        val cellHpx = with(density) { cellH.toPx() }
        for (item in items) {
            key(keyOf(item)) {
                val cell = displaced[item.id] ?: item.cell
                val target = IntOffset((cell.x * cellWpx).roundToInt(), (cell.y * cellHpx).roundToInt())
                val position = remember { Animatable(target, IntOffset.VectorConverter) }
                LaunchedEffect(target) {
                    if (removed) position.snapTo(target) else position.animateTo(target, motion.defaultSpatialSpec())
                }
                // フォルダの小・大の切り替えは、元の矩形から新しい矩形へばねで広がる・縮む（急に変わっていた。マスター指摘 2026-12-22）。
                // 置き場所は新しい大きさで決め、見た目だけを描く所で縮めて元の矩形に合わせる（毎フレーム並べ直さない）
                val boxSize = androidx.compose.ui.geometry.Size(cellWpx * item.span.w, cellHpx * item.span.h)
                val former = remember { meltedFrom(item) }
                val drawnSize = remember { Animatable(former?.let { androidx.compose.ui.geometry.Size(cellWpx * it.span.w, cellHpx * it.span.h) } ?: boxSize, androidx.compose.ui.geometry.Size.VectorConverter) }
                LaunchedEffect(boxSize) {
                    // ウィジェットは縮むときは枠がもう小さいので、すぐ合わせる
                    val growing = boxSize.width > drawnSize.value.width || boxSize.height > drawnSize.value.height
                    if (removed || !(item is FolderItem || former != null || item is WidgetItem && growing)) drawnSize.snapTo(boxSize)
                    else drawnSize.animateTo(boxSize, motion.defaultSpatialSpec())
                }
                // フォルダの大・小の入れ替わりは、前の姿が同じ矩形のまま薄れ、新しい姿が濃くなる（1 つのフォルダが形を変えて見える）
                val last = remember { arrayOf(former) }
                val swap = remember((item as? FolderItem)?.large) {
                    last[0]?.takeIf { !removed && (item !is FolderItem || it.large != item.large) }?.let { FolderSwap(it) }
                }
                SideEffect { last[0] = item as? FolderItem }
                LaunchedEffect(swap) {
                    swap?.fade?.animateTo(1f, motion.defaultEffectsSpec())
                    swap?.done = true
                }
                Box(
                    Modifier
                        .offset { position.value }
                        .size(cellW * item.span.w, cellH * item.span.h)
                        .graphicsLayer {
                            move(position.value.x.toFloat(), position.value.y + size.height / 2f)
                            // 大きくしたウィジェットは、新しい大きさで描いて、前の大きさから切り抜きを広げる（引き伸ばすと文字が歪む）
                            val d = drawnSize.value
                            // 1px 未満の差は枠の大きさの端数（止まっていても切り抜かれたままになり、面の影が枠の形に途切れた。マスター指摘 2026-12-25）
                            if (item is WidgetItem && (size.width - d.width >= 1f || size.height - d.height >= 1f)) {
                                clip = true
                                shape = RevealShape(d)
                            }
                        },
                ) {
                    if (swap != null && !swap.done) {
                        val before = swap.before
                        val beforeSize = androidx.compose.ui.geometry.Size(cellWpx * before.span.w, cellHpx * before.span.h)
                        Box(
                            Modifier
                                // 小にするときは箱より大きい。縮めずに左上から置く
                                .wrapContentSize(Alignment.TopStart, unbounded = true)
                                .size(cellW * before.span.w, cellH * before.span.h)
                                .graphicsLayer {
                                    stretchTo(drawnSize.value, beforeSize)
                                    alpha = 1f - swap.fade.value.coerceIn(0f, 1f)
                                },
                            contentAlignment = Alignment.Center,
                        ) { content(before, cellW, cellH) }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (item is FolderItem) stretchTo(drawnSize.value, boxSize)
                                alpha = swap?.fade?.value?.coerceIn(0f, 1f) ?: 1f
                            },
                        contentAlignment = Alignment.Center,
                    ) { content(item, cellW, cellH) }
                }
            }
        }
    }
}

/** フォルダの大・小の入れ替わり（[before] は前の姿、[fade] は 0 → 1）。 */
@Stable
private class FolderSwap(val before: FolderItem) {
    val fade = Animatable(0f)
    var done by mutableStateOf(false)
}

/** 左上を起点に、大きさ [from] の中身を [to] の大きさに見せる。 */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.stretchTo(to: androidx.compose.ui.geometry.Size, from: androidx.compose.ui.geometry.Size) {
    if (to == from || from.width <= 0f || from.height <= 0f) return
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
    scaleX = to.width / from.width
    scaleY = to.height / from.height
}

/** 左上から [shown] の大きさまでを見せる切り抜き。 */
private class RevealShape(private val shown: androidx.compose.ui.geometry.Size) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        androidx.compose.ui.graphics.Outline.Rectangle(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, shown))
}

/** ページの点。今のページは横に長い形で示す（色だけに頼らない。AGENTS.md 2.2）。 */
@Composable
fun PageIndicator(
    pager: PagerState,
    modifier: Modifier = Modifier,
    /** 点の色。面の上ならその面の文字の色、壁紙の上なら壁紙に合わせた色（wallpaperInk）。 */
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    /** 左端のフィードを使う設定か。1 ページだけでも場所を取っておく（つながったときに格子の大きさが変わらないように）。 */
    feedEnabled: Boolean = false,
    /** フィードにつながっていて引き出せる。点の左に印を出す（マスター指定 2026-12-23）。 */
    feedShown: Boolean = false,
    /** 隣のカレンダーを引き出せる。フィードの印と同じ列に、短い縦の線と点の印を出す。 */
    calendarShown: Boolean = false,
    /** カレンダーがフィードの手前（点に近い側）か。 */
    calendarFirst: Boolean = true,
) {
    val count = pager.pageCount
    if (count <= 1 && !feedEnabled) return
    val active = color.copy(alpha = INDICATOR_ACTIVE_ALPHA)
    val idle = color.copy(alpha = INDICATOR_IDLE_ALPHA)
    val d = Dimens.pageIndicatorDot
    val pill = d * INDICATOR_PILL
    val step = d * INDICATOR_STEP
    val width = step * (count - 1) + pill
    val pages = androidx.compose.ui.res.stringResource(jp.miyavi.android.kobitolauncher.R.string.page_indicator_cd, pager.currentPage + 1, count)
    val feedHint = androidx.compose.ui.res.stringResource(jp.miyavi.android.kobitolauncher.R.string.page_indicator_feed_cd)
    val calendarHint = androidx.compose.ui.res.stringResource(jp.miyavi.android.kobitolauncher.R.string.page_indicator_calendar_cd)
    // 右へ引いて、すぐ出る方を読み上げる
    val description = if (calendarShown && (calendarFirst || !feedShown)) "$pages, $calendarHint" else if (feedShown) "$pages, $feedHint" else pages
    // 今のページは横に長い形（色だけに頼らない。AGENTS.md 2.2）。指に付いて動き、ページの間では前を先に伸ばしてから
    // 後ろを引き寄せる（尺取り虫のように。M3 Expressive。マスター指定 2026-12-19）。値は描く所で読み、再構成しない
    androidx.compose.foundation.layout.Row(
        modifier.height(d).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
    val motion = MaterialTheme.motionScheme
    @Composable
    fun Mark(shown: Boolean, width: androidx.compose.ui.unit.Dp, end: androidx.compose.ui.unit.Dp, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) = androidx.compose.animation.AnimatedVisibility(
        shown,
        enter = androidx.compose.animation.expandHorizontally(motion.defaultSpatialSpec(), clip = false) + androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()),
        exit = androidx.compose.animation.shrinkHorizontally(motion.defaultSpatialSpec(), clip = false) + androidx.compose.animation.fadeOut(motion.fastEffectsSpec()),
        label = "sideMark",
    ) { Spacer(Modifier.padding(end = end).size(width, d).drawBehind(draw)) }
    val beforeDots = step - (pill + d) / 2
    val feedMark = @Composable {
        // 二本線（長い行と短い行。案 E。マスター選択 2026-12-23。モック kobitolauncher-feed-mark）。高さも濃さも点と同じにして、列を乱さない
        Mark(feedShown, d * FEED_MARK_WIDTH, if (calendarShown && calendarFirst) step - d else beforeDots) {
            val line = size.height * FEED_MARK_LINE
            val corner = androidx.compose.ui.geometry.CornerRadius(line / 2f, line / 2f)
            val short = size.width * FEED_MARK_SHORT
            // 行の頭をそろえる（右から左へ書く言語では右）
            val left = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - short else 0f
            drawRoundRect(idle, size = androidx.compose.ui.geometry.Size(size.width, line), cornerRadius = corner)
            drawRoundRect(idle, topLeft = androidx.compose.ui.geometry.Offset(left, size.height - line), size = androidx.compose.ui.geometry.Size(short, line), cornerRadius = corner)
        }
    }
    // カレンダーは角の丸い四角の枠（暦の 1 枚）。点と間違えないよう、塗らない
    val calendarMark = @Composable {
        Mark(calendarShown, d, if (feedShown && !calendarFirst) step - d else beforeDots) {
            val line = size.height * FEED_MARK_LINE * CALENDAR_MARK_LINE
            drawRoundRect(
                idle, androidx.compose.ui.geometry.Offset(line / 2f, line / 2f), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
                androidx.compose.ui.geometry.CornerRadius(size.height * 0.28f), style = androidx.compose.ui.graphics.drawscope.Stroke(line),
            )
        }
    }
    // 点に近い方が、先に出る面
    if (calendarFirst) { feedMark(); calendarMark() } else { calendarMark(); feedMark() }
    if (count > 1 || feedShown || calendarShown) Spacer(
        Modifier
            .size(width, d)
            .drawBehind {
                val dotR = d.toPx() / 2f
                val stepPx = step.toPx()
                val half = pill.toPx() / 2f
                val y = size.height / 2f
                fun centerOf(i: Float) = half + i * stepPx
                val pos = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, (count - 1).toFloat())
                val from = kotlin.math.floor(pos)
                val f = pos - from
                // 前の端は前半で、後ろの端は後半で次のページへ
                val head = centerOf(from + (f * 2f).coerceAtMost(1f))
                val tail = centerOf(from + (f * 2f - 1f).coerceAtLeast(0f))
                for (i in 0 until count) {
                    val c = centerOf(i.toFloat())
                    if (c < tail - half || c > head + half) drawCircle(idle, dotR, androidx.compose.ui.geometry.Offset(c, y))
                }
                drawRoundRect(
                    active,
                    topLeft = androidx.compose.ui.geometry.Offset(tail - half, 0f),
                    size = androidx.compose.ui.geometry.Size(head - tail + half * 2f, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(dotR, dotR),
                )
            },
    )
    }
}

/** 点の濃さと、今のページの長さ・点の間隔（点の大きさに対する倍率）。 */
private const val INDICATOR_ACTIVE_ALPHA = 0.9f
private const val INDICATOR_IDLE_ALPHA = 0.35f
/** フィードの印（二本線）の幅（点の大きさに対する倍率）・1 本の太さ（高さに対する割合）・短い行の長さ（幅に対する割合）。 */
private const val FEED_MARK_WIDTH = 4f / 3f
private const val FEED_MARK_LINE = 0.38f
/** カレンダーの印の枠の太さ（フィードの印の線に対して）。 */
private const val CALENDAR_MARK_LINE = 0.7f
private const val FEED_MARK_SHORT = 0.625f
private const val INDICATOR_PILL = 3f
private const val INDICATOR_STEP = 2.6f

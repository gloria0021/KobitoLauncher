package jp.miyavi.android.genericlauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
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
import jp.miyavi.android.genericlauncher.core.designsystem.Dimens
import jp.miyavi.android.genericlauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.genericlauncher.core.model.Cell
import jp.miyavi.android.genericlauncher.core.model.HomeItem
import kotlin.math.roundToInt

/**
 * ランチャーで選んだ壁紙を自分で描く（research R1・R2。Haze の透かす元）。位置はページ送りの割合だけから決め、ガラスの下の絵と
 * 面の外の絵がずれない（SC-005）。毎フレームの値は描画の中で読む。
 */
@Composable
fun WallpaperLayer(image: ImageBitmap, pager: PagerState, dim: Float, scroll: Boolean, modifier: Modifier = Modifier) {
    val scrim = MaterialTheme.colorScheme.scrim
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val scale = size.height / image.height
            val drawW = image.width * scale
            onDrawBehind {
                val fraction = wallpaperFraction(pager, scroll)
                val dx = if (drawW > size.width) -(drawW - size.width) * fraction else (size.width - drawW) / 2f
                drawImage(
                    image,
                    dstOffset = IntOffset(dx.roundToInt(), 0),
                    dstSize = IntSize(drawW.roundToInt(), size.height.roundToInt()),
                )
                if (dim > 0f) drawRect(scrim.copy(alpha = dim))
            }
        },
    )
}

/**
 * アプリ一覧の後ろのぼけた壁紙。ぼかし済みの絵を開く割合 [progress] の濃さで重ねるだけ（毎フレームぼかさない）。
 * 透かす元（haze）には入れない（ドックや検索欄のガラスを毎フレーム描き直さない）。
 */
@Composable
fun WallpaperDepthLayer(image: ImageBitmap, pager: PagerState, scroll: Boolean, dim: Float, progress: () -> Float, modifier: Modifier = Modifier) {
    val scrim = MaterialTheme.colorScheme.scrim
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val scale = size.height / image.height
            val drawW = image.width * scale
            onDrawBehind {
                val p = progress()
                if (p <= 0f) return@onDrawBehind
                val fraction = wallpaperFraction(pager, scroll)
                val dx = if (drawW > size.width) -(drawW - size.width) * fraction else (size.width - drawW) / 2f
                drawImage(
                    image,
                    dstOffset = IntOffset(dx.roundToInt(), 0),
                    dstSize = IntSize(drawW.roundToInt(), size.height.roundToInt()),
                    alpha = p,
                )
                // 下の壁紙と同じ暗さを保つ
                if (dim > 0f) drawRect(scrim.copy(alpha = dim * p))
            }
        },
    )
}

/** システムの壁紙の横の位置（0〜1。setWallpaperOffsets）。「ページに合わせて壁紙を動かす」がオフなら真ん中で止める。 */
fun wallpaperFraction(pager: PagerState, scroll: Boolean): Float = if (scroll) pagerFraction(pager) else WALLPAPER_CENTER

/** 壁紙を動かさないときの位置。 */
const val WALLPAPER_CENTER = 0.5f

/** ページ送りの割合（0〜1）。システムの壁紙と同じ規則（1 ページなら 0）。 */
fun pagerFraction(pager: PagerState): Float {
    val count = pager.pageCount
    if (count <= 1) return 0f
    return ((pager.currentPage + pager.currentPageOffsetFraction) / (count - 1)).coerceIn(0f, 1f)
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
            key(item.id) {
                val cell = displaced[item.id] ?: item.cell
                val target = IntOffset((cell.x * cellWpx).roundToInt(), (cell.y * cellHpx).roundToInt())
                val position = remember { Animatable(target, IntOffset.VectorConverter) }
                LaunchedEffect(target) {
                    if (removed) position.snapTo(target) else position.animateTo(target, motion.defaultSpatialSpec())
                }
                Box(
                    Modifier
                        .offset { position.value }
                        .size(cellW * item.span.w, cellH * item.span.h),
                    contentAlignment = Alignment.Center,
                ) { content(item, cellW, cellH) }
            }
        }
    }
}

/** ページの点。今のページは横に長い形で示す（色だけに頼らない。AGENTS.md 2.2）。 */
@Composable
fun PageIndicator(pager: PagerState, modifier: Modifier = Modifier) {
    if (pager.pageCount <= 1) return
    val current = pager.currentPage
    val colors = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(pager.pageCount) { i ->
            val active = i == current
            Box(
                Modifier
                    .size(width = if (active) Dimens.pageIndicatorDot * 3 else Dimens.pageIndicatorDot, height = Dimens.pageIndicatorDot)
                    .graphicsLayer { alpha = if (active) 1f else 0.6f }
                    .background(colors.onSurface.copy(alpha = if (active) 0.9f else 0.5f), CircleShape),
            )
        }
    }
}

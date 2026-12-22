package jp.miyavi.android.kobitolauncher.feature.widgets

import android.appwidget.AppWidgetProviderInfo
import android.util.SizeF
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import jp.miyavi.android.kobitolauncher.core.widgets.WidgetTypefaces
import jp.miyavi.android.kobitolauncher.core.widgets.BackingShape
import jp.miyavi.android.kobitolauncher.core.widgets.WidgetBacking
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlin.math.ceil

/** システムのウィジェットの角丸に合わせる。 */
@Composable
fun widgetShape(): RoundedCornerShape = RoundedCornerShape(dimensionResource(android.R.dimen.system_app_widget_background_radius))

/**
 * 置いたウィジェット（FR-021・022）。台は敷かない（マスター指定 2026-12-18）。
 * [translucent]（ウィジェットに透過効果を適用する）がオンなら、ウィジェットの背景を設定の不透明度（既定 50%）にし、
 * その背景とぴったり同じ所にだけ透過効果を敷く（壁紙だけを透かす。はみ出した縁は作らない）。
 * 長押しはホストビューで拾い、ランチャーのメニューとドラッグへ渡す。
 */
@Composable
fun WidgetFrame(
    item: WidgetItem,
    widthDp: Dp,
    heightDp: Dp,
    translucent: Boolean,
    /** 背景の不透明度（%）。 */
    opacityPercent: Int,
    onLongPress: (rootBounds: androidx.compose.ui.geometry.Rect, pointerInRoot: Offset) -> Unit,
    modifier: Modifier = Modifier,
    /** 押した（長押しでない）。アプリを開く動きに使う。 */
    onTap: () -> Unit = {},
    /** 「カスタムフォントを適用」のときのフォント名（Google Fonts）。null なら元のフォント。 */
    fontName: String? = null,
    /** スタックの後ろのウィジェット（画面から外さずに隠す。外すと一覧のウィジェットの中身の取得が止まり、指も取らない）。 */
    visible: Boolean = true,
) {
    val context = LocalContext.current
    // フォントは裏で取り、取れたら当てる（取れるまで・取れないときは元のフォント）
    val typeface by produceState(fontName?.let { WidgetTypefaces.peek(it) }, fontName) {
        value = fontName?.let { WidgetTypefaces.get(context, it) }
    }
    val host = context.launcherApp.widgets
    val shape = widgetShape()
    // 位置は再構成をまたいで 1 つの入れ物に持つ。ローカルの var にしていたので、再構成（ウィジェットの中身が変わって背景を
    // 測り直したときなど）のたびに Rect.Zero に戻り、位置が変わらないと測り直されず、長押しのメニューが左上に出ていた（マスター指摘 2026-12-19）
    // 位置ではなく座標系を持ち、押したときに測る（ホームが縮んでいる間に置くと、拡大率の変化では測り直されず、古い矩形で重ねの判定が外れた）
    val coordsRef = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    var background by remember(item.appWidgetId) { mutableStateOf<WidgetBacking?>(null) }
    val density = LocalDensity.current
    Box(
        modifier
            .fillMaxSize()
            .padding(Spacing.xs)
            .onGloballyPositioned { coordsRef[0] = it },
    ) {
        val backing = background
        // 置き直しの合図が変わったら面を作り直し、映す壁紙の場所を測り直す（スタックの編集の後、映す場所がずれて暗く沈んでいた。
        // 透過効果は置き直されたときにしか場所を測らない。マスター指摘 2026-12-22）
        if (translucent && backing != null && backing.shape != BackingShape.Empty) androidx.compose.runtime.key(LocalWidgetGlassEpoch.current) {
            val bg = backing.bounds
            val mask = (backing.shape as? BackingShape.Shaped)?.mask
            val maskImage = remember(mask) { mask?.asImageBitmap() }
            with(density) {
                Box(
                    Modifier
                        .offset { IntOffset(bg.left.toInt(), bg.top.toInt()) }
                        .size(bg.width().toDp(), bg.height().toDp())
                        // 丸・雲形の背景は、その形で面を切り抜く（四角の縁を出さない）
                        .maskedBy(maskImage)
                        // メニューと同じ濃さ。壁紙だけを映す（自分の上のウィジェットは映さない。壁紙の層が無ければ色味だけ）
                        .glassSurface(commonSpec(CommonOpacity.menu, GlassSource.WallpaperOnly), shape),
                )
            }
        }

        // 結び直したら（バックアップから戻した直後は未接続）作り直す
        androidx.compose.runtime.key(item.appWidgetId) { AndroidView(
            factory = { ctx -> host.createView(ctx, item.appWidgetId) ?: android.view.View(ctx) },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                (view as? jp.miyavi.android.kobitolauncher.core.widgets.LauncherAppWidgetHostView)?.let { hv ->
                    hv.onBackgroundBounds = { background = it }
                    hv.translucentAlpha = (opacityPercent * 255 + 50) / 100
                    hv.translucent = translucent
                    hv.onLongPress = { x, y ->
                        coordsRef[0]?.takeIf { it.isAttached }?.let { c -> onLongPress(c.boundsInRoot(), c.localToRoot(Offset(x, y))) }
                    }
                    hv.onTap = onTap
                    hv.customTypeface = typeface
                    val w = (widthDp - Spacing.xs * 2).value
                    val h = (heightDp - Spacing.xs * 2).value
                    hv.setSizeIfChanged(SizeF(w, h))
                }
            },
        ) }
    }
}

/** ウィジェットの透過効果の面を作り直す合図（スタックの編集を閉じるたびに増える）。 */
val LocalWidgetGlassEpoch = androidx.compose.runtime.compositionLocalOf { 0 }

/** 提供元の大きさから、格子のセルの数を決める（targetCell があればそれを使う）。 */
fun spanFor(info: AppWidgetProviderInfo, cellWidthPx: Float, cellHeightPx: Float, cols: Int, rows: Int): Pair<Int, Int> {
    val w = if (info.targetCellWidth > 0) info.targetCellWidth else ceil(info.minWidth / cellWidthPx).toInt()
    val h = if (info.targetCellHeight > 0) info.targetCellHeight else ceil(info.minHeight / cellHeightPx).toInt()
    return w.coerceIn(1, cols) to h.coerceIn(1, rows)
}

/** 大きさを変えられる下限（セル）。 */
fun minSpanFor(info: AppWidgetProviderInfo?, cellWidthPx: Float, cellHeightPx: Float): Pair<Int, Int> {
    if (info == null) return 1 to 1
    val minW = if (info.minResizeWidth > 0) info.minResizeWidth else info.minWidth
    val minH = if (info.minResizeHeight > 0) info.minResizeHeight else info.minHeight
    return ceil(minW / cellWidthPx).toInt().coerceAtLeast(1) to ceil(minH / cellHeightPx).toInt().coerceAtLeast(1)
}

/** 面を [mask] の形で切り抜く（null ならそのまま）。面だけを別の層に描いて、形の外を消す。 */
private fun Modifier.maskedBy(mask: ImageBitmap?): Modifier = if (mask == null) this else this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawImage(
            mask,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(mask.width, mask.height),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            blendMode = BlendMode.DstIn,
            filterQuality = FilterQuality.Low,
        )
    }

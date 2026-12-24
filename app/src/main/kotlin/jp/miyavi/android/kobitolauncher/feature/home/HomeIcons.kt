package jp.miyavi.android.kobitolauncher.feature.home

import jp.miyavi.android.kobitolauncher.core.designsystem.FolderSlots
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.key
import androidx.compose.animation.core.animateIntOffsetAsState
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassSource
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import android.content.pm.ShortcutInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.material3.LocalContentColor
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberBoundsRef
import jp.miyavi.android.kobitolauncher.core.designsystem.trackBounds
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderBackShape
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderColors
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate
import jp.miyavi.android.kobitolauncher.core.designsystem.SmallFolderRatio
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.folderColors
import jp.miyavi.android.kobitolauncher.core.designsystem.folderSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.iconPlate
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.CountBadge
import jp.miyavi.android.kobitolauncher.core.designsystem.badgeOffset
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_TARGET_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.LabelShadow
import jp.miyavi.android.kobitolauncher.core.designsystem.composeShape
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.BadgeStyle
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import jp.miyavi.android.kobitolauncher.core.model.ItemAppearance
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 壁紙の明るさがこれより低ければ、透過効果の印を明るい色にする。 */
private const val GLYPH_WALLPAPER_SPLIT = 0.4f

/** 絵は一番大きい設定（130%）の大きさで 1 回だけ描き、表示の大きさは縮めて合わせる。 */
private val ICON_RENDER_SIZE = Dimens.iconBase * 1.3f

@Composable
fun rememberIconSpec(shape: IconShape, style: IconStyle, wallpaper: androidx.compose.ui.graphics.Color? = null): IconSpec {
    val px = with(LocalDensity.current) { ICON_RENDER_SIZE.roundToPx() }
    // テーマアイコンの色は Pixel のホームに合わせる（ライト: 淡い面に灰色の線、ダーク: 暗い面にテーマの淡い色の線）
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val bg = colors.surfaceContainerHighest.toArgb()
    // 透過効果のアイコンの印: 台は壁紙を映すので、テーマの明暗ではなく後ろの壁紙の明るさで明暗を選ぶ
    // （ライトで暗い壁紙のとき、濃い印が沈んだ。マスター指摘 2026-12-18）。色はテーマの文字の色とその反転
    val lightGlyph = if (dark) colors.onSurface else colors.inverseOnSurface
    val darkGlyph = if (dark) colors.inverseOnSurface else colors.onSurface
    val behindDark = wallpaper?.let { it.luminance() < GLYPH_WALLPAPER_SPLIT } ?: dark
    val fg = when (style) {
        IconStyle.Glass -> (if (behindDark) lightGlyph else darkGlyph).toArgb()
        else -> (if (dark) colors.primary else colors.onSurfaceVariant).toArgb()
    }
    val themed = style == IconStyle.Minimal
    val glass = style == IconStyle.Glass
    val aiEra = style == IconStyle.AiEra
    return remember(shape, themed, glass, aiEra, px, bg, fg) { IconSpec(shape, themed, px, bg, fg, glass, aiEra) }
}

@Composable
fun rememberAppIcon(entry: AppEntry?, spec: IconSpec): ImageBitmap? {
    val context = LocalContext.current
    val app = context.launcherApp
    val cache = app.icons
    val dpi = context.resources.displayMetrics.densityDpi
    // 出どころ（差し替え・アイコンパック）を読み終えるまでは描かない（アプリの絵が出てからパックの絵に入れ替わるのを避ける）
    val source by app.iconSource.state.collectAsStateWithLifecycle()
    val src = source
    val key = if (entry != null && src != null) src.keyFor(entry) else null
    val image by produceState(initialValue = key?.let { cache.peek(it, spec) }, key, spec) {
        if (key != null && entry != null && src != null) value = cache.get(key, spec) { src.drawable(entry, dpi, spec.sizePx) }
    }
    return image
}

/** ホームに置いたショートカットの今の姿（名前・絵・使えるか）。 */
data class ShortcutVisual(val label: String, val image: ImageBitmap?, val enabled: Boolean, val disabledMessage: String?)

@Composable
fun rememberShortcutVisual(item: ShortcutItem, spec: IconSpec, version: Int): ShortcutVisual? {
    val context = LocalContext.current
    val app = context.launcherApp
    val visual by produceState<ShortcutVisual?>(initialValue = null, item.packageName, item.shortcutId, spec, version) {
        value = withContext(Dispatchers.IO) {
            val info = app.shortcuts.pinned(item.packageName, item.shortcutId) ?: return@withContext null
            val key = "shortcut:${item.packageName}/${item.shortcutId}@${info.lastChangedTimestamp}"
            val image = app.icons.get(key, spec) { app.shortcuts.icon(info) }
            ShortcutVisual(info.label(), image, info.isEnabled, info.disabledMessage?.toString())
        }
    }
    return visual
}

fun ShortcutInfo.label(): String = (shortLabel ?: longLabel)?.toString().orEmpty()

/** アイコンの大きさ。設定の割合を掛け、セルに入る大きさを上限にする（FR-037）。 */
fun iconSizeFor(appearance: ItemAppearance, cellWidth: Dp, cellHeight: Dp, labelHeight: Dp): Dp {
    val wanted = Dimens.iconBase * (appearance.iconScale / 100f)
    val room = if (appearance.showLabel) cellHeight - labelHeight - Dimens.iconLabelGap - 4.dp else cellHeight - 4.dp
    return min(wanted, min(cellWidth - 8.dp, room)).coerceAtLeast(16.dp)
}

@Composable
fun labelStyle(appearance: ItemAppearance, shadow: Boolean): TextStyle {
    val base = MaterialTheme.typography.labelMedium
    val scaled = base.copy(fontSize = base.fontSize * (appearance.labelScale / 100f), textAlign = TextAlign.Center)
    return if (shadow) {
        scaled.copy(
            shadow = Shadow(MaterialTheme.colorScheme.scrim.copy(alpha = LabelShadow.ALPHA), LabelShadow.offset, LabelShadow.BLUR),
        )
    } else scaled
}

@Composable
fun labelHeightFor(style: TextStyle): Dp = with(LocalDensity.current) { (style.fontSize * 1.45f).toDp() }

/**
 * アイコン 1 つ（絵・名前・件数）。押した反応の縮みは [pressed] から graphicsLayer で掛ける。
 * [mergeTarget] はフォルダの台になっている間、少し大きくする。
 */
@Composable
fun ItemTile(
    image: ImageBitmap?,
    label: String,
    iconSize: Dp,
    style: TextStyle,
    showLabel: Boolean,
    labelColor: androidx.compose.ui.graphics.Color,
    shape: IconShape,
    badge: Int,
    badgeStyle: BadgeStyle,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    mergeTarget: Boolean = false,
    pressed: Boolean = false,
    cover: (@Composable () -> Unit)? = null,
    /** 透過効果のアイコンの台（絵は印だけなので、後ろにガラスの台を敷く）。 */
    plate: IconPlate = IconPlate.None,
    /** アプリ一覧の先頭にピン留めしている（見た目は棚が示すので、読み上げにだけ足す）。 */
    pinned: Boolean = false,
    /** 名前の濃さ（描く所で読む）。 */
    labelAlpha: (() -> Float)? = null,
    /** 絵に掛ける弾み（描く所で読む）。 */
    bump: (() -> Float)? = null,
) {
    val motion = MaterialTheme.motionScheme
    val scale by animateFloatAsState(
        targetValue = when {
            mergeTarget -> FOLDER_TARGET_SCALE
            pressed -> jp.miyavi.android.kobitolauncher.core.designsystem.PRESS_SCALE
            else -> 1f
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "tileScale",
    )
    val named = if (pinned) stringResource(R.string.pinned_cd, label) else label
    val description = if (badge > 0 && badgeStyle != BadgeStyle.None) pluralStringResource(R.plurals.badge_cd, badge, named, badge) else named
    Column(
        modifier = modifier.semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(iconSize).graphicsLayer { val k = scale * (bump?.invoke() ?: 1f); scaleX = k; scaleY = k; alpha = if (dimmed) 0.45f else 1f }) {
            when {
                cover != null -> cover()
                image != null -> Image(image, contentDescription = null, modifier = Modifier.size(iconSize).iconPlate(plate, shape.composeShape()))
                else -> Box(Modifier.size(iconSize).clip(shape.composeShape()).background(MaterialTheme.colorScheme.surfaceVariant))
            }
            CountBadge(
                count = badge,
                style = badgeStyle,
                modifier = Modifier.align(Alignment.TopEnd).offset(badgeOffset(iconSize, shape, badgeStyle).x, badgeOffset(iconSize, shape, badgeStyle).y),
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(Dimens.iconLabelGap))
            Text(
                label,
                style = style,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(iconSize + 24.dp).padding(horizontal = 2.dp)
                    .then(if (labelAlpha == null) Modifier else Modifier.graphicsLayer { alpha = labelAlpha().coerceIn(0f, 1f) }),
            )
        }
    }
}

/**
 * 小のフォルダの表紙（案 A。マスター選択 2026-12-18）。紙のフォルダの形で、後ろの板の左上にタブ、少し下げた前の板に
 * 中の先頭 4 つを小さく並べる（FR-059）。名前はアイコンの下（アプリと同じ）。
 */
@Composable
fun FolderCover(
    folder: FolderItem,
    state: HomeUiState,
    spec: IconSpec,
    size: Dp,
    /** 0 = 1 つ目のアプリのアイコンだけ、1 = フォルダ（描く所で読む）。null ならフォルダ。 */
    morph: (() -> Float)? = null,
    /** 中の小さなアイコンも描く（列が広がる間は、列のほうが描く）。 */
    contents: Boolean = true,
) {
    val colors = folderColors()
    val h = size * SmallFolderRatio.HEIGHT
    val flapH = h * (1f - SmallFolderRatio.FLAP_TOP)
    val tile = flapH * SmallFolderRatio.TILE
    val back = remember(size) {
        FolderBackShape(size * SmallFolderRatio.SHOULDER_WIDTH, size * SmallFolderRatio.RAMP_WIDTH, h * SmallFolderRatio.STEP, size * SmallFolderRatio.CORNER)
    }
    val flapShape = RoundedCornerShape(size * SmallFolderRatio.FLAP_CORNER)
    val fx = LocalFolderFx.current
    // 外へ持ち出しているアプリを除いて詰める。飛び込んでくるアプリは、着くまで場所だけ空ける
    val away = fx?.takenFrom(folder.id)
    val flying = fx?.flying
    val shown = remember(folder.contents, away) { folder.contents.filterNot { it.id == away }.take(FolderSlots.SHOWN) }
    val initial = remember { folder.contents.mapTo(HashSet()) { it.id } }
    val motion = MaterialTheme.motionScheme
    val removed = jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved()
    val sizePx = with(LocalDensity.current) { size.toPx() }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size, h).graphicsLayer {
                val m = morph?.invoke() ?: return@graphicsLayer
                alpha = (m * PLATE_FADE_SPEED).coerceIn(0f, 1f)
                val k = PLATE_FROM + (1f - PLATE_FROM) * m.coerceAtLeast(0f)
                scaleX = k
                scaleY = k
            },
        ) {
            // 後ろの板は上の肩の部分だけ。前の板の下へ入る所は薄れて消える（下や横から覗かない。マスター指摘 2026-12-18）
            val topH = h - flapH
            Box(Modifier.matchParentSize().background(backStrip(colors.back, topH, topH * BACK_FADE_RATIO), back))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(flapH)
                    .align(Alignment.BottomCenter)
                    // 前の板は壁紙を映すガラス（ほかの面と同じ透過効果。マスター指摘 2026-12-18）
                    .glassSurface(folderSpec(), flapShape),
            )
        }
        if (contents) shown.forEachIndexed { i, leaf ->
            key(leaf.id) {
                // 数が変わると、残りがばねで詰まる・場所を空ける
                val target = FolderSlots.offset(i, shown.size) * sizePx
                val at = remember { Animatable(target, Offset.VectorConverter) }
                LaunchedEffect(target) { if (removed) at.snapTo(target) else at.animateTo(target, motion.defaultSpatialSpec()) }
                val appear = rememberAppear(removed || leaf.id in initial || leaf.id == flying)
                Box(
                    Modifier.size(tile).graphicsLayer {
                        // 1 つ目は、フォルダになる・ほどけるとき、アイコンの大きさ・場所との間を行き来する
                        val m = if (i == 0) morph?.invoke() ?: 1f else 1f
                        translationX = at.value.x * m
                        translationY = at.value.y * m
                        val full = sizePx / this.size.width
                        val k = (full + (1f - full) * m) * appear.value.coerceAtLeast(0f)
                        scaleX = k
                        scaleY = k
                        alpha = if (leaf.id == flying) 0f else 1f
                    },
                    // 透過効果のアイコンのときは、中の小さなアイコンも透過効果でそろえる（2026-12-19 改訂。以前は元の絵。マスター指定）
                ) { LeafImage(leaf, state, spec, tile) }
            }
        }
    }
}

/** 後から現れたもの（戻ってきた・隠れていて見えるようになった）は、小さい所からばねで出る。[shown] なら初めからそのまま。 */
@Composable
private fun rememberAppear(shown: Boolean): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val appear = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spec) }
    return appear
}

/** フォルダになる・ほどけるときの、板の始まりの大きさと濃くなる速さ。 */
private const val PLATE_FROM = 0.6f
private const val PLATE_FADE_SPEED = 1.6f

/**
 * 大のフォルダ（2×2。マスター選択 2026-12-18）。タブに名前と件数、前の板に中のアイコン 4 つ（5 個以上なら 3 つと、残りをまとめた「+n」）。
 * 中のアイコンを押すとそのアプリが開き、タブ・「+n」・空いた所を押すとフォルダが開く。長押しはフォルダのメニューとドラッグ。
 */
@Composable
fun LargeFolder(
    folder: FolderItem,
    state: HomeUiState,
    spec: IconSpec,
    /** セルの縁からフォルダまでの余白（ホームのアイコンの格子にそろえる）。 */
    inset: PaddingValues,
    iconLimit: Dp,
    mergeTarget: Boolean,
    onLaunch: (LeafItem, Rect) -> Unit,
    onOpen: (Rect) -> Unit,
    onLongPress: (Rect, Offset) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 中のアイコンの長押し: そのアプリを持ち上げる（フォルダの外へ動かせる）。フォルダごと持ち上げていて、フォルダが
     * アイコンの大きさに縮んで消えたように見えていた（マスター指摘 2026-12-19）。フォルダを動かすのは空いた所・名前の長押し。
     */
    onLeafLongPress: (LeafItem, Rect, Offset) -> Unit = { _, b, p -> onLongPress(b, p) },
    /** 持ち上げている中のアイコン（その場所は空けて見せる）。 */
    hiddenLeafId: Long? = null,
    /** 持ち上げた中のアイコンを、このフォルダの中で置こうとしている番号（ほかのアイコンがばねで場所を空ける）。 */
    dropIndex: Int? = null,
    /** 前の板の 2×2 の区画の範囲（px。[inset] を含む外の縁の左上から）。中へ置くときの吸い込み先に使う。 */
    onSlotArea: (Rect) -> Unit = {},
) {
    val colors = folderColors()
    val motion = MaterialTheme.motionScheme
    val fx = LocalFolderFx.current
    val gulp = fx?.gulpOf(folder.id)
    val away = fx?.takenFrom(folder.id)
    val flying = fx?.flying
    val removed = jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved()
    val initial = remember { folder.contents.take(LARGE_FOLDER_SLOTS).mapTo(HashSet()) { it.id } }
    val scale by animateFloatAsState(if (mergeTarget) LARGE_FOLDER_TARGET_SCALE else 1f, motion.fastSpatialSpec(), label = "largeFolderScale")
    val bounds = rememberBoundsRef()
    val name = folder.name.ifEmpty { stringResource(R.string.folder_unnamed) }
    val nameStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val back = remember { FolderBackShape(FolderDimens.shoulderWidth, FolderDimens.rampWidth, FolderDimens.stepHeight, FolderDimens.corner) }
    val flapShape = RoundedCornerShape(FolderDimens.flapCorner)
    val badgeTotal = FolderRules.badgeTotal(folder) { state.badgeFor(it) }
    val description = if (badgeTotal > 0 && state.settings.badgeStyle != BadgeStyle.None) pluralStringResource(R.plurals.badge_cd, badgeTotal, name, badgeTotal) else name
    Box(
        modifier
            .fillMaxSize()
            .padding(inset)
            .graphicsLayer { val k = scale * (gulp?.value ?: 1f); scaleX = k; scaleY = k }
            .trackBounds(bounds)
            .semantics { contentDescription = description }
            .pointerInput(folder.id) {
                detectTapGestures(
                    onTap = { onOpen(bounds.value) },
                    onLongPress = { p -> bounds.value.let { b -> onLongPress(b, b.topLeft + p) } },
                )
            },
    ) {
        // 後ろの板（左の肩だけ少し持ち上がる。案 B）と、少し下げて重ねた前の板。名前と件数は前の板の左上に小さく
        // 後ろの板は上の肩の部分だけ（前の板の下で薄れて消える。下や横から覗かない）
        Box(Modifier.matchParentSize().background(backStrip(colors.back, FolderDimens.flapTop, FolderDimens.flapTop * BACK_FADE_RATIO), back))
        val flapSpec = folderSpec()
        val nameBand = rememberGlassBand()
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = FolderDimens.flapTop)
                .glassSurface(flapSpec, flapShape)
                .padding(FolderDimens.flapPadding),
        ) {
            Row(
                Modifier.height(FolderDimens.nameHeight).padding(horizontal = FolderDimens.namePadding).glassBand(nameBand),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 名前の明暗は、前の板の後ろに実際に見える色で決める（ライトで暗い壁紙の上で沈んだ。マスター指摘 2026-12-19）
                GlassInk(flapSpec, nameBand) {
                    val ink = LocalContentColor.current
                    val style = nameStyle.onGlass()
                    Text(name, style = style, color = ink.copy(alpha = FolderDimens.NAME_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(FolderDimens.nameGap))
                    Text((folder.contents.size - if (away != null) 1 else 0).toString(), style = style, color = ink.copy(alpha = FolderDimens.COUNT_ALPHA), maxLines = 1)
                }
            }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // 区画は正方形で真ん中に寄せる（アイコンの間と縁までの間を縦横ともそろえる）
            val cellW = min(maxWidth, maxHeight) / 2
            val cellH = cellW
            val originX = (maxWidth - cellW * 2) / 2
            val originY = (maxHeight - cellH * 2) / 2
            val iconSize = min(cellW * FolderDimens.ICON_FILL, iconLimit)
            val layoutDirection = LocalLayoutDirection.current
            val area = with(LocalDensity.current) {
                Rect(
                    Offset(
                        (inset.calculateLeftPadding(layoutDirection) + FolderDimens.flapPadding + originX).toPx(),
                        (inset.calculateTopPadding() + FolderDimens.flapTop + FolderDimens.flapPadding + FolderDimens.nameHeight + originY).toPx(),
                    ),
                    Size((cellW * 2).toPx(), (cellH * 2).toPx()),
                )
            }
            val reportArea by rememberUpdatedState(onSlotArea)
            LaunchedEffect(area) { reportArea(area) }
            // 並べ替えの途中は、置こうとしている所へ移した並びで見せる（離すと同じ並びで確定する。マスター指摘 2026-12-19）
            // 外へ持ち出している間は、残りが詰まる
            val order = remember(folder.contents, hiddenLeafId, dropIndex, away) {
                if (away != null) return@remember folder.contents.filterNot { it.id == away }
                val from = folder.contents.indexOfFirst { it.id == hiddenLeafId }
                if (from < 0 || dropIndex == null) folder.contents
                else folder.contents.toMutableList().apply { add(dropIndex.coerceIn(0, lastIndex), removeAt(from)) }
            }
            val shown = if (order.size > LARGE_FOLDER_SLOTS) order.take(LARGE_FOLDER_SLOTS - 1) else order
            val rest = order.drop(shown.size)
            val motion = MaterialTheme.motionScheme
            val density = LocalDensity.current
            Box(Modifier.fillMaxSize()) {
                shown.forEachIndexed { i, leaf ->
                    key(leaf.id) {
                        // 場所が変わったアイコンは、ばねで新しい区画へ動く
                        val target = with(density) { IntOffset((originX + cellW * (i % 2)).roundToPx(), (originY + cellH * (i / 2)).roundToPx()) }
                        val pos by animateIntOffsetAsState(target, motion.defaultSpatialSpec(), label = "largeFolderSlot")
                        val appear = rememberAppear(removed || leaf.id in initial || leaf.id == flying)
                        Box(
                            Modifier
                                .offset { pos }
                                .size(cellW, cellH)
                                .graphicsLayer {
                                    alpha = if (leaf.id == hiddenLeafId || leaf.id == flying) 0f else 1f
                                    appear.value.coerceAtLeast(0f).let { scaleX = it; scaleY = it }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            LargeFolderIcon(leaf, state, spec, iconSize, onLaunch) { b, p -> onLeafLongPress(leaf, b, p) }
                        }
                    }
                }
                if (rest.isNotEmpty()) {
                    val appear = rememberAppear(removed || folder.contents.size > LARGE_FOLDER_SLOTS && initial.size == LARGE_FOLDER_SLOTS && rest.none { it.id == flying })
                    Box(Modifier.offset(originX + cellW, originY + cellH).size(cellW, cellH).graphicsLayer { appear.value.coerceAtLeast(0f).let { scaleX = it; scaleY = it } }, contentAlignment = Alignment.Center) {
                        MoreTile(rest, state, spec, iconSize, colors)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun LargeFolderIcon(
    leaf: LeafItem,
    state: HomeUiState,
    spec: IconSpec,
    iconSize: Dp,
    onLaunch: (LeafItem, Rect) -> Unit,
    onLongPress: (Rect, Offset) -> Unit,
) {
    val bounds = rememberBoundsRef()
    var pressed by remember { mutableStateOf(false) }
    val (image, label, badge, disabled) = rememberLeafVisual(leaf, state, spec)
    ItemTile(
        image = image,
        label = label,
        iconSize = iconSize,
        style = MaterialTheme.typography.labelMedium,
        showLabel = false,
        labelColor = MaterialTheme.colorScheme.onSurface,
        shape = state.settings.iconShape,
        badge = badge,
        badgeStyle = state.settings.badgeStyle,
        dimmed = disabled,
        pressed = pressed,
        plate = if (spec.glass) IconPlate.Frosted else IconPlate.None,
        modifier = Modifier
            .trackBounds(bounds)
            .pointerInput(leaf.id) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { onLaunch(leaf, bounds.value) },
                    onLongPress = { p -> pressed = false; bounds.value.let { b -> onLongPress(b, b.topLeft + p) } },
                )
            },
    )
}

/** 入りきらない残りをまとめた所（小さく 4 つと「+n」）。押すとフォルダが開く（親のタップ）。 */
@Composable
private fun MoreTile(rest: List<LeafItem>, state: HomeUiState, spec: IconSpec, size: Dp, colors: FolderColors) {
    val tile = size * MORE_TILE
    val gap = size * MORE_GAP
    val shape = RoundedCornerShape(size * SmallFolderRatio.FLAP_CORNER)
    Box(Modifier.size(size).clip(shape).background(colors.back, shape), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.graphicsLayer { alpha = MORE_ICON_ALPHA }) {
            rest.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { leaf -> Box(Modifier.size(tile)) { LeafImage(leaf, state, spec, tile) } }
                    if (row.size == 1) Spacer(Modifier.size(tile))
                }
            }
        }
        Text("+${rest.size}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.onBack)
    }
}

private const val LARGE_FOLDER_TARGET_SCALE = 1.04f
/** 大のフォルダの前の板の区画の数（2×2）。 */
const val LARGE_FOLDER_SLOTS = 4
private const val MORE_TILE = 0.3f
private const val MORE_GAP = 0.08f
private const val MORE_ICON_ALPHA = 0.55f

/** アプリかショートカットの見た目（絵・名前・件数・使えないか）。ホーム・フォルダの中・大のフォルダで同じものを使う。 */
data class LeafVisual(val image: ImageBitmap?, val label: String, val badge: Int, val disabled: Boolean)

@Composable
fun rememberLeafVisual(leaf: LeafItem, state: HomeUiState, spec: IconSpec): LeafVisual = when (leaf) {
    is AppItem -> {
        val entry = state.app(leaf.app)
        LeafVisual(rememberAppIcon(entry, spec), entry?.label.orEmpty(), state.badgeFor(leaf.app.packageName), disabled = false)
    }
    is ShortcutItem -> {
        // 元のアプリが無効にしたショートカットは薄く（FR-051。フォルダの中でも同じ。コードレビュー 2026-12-18）
        val v = rememberShortcutVisual(leaf, spec, state.shortcutsVersion)
        LeafVisual(v?.image, v?.label.orEmpty(), 0, disabled = v?.enabled == false)
    }
}

@Composable
fun LeafImage(leaf: LeafItem, state: HomeUiState, spec: IconSpec, size: Dp) {
    val image = when (leaf) {
        is AppItem -> rememberAppIcon(state.app(leaf.app), spec)
        is ShortcutItem -> rememberShortcutVisual(leaf, spec, state.shortcutsVersion)?.image
    }
    // 透過効果のアイコンは印だけなので、後ろに台を敷く。フォルダの中は面がもう透過効果なので色味だけの台（AGENTS.md 2.5）
    val plate = if (spec.glass) IconPlate.Frosted else IconPlate.None
    if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(size).iconPlate(plate, spec.shape.composeShape()))
}

/** 設定から、その面の名前の見た目の要否。 */
fun LauncherSettings.homeAppearance() = home

/** アプリのアイコンの絵のキャッシュの鍵（版が変われば変わる）。 */
/** キャッシュのキー（出どころを含む。出どころを読む前はアプリの絵のキー）。 */
fun appIconKey(entry: AppEntry, source: jp.miyavi.android.kobitolauncher.core.icons.IconSourceState?): String =
    source?.keyFor(entry) ?: "${entry.componentKey()}@${entry.versionStamp}"

/**
 * 後ろの板の色: 上から [solid]（前の板の上の辺）までは色のまま、そこから [fade] で消える。板は大きさいっぱいの形で描き
 * （右上の角の丸みを前の板と同じにするため）、色だけで消す。
 */
@Composable
private fun backStrip(color: androidx.compose.ui.graphics.Color, solid: Dp, fade: Dp): Brush {
    val d = LocalDensity.current
    val s = with(d) { solid.toPx() }
    val e = s + with(d) { fade.toPx() }
    return Brush.verticalGradient(0f to color, (s / e) to color, 1f to color.copy(alpha = 0f), startY = 0f, endY = e)
}

/** 前の板の下で後ろの板が消えるまでの長さ（前の板の上の辺までの高さに対する割合）。 */
private const val BACK_FADE_RATIO = 0.6f

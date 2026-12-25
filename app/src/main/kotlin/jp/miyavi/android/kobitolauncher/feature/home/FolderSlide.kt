package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.model.BadgeStyle
import jp.miyavi.android.kobitolauncher.core.designsystem.CardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.CountBadge
import jp.miyavi.android.kobitolauncher.core.designsystem.FALLBACK_OPACITY
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_SLIDE_STAY_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.ReportWindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.badgeOffset
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.drawFreeSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.effectiveColor
import jp.miyavi.android.kobitolauncher.core.designsystem.folderColors
import jp.miyavi.android.kobitolauncher.core.designsystem.glassMark
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.plainSurfaceColor
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 小のフォルダを長押しして、中のアプリをなぞって選ぶ（specs/004-smart-folder。マスター指定 2026-12-24）。
 * 長押しで [SlideRow] が広がり、指を離すと選んだアプリが開く。格子の外まで上か下へ大きく引き出すと、フォルダとして持ち上がる。
 * 指は、長押しから離すまでホームの一番外（子より先）で受けて、[move]・[release] へ渡してもらう。
 */
@Stable
class FolderSlide(
    private val scope: CoroutineScope,
    private val haptics: () -> LauncherHaptics,
    private val animationsRemoved: () -> Boolean,
    private val folderOf: (Long) -> FolderItem?,
    private val canLift: () -> Boolean,
    /** 選んだアプリを開く。[Rect] は面の中のアイコン。アイコンが飛んでいくなら true（面はその後ろで消える）。 */
    private val onLaunch: (LeafItem, Rect) -> Boolean,
    /** フォルダとして持ち上げる（[Offset] は指）。 */
    private val onLift: (Session, Offset) -> Unit,
    /** 運んでいるフォルダの、絵の真ん中と倍率。運び終わっていれば null。 */
    private val carried: (Session) -> Pair<Offset, Float>?,
    /** 何も開かずに、フォルダへ戻りきった。 */
    private val onLanded: (Long) -> Unit,
    private val stayMs: () -> Long = { FOLDER_SLIDE_STAY_MS },
) {
    /** 広がっている 1 つ。[bounds] は置いてあるセル、[face] はその中のフォルダの絵。 */
    class Session(val id: Long, val origin: DragOrigin, val bounds: Rect, val face: Rect, val row: SlideRow)
    enum class Phase { Held, Stay, Fold, Carry, Launch }

    var session by mutableStateOf<Session?>(null); private set
    var phase by mutableStateOf(Phase.Fold); private set
    /** 開いたアプリ（アイコンが飛んでいる間、面には出さない）。 */
    var launched by mutableStateOf<Long?>(null); private set

    private var press = Offset.Zero
    private var moved = false
    private var again = false
    private var refused = false
    private var stay: Job? = null
    private var frames: Job? = null

    /** 指を取っている（ほかの操作へ渡さない）。 */
    val held: Boolean get() = session != null && phase == Phase.Held
    /** 開いたまま、次に押されるのを待っている。 */
    val staying: Boolean get() = session != null && phase == Phase.Stay
    val folderId: Long? get() = session?.id
    /** 後ろのホームが奥へ引く度合い（描く所で読む）。 */
    val depth: Float get() = session?.row?.let { it.watch(); it.depth } ?: 0f

    /** 長押しされた。同じフォルダへ戻っている途中なら、今の形から続ける。 */
    fun start(id: Long, origin: DragOrigin, bounds: Rect, face: Rect, at: Offset, makeRow: () -> SlideRow) {
        val s = session?.takeIf { it.id == id && phase == Phase.Fold } ?: Session(id, origin, bounds, face, makeRow())
        stay?.cancel()
        session = s; phase = Phase.Held; launched = null
        press = at; moved = false; again = false; refused = false
        haptics().grab()
        s.row.spread(at)
        wake()
    }

    /** 戻りかけの面を触った。今の形から続けて、また広げる（下のホームには渡さない）。もう小さければ false。 */
    fun catch(at: Offset): Boolean {
        val s = session?.takeIf { phase == Phase.Fold && it.row.covers(at) } ?: return false
        stay?.cancel()
        again = s.row.touch(at)
        if (!again) s.row.spread(at)
        phase = Phase.Held; press = at; moved = false; refused = false
        haptics().detent()
        wake()
        return true
    }

    /** 開いたままの面を触った。アプリの無い所・面の外なら閉じる。 */
    fun touch(at: Offset) {
        val s = session ?: return
        stay?.cancel()
        if (!s.row.touch(at)) { fold(); return }
        phase = Phase.Held; press = at; moved = false; again = true; refused = false
        haptics().detent()
        wake()
    }

    fun move(at: Offset, slop: Float) {
        val s = session?.takeIf { held } ?: return
        if (!moved && (at - press).getDistance() < slop) return
        moved = true
        val was = s.row.selected; val wasOut = s.row.out
        s.row.move(at)
        when {
            s.row.out != wasOut -> haptics().threshold()
            s.row.selected != was && s.row.selected >= 0 -> haptics().detent()
        }
        if (s.row.away >= 1f) {
            if (canLift()) { phase = Phase.Carry; s.row.fold(); onLift(s, at) }
            else if (!refused) { refused = true; haptics().reject() }
        }
        wake()
    }

    fun release() {
        val s = session?.takeIf { held } ?: return
        val leaf = s.row.cells.getOrNull(s.row.selected)?.let { c -> folderOf(s.id)?.contents?.firstOrNull { it.id == c.id } }
        when {
            leaf != null && (moved || again) -> launch(leaf)
            !moved && !again -> {
                phase = Phase.Stay
                s.row.stay()
                stay = scope.launch { delay(stayMs()); fold() }
                wake()
            }
            else -> fold()
        }
    }

    /** 面の中のアプリを開く。 */
    fun launch(leaf: LeafItem) {
        val s = session ?: return
        val cell = s.row.cells.firstOrNull { it.id == leaf.id } ?: return
        stay?.cancel()
        val half = cell.size / 2f
        if (onLaunch(leaf, Rect(cell.x - half, cell.y - half, cell.x + half, cell.y + half))) {
            launched = leaf.id
            phase = Phase.Launch
        } else fold()
    }

    /** 何も開かずに戻る。 */
    fun fold() {
        val s = session ?: return
        if (phase == Phase.Carry || phase == Phase.Fold) return
        stay?.cancel()
        phase = Phase.Fold; launched = null
        s.row.fold()
        wake()
    }

    /** 動きを付けずに片付ける（ホームが隠れた・アプリが開いた）。 */
    fun clear() { stay?.cancel(); frames?.cancel(); session = null; launched = null; phase = Phase.Fold }

    /** 中のアプリが変わった。フォルダが無くなったら片付ける。 */
    fun sync(folder: FolderItem?) {
        val s = session ?: return
        if (folder == null) { if (phase != Phase.Carry) clear(); return }
        s.row.sync(folder.contents.map { it.id })
        wake()
    }

    /** 動いている間だけ、フレームごとに進める。 */
    fun wake() {
        if (frames?.isActive == true) return
        frames = scope.launch {
            var last = 0L
            while (true) {
                val s = session ?: break
                val live = withFrameNanos { now ->
                    val dt = if (last == 0L) FIRST_FRAME else ((now - last) / 1e9f).coerceAtMost(LONG_FRAME)
                    last = now
                    if (phase == Phase.Carry) carried(s)?.let { (at, scale) -> s.row.carryTo(at, scale) }
                    if (animationsRemoved()) { s.row.snap(); false } else s.row.step(dt)
                }
                // 戻っている途中に別のフォルダが広がった: 続けてそちらを進める
                if (session !== s) continue
                if (phase == Phase.Carry && (s.row.folded || carried(s) == null)) { session = null; break }
                if (phase == Phase.Fold && s.row.folded) { session = null; onLanded(s.id); break }
                if (!live && phase != Phase.Carry) break
            }
        }
    }

    private companion object {
        const val FIRST_FRAME = 1f / 120f
        const val LONG_FRAME = 0.032f
    }
}

/**
 * [slide] を描く層（画面いっぱい）。[ghost] は、置いてあるのと同じフォルダ（中のアイコン無し）を、セルの大きさで描く。
 * 位置・大きさ・形は、どれも描く所で読む。
 */
@Composable
fun FolderSlideLayer(slide: FolderSlide, folder: FolderItem, state: HomeUiState, spec: IconSpec, backdrop: CardBackdrop?, ghost: @Composable (labelAlpha: () -> Float) -> Unit) {
    val s = slide.session ?: return
    val row = s.row
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val env = LocalGlass.current
    val plain = env.plain
    // 面の濃さ・色味と文字の明暗は、開いたフォルダ（FolderSheet）と同じ決め方にする（マスター指摘 2026-12-25）
    val glass = backdrop.takeIf { env.real && !plain && env.commonStrength > 0 }
    val face = if (plain) plainSurfaceColor() else commonSpec(CommonOpacity.folder).effectiveColor().let { if (glass == null) it.copy(alpha = FALLBACK_OPACITY) else it }
    val screenH = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1).toFloat()
    val band = remember(row) { GlassBand().apply { top = row.row.top / screenH; bottom = row.row.bottom / screenH } }
    val flap = folderColors().flap
    val outline = remember { Path() }
    val chosen = remember { Path() }
    val density = LocalDensity.current
    val name = folder.name.ifEmpty { stringResource(R.string.folder_unnamed) }

    // 後ろの壁紙は、広がる割合で OS がぼかす
    ReportWindowDepth { slide.depth }
    Box(Modifier.fillMaxSize().semantics { paneTitle = name }) {
        // 元のフォルダ。板の形が変わり始めたら、肩が消えて面に引き継ぐ
        Box(
            Modifier
                .offset { IntOffset(s.bounds.left.roundToInt(), s.bounds.top.roundToInt()) }
                .size(with(density) { s.bounds.width.toDp() }, with(density) { s.bounds.height.toDp() })
                .graphicsLayer {
                    row.watch()
                    val (at, k) = row.folder()
                    transformOrigin = TransformOrigin((s.face.center.x - s.bounds.left) / s.bounds.width, (s.face.center.y - s.bounds.top) / s.bounds.height)
                    translationX = at.x - s.face.center.x
                    translationY = at.y - s.face.center.y
                    scaleX = k; scaleY = k
                    alpha = 1f - smooth(0.04f, 0.3f, row.progress)
                }
                .clearAndSetSemantics { },
        ) { ghost { 1f - row.progress * 5f } }
        Box(
            Modifier.fillMaxSize().drawBehind {
                row.watch()
                if (row.progress <= 0f && plain.not()) return@drawBehind
                row.outline(outline)
                val shown = if (slide.phase == FolderSlide.Phase.Launch) 1f else if (plain) 1f else smooth(0f, 0.22f, row.progress)
                val fill = if (plain) lerp(flap, face, (row.progress * 1.3f).coerceIn(0f, 1f)) else face
                drawFreeSurface(outline, glass, fill, colors.scrim, dark, shown)
            },
        )
        GlassInk(face, band) {
        // 選んだものの後ろの、透ける背景と透ける縁（伸びる円の 2。マスター選択 2026-12-25）
        val mark = glassMark()
        val fill = if (mark.luminance() > 0.5f) PICK_FILL_BRIGHT else PICK_FILL_DEEP
        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChosen() {
            val shown = if (slide.launched != null) 0f else row.markAlpha
            if (shown <= 0f) return
            row.mark(chosen)
            drawPath(chosen, mark, alpha = fill * shown)
            drawPath(chosen, mark, alpha = PICK_EDGE * shown, style = androidx.compose.ui.graphics.drawscope.Stroke(PICK_EDGE_WIDTH.toPx()))
        }
        Box(Modifier.fillMaxSize().drawWithContent {
            row.watch()
            if (row.clips) clipPath(outline) { drawChosen(); this@drawWithContent.drawContent() } else { drawChosen(); drawContent() }
        }) {
            val range by remember(row) { derivedStateOf { row.visible() } }
            val cover by remember(row) { derivedStateOf { row.showsCover } }
            val style = labelStyle(state.settings.home, shadow = false).onGlass()
            val strong = remember(style) { style.copy(fontWeight = FontWeight.Bold, fontSize = style.fontSize * PICK_TEXT, lineHeight = style.lineHeight * PICK_TEXT) }
            val leaves = remember(folder.contents) { folder.contents.associateBy { it.id } }
            val cellWidth = with(density) { (row.cellWidth).toDp() }
            for (i in row.cells.indices) {
                if (!row.draws(i, range, cover)) continue
                val cell = row.cells[i]
                val leaf = leaves[cell.id] ?: continue
                key(cell.id) { SlideCell(slide, row, cell, leaf, state, spec, style, strong, cellWidth, i >= jp.miyavi.android.kobitolauncher.core.designsystem.FolderSlots.SHOWN) }
            }
        } }
    }
}

/** 面の 1 つ: アイコンと、その下の名前（ホームと同じ並べ方）。選ぶと、名前は太く大きいほうへ替わる。 */
@Composable
private fun SlideCell(
    slide: FolderSlide, row: SlideRow, cell: SlideRow.Cell, leaf: LeafItem, state: HomeUiState, spec: IconSpec,
    style: TextStyle, strong: TextStyle, width: Dp, late: Boolean,
) {
    val density = LocalDensity.current
    val visual = rememberLeafVisual(leaf, state, spec)
    val iconSize = with(density) { row.iconSize.toDp() }
    val shape = state.settings.iconShape
    val badgeStyle = state.settings.badgeStyle
    val described = if (visual.badge > 0 && badgeStyle != BadgeStyle.None) pluralStringResource(R.plurals.badge_cd, visual.badge, visual.label, visual.badge) else visual.label
    Box(
        Modifier.size(iconSize)
            .graphicsLayer {
                row.watch()
                val k = cell.size / size.width
                translationX = cell.x - size.width / 2f
                translationY = cell.y - size.height / 2f
                scaleX = k; scaleY = k
            }
            // 動かす層とは分ける。1 つずつ別の絵に描いてから薄くすることもしない（数が多いと重い）
            .graphicsLayer {
                row.watch()
                val shown = if (late) (cell.flown * 2.5f).coerceIn(0f, 1f) else 1f
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = if (slide.launched == cell.id) 0f else shown * (if (visual.disabled) DISABLED_ALPHA else 1f) * row.hush(cell, HUSH_ICON)
            }
            .semantics { contentDescription = described; onClick { slide.launch(leaf); true } },
    ) {
        LeafImage(leaf, state, spec, iconSize)
        val at = badgeOffset(iconSize, shape, badgeStyle)
        Box(Modifier.align(Alignment.TopEnd).graphicsLayer { row.watch(); alpha = (cell.flown * 3f - 2f).coerceIn(0f, 1f) }) {
            CountBadge(visual.badge, badgeStyle, Modifier.offset(at.x, at.y))
        }
    }
    val colors = MaterialTheme.colorScheme
    SlideName(visual.label, style, colors.onSurface, Modifier.width(width - NAME_GAP), row, cell) { shown -> shown * (1f - cell.picked.coerceIn(0f, 1f) * 2f).coerceIn(0f, 1f) }
    // 選んでいないものの太い名前は組まない
    val picked by remember(cell) { derivedStateOf { row.watch(); cell.picked > 0.01f } }
    if (picked) SlideName(visual.label, strong, colors.onSurface, Modifier.widthIn(max = with(density) { row.nameMax.toDp() }), row, cell) { shown -> shown * (cell.picked.coerceIn(0f, 1f) * 2f - 1f).coerceIn(0f, 1f) }
}

@Composable
private fun SlideName(text: String, style: TextStyle, color: Color, modifier: Modifier, row: SlideRow, cell: SlideRow.Cell, alphaOf: (Float) -> Float) {
    Text(
        text, style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer {
                row.watch()
                translationX = row.keep(cell.nameX, size.width) - size.width / 2f
                translationY = cell.nameY - size.height / 2f
            }
            .graphicsLayer {
                row.watch()
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = alphaOf((row.progress * 4f - 3f).coerceIn(0f, 1f) * (cell.flown * 1.5f - 0.5f).coerceIn(0f, 1f)) * row.hush(cell, HUSH_NAME)
            }
            .then(modifier)
            .clearAndSetSemantics { },
    )
}

/** 何かを選んでいる間、ほかのものを [amount] だけ引く。 */
private fun SlideRow.hush(cell: SlideRow.Cell, amount: Float) = 1f - amount * focus * (1f - cell.picked.coerceIn(0f, 1f))

private fun smooth(from: Float, to: Float, v: Float): Float {
    val t = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 選んだものの後ろの背景の濃さ（明るい色・濃い色）と、重ねる縁の濃さ・太さ。 */
private const val PICK_FILL_BRIGHT = 0.46f
private const val PICK_FILL_DEEP = 0.38f
private const val PICK_EDGE = 0.5f
private val PICK_EDGE_WIDTH = Dp(2.6f)
/** 選んだものの名前の大きさ（ふだんの名前に対する倍率）・隣の名前との間。 */
private const val PICK_TEXT = 1.16f
private val NAME_GAP = androidx.compose.ui.unit.Dp(6f)
private const val DISABLED_ALPHA = 0.45f
/** 何かを選んでいる間に、ほかのアイコンと名前が引く量。 */
private const val HUSH_ICON = 0.18f
private const val HUSH_NAME = 0.2f

package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_SHIMMER_PER_SECOND
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_TYPING_LONGEST
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_TYPING_PER_SECOND
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/** 今、訳しているもの（見出しは記事の id、本文は `FeedTranslator.bodyKey`）。 */
internal val LocalFeedWorking = compositionLocalOf { emptySet<String>() }

/**
 * 訳に入れ替わる文（案 B。マスター選択 2026-12-24。モック kobitolauncher-translate-shimmer）。
 * - 訳している間（[working]）: 行ごとの帯（プレースホルダー）が原文に重なり、柔らかい光が流れ続ける。原文は帯の下にうっすら透ける
 * - 訳せたら: 訳が一文字ずつ、帯を左から押しのけて出る。帯は先に訳の行の長さへ変わる
 *
 * 文字の部品は 1 つだけで、読み上げには新しい文だけが届く。動きの値は描く所で読む（再構成しない）。
 */
@Composable
internal fun TranslatingText(
    text: String, working: Boolean, style: TextStyle, color: Color, modifier: Modifier = Modifier,
    minLines: Int = 1, maxLines: Int = Int.MAX_VALUE,
) {
    if (!LocalFeedTranslating.current) {
        Text(text, modifier, color, style = style, minLines = minLines, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    val removed = rememberAnimationsRemoved()
    val motion = MaterialTheme.motionScheme
    val effects = motion.defaultEffectsSpec<Float>()
    val latest = remember { arrayOfNulls<TextLayoutResult>(1) }
    // 組んだその時に決める（1 コマ目から入れ替わりを描き、新しい文が一瞬だけ先に見えない）
    val shown = remember { arrayOf(text) }
    var typing by remember { mutableStateOf<Typing?>(null) }
    if (shown[0] != text) {
        shown[0] = text
        // 右から左へ書く文は、一文字ずつの切り抜きが合わないので、すぐ入れ替える
        typing = latest[0]?.takeIf { !removed && it.getParagraphDirection(0) == ResolvedTextDirection.Ltr }?.let(::Typing)
    }
    val cover = remember { Animatable(0f) }
    val busy = working && !removed
    LaunchedEffect(busy, typing) {
        if (busy || typing != null) cover.animateTo(1f, effects) else cover.animateTo(0f, effects)
    }
    LaunchedEffect(typing) {
        val t = typing ?: return@LaunchedEffect
        launch { t.morph.animateTo(1f, effects) }
        val step = max(FEED_TYPING_PER_SECOND, text.length / FEED_TYPING_LONGEST)
        var last = withFrameNanos { it }
        while (t.head < (latest[0]?.length() ?: 0) + FADING) withFrameNanos { t.head += (it - last) / 1e9f * step; last = it }
        cover.snapTo(0f)
        typing = null
    }
    // 光は一定の速さで、訳が出きるまで流れ続ける
    var light by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(busy || typing != null) {
        if (!busy && typing == null) return@LaunchedEffect
        light = 0f
        var last = withFrameNanos { it }
        while (true) withFrameNanos { light = (light + (it - last) / 1e9f * FEED_SHIMMER_PER_SECOND) % 1f; last = it }
    }
    val bar = color.copy(alpha = color.alpha * BAR_ALPHA)
    val glint = feedGlint(dark = color.luminance() > 0.5f, GLINT_ON_DARK, GLINT_ON_LIGHT)

    Text(
        text,
        // 幅はいつもいっぱいに取る（訳のほうが短くても、原文の帯が切れない）
        modifier
            .fillMaxWidth()
            .then(if (removed) Modifier else Modifier.animateContentSize(motion.defaultSpatialSpec()))
            .drawWithContent {
                val now = latest[0]
                val t = typing
                val c = cover.value.coerceIn(0f, 1f)
                if (now == null || t == null && c <= 0f) { drawContent(); return@drawWithContent }
                val high = (if (style.fontSize.isSp) style.fontSize.toPx() * BAR_HEIGHT else Float.MAX_VALUE)
                if (t == null) {
                    drawText(now, color.copy(alpha = color.alpha * lerp(1f, UNDER_BAR, c)))
                    bars(now, now, 0f, c, -1, 0f, high, bar, glint, light)
                    return@drawWithContent
                }
                val m = t.morph.value.coerceIn(0f, 1f)
                val (line, edge) = typed(now, t.head, color)
                // 消えていく原文は、まだ訳を書いていない所にだけ残す（書いた字の下に重ねない）
                if (m < 1f && line < t.from.lineCount) {
                    val ghost = color.copy(alpha = color.alpha * UNDER_BAR * (1f - m))
                    val end = t.from.getLineBottom(line)
                    clipRect(left = edge, top = t.from.getLineTop(line), bottom = end) { drawText(t.from, ghost) }
                    if (line < t.from.lineCount - 1) clipRect(top = end, bottom = t.from.size.height.toFloat()) { drawText(t.from, ghost) }
                }
                bars(t.from, now, m, 1f, line, edge, high, bar, glint, light)
            },
        color, style = style, minLines = minLines, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        onTextLayout = { latest[0] = it },
    )
}

/** 1 回の入れ替わり。[from] は前の文、[head] は出た文字の数、[morph] は帯が新しい行の長さへ変わる割合。 */
private class Typing(val from: TextLayoutResult) {
    var head by mutableFloatStateOf(0f)
    val morph = Animatable(0f)
}

/** 見えている文字の数。 */
private fun TextLayoutResult.length(): Int = if (lineCount == 0) 0 else getLineEnd(lineCount - 1, visibleEnd = true)

/** [head] 文字目までを描く。先頭の数文字は薄い所から濃くなる。返すのは、書いている行と、その右の端。 */
private fun ContentDrawScope.typed(layout: TextLayoutResult, head: Float, color: Color): Pair<Int, Float> {
    val length = layout.length()
    val solid = (head - FADING).toInt().coerceIn(0, length)
    if (solid >= length) { drawText(layout, color); return Int.MAX_VALUE to 0f }
    val at = layout.getLineForOffset(solid)
    val x = layout.getBoundingBox(solid).left
    if (at > 0) clipRect(bottom = layout.getLineBottom(at - 1)) { drawText(layout, color) }
    if (x > 0f) clipRect(right = x, top = layout.getLineTop(at), bottom = layout.getLineBottom(at)) { drawText(layout, color) }
    var line = at
    var edge = x
    for (i in solid until min(length, head.toInt() + 1)) {
        val box = layout.getBoundingBox(i)
        val a = ((head - i) / FADING).coerceIn(0f, 1f)
        if (a <= 0f || box.width <= 0f) continue
        clipRect(box.left, box.top, box.right, box.bottom) { drawText(layout, color.copy(alpha = color.alpha * a)) }
        line = layout.getLineForOffset(i)
        edge = lerp(box.left, box.right, (head - i).coerceIn(0f, 1f))
    }
    return line to edge
}

/**
 * 行ごとの帯。[from] の行の長さから [to] の行の長さへ [morph] で変わり、[grow] で左から伸びる。書き終えた行（[line] より上）には出さず、
 * 書いている行では [edge] から右だけに出す。光は文の全体を 1 本で横切る。
 */
private fun ContentDrawScope.bars(from: TextLayoutResult, to: TextLayoutResult, morph: Float, grow: Float, line: Int, edge: Float, high: Float, bar: Color, glint: Color, light: Float) {
    val reach = GLINT_REACH.toPx()
    val x = lerp(-reach, size.width + reach, light)
    val shine = Brush.linearGradient(listOf(Color.Transparent, glint, Color.Transparent), Offset(x - reach, 0f), Offset(x + reach, reach * GLINT_SLANT))
    for (i in max(line, 0) until max(from.lineCount, to.lineCount)) {
        val a = from.row(i); val b = to.row(i)
        val g = ((grow - i * LINE_LAG) / (1f - i * LINE_LAG).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
        val start = lerp(a?.left ?: 0f, b?.left ?: 0f, morph)
        val right = start + lerp(a?.width ?: 0f, b?.width ?: 0f, morph) * g
        val left = if (i == line) max(start, edge + BAR_GAP.toPx()) else start
        val w = right - left
        if (w <= 0f) continue
        val place = b ?: a ?: continue
        val h = min(place.height * 0.86f, high)
        val top = place.center.y - h / 2f
        // 残りが短くなったら消えていく
        val alpha = (w / BAR_FADE.toPx()).coerceAtMost(1f)
        val corner = CornerRadius(min(BAR_CORNER.toPx(), min(w, h) / 2f))
        drawRoundRect(bar, Offset(left, top), Size(w, h), corner, alpha = alpha)
        drawRoundRect(shine, Offset(left, top), Size(w, h), corner, alpha = alpha)
    }
}

private fun TextLayoutResult.row(i: Int): Rect? = if (i >= lineCount) null else Rect(getLineLeft(i), getLineTop(i), getLineRight(i), getLineBottom(i))

/** 書いている先で、薄い所から濃くなる文字の数。 */
private const val FADING = 2.5f
/** 帯の下に透ける原文・帯・光の濃さ。 */
private const val UNDER_BAR = 0.3f
private const val BAR_ALPHA = 0.16f
private const val GLINT_ON_DARK = 0.34f
private const val GLINT_ON_LIGHT = 0.85f
/** 帯の高さ（文字の大きさに対する倍率）と、次の行が遅れて伸びる割合。 */
private const val BAR_HEIGHT = 1.3f
private const val LINE_LAG = 0.12f
private const val GLINT_SLANT = 0.35f
private val GLINT_REACH = 76.dp
private val BAR_CORNER = 7.dp
private val BAR_GAP = 3.dp
private val BAR_FADE = 10.dp

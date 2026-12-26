package jp.miyavi.android.kobitolauncher.feature.calendar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.EmptyMood
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarInk
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.PageKid
import jp.miyavi.android.kobitolauncher.core.designsystem.PagePose
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.pageKid
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberPageKid
import jp.miyavi.android.kobitolauncher.feature.feed.SidePanel
import jp.miyavi.android.kobitolauncher.feature.feed.ridesIn
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * 予定が 1 件も無い日の、めくりの子（マスター選択 2026-12-26）。今日はいつも今の時刻の所にいるので、「今が主役」のまま。
 * 揺れるのは、面が開いた・日やビューが替わったときだけ（[CalendarPulse.sway]）。指と読み上げは受けない（一言は読み上げる）。
 */

/** その日の一言。 */
internal val EmptyMood.words: Int get() = when (this) {
    EmptyMood.Morning, EmptyMood.Daytime -> R.string.calendar_empty_today
    EmptyMood.Night -> R.string.calendar_empty_night
    EmptyMood.Ahead -> R.string.calendar_empty_ahead
}

private fun EmptyMood.pose(afloat: Boolean) = when (this) {
    EmptyMood.Morning -> PagePose.Stretch
    EmptyMood.Daytime -> if (afloat) PagePose.Float else PagePose.Sit
    EmptyMood.Night -> PagePose.Sleep
    EmptyMood.Ahead -> PagePose.Wave
}

/** 載る所（水面・線）から、体の真ん中まで。 */
private fun PagePose.stands() = when (this) {
    PagePose.Float -> 36f
    PagePose.Sit, PagePose.Sleep -> 31f
    else -> 34f
}

/** [foot] の上に描く。[size] は大きさ（1 で設計の単位が 1dp）。 */
private fun DrawScope.stand(kid: PageKid, pose: PagePose, foot: Offset, size: Float, pulse: CalendarPulse, ink: CalendarInk, snores: Boolean = true) {
    if (size <= 0f) return
    val u = 1.dp.toPx() * size
    val sway = pulse.sway.value
    withTransform({
        translate(foot.x, foot.y)
        rotate((if (pose == PagePose.Sleep) -5f else 0f) + sway, Offset.Zero)
        translate(0f, (-pose.stands() - if (pose == PagePose.Float) 0f else abs(sway) * 0.4f) * u)
        scale(u, u, Offset.Zero)
    }) { pageKid(kid, pose, (sway / 12f).coerceIn(-1f, 1f), pulse.tail.value, if (snores) ink.text else androidx.compose.ui.graphics.Color.Transparent) }
}

/**
 * タイムラインの「今」のカードの水面に浮かぶ。水面が下の文字（高さ [clear]）まで来たら、「おわり」の横へ移って眠る（寝息は、上のカードの文字に重なるので出さない）。
 * [water] は水面、[bottom] はカードの下の端、[end] は「おわり」の行の真ん中（どれもこの絵の中の px）。[left] はカードの左の端。
 */
@Composable
internal fun EmptyAfloat(mood: EmptyMood, day: Int, water: () -> Float, bottom: () -> Float, end: () -> Float, clear: Float, left: Float, line: () -> Float, shift: (Float) -> Float, pulse: CalendarPulse, ink: CalendarInk) {
    val kid = rememberPageKid(day)
    val late by remember(clear) { derivedStateOf { water() > bottom() - clear } }
    val aside = animateFloatAsState(if (late) 1f else 0f, LargeMotionScheme.defaultSpatialSpec(), label = "emptyAside")
    val pose = mood.pose(afloat = true)
    val dip = remember { Path() }
    val dry = remember { Path() }
    Box(Modifier.fillMaxSize().drawBehind {
        val shown = smooth(0.02f, 0.25f, line())
        if (shown <= 0f) return@drawBehind
        val a = aside.value.coerceIn(0f, 1f)
        val x = size.width - Spacing.l.toPx() - FROM_EDGE.toPx()
        val sway = pulse.sway.value
        fun surface(at: Float) = water() + wave(at - left, pulse)
        val y = lerp(surface(x), end() + 14.dp.toPx(), a)
        val foot = Offset(x + shift(y), y)
        val s = shown * lerp(1f, SMALL, a)
        if (pose != PagePose.Float || a > 0f) { stand(kid, if (a > 0.5f) PagePose.Sleep else if (pose == PagePose.Float) PagePose.Sit else pose, foot, s, pulse, ink, snores = a == 0f); return@drawBehind }
        // うきわの所だけ、水面が手前へ下がる。その下は水の中なので描かない
        val r = (PageKid.RING_RX + 1f).dp.toPx() * s
        val y0 = surface(x - r)
        val y1 = surface(x + r)
        val low = (y0 + y1) / 2f + 15.dp.toPx() * s
        dip.rewind(); dip.moveTo(foot.x - r, y0); dip.cubicTo(foot.x - r * 0.7f, low, foot.x + r * 0.7f, low, foot.x + r, y1)
        dry.rewind(); dry.addPath(dip); dry.lineTo(foot.x + r * 2f, y1); dry.lineTo(foot.x + r * 2f, y1 - r * 4f); dry.lineTo(foot.x - r * 2f, y0 - r * 4f); dry.lineTo(foot.x - r * 2f, y0); dry.close()
        clipPath(dry) { this@drawBehind.stand(kid, pose, foot + Offset(0f, sway * 0.2f * density), s, pulse, ink) }
        drawPath(dip, ink.now, alpha = shown, style = Stroke(CalendarDimens.nowLine.toPx(), cap = StrokeCap.Round))
        // さざ波
        for ((part, down, alpha) in RIPPLES) {
            dip.rewind(); dip.moveTo(foot.x - r * part, low + down.dp.toPx()); dip.quadraticTo(foot.x, low + (down + 9f * part).dp.toPx(), foot.x + r * part, low + down.dp.toPx())
            drawPath(dip, ink.now, alpha = alpha * shown, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    })
}

/** 今の線に腰かける（日ビュー）。線より手前に描き、体の後ろの線は隠す（線が体を貫いて見えた。マスター指摘 2026-12-26）。一言は横の吹き出し。線が上の端に近くて横に入らなければ、線の下に出す。 */
@Composable
internal fun EmptyOnLine(mood: EmptyMood, day: Int, y: () -> Float, line: () -> Float, shift: (Float) -> Float, pane: SidePanel, side: Float, pulse: CalendarPulse, ink: CalendarInk, style: TextStyle, startPad: Dp) {
    val kid = rememberPageKid(day)
    val pose = mood.pose(afloat = false)
    BoxWithConstraints(Modifier.zIndex(3f).fillMaxSize()) {
        val x = maxWidth * ON_LINE
        Box(Modifier.fillMaxSize().drawBehind {
            val at = y()
            stand(kid, pose, Offset(x.toPx() + shift(at), at), smooth(0.02f, 0.25f, line()), pulse, ink)
        })
        val tail = remember { Path() }
        Box(
            Modifier.fillMaxWidth().padding(start = startPad + Spacing.s, end = (maxWidth - x + if (pose == PagePose.Stretch) 60.dp else 46.dp).coerceAtLeast(0.dp)).layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0))
                layout(p.width, 0) {
                    val at = y()
                    val beside = at - 34.dp.toPx() - p.height / 2f
                    p.place(0, (if (beside >= 0f) beside else at + 20.dp.toPx()).roundToInt())
                }
            }.ridesIn(pane, side).graphicsLayer { alpha = smooth(0.7f, 1f, line()) },
            Alignment.CenterEnd,
        ) {
            Words(mood, style, ink, Modifier.drawBehind {
                if (y() - 34.dp.toPx() - size.height / 2f < 0f) return@drawBehind
                val h = 6.dp.toPx()
                tail.rewind(); tail.moveTo(size.width - 1f, size.height / 2f - h); tail.lineTo(size.width + h * 1.3f, size.height / 2f); tail.lineTo(size.width - 1f, size.height / 2f + h); tail.close()
                drawPath(tail, ink.freeFace)
            })
        }
    }
}

/** 今の線が無い日（先の日・終わった日・範囲の外）。[foot] の上に立ち、一言は [words] の高さに出す。[room] は頭の上の空き。 */
@Composable
internal fun EmptyStanding(mood: EmptyMood, day: Int, foot: Offset, words: Float, room: Float, reveal: () -> Float, shift: (Float) -> Float, pane: SidePanel, side: Float, pulse: CalendarPulse, ink: CalendarInk, style: TextStyle, startPad: Dp) {
    val kid = rememberPageKid(day)
    val pose = mood.pose(afloat = false).let { if (it == PagePose.Sit) PagePose.Wave else it }
    Box(Modifier.fillMaxSize().drawBehind {
        // 狭い所では、入る大きさまで小さくする
        val s = (room / 82.dp.toPx()).coerceIn(0f, LARGE)
        if (s >= 0.4f) stand(kid, pose, foot + Offset(shift(foot.y), 0f), s * smooth(0.4f, 0.85f, reveal()), pulse, ink)
    })
    Box(
        Modifier.fillMaxWidth().padding(start = startPad, end = Spacing.l).layout { m, c -> val p = m.measure(c.copy(minHeight = 0)); layout(p.width, 0) { p.place(0, words.roundToInt()) } }
            .ridesIn(pane, side).graphicsLayer { alpha = smooth(0.55f, 0.95f, reveal()) },
        Alignment.Center,
    ) { Words(mood, style, ink) }
}

/** 一言のピル（空き時間のピルと同じ面）。 */
@Composable
private fun Words(mood: EmptyMood, style: TextStyle, ink: CalendarInk, modifier: Modifier = Modifier) = Text(
    stringResource(mood.words), style = style.copy(fontWeight = FontWeight.Bold, shadow = null), color = ink.free, textAlign = TextAlign.Center,
    modifier = modifier.background(ink.freeFace, RoundedCornerShape(20.dp)).padding(horizontal = Spacing.m, vertical = Spacing.s),
)

/** 「おわり」の横にいるときの大きさと、今の線が無い日の大きさの上限。 */
private const val SMALL = 0.6f
private const val LARGE = 1.4f
/** 日ビューで腰かける所（幅に対する割合）。 */
private const val ON_LINE = 0.76f
/** カードの右の端から、子の真ん中まで。 */
private val FROM_EDGE = 74.dp
/** うきわの下のさざ波: 幅の割合・水際からの距離（dp）・濃さ。 */
private val RIPPLES = listOf(Triple(0.74f, 6f, 0.5f), Triple(0.42f, 17f, 0.28f))

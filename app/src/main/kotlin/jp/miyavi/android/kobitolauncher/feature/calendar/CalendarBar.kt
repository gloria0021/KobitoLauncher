package jp.miyavi.android.kobitolauncher.feature.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as mix
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.CalendarDimens
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.feature.feed.onBackdrop
import jp.miyavi.android.kobitolauncher.feature.home.stackOffset
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 下の 3 つ組: 前の日・今のビューの名前・次の日（案 A「弾む 3 つ組」。マスター選択 2026-12-24。モック kobitolauncher-calendar-foot）。
 * 押した所がふくらみ、隣が縮む。今日を離れると（[away]）、真ん中が色と形を変えて「今日へ戻る」になる。
 * ビューは上下のスワイプで替えるので、ここでは選ばせない。名前は切り替えの動き（[pos]）に付いて入れ替わる。
 * 幅・形・色は置く所と描く所で読む（再構成しない）。
 */
@Composable
internal fun CalendarBar(names: List<String>, front: Int, pos: () -> Float, away: Boolean, onDay: (Int) -> Unit, onToday: () -> Unit, modifier: Modifier) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val removed = rememberAnimationsRemoved()
    val touches = remember { List(3) { MutableInteractionSource() } }
    val grown = touches.map { t ->
        val down by t.collectIsPressedAsState()
        animateFloatAsState(if (down) 1f else 0f, motion.fastSpatialSpec(), label = "calendarBarPress")
    }
    val gone = animateFloatAsState(if (away) 1f else 0f, motion.defaultSpatialSpec(), label = "calendarBarAway")
    // 送った向きへの弾み（すぐ離したタップでも見える）
    val kick = remember { Animatable(0f) }
    fun step(way: Int) {
        if (!removed) scope.launch { kick.animateTo(0f, spring(0.34f, 420f), initialVelocity = way * 11f) }
        onDay(way)
    }
    val back = stringResource(R.string.calendar_back_today)
    val name = names.getOrNull(front).orEmpty()
    Layout(
        content = {
            SideButton(R.drawable.ic_huge_chevron_left, stringResource(R.string.calendar_previous_day), touches[0], lead = true) { step(-1) }
            Box(
                Modifier.graphicsLayer {
                    shape = RoundedCornerShape(lerp(CalendarDimens.barHeight.toPx() / 2f, 20.dp.toPx(), gone.value.coerceIn(0f, 1.2f)))
                    clip = true
                }.drawBehind { drawRect(mix(colors.primaryContainer, colors.primary, gone.value.coerceIn(0f, 1f))) }
                    .clickable(touches[1], LocalIndication.current, role = Role.Button) { if (away) onToday() }
                    .semantics { contentDescription = if (away) "$name、$back" else name; liveRegion = LiveRegionMode.Polite },
                contentAlignment = Alignment.Center,
            ) {
                val ink = { mix(colors.onPrimaryContainer, colors.onPrimary, ((gone.value - 0.3f) / 0.4f).coerceIn(0f, 1f)) }
                ViewName(names, pos, ink, Modifier.padding(horizontal = Spacing.m).graphicsLayer { translationY = -9.dp.toPx() * gone.value })
                Row(
                    Modifier.clearAndSetSemantics { }.graphicsLayer { alpha = smooth(0.35f, 1f, gone.value); translationY = lerp(22.dp.toPx(), 13.dp.toPx(), gone.value) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Icon(painterResource(R.drawable.ic_huge_arrow_back_today), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
                    BasicText(back, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, color = ink)
                }
            }
            SideButton(R.drawable.ic_huge_chevron_right, stringResource(R.string.calendar_next_day), touches[2], lead = false) { step(1) }
        },
        modifier = modifier,
    ) { parts, constraints ->
        val gap = Spacing.xs.roundToPx()
        val room = (constraints.maxWidth - gap * 2).toFloat()
        val g = gone.value
        val k = kick.value
        val grow = CalendarDimens.barGrow.toPx()
        val p = List(3) { grown[it].value }
        // 押した所が広がった分を、残りの 2 つが半分ずつ譲る
        fun give(i: Int) = grow * (p[i] - (p.sum() - p[i]) / 2f)
        val side = CalendarDimens.barSide.toPx() - Spacing.s.toPx() * g
        val left = side + give(0) + grow * (-k).coerceAtLeast(0f)
        val right = side + give(2) + grow * k.coerceAtLeast(0f)
        val name0 = maxOf(CalendarDimens.barName.toPx(), parts[1].maxIntrinsicWidth(Constraints.Infinity) + Spacing.l.toPx()) + Spacing.l.toPx() * g
        val middle = (name0 + give(1) - grow * abs(k) / 2f).coerceAtMost(room - left - right)
        val h = CalendarDimens.barHeight.roundToPx()
        val w = listOf(left, middle, right).map { it.roundToInt().coerceAtLeast(0) }
        val placed = parts.mapIndexed { i, m -> m.measure(Constraints.fixed(w[i], h)) }
        layout(constraints.maxWidth, h) {
            var x = (constraints.maxWidth - w.sum() - gap * 2) / 2 + (Spacing.s.toPx() * k).roundToInt()
            placed.forEach { it.placeRelative(x, 0); x += it.width + gap }
        }
    }
}

/** 前の日・次の日。つながった側の角だけ小さく、押すと 4 つの角がそろう。 */
@Composable
private fun SideButton(icon: Int, name: String, touch: MutableInteractionSource, lead: Boolean, onClick: () -> Unit) {
    val down by touch.collectIsPressedAsState()
    val motion = MaterialTheme.motionScheme
    val outer by animateDpAsState(if (down) 20.dp else CalendarDimens.barHeight / 2, motion.fastSpatialSpec(), label = "calendarBarOuter")
    val inner by animateDpAsState(if (down) 20.dp else Spacing.m, motion.fastSpatialSpec(), label = "calendarBarInner")
    val o = outer.coerceAtLeast(0.dp)
    val i = inner.coerceAtLeast(0.dp)
    val shape = if (lead) RoundedCornerShape(topStart = o, bottomStart = o, topEnd = i, bottomEnd = i) else RoundedCornerShape(topStart = i, bottomStart = i, topEnd = o, bottomEnd = o)
    val spec = onBackdrop()
    val band = rememberGlassBand()
    Box(
        Modifier.glassPanel(spec, shape, band).clip(shape).clickable(touch, LocalIndication.current, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
    ) { GlassInk(spec, band) { Icon(painterResource(icon), contentDescription = name, modifier = Modifier.size(24.dp)) } }
}

/** 今のビューの名前。切り替えの動きにそのまま付いて、上下に入れ替わる。 */
@Composable
private fun ViewName(names: List<String>, pos: () -> Float, color: () -> androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val more = with(LocalDensity.current) { Spacing.xs.toPx() }
    Layout(content = { names.forEach { BasicText(it, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color) } }, modifier = modifier.clearAndSetSemantics { }) { parts, constraints ->
        val texts = parts.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val w = texts.maxOfOrNull { it.width } ?: 0
        val h = texts.maxOfOrNull { it.height } ?: 0
        layout(w, h) {
            texts.forEachIndexed { i, p ->
                val far = stackOffset(i, pos(), texts.size)
                val near = (1f - abs(far)).coerceAtLeast(0f)
                if (near > 0f) p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { alpha = near * near; translationY = far * (h + more) }
            }
        }
    }
}

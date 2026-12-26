package jp.miyavi.android.kobitolauncher.feature.feed

import jp.miyavi.android.kobitolauncher.core.designsystem.starKid
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberStarKid
import jp.miyavi.android.kobitolauncher.core.designsystem.STAR_KID_RADIUS
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.util.lerp
import androidx.compose.material3.Text
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_DAMPING
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_LAST_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_STAGGER_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_STAR_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_STIFFNESS
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_SWAY
import jp.miyavi.android.kobitolauncher.core.designsystem.FEED_DONE_WORDS_MS
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperHalo
import jp.miyavi.android.kobitolauncher.core.designsystem.wallpaperInk
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 積み上がる動き。1 は積み終わった姿。値は描く所で読む。 */
@Stable
private class DonePile(start: Float) {
    val cards = List(PILE.size) { Animatable(start, 0.002f) }
    val star = Animatable(start, 0.002f)
    /** 星の傾き（度）。 */
    val sway = Animatable(0f)
    val words = Animatable(start, 0.002f)

    suspend fun play() = coroutineScope {
        cards.forEachIndexed { i, card ->
            launch { delay(if (i == cards.lastIndex) FEED_DONE_LAST_MS else i * FEED_DONE_STAGGER_MS); card.animateTo(1f, spring(FEED_DONE_DAMPING, FEED_DONE_STIFFNESS)) }
        }
        launch {
            delay(FEED_DONE_STAR_MS)
            launch { sway.animateTo(0f, spring(0.22f, 64f), initialVelocity = FEED_DONE_SWAY) }
            star.animateTo(1f, spring(0.45f, 240f))
        }
        launch { delay(FEED_DONE_WORDS_MS); words.animateTo(1f, spring(0.8f, 260f)) }
    }
}

/** 記事 1 枚: 横のずれ・幅・高さ・傾き（設計の単位。[TALL] が絵の高さ）。下から順。 */
private class PileCard(val x: Float, val width: Float, val height: Float, val tilt: Float)
private val PILE = listOf(PileCard(0f, 176f, 40f, 0f), PileCard(-9f, 150f, 38f, -2.2f), PileCard(10f, 126f, 36f, 2.6f), PileCard(-4f, 98f, 34f, -3.4f))
private const val WIDE = 184f
private const val TALL = 230f

/**
 * 未読が無くなったときの絵と一言（案 B。マスター選択 2026-12-26。モック kobitolauncher-feed-done）。読んだ記事が積み重なり、てっぺんに星が乗ってゆれる。
 * 動くのは、最後の 1 件を読んで抜けたとき（[celebrate]）だけ。開いたときにもう空なら、積み終わった姿で出す。
 * 最後の 1 枚は、記事が消えた高さ（[from]。この要素の親の上端からの px）から落ちる。
 */
@Composable
internal fun FeedDone(celebrate: Boolean, from: Float, modifier: Modifier) {
    val pile = remember { DonePile(if (celebrate) 0f else 1f) }
    LaunchedEffect(pile) { if (celebrate) pile.play() }
    val colors = MaterialTheme.colorScheme
    val kid = rememberStarKid()
    val band = rememberGlassBand()
    val ink = wallpaperInk(band)
    val halo = if (LocalGlass.current.plain) null else wallpaperHalo(ink)
    val tops = remember { FloatArray(2) }
    val faces = listOf(colors.secondaryContainer to colors.onSecondaryContainer, colors.secondary to colors.onSecondary, colors.tertiaryContainer to colors.onTertiaryContainer, colors.primary to colors.onPrimary)
    Column(modifier.onPlaced { tops[0] = it.positionInRoot().y }, Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Canvas(Modifier.weight(1f, fill = false).heightIn(max = Dimens.feedDone).aspectRatio(WIDE / TALL, matchHeightConstraintsFirst = true).onPlaced { tops[1] = it.positionInRoot().y }.clearAndSetSemantics { }) {
            val unit = size.height / TALL
            var foot = TALL
            PILE.forEachIndexed { i, card ->
                val at = foot - card.height / 2f
                foot -= card.height + 3f
                val p = pile.cards[i].value
                if (p <= 0f) return@forEachIndexed
                val last = i == PILE.lastIndex
                val start = if (last) (from - (tops[1] - tops[0])) / unit else -card.height * 2f
                withTransform({
                    translate((WIDE / 2f + card.x) * unit, lerp(start, at, p) * unit)
                    rotate(card.tilt * p, Offset.Zero)
                    // 最後の 1 枚は、縮んだ記事と入れ替わりに現れる
                    val s = unit * if (last) (0.4f + p).coerceAtMost(1f) else 1f
                    scale(s, s, Offset.Zero)
                }) { article(card, faces[i].first, faces[i].second, (p * 4f).coerceIn(0f, 1f)) }
            }
            val s = pile.star.value
            if (s > 0f) withTransform({
                translate((WIDE / 2f + PILE.last().x) * unit, (foot + 3f) * unit)
                rotate(pile.sway.value, Offset.Zero)
                translate(0f, -STAR_KID_RADIUS * 0.92f * unit)
                scale(unit * s, unit * s, Offset.Zero)
            }) { starKid(kid) }
        }
        Column(
            Modifier.glassBand(band).padding(horizontal = Spacing.xl).graphicsLayer { alpha = pile.words.value.coerceIn(0f, 1f); translationY = (1f - pile.words.value) * Spacing.l.toPx() },
            Arrangement.spacedBy(Spacing.xs), Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.feed_done), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, shadow = halo), color = ink, textAlign = TextAlign.Center)
            Text(stringResource(R.string.feed_done_next), style = MaterialTheme.typography.bodyMedium.copy(shadow = halo), color = ink, textAlign = TextAlign.Center)
        }
    }
}

/** 記事の形: 見出しの 2 行と、写真の丸。 */
private fun DrawScope.article(card: PileCard, face: Color, on: Color, alpha: Float) {
    val w = card.width
    val h = card.height
    drawRoundRect(face, Offset(-w / 2f, -h / 2f), Size(w, h), CornerRadius(13f), alpha = alpha)
    drawRoundRect(on, Offset(-w / 2f + 14f, -7f), Size(w * 0.42f, 5f), CornerRadius(2.5f), alpha = 0.6f * alpha)
    drawRoundRect(on, Offset(-w / 2f + 14f, 3f), Size(w * 0.27f, 5f), CornerRadius(2.5f), alpha = 0.35f * alpha)
    drawCircle(on, 9f, Offset(w / 2f - 19f, 0f), alpha = 0.45f * alpha)
}

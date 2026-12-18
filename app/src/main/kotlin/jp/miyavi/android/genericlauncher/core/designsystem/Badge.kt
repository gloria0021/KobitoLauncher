package jp.miyavi.android.genericlauncher.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.size
import jp.miyavi.android.genericlauncher.core.model.IconShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import jp.miyavi.android.genericlauncher.core.model.BadgeStyle

/** 件数の表示（AGENTS.md 2.9）。1〜99 は数字、100 以上は「99+」。 */
fun badgeText(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

/** 件数の丸の高さ・ドットの大きさ（アイコンの大きさに合わせて変えない。AGENTS.md 2.9。マスター指摘 2026-12-18: 小さい）。 */
val BADGE_HEIGHT = 20.dp
val BADGE_DOT = 12.dp

/**
 * 件数をアイコンの縁に重ねる位置。アイコンの右上の縁（サークルは 45° の点、スクエアは角の丸みの 45° の点）に
 * 件数の丸の中心を置く（よくあるランチャーと同じく、アイコンに半分かぶる）。TopEnd に置いてこのぶんずらす。
 */
fun badgeOffset(iconSize: Dp, shape: IconShape, style: BadgeStyle): DpOffset {
    val inset = when (shape) {
        IconShape.Circle -> iconSize * (0.5f - 0.5f * SQRT_HALF)
        IconShape.Square -> iconSize * (SQUARE_CORNER_FRACTION * (1f - SQRT_HALF))
    }
    val r = (if (style == BadgeStyle.Dot) BADGE_DOT else BADGE_HEIGHT) / 2
    return DpOffset(r - inset, inset - r)
}

private const val SQRT_HALF = 0.70710677f

@Composable
fun CountBadge(count: Int, style: BadgeStyle, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    val visible = count > 0 && style != BadgeStyle.None
    val colors = LocalBadgeColors.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec()),
        label = "badgeVisibility",
    ) {
        if (style == BadgeStyle.Dot) {
            Box(Modifier.size(BADGE_DOT).background(colors.container, CircleShape))
        } else {
            Box(
                Modifier
                    .height(BADGE_HEIGHT)
                    .widthIn(min = BADGE_HEIGHT)
                    .background(colors.container, CircleShape)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    badgeText(count).orEmpty(),
                    color = colors.content,
                    style = TextStyle(fontSize = BadgeTextSize, fontWeight = FontWeight.Medium, lineHeight = BadgeTextSize),
                    maxLines = 1,
                )
            }
        }
    }
}

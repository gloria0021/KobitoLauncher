package jp.miyavi.android.genericlauncher.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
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

@Composable
fun CountBadge(count: Int, style: BadgeStyle, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    val visible = count > 0 && style != BadgeStyle.None
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec()),
        label = "badgeVisibility",
    ) {
        if (style == BadgeStyle.Dot) {
            Badge(Modifier.size(Dimens.badgeDot), containerColor = MaterialTheme.colorScheme.error)
        } else {
            Badge(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) {
                Text(badgeText(count).orEmpty(), style = TextStyle(fontSize = BadgeTextSize))
            }
        }
    }
}

package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

/**
 * 星の子。保存した記事の印を顔にした、フィードのキャラクター（FeedDone.kt。マスター選択 2026-12-26。モック kobitolauncher-feed-done）。
 * フィードのほかでは使わない（カレンダーには [PageKid]。マスター指摘）。色はテーマの「固定」の役で、ライトでもダークでも同じ子に見える。
 */
@Immutable
class StarKid internal constructor(internal val body: Path, internal val face: Color, internal val on: Color, internal val cheek: Color)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberStarKid(): StarKid {
    val c = MaterialTheme.colorScheme
    val body = MaterialShapes.Sunny.toPath()
    return remember(c.tertiaryFixedDim, c.onTertiaryFixed, c.onTertiaryFixedVariant) { StarKid(body, c.tertiaryFixedDim, c.onTertiaryFixed, c.onTertiaryFixedVariant) }
}

/** 体の半径（設計の単位）。 */
const val STAR_KID_RADIUS = 36f

/** 原点が体の真ん中。単位は設計の単位（呼ぶ側が拡大する）。 */
fun DrawScope.starKid(kid: StarKid) {
    withTransform({ scale(STAR_KID_RADIUS * 2f, STAR_KID_RADIUS * 2f, Offset.Zero); translate(-0.5f, -0.5f) }) { drawPath(kid.body, kid.face) }
    drawCircle(kid.on, 3.7f, Offset(-12f, -2f)); drawCircle(kid.on, 3.7f, Offset(12f, -2f))
    drawPath(Path().apply { moveTo(-7f, 6f); quadraticTo(0f, 14f, 7f, 6f) }, kid.on, style = Stroke(3.2f, cap = StrokeCap.Round))
    drawCircle(kid.cheek, 4.2f, Offset(-20f, 7f), alpha = 0.3f); drawCircle(kid.cheek, 4.2f, Offset(20f, 7f), alpha = 0.3f)
}

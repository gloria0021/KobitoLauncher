package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * 部品の画面の上の位置。座標系だけを持ち、押したときなど使うときに測る。動くたびに測って状態に書くと、ページ送り・アプリ一覧の
 * 開閉の間、見えているアイコンの数だけ毎フレーム計算と書き込みが走った（レビュー 2026-12-22。AGENTS.md 2.8）。
 */
class BoundsRef {
    internal var coordinates: LayoutCoordinates? = null

    /** 縮めて描いていても変わらない、並べたときの幅（px）。まだ置かれていなければ 0。 */
    val laidWidth: Int get() = coordinates?.takeIf { it.isAttached }?.size?.width ?: 0

    /** 今の位置（ルートの座標）。まだ置かれていなければ空。 */
    val value: Rect get() = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero
}

@Composable
fun rememberBoundsRef(): BoundsRef = remember { BoundsRef() }

fun Modifier.trackBounds(ref: BoundsRef): Modifier = onGloballyPositioned { ref.coordinates = it }

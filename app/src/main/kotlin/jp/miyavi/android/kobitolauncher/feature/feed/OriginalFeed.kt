package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** オリジナルのフィードの面。 */
class OriginalFeed : SidePanel() {
    /** タブ・設定ボタン・メニュー・お知らせが透かす元（ぼかした壁紙と、フィードの記事）。 */
    val haze = dev.chrisbanes.haze.HazeState()
    /** 記事の上に浮く面（メニュー・お知らせ）の後ろに、今見えている色。 */
    var cardTone by mutableStateOf<jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone?>(null)
    /** 開いている記事の、上の端の色（ステータスバーの印の明暗を決める）。開いていなければ null。 */
    /** 記事を開いているか。 */
    var reading by mutableStateOf(false)
    var statusBack by mutableStateOf<androidx.compose.ui.graphics.Color?>(null)
}

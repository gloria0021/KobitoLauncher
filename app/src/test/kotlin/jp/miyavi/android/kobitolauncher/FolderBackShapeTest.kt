package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderBackShape
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** フォルダの後ろの板の形が、どんな大きさでも作れること（狭いときに落ちていた。2026-12-18）。 */
@RunWith(RobolectricTestRunner::class)
class FolderBackShapeTest {
    @Test fun anySizeMakesAnOutline() {
        val shape = FolderBackShape(40.dp, 34.dp, 13.dp, 22.dp)
        val density = Density(2.625f)
        for (w in listOf(0f, 1f, 20f, 60f, 147f, 300f)) for (h in listOf(0f, 1f, 30f, 120f, 400f)) {
            shape.createOutline(Size(w, h), LayoutDirection.Ltr, density)
        }
    }
}

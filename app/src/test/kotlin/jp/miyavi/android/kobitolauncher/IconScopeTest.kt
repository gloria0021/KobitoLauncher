package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.IconShape
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** アイコンの適用範囲（全て・ホームのみ）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconScopeTest {
    /** 「ホームのみ」でも、アプリ一覧の形はホームと同じ。通常に戻るのは見た目だけ。 */
    @Test fun homeOnlyLeavesOnlyTheStylePlain() {
        val s = LauncherSettings(iconShape = IconShape.Square, iconStyle = IconStyle.Minimal)
        assertEquals(IconStyle.Minimal, s.drawerIconStyle)
        val home = s.copy(drawerPlainIcons = true)
        assertEquals(IconStyle.Normal, home.drawerIconStyle)
        assertEquals(IconShape.Square to IconStyle.Minimal, home.iconShape to home.effectiveIconStyle)
    }

    @Test @Config(qualifiers = "ja-w411dp-h1800dp-420dpi", instrumentedPackages = ["kobito.icon.scope"]) fun choosesInSettings() {
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        fun settings() = runBlocking { app.store.settings.first() }
        runBlocking { app.store.replaceAll(jp.miyavi.android.kobitolauncher.core.model.HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL.copy(iconShape = IconShape.Circle, iconStyle = IconStyle.Normal)) }
        val c = Robolectric.buildActivity(jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity::class.java).setup().get()
        ScreenDriver(c).run {
            pass(900); tap("見た目"); pass(900)
            assertNull("形だけ変えても、選ぶものは無い", find("アイコンの適用範囲"))
            tap("ミニマル"); pass(600)
            assertNotNull(find("アイコンの適用範囲"))
            tap("ホームのみ"); pass(400)
            shot("icon_scope")
            assertEquals(IconStyle.Normal, settings().drawerIconStyle)
            assertEquals("形はそのまま", IconShape.Circle, settings().iconShape)
            tap("全て"); pass(400)
            assertEquals(IconStyle.Minimal, settings().drawerIconStyle)
        }
    }
}

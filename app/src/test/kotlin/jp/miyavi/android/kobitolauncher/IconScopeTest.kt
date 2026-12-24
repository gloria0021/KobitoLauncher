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
    /** 「ホームのみ」なら、アプリ一覧は形も見た目も通常。 */
    @Test fun homeOnlyLeavesTheDrawerPlain() {
        val s = LauncherSettings(iconShape = IconShape.Square, iconStyle = IconStyle.Minimal)
        assertEquals(IconShape.Square to IconStyle.Minimal, s.drawerIconShape to s.drawerIconStyle)
        val home = s.copy(drawerPlainIcons = true)
        assertEquals(IconShape.Normal to IconStyle.Normal, home.drawerIconShape to home.drawerIconStyle)
        assertEquals(IconShape.Square to IconStyle.Minimal, home.iconShape to home.effectiveIconStyle)
    }

    @Test @Config(qualifiers = "ja-w411dp-h1800dp-420dpi", instrumentedPackages = ["kobito.icon.scope"]) fun choosesInSettings() {
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        fun settings() = runBlocking { app.store.settings.first() }
        runBlocking { app.store.replaceAll(jp.miyavi.android.kobitolauncher.core.model.HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL.copy(iconShape = IconShape.Circle, iconStyle = IconStyle.Normal)) }
        val c = Robolectric.buildActivity(jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity::class.java).setup().get()
        ScreenDriver(c).run {
            pass(900); tap("見た目"); pass(900)
            assertNotNull("形だけ変えていても出る", find("アイコンの適用範囲"))
            tap("ホームのみ"); pass(400)
            shot("icon_scope")
            assertEquals(IconShape.Normal, settings().drawerIconShape)
            tap("全て"); pass(400)
            assertEquals(IconShape.Circle, settings().drawerIconShape)
            // どちらも通常なら、違いが無いので出さない（形と見た目の「通常」のうち、先にあるのが形）
            tap("通常"); pass(600)
            assertEquals(IconShape.Normal, settings().iconShape)
            assertNull(find("アイコンの適用範囲"))
        }
    }
}

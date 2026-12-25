package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Offset
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.settings.SettingsActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 設定の「Google Play で評価する」。ストアのページが開き、押した後も残る。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RateRowScreenTest {
    @Test @Config(qualifiers = "ja-w411dp-h1900dp-420dpi", instrumentedPackages = ["kobito.settings.rate"]) fun opensTheStorePage() {
        val app = RuntimeEnvironment.getApplication() as LauncherApplication
        runBlocking { app.store.replaceAll(HomeLayout(), emptySet(), LauncherSettings.FRESH_INSTALL) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        ScreenDriver(c).run {
            pass(900); repeat(2) { swipe(Offset(decor.width * 0.5f, decor.height * 0.8f), Offset(decor.width * 0.5f, decor.height * 0.2f)) }; shot("rate")
            tap("Google Play で評価する"); pass(300)
            val i = shadowOf(c).nextStartedActivity
            assertEquals("market://details?id=jp.miyavi.android.kobitolauncher", i.dataString); assertEquals("com.android.vending", i.`package`)
            assertNotNull("押した後も残る", find("Google Play で評価する"))
        }
    }
}

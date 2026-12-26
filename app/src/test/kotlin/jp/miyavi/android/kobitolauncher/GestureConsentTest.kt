package jp.miyavi.android.kobitolauncher

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import jp.miyavi.android.kobitolauncher.feature.settings.GestureConsentSheet
import jp.miyavi.android.kobitolauncher.feature.settings.openGesturePermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** ユーザー補助の許可の前に説明を出し、「同意する」を押したときだけ端末の設定を開く。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GestureConsentTest {
    private fun ask(answer: String): String? {
        ScreenDriver.paced()
        val open = mutableStateOf(true)
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent { MaterialTheme { if (open.value) GestureConsentSheet({ a.openGesturePermission() }, { open.value = false }) } }
        ScreenDriver(a).pass(1200)
        val s = ScreenDriver(ShadowDialog.getLatestDialog().window!!)
        s.shot("consent")
        assertTrue(s.starting("画面の内容や、入力した文字は読み取りません").isNotEmpty())
        val phone = shadowOf(RuntimeEnvironment.getApplication())
        assertNull("答える前には開かない", phone.peekNextStartedActivity())
        s.tap(answer); s.pass(1200)
        assertFalse("閉じる", open.value)
        return phone.nextStartedActivity?.action
    }

    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.consent.yes"]) fun agreeing() = assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, ask("同意する"))
    @Test @Config(qualifiers = "ja-w411dp-h914dp-420dpi", instrumentedPackages = ["kobito.consent.no"]) fun declining() = assertNull(ask("今はしない"))
}

package jp.miyavi.android.genericlauncher.feature.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.genericlauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.genericlauncher.core.designsystem.ProvideLauncherHaptics
import jp.miyavi.android.genericlauncher.core.model.LauncherSettings
import jp.miyavi.android.genericlauncher.launcherApp

/** ランチャーの設定（contracts/ui.md の設定の表）。 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by launcherApp.store.settings.collectAsStateWithLifecycle(LauncherSettings())
            LauncherTheme {
                ProvideLauncherHaptics(settings.haptics) {
                    SettingsScreen(onBack = ::finish)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        launcherApp.wallpaper.refresh()
    }
}

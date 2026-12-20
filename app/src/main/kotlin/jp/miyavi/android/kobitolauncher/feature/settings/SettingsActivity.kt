package jp.miyavi.android.kobitolauncher.feature.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.kobitolauncher.core.designsystem.ProvideLauncherHaptics
import jp.miyavi.android.kobitolauncher.launcherApp

/** ランチャーの設定（contracts/ui.md の設定の表）。 */
class SettingsActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        launcherApp.wallpaper.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // 読み込むまでは描かない（テーマの色が一瞬だけ違って見えないように）
            val settings by launcherApp.store.settings.collectAsStateWithLifecycle(null)
            settings?.let { s ->
                LauncherTheme(s.colorTheme, s.customSeedArgb, s.fontFamily) {
                    ProvideLauncherHaptics(s.haptics) {
                        SettingsScreen(onBack = ::finish)
                    }
                }
            }
        }
    }
}

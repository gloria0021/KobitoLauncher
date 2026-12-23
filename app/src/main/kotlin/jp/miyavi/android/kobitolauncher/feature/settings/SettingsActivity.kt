package jp.miyavi.android.kobitolauncher.feature.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.kobitolauncher.core.designsystem.ProvideLauncherHaptics
import jp.miyavi.android.kobitolauncher.launcherApp

/** ランチャーの設定（contracts/ui.md の設定の表）。 */
class SettingsActivity : ComponentActivity() {
    /** フィードの歯車から来た: 「フィード」のページから始める。 */
    private var startWithFeed by androidx.compose.runtime.mutableIntStateOf(0)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra(EXTRA_PAGE) == PAGE_FEED) startWithFeed++
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_FEED = "feed"
    }

    override fun onStart() {
        super.onStart()
        launcherApp.wallpaper.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.getStringExtra(EXTRA_PAGE) == PAGE_FEED) startWithFeed++
        setContent {
            // 読み込むまでは描かない（テーマの色が一瞬だけ違って見えないように）
            val settings by launcherApp.store.settings.collectAsStateWithLifecycle(null)
            settings?.let { s ->
                LauncherTheme(s.colorTheme, s.customSeedArgb, s.fontFamily) {
                    ProvideLauncherHaptics(s.haptics) {
                        SettingsScreen(onBack = ::finish, startWithFeed = startWithFeed)
                    }
                }
            }
        }
    }
}

package jp.miyavi.android.kobitolauncher.feature.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.kobitolauncher.core.designsystem.ProvideLauncherHaptics
import jp.miyavi.android.kobitolauncher.launcherApp

/** ランチャーの設定（contracts/ui.md の設定の表）。 */
class SettingsActivity : ComponentActivity() {
    /** フィード・カレンダーの歯車から来た: そのページから始める（同じページでも、押すたびに新しい値になる）。 */
    private var start by androidx.compose.runtime.mutableStateOf<StartPage?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_PAGE)?.let { start = StartPage(it) }
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_FEED = "feed"
        const val PAGE_CALENDAR = "calendar"
    }

    /**
     * ホームに戻って、壁紙のシートを開く（本物のホームを見ながら決める）。既定のホームなら、部品を名指ししないホームの呼び出しで戻る
     * （名指しで開くと、今のホームとは別にもう 1 つ作られる）。
     */
    private fun openWallpapers(defaultHome: Boolean) {
        // 準備がまだなら、準備の壁紙の画面へ（シートの頼みを残すと、準備が終わった後に急に開いた。コードレビュー 2026-12-26）
        if (launcherApp.setup.step.value != null) launcherApp.setup.go(jp.miyavi.android.kobitolauncher.core.setup.SetupStep.Wallpaper)
        else launcherApp.wallpaperRequest.value = true
        val home = if (defaultHome) android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        else android.content.Intent(this, jp.miyavi.android.kobitolauncher.LauncherActivity::class.java)
        startActivity(home.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onStart() {
        super.onStart()
        launcherApp.wallpaper.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // ストアの「開く」やアプリ一覧からは、この設定が開く。はじめての起動の準備がまだなら、先にそちらを見せる（specs/006-first-run）
        if (intent.hasCategory(android.content.Intent.CATEGORY_LAUNCHER) && launcherApp.setup.step.value != null) {
            startActivity(android.content.Intent(this, jp.miyavi.android.kobitolauncher.LauncherActivity::class.java))
            finish()
            return
        }
        if (savedInstanceState == null) start = intent.getStringExtra(EXTRA_PAGE)?.let { StartPage(it) }
        setContent {
            // 読み込むまでは描かない（テーマの色が一瞬だけ違って見えないように）
            val settings by launcherApp.store.settings.collectAsStateWithLifecycle(null)
            settings?.let { s ->
                LauncherTheme(s.colorTheme, s.customSeedArgb, s.fontFamily) {
                    ProvideLauncherHaptics(s.haptics) {
                        SettingsScreen(onBack = ::finish, start = start, onWallpapers = ::openWallpapers)
                    }
                }
            }
        }
    }
}

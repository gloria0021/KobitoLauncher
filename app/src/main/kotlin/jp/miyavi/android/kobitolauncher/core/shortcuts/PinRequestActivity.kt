package jp.miyavi.android.kobitolauncher.core.shortcuts

import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 他のアプリの「ホーム画面に追加」（FR-048、research R16）。確認の後に空きへ置く。ロック中も受け付ける（FR-052）。
 */
class PinRequestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launcherApps = getSystemService(LauncherApps::class.java)
        val request = launcherApps.getPinItemRequest(intent)
        if (request == null || !request.isValid) {
            finish()
            return
        }
        val label = when (request.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> request.shortcutInfo?.let { (it.shortLabel ?: it.longLabel)?.toString() }
            else -> request.getAppWidgetProviderInfo(this)?.loadLabel(packageManager)
        }.orEmpty()
        setContent {
            val settings by launcherApp.store.settings.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            LauncherTheme(s.colorTheme, s.customSeedArgb, s.fontFamily) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text(stringResource(R.string.pin_title)) },
                    text = { Text(label) },
                    confirmButton = { TextButton(onClick = { accept(request) }) { Text(stringResource(R.string.pin_add)) } },
                    dismissButton = { TextButton(onClick = { finish() }) { Text(stringResource(R.string.pin_cancel)) } },
                )
            }
        }
    }

    private fun accept(request: LauncherApps.PinItemRequest) {
        val app = launcherApp
        lifecycleScope.launch {
            val settings = app.store.settings.first()
            when (request.requestType) {
                LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> {
                    val info = request.shortcutInfo
                    if (info != null && request.accept()) {
                        app.store.updateLayout { layout ->
                            val item = ShortcutItem(layout.nextId, info.`package`, info.id, app.apps.myUserSerial)
                            GridPlacement.addToHome(layout.copy(nextId = layout.nextId + 1), item, 0, settings.columns, settings.rows)
                        }
                    }
                }
                LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> {
                    val info = request.getAppWidgetProviderInfo(this@PinRequestActivity)
                    if (info != null) {
                        val id = app.widgets.allocateId()
                        if (request.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) })) {
                            // 一覧から置くときと同じ格子・同じ決め方で大きさを決める（C1）
                            val (cellW, cellH) = jp.miyavi.android.kobitolauncher.core.widgets.CellMetrics.cell(this@PinRequestActivity, settings.columns, settings.rows)
                            val (w, h) = jp.miyavi.android.kobitolauncher.feature.widgets.spanFor(info, cellW, cellH, settings.columns, settings.rows)
                            app.store.updateLayout { layout ->
                                val item = WidgetItem(layout.nextId, id, info.provider.flattenToString(), jp.miyavi.android.kobitolauncher.core.model.Cell(0, 0),
                                    Span(w, h))
                                GridPlacement.addToHome(layout.copy(nextId = layout.nextId + 1), item, 0, settings.columns, settings.rows)
                            }
                        } else {
                            app.widgets.deleteId(id)
                        }
                    }
                }
            }
            finish()
        }
    }
}

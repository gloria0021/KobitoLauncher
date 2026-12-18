package jp.miyavi.android.genericlauncher.core.shortcuts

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
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.genericlauncher.core.model.LauncherSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import jp.miyavi.android.genericlauncher.core.model.ShortcutItem
import jp.miyavi.android.genericlauncher.core.model.Span
import jp.miyavi.android.genericlauncher.core.model.WidgetItem
import jp.miyavi.android.genericlauncher.feature.home.GridPlacement
import jp.miyavi.android.genericlauncher.launcherApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.ceil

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
                            val metrics = resources.displayMetrics
                            val cellW = metrics.widthPixels / settings.columns.toFloat()
                            val cellH = metrics.heightPixels * 0.7f / settings.rows
                            val w = if (info.targetCellWidth > 0) info.targetCellWidth else ceil(info.minWidth / cellW).toInt()
                            val h = if (info.targetCellHeight > 0) info.targetCellHeight else ceil(info.minHeight / cellH).toInt()
                            app.store.updateLayout { layout ->
                                val item = WidgetItem(layout.nextId, id, info.provider.flattenToString(), jp.miyavi.android.genericlauncher.core.model.Cell(0, 0),
                                    Span(w.coerceIn(1, settings.columns), h.coerceIn(1, settings.rows)))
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

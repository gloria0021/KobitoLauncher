package jp.miyavi.android.genericlauncher.core.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Process

/** アプリごとにまとめたウィジェットの一覧（選ぶ画面用）。 */
data class WidgetProviderGroup(val packageName: String, val appLabel: String, val providers: List<AppWidgetProviderInfo>)

/**
 * ウィジェットを置く・描く・消す（research R7）。ホストの ID は 1 つ。
 * 許可（BIND_APPWIDGET）はシステムだけのものなので、結び付けられないときは利用者に許可を求める画面を通す。
 */
class LauncherWidgetHost(private val context: Context) {
    private val manager = AppWidgetManager.getInstance(context)
    val host = AppWidgetHost(context, HOST_ID)

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun deleteId(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    /** 確認なしで結び付けられれば true。false なら ACTION_APPWIDGET_BIND で許可を求める。 */
    fun bindIfAllowed(id: Int, provider: ComponentName): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, Process.myUserHandle(), provider, null)

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    fun createView(id: Int): AppWidgetHostView? {
        val info = info(id) ?: return null
        return host.createView(context.applicationContext, id, info)
    }

    fun providerGroups(): List<WidgetProviderGroup> {
        val pm = context.packageManager
        return manager.getInstalledProvidersForProfile(Process.myUserHandle())
            .groupBy { it.provider.packageName }
            .map { (pkg, list) ->
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                WidgetProviderGroup(pkg, label, list.sortedBy { it.loadLabel(pm) })
            }
            .sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.JAPANESE)) { it.appLabel })
    }

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    companion object {
        const val HOST_ID = 1024
    }
}

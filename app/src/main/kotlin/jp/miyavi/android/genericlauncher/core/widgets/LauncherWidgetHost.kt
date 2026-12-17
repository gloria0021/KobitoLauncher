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
    val host: AppWidgetHost = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
            LauncherAppWidgetHostView(context)
    }

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun deleteId(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    /** 確認なしで結び付けられれば true。false なら ACTION_APPWIDGET_BIND で許可を求める。 */
    fun bindIfAllowed(id: Int, provider: ComponentName): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, Process.myUserHandle(), provider, null)

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    fun createView(viewContext: Context, id: Int): LauncherAppWidgetHostView? {
        val info = info(id) ?: return null
        return host.createView(viewContext, id, info) as? LauncherAppWidgetHostView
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

/**
 * 長押しを拾うホストビュー。ウィジェットの中のボタンより先に長押しを見て、成立したら子への入力を取り消す
 * （ドラッグとメニューはランチャーが扱う）。
 */
class LauncherAppWidgetHostView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: ((x: Float, y: Float) -> Unit)? = null
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private val trigger = Runnable {
        longPressed = true
        onLongPress?.invoke(downX, downY)
        // 子に取り消しを送る
        val cancel = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; longPressed = false
                postDelayed(trigger, android.view.ViewConfiguration.getLongPressTimeout().toLong())
            }
            android.view.MotionEvent.ACTION_MOVE -> if (kotlin.math.hypot(ev.x - downX, ev.y - downY) > slop) removeCallbacks(trigger)
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> removeCallbacks(trigger)
        }
        return longPressed
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            removeCallbacks(trigger)
        }
        return longPressed || super.onTouchEvent(event)
    }
}

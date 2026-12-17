package jp.miyavi.android.genericlauncher.core.gestures

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * ジェスチャー用のユーザー補助サービス（FR-064〜067、research R20）。
 * 画面の中身を読む設定にせず（イベントを購読しない・canRetrieveWindowContent=false）、
 * ランチャーから頼まれた 2 つの操作（通知を開く・画面ロック）をシステムに渡すことだけを行う。
 */
class LauncherGestureService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: LauncherGestureService? = null

        val isEnabled: Boolean get() = instance != null

        fun openNotifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false

        fun lockScreen(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
    }
}

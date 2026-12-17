package jp.miyavi.android.genericlauncher.feature.home

/** 配置のロック（FR-052）。ロック中に許す操作だけを決める。 */
object LayoutLock {
    enum class Action { Launch, OpenMenu, AppInfo, Move, Add, Remove, Resize, CreateFolder, PinRequest, Hide, Uninstall }

    fun allows(locked: Boolean, action: Action): Boolean = !locked || action in ALLOWED_WHILE_LOCKED

    private val ALLOWED_WHILE_LOCKED = setOf(
        Action.Launch, Action.OpenMenu, Action.AppInfo,
        // 他のアプリからの「ホーム画面に追加」は、確認の後に受け付ける
        Action.PinRequest,
        // 非表示・アンインストールはホームの並びを変える操作ではない
        Action.Hide, Action.Uninstall,
    )
}

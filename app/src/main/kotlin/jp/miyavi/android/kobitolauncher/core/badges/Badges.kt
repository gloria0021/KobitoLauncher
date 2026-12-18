package jp.miyavi.android.kobitolauncher.core.badges

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 件数を数えるための通知の写し。中身（タイトル・本文・送り主）は持たない（FR-034）。 */
data class NotificationSnapshot(
    val packageName: String,
    val number: Int,
    val isGroupSummary: Boolean,
    val isOngoing: Boolean,
    val canShowBadge: Boolean,
    val hasContent: Boolean,
)

/** 数え方（FR-030、research R8、contracts/rules.md）。 */
object BadgeCounter {
    fun count(notifications: List<NotificationSnapshot>): Map<String, Int> =
        notifications.asSequence()
            .filter { it.canShowBadge && !it.isGroupSummary && !it.isOngoing && it.hasContent }
            .groupBy { it.packageName }
            .mapValues { (_, list) -> list.sumOf { if (it.number > 0) it.number else 1 } }
            .filterValues { it > 0 }
}

/** 今の件数（同じプロセスの通知リスナーが書き、ホームが読む）。保存しない。 */
object BadgeRepository {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    internal fun publish(counts: Map<String, Int>) { _counts.value = counts }
    internal fun setConnected(value: Boolean) {
        _connected.value = value
        if (!value) _counts.value = emptyMap()
    }
}

/** OS がバブルの通知をどう判定したか（[BadgeListenerService.bubbleVerdict]）。 */
data class BubbleVerdict(val isConversation: Boolean, val canBubble: Boolean)

/** 通知へのアクセス（FR-029）。件数だけを数え、中身は読まずに捨てる。ログにも出さない。 */
class BadgeListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        current = this
        BadgeRepository.setConnected(true)
        recount()
    }

    override fun onListenerDisconnected() {
        current = null
        handler.removeCallbacks(recountTask)
        BadgeRepository.setConnected(false)
    }

    override fun onDestroy() {
        if (current === this) current = null
        handler.removeCallbacks(recountTask)
        super.onDestroy()
    }

    companion object {
        @Volatile private var current: BadgeListenerService? = null

        /**
         * 自分の通知（バブル）を OS がどう判定したか。会話として扱われたか・バブルが許されたか。
         * 通知へのアクセスが無ければ null。中身は読まない。
         */
        fun bubbleVerdict(key: String): BubbleVerdict? {
            val service = current ?: return null
            val ranking = runCatching { service.currentRanking }.getOrNull() ?: return null
            val r = Ranking()
            if (!ranking.getRanking(key, r)) return null
            return BubbleVerdict(isConversation = r.isConversation, canBubble = r.canBubble())
        }
    }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = scheduleRecount()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = scheduleRecount()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = scheduleRecount()

    /**
     * 続けて届いた変化（投稿・削除・順位の更新が 1 回の通知で何度も来る）をまとめて 1 回だけ数え直す。毎回すべての通知を
     * 取り直していた（コードレビュー 2026-12-18）。件数への反映は 1 秒以内（FR-031）に収まる。
     */
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val recountTask = Runnable { recount() }

    private fun scheduleRecount() {
        handler.removeCallbacks(recountTask)
        handler.postDelayed(recountTask, RECOUNT_DEBOUNCE_MS)
    }

    private fun recount() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val ranking = runCatching { currentRanking }.getOrNull()
        val snapshots = active.map { sbn ->
            val n = sbn.notification
            val r = Ranking()
            val canShow = ranking?.getRanking(sbn.key, r) != true || r.canShowBadge()
            val extras = n.extras
            NotificationSnapshot(
                packageName = sbn.packageName,
                number = n.number,
                isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                isOngoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0,
                canShowBadge = canShow,
                hasContent = !extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank() ||
                    !extras.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank(),
            )
        }
        BadgeRepository.publish(BadgeCounter.count(snapshots))
    }
}

/** 続けて届いた通知の変化をまとめる時間。 */
private const val RECOUNT_DEBOUNCE_MS = 150L

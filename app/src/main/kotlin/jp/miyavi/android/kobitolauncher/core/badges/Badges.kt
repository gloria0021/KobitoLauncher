package jp.miyavi.android.kobitolauncher.core.badges

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull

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

/** OS がバブルの通知をどう判定したか（[BadgeListenerService.bubbleVerdict]）。 */
data class BubbleVerdict(val isConversation: Boolean, val canBubble: Boolean)

/** 通知へのアクセス（FR-029）。件数だけを数え、中身は読まずに捨てる。ログにも出さない。 */
class BadgeListenerService : NotificationListenerService() {
    private var countedVersion = -1L
    private var lastCounts: Map<String, Int> = emptyMap()

    override fun onListenerConnected() {
        current = this
        invalidate()
    }

    override fun onListenerDisconnected() = disconnect()

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (current === this) {
            current = null
            invalidate()
        }
    }

    companion object {
        @Volatile private var current: BadgeListenerService? = null
        private val changes = MutableStateFlow(0L)
        private fun invalidate() { changes.value++ }

        // 購読のない間は変更番号だけを進める。連続通知でも集計を先送りし続けない。
        val counts = changes.mapNotNull {
            val service = current ?: return@mapNotNull emptyMap<String, Int>()
            if (it == service.countedVersion) return@mapNotNull service.lastCounts
            delay(RECOUNT_DEBOUNCE_MS)
            if (service !== current) return@mapNotNull null
            val version = changes.value
            val counts = service.recount() ?: return@mapNotNull null
            if (service !== current) return@mapNotNull null
            service.lastCounts = counts
            service.countedVersion = version
            counts
        }.flowOn(Dispatchers.IO)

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
    override fun onNotificationPosted(sbn: StatusBarNotification?) = invalidate()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = invalidate()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = invalidate()

    private fun recount(): Map<String, Int>? {
        val active = runCatching { activeNotifications }.getOrNull() ?: return null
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
        return BadgeCounter.count(snapshots)
    }
}

/** 続けて届いた通知の変化をまとめる時間。 */
private const val RECOUNT_DEBOUNCE_MS = 150L

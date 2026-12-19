package jp.miyavi.android.kobitolauncher.feature.home

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.badges.BadgeListenerService
import jp.miyavi.android.kobitolauncher.feature.settings.PermissionCard
import jp.miyavi.android.kobitolauncher.feature.settings.PermissionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CHANNEL = "app_bubbles"
private const val ICON_PX = 128
private const val HEIGHT_DP = 580
private enum class Gate { Notify, Bubbles, Channel, Conversation, Ready }

/**
 * 通知を出したのにバブルにならなかったときの理由。バブルの許可は通知カテゴリの画面には無く、アプリ全体（バブルの設定）と
 * 会話ごと（会話の設定の「バブル」）にある。通知へのアクセスがあれば OS の判定（Ranking）で見分ける。
 */
internal fun refusalGate(conversationBubbleOff: Boolean, isConversation: Boolean?, canBubble: Boolean?): String = when {
    // canBubble が false なのは、会話のバブルがオフのときだけではない。行き先の画面が大きさを変えられない
    // （android:resizeableActivity="false"）ときも OS は false にする（AOSP BubbleExtractor.canLaunchInTaskView）。
    // 会話の設定へ送るのは、その会話の設定でバブルが切られているのを確かめたときだけ
    conversationBubbleOff -> "Conversation"
    isConversation == false -> "NotConversation"
    else -> "Refused"
}

private fun NotificationManager.gate(name: String): Gate {
    createNotificationChannel(NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_HIGH).apply {
        setShowBadge(false)
        setSound(null, null)
    })
    val channel = getNotificationChannel(CHANNEL)
    return when {
        !areNotificationsEnabled() -> Gate.Notify
        !areBubblesEnabled() || bubblePreference != NotificationManager.BUBBLE_PREFERENCE_ALL -> Gate.Bubbles
        channel.importance == NotificationManager.IMPORTANCE_NONE -> Gate.Channel
        else -> Gate.Ready
    }
}

@Composable
internal fun BubbleRequest(
    entry: AppEntry,
    /** お知らせ（スナックバー）に出す文言。ダイアログを閉じたあとも出し続けられるよう、ホームが出す。 */
    notify: (Int) -> Unit,
    close: () -> Unit,
) {
    val context = LocalContext.current
    val nm = remember { context.getSystemService(NotificationManager::class.java)!! }
    val channelName = stringResource(R.string.menu_bubble)
    var gate by remember { mutableStateOf<Gate?>(null) }
    var asked by remember { mutableStateOf(false) }
    var check by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked = true; check++ }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { check++ }
    fun failed() {
        notify(R.string.bubble_failed)
        close()
    }
    LaunchedEffect(check) {
        try {
            val result = withContext(Dispatchers.IO) { nm.gate(channelName) }
            gate = result
            if (result == Gate.Ready) {
                val id = withContext(Dispatchers.IO) { context.postBubble(entry, nm) }
                kotlinx.coroutines.delay(900)
                val rejected = withContext(Dispatchers.IO) {
                    nm.activeNotifications.firstOrNull { it.tag == id && it.notification.flags and Notification.FLAG_BUBBLE == 0 }?.key
                }
                if (rejected != null) {
                    // 会話ごとのバブルがオフか（利用者がその会話の設定で切った）
                    val conversationOff = withContext(Dispatchers.IO) {
                        runCatching { nm.getNotificationChannel(CHANNEL, id) }.getOrNull()
                            ?.let { it.conversationId == id && !it.canBubble() } == true
                    }
                    val verdict = BadgeListenerService.bubbleVerdict(rejected)
                    val reason = refusalGate(conversationOff, verdict?.isConversation, verdict?.canBubble)
                    // 理由だけを残す（アプリ名・通知の中身は出さない。憲章 IV）
                    Log.i(TAG, "bubble refused: $reason conversation=${verdict?.isConversation} canBubble=${verdict?.canBubble}")
                    nm.cancel(id, 1)
                    if (reason == "Conversation") {
                        gate = Gate.Conversation
                    } else {
                        // 大きさを変えられないアプリは設定で直せないので、ダイアログではなくお知らせで伝えて閉じる（マスター指定 2026-12-18）
                        notify(R.string.bubble_refused)
                        close()
                    }
                    return@LaunchedEffect
                }
                // バブルになったか、通知ごと消えたか（行き先のアプリが小窓の中で開けず、別の窓へ移ると OS はバブルを片付ける。
                // そのときは何も出ずに終わっていた。マスター指摘 2026-12-18: Slack でスナックバーも出ない）
                kotlinx.coroutines.delay(BUBBLE_SETTLE_MS)
                val alive = withContext(Dispatchers.IO) {
                    nm.activeNotifications.firstOrNull { it.tag == id }?.let { it.notification.flags and Notification.FLAG_BUBBLE != 0 }
                }
                // 理由だけを残す（アプリ名は出さない。憲章 IV）
                Log.i(TAG, "bubble posted: alive=$alive")
                if (alive != true) {
                    nm.cancel(id, 1)
                    // 行き先のアプリが自分の画面（singleTask など）へ移ると、OS は小窓を閉じてアプリを全画面で開く。そのときホームは
                    // 隠れているので、スナックバーでは見えない。ほかのアプリの上にも出るトーストで伝える（マスター指摘 2026-12-18: Slack）
                    android.widget.Toast.makeText(context.applicationContext, R.string.bubble_vanished, android.widget.Toast.LENGTH_LONG).show()
                }
                close()
            }
        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { failed() }
    }
    val step = gate ?: return
    if (step == Gate.Ready) return
    val request = step == Gate.Notify && !asked
    Dialog(onDismissRequest = close) {
        PermissionCard(
            icon = R.drawable.ic_huge_layers, title = stringResource(R.string.menu_bubble),
            summary = stringResource(when (step) {
                Gate.Notify -> R.string.bubble_notify
                Gate.Channel -> R.string.bubble_channel
                Gate.Conversation -> R.string.bubble_conversation
                else -> R.string.bubble_enable
            }),
            state = PermissionState.Needed, status = null,
            actionLabel = if (request) null else stringResource(R.string.bubble_settings),
            onRequest = {
                try {
                    if (request) permission.launch(POST_NOTIFICATIONS) else {
                        val action = when (step) {
                            Gate.Notify -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
                            Gate.Channel, Gate.Conversation -> Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                            else -> Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS
                        }
                        val intent = Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
                        // 会話の設定（「バブル」のスイッチがある画面）を開く
                        if (step == Gate.Conversation) intent.putExtra(Settings.EXTRA_CONVERSATION_ID, bubbleId(entry))
                        settings.launch(intent)
                    }
                } catch (_: RuntimeException) { failed() }
            },
        )
    }
}

private const val TAG = "LauncherBubble"

/** バブルを出してから、消えていないかを確かめるまでの時間（小窓が開いて、行き先のアプリが動き出すまで）。 */
private const val BUBBLE_SETTLE_MS = 2500L

private fun bubbleId(entry: AppEntry) = "bubble:" + entry.component.flattenToString()

internal fun bubbleIntent(component: android.content.ComponentName): Intent =
    Intent.makeMainActivity(component).setFlags(0)

private fun Context.postBubble(entry: AppEntry, nm: NotificationManager): String {
    check(checkSelfPermission(POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    val id = bubbleId(entry)
    val icon = Icon.createWithBitmap(entry.info.getIcon(0).toBitmap(ICON_PX, ICON_PX))
    val person = Person.Builder().setKey(id).setName(entry.label).setIcon(icon).build()
    val intent = bubbleIntent(entry.component)
    getSystemService(ShortcutManager::class.java)!!.pushDynamicShortcut(
        ShortcutInfo.Builder(this, id).setShortLabel(entry.label).setIcon(icon)
            .setIntent(intent).setPerson(person).setLongLived(true)
            .build(),
    )
    // Android requires a mutable, explicitly targeted activity pending intent for bubbles.
    val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    val metadata = Notification.BubbleMetadata.Builder(pi, icon).setDesiredHeight(HEIGHT_DP)
        .setAutoExpandBubble(true).setSuppressNotification(true).build()
    val title = getString(R.string.menu_bubble)
    val style = Notification.MessagingStyle(Person.Builder().setName(getString(R.string.app_name)).build())
        .addMessage(title, System.currentTimeMillis(), person)
    val notification = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_huge_layers)
        .setStyle(style).setShortcutId(id).setCategory(Notification.CATEGORY_MESSAGE)
        .setOnlyAlertOnce(true).setBubbleMetadata(metadata).setVisibility(Notification.VISIBILITY_SECRET).build()
    // 前の通知を消してから出し直す。前に小窓を閉じた通知を更新すると、OS は「閉じられた」ままにしてバブルにしない
    nm.cancel(id, 1)
    nm.notify(id, 1, notification)
    return id
}

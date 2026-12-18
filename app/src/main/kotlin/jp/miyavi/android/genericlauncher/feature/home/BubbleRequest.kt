package jp.miyavi.android.genericlauncher.feature.home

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
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.apps.AppEntry
import jp.miyavi.android.genericlauncher.feature.settings.PermissionCard
import jp.miyavi.android.genericlauncher.feature.settings.PermissionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CHANNEL = "app_bubbles"
private const val ICON_PX = 128
private const val HEIGHT_DP = 580
private enum class Gate { Notify, Bubbles, Channel, Ready }

private fun NotificationManager.gate(): Gate {
    createNotificationChannel(NotificationChannel(CHANNEL, "バブル", NotificationManager.IMPORTANCE_HIGH).apply {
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
internal fun BubbleRequest(entry: AppEntry, close: () -> Unit) {
    val context = LocalContext.current
    val nm = remember { context.getSystemService(NotificationManager::class.java)!! }
    var gate by remember { mutableStateOf<Gate?>(null) }
    var asked by remember { mutableStateOf(false) }
    var check by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked = true; check++ }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { check++ }
    fun failed() {
        Toast.makeText(context, R.string.bubble_failed, Toast.LENGTH_SHORT).show()
        close()
    }
    LaunchedEffect(check) {
        try {
            val result = withContext(Dispatchers.IO) { nm.gate() }
            gate = result
            if (result == Gate.Ready) {
                val id = withContext(Dispatchers.IO) { context.postBubble(entry, nm) }
                kotlinx.coroutines.delay(900)
                val rejected = withContext(Dispatchers.IO) {
                    nm.activeNotifications.any { it.tag == id && it.notification.flags and Notification.FLAG_BUBBLE == 0 }
                }
                if (rejected) {
                    nm.cancel(id, 1)
                    gate = Gate.Channel
                    return@LaunchedEffect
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
                else -> R.string.bubble_enable
            }),
            state = PermissionState.Needed, status = null,
            actionLabel = if (request) null else stringResource(R.string.bubble_settings),
            onRequest = {
                try {
                    if (request) permission.launch(POST_NOTIFICATIONS) else {
                        val action = when (step) {
                            Gate.Notify -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
                            Gate.Channel -> Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                            else -> Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS
                        }
                        settings.launch(Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL))
                    }
                } catch (_: RuntimeException) { failed() }
            },
        )
    }
}

internal fun bubbleIntent(component: android.content.ComponentName): Intent =
    Intent.makeMainActivity(component).setFlags(0)

private fun Context.postBubble(entry: AppEntry, nm: NotificationManager): String {
    check(checkSelfPermission(POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    val id = "bubble:" + entry.component.flattenToString()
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
    nm.notify(id, 1, notification)
    return id
}

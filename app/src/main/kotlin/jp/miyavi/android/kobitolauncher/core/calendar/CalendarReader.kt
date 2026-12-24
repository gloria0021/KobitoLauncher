package jp.miyavi.android.kobitolauncher.core.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.time.Instant

/** 端末のカレンダーを読む窓口（読むだけで、書かない。憲章 IV）。試験で差し替える。 */
interface CalendarReader {
    fun granted(): Boolean
    fun calendars(): List<CalendarInfo>
    /** [from] から [to] に掛かる予定（繰り返しは展開済み）。待つのをやめたら、読むのも途中でやめる。 */
    suspend fun instances(from: Instant, to: Instant, calendarIds: Set<Long>): List<EventInstance>
    /** 予定かカレンダーが変わった知らせ。定期的には見に行かない（憲章 V）。 */
    fun changes(): Flow<Unit>
}

/** 端末を替えても同じになる、カレンダーの見分けの値。メールアドレスを設定やバックアップに残さないよう、混ぜて短くした値だけを使う。 */
object CalendarKeys {
    fun of(accountType: String, accountName: String, owner: String, name: String): String {
        // 持ち主の値が無いカレンダー（端末の中だけのもの）は、名前で見分ける
        return hash(accountType, accountName, owner.ifBlank { name })
    }

    /**
     * 同じアカウント・同じ持ち主のカレンダーが 2 つ以上あるときは、[of] では見分けられない。そのときだけ、端末の中の名前（[inner]）も混ぜた値を使う。
     * いつも混ぜると、名前を変えただけで選択が外れる。1 つになったら [of] に戻し、混ぜた値で残っている設定も読む。どれのことか決まらない古い値は使わない。
     */
    fun distinct(list: List<Pair<CalendarInfo, String>>): List<CalendarInfo> {
        val counts = list.groupingBy { it.first.key }.eachCount()
        return list.map { (c, inner) ->
            val fine = hash(c.key, inner)
            if (counts.getValue(c.key) > 1) c.copy(key = fine) else c.copy(alias = fine)
        }
    }

    private fun hash(vararg parts: String): String {
        val raw = parts.joinToString("\u0000")
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }
}

/** CalendarContract を読む。予定の中身はログに出さない（憲章 IV）。 */
class DeviceCalendars(context: Context) : CalendarReader {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    override fun granted(): Boolean = app.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override fun calendars(): List<CalendarInfo> {
        if (!granted()) return emptyList()
        val projection = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.CALENDAR_COLOR,
            Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.IS_PRIMARY, Calendars.OWNER_ACCOUNT, Calendars.VISIBLE, Calendars.NAME,
        )
        val out = mutableListOf<Pair<CalendarInfo, String>>()
        resolver.query(Calendars.CONTENT_URI, projection, "${Calendars.SYNC_EVENTS} = 1", null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1).orEmpty()
                val account = c.getString(3).orEmpty()
                val type = c.getString(4).orEmpty()
                out += CalendarInfo(
                    id = c.getLong(0), name = name, color = c.getInt(2), accountName = account, accountType = type,
                    isPrimary = !c.isNull(5) && c.getInt(5) == 1, key = CalendarKeys.of(type, account, c.getString(6).orEmpty(), name),
                    visible = c.isNull(7) || c.getInt(7) == 1,
                ) to c.getString(8).orEmpty().ifBlank { name }
            }
        }
        return CalendarKeys.distinct(out).sortedWith(compareBy<CalendarInfo> { it.accountName }.thenByDescending { it.isPrimary }.thenBy { it.name })
    }

    /** 予定の色は、予定に色が付いていればそれ、無ければカレンダーの色（端末の値のまま。設定で変えた色は [CalendarRepository] が当てる）。 */
    override suspend fun instances(from: Instant, to: Instant, calendarIds: Set<Long>): List<EventInstance> {
        if (!granted() || calendarIds.isEmpty()) return emptyList()
        return coroutineScope {
            val signal = CancellationSignal()
            val watch = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { signal.cancel() } }
            try { query(from, to, calendarIds, signal) } finally { watch.cancel() }
        }
    }

    private fun query(from: Instant, to: Instant, calendarIds: Set<Long>, cancel: CancellationSignal): List<EventInstance> {
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.toEpochMilli())
            ContentUris.appendId(it, to.toEpochMilli())
        }.build()
        val projection = arrayOf(
            Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
            Instances.DISPLAY_COLOR, Instances.SELF_ATTENDEE_STATUS, Instances.STATUS, Instances.EVENT_COLOR, Instances.UID_2445,
        )
        val selection = "${Instances.CALENDAR_ID} IN (${calendarIds.joinToString(",") { "?" }})"
        val out = mutableListOf<EventInstance>()
        resolver.query(uri, projection, selection, calendarIds.map { it.toString() }.toTypedArray(), "${Instances.BEGIN} ASC", cancel)?.use { c ->
            while (c.moveToNext()) {
                val own = if (c.isNull(9)) 0 else c.getInt(9)
                out += EventInstance(
                    eventId = c.getLong(0), calendarId = c.getLong(1), title = c.getString(2).orEmpty(),
                    begin = Instant.ofEpochMilli(c.getLong(3)), end = Instant.ofEpochMilli(c.getLong(4)), allDay = c.getInt(5) == 1,
                    color = if (own != 0) own else c.getInt(6), ownColor = own != 0,
                    response = responseOf(if (c.isNull(7)) null else c.getInt(7)),
                    canceled = !c.isNull(8) && c.getInt(8) == Events.STATUS_CANCELED,
                    uid = if (c.isNull(10)) null else c.getString(10).takeIf { it.isNotBlank() },
                )
            }
        }
        return out
    }

    override fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        val watching = runCatching { resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }.isSuccess
        awaitClose { if (watching) resolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun responseOf(status: Int?): Response = when (status) {
        Attendees.ATTENDEE_STATUS_ACCEPTED -> Response.Accepted
        Attendees.ATTENDEE_STATUS_DECLINED -> Response.Declined
        Attendees.ATTENDEE_STATUS_INVITED -> Response.NeedsAction
        Attendees.ATTENDEE_STATUS_TENTATIVE -> Response.Tentative
        else -> Response.None
    }
}

package jp.miyavi.android.kobitolauncher

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarReader
import jp.miyavi.android.kobitolauncher.core.calendar.EventInstance
import kotlinx.coroutines.flow.emptyFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 計測版の予定。端末のカレンダーは読まず、許可も求めない（人の予定に触れない。毎回同じ重さで測れる）。 */
private class BenchmarkCalendars : CalendarReader {
    private val list = listOf(CalendarInfo(1, "me", 0xFF4285F4.toInt(), "me", "local", true, "k-1"), CalendarInfo(2, "work", 0xFFF4511E.toInt(), "me", "local", false, "k-2"), CalendarInfo(3, "team", 0xFF0B8043.toInt(), "me", "local", false, "k-3"))
    override fun granted() = true
    override fun calendars() = list
    override fun changes() = emptyFlow<Unit>()
    override suspend fun instances(from: Instant, to: Instant, calendarIds: Set<Long>): List<EventInstance> {
        val zone = ZoneId.systemDefault()
        return (LocalDate.ofInstant(from, zone).toEpochDay() - 1..LocalDate.ofInstant(to, zone).toEpochDay()).flatMap { d ->
            val start = LocalDate.ofEpochDay(d).atStartOfDay(zone).toInstant()
            HOURS.mapIndexed { i, (a, b) -> EventInstance(d * 100 + i, 1L + i % 3, "Event ${i + 1}", start.plusSeconds((a * 3600).toLong()), start.plusSeconds((b * 3600).toLong()), false, list[i % 3].color) }
        }.filter { it.calendarId in calendarIds && it.begin < to && it.end > from }
    }

    private companion object { val HOURS = listOf(8.0 to 9.0, 9.5 to 12.0, 10.5 to 11.5, 13.0 to 17.0, 13.0 to 15.0, 14.5 to 15.5, 16.0 to 18.0, 19.0 to 21.0) }
}

/** ホームより先に、計測版の予定へ差し替える（プロバイダーは Application の前に動く）。 */
class BenchmarkCalendarProvider : ContentProvider() {
    override fun onCreate(): Boolean { context!!.launcherApp.calendarReader = { BenchmarkCalendars() }; return true }
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}

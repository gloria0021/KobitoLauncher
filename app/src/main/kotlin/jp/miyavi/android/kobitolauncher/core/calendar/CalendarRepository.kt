package jp.miyavi.android.kobitolauncher.core.calendar

import jp.miyavi.android.kobitolauncher.core.model.CalendarPick
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** 1 つのビューの 1 日分。[names] は予定に添える持ち主の名前（カレンダーが 1 つなら空）。 */
data class CalendarDay(val agenda: DayAgenda, val nextCount: Int, val names: Map<Long, String>)

/** カレンダーの面と設定が使う、予定の出どころ（specs/003-calendar-pane）。中身は手元に残さず、開くときに端末から読む。 */
class CalendarRepository(private val reader: CalendarReader) {
    private val allowed = MutableStateFlow(reader.granted())
    /** 端末の「カレンダー」の許可。端末の設定で変わるので、画面に戻るたびに [check] で見直す。 */
    val granted: StateFlow<Boolean> = allowed.asStateFlow()
    fun check() { allowed.value = reader.granted() }

    fun changes(): Flow<Unit> = reader.changes()

    suspend fun calendars(): List<CalendarInfo> = withContext(Dispatchers.IO) { runCatching { reader.calendars() }.getOrDefault(emptyList()) }

    /** [date] の、[views] それぞれの予定（鍵はビューの id）。読めなければ null。端末への問い合わせは、ビューの数によらず 1 回。待つのをやめたら、問い合わせも止める。 */
    suspend fun load(views: List<CalendarView>, date: LocalDate, zone: ZoneId, colors: Map<String, Int>): Map<String, CalendarDay>? = withContext(Dispatchers.IO) {
        if (!reader.granted()) return@withContext null
        runCatching {
            val all = reader.calendars()
            val picked = views.associate { it.id to pick(it, all) }
            val tint = all.mapNotNull { c -> c.colorIn(colors)?.let { c.id to it } }.toMap()
            val (from, _) = AgendaBuilder.queryWindow(date, zone)
            val (_, to) = AgendaBuilder.queryWindow(date.plusDays(1), zone)
            val events = reader.instances(from, to, picked.values.flatten().toSet()).map { e -> if (e.ownColor) e else tint[e.calendarId]?.let { e.copy(color = it) } ?: e }
            picked.mapValues { (_, ids) ->
                val next = AgendaBuilder.build(events, date.plusDays(1), zone, ids)
                CalendarDay(
                    AgendaBuilder.build(events, date, zone, ids),
                    next.timed.count { !it.startsBeforeDay } + next.allDay.size,
                    CalendarLabels.forGroup(all, ids),
                )
            }
        }.getOrNull()
    }

    companion object {
        /** [view] に出すカレンダー。カレンダーのアプリで全部隠していれば、何も出さない（隠した予定を勝手に見せない）。自分のカレンダーが分からない端末では、表示にしてあるもの。 */
        fun pick(view: CalendarView, all: List<CalendarInfo>): Set<Long> = when (view.pick) {
            CalendarPick.All -> all
            CalendarPick.Visible -> all.filter { it.visible }
            CalendarPick.Primary -> all.filter { it.isPrimary }.ifEmpty { all.filter { it.visible } }
            CalendarPick.Chosen -> all.filter { it.isIn(view.calendars) }
        }.mapTo(LinkedHashSet()) { it.id }
    }
}

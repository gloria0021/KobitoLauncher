package jp.miyavi.android.kobitolauncher.core.calendar

/**
 * 日ビューの帯に添える、カレンダーの持ち主の名前（マスター指定 2026-12-15「誰のカレンダーか分かるように」）。
 * 名前は端末のカレンダーの表示名。Google のメインのカレンダーは表示名がメールアドレスなので、@ の前だけにする
 * （連絡先は読まない。憲章 IV で許可を求める権限は READ_CALENDAR だけ）。
 * グループのカレンダーが 1 つなら、誰のかは明らかなので出さない（空の表を返す）。
 */
object CalendarLabels {
    fun forGroup(calendars: List<CalendarInfo>, calendarIds: Set<Long>): Map<Long, String> {
        val inGroup = calendars.filter { it.id in calendarIds }
        if (inGroup.size < 2) return emptyMap()
        return inGroup.associate { it.id to label(it.name) }.filterValues { it.isNotBlank() }
    }

    /**
     * まとめた予定の持ち主の連名（「自分・家族」）。グループのカレンダーが全部そろえば「全員」（3 つ以上のとき）。
     * [names] が空（グループのカレンダーが 1 つ）なら null。
     */
    fun owners(names: Map<Long, String>, calendarIds: List<Long>, everyone: String): String? {
        val list = calendarIds.mapNotNull { names[it] }
        if (list.isEmpty()) return null
        if (list.size >= 3 && list.size == names.size) return everyone
        return list.joinToString("・")
    }

    fun label(name: String): String = name.trim().let { if ('@' in it) it.substringBefore('@') else it }
}

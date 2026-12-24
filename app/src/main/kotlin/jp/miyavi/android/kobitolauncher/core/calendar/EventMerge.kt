package jp.miyavi.android.kobitolauncher.core.calendar

import java.text.Normalizer

/**
 * 別々のカレンダーに入った同じ予定を 1 つにまとめる（マスター指定 2026-12-17）。
 * 始まりと終わり（と終日かどうか）が同じで、さらに次のどちらかなら同じ予定とみなす。
 * - 招待で共有された同じ予定（[EventInstance.uid] が同じ）。タイトルを変えていても確実。
 * - タイトルが、表記をそろえると完全に一致する（[normalize]）。
 * 前方一致・「含む」は使わない（「【六甲道】第3週木曜日」と「【六甲道】第3週レッスン」、「出勤」と「再出勤」をまとめてしまう）。
 * 同じカレンダーの中の重複はまとめない（重ねても同じ色で意味が無い）。
 *
 * まとめた予定は、手前の 1 つ（[front]）に、ほかを [EventInstance.others] として持たせる。
 */
object EventMerge {

    fun merge(instances: List<EventInstance>): List<EventInstance> {
        val groups = mutableListOf<MutableList<EventInstance>>()
        for (e in instances) {
            val g = groups.firstOrNull { g -> g.none { it.calendarId == e.calendarId } && same(g.first(), e) }
            if (g != null) g += e else groups += mutableListOf(e)
        }
        return groups.map { g ->
            if (g.size == 1) g.single()
            else {
                val sorted = g.sortedWith(FRONT_ORDER)
                sorted.first().copy(others = sorted.drop(1))
            }
        }
    }

    fun same(a: EventInstance, b: EventInstance): Boolean {
        if (a.begin != b.begin || a.end != b.end || a.allDay != b.allDay) return false
        if (a.uid != null && a.uid == b.uid) return true
        val ta = normalize(a.title)
        return ta.isNotEmpty() && ta == normalize(b.title)
    }

    /** 全角・半角をそろえ（NFKC）、前後の空白を除き、続いた空白を 1 つにし、英字を小文字にする。 */
    fun normalize(title: String): String =
        Normalizer.normalize(title, Normalizer.Form.NFKC).trim().replace(Regex("\\s+"), " ").lowercase()

    /** 手前に出すのは、返事を待っていない予定（縁だけの面にならないように）、次にカレンダーの ID の小さい順。 */
    private val FRONT_ORDER = compareBy<EventInstance> { if (it.response == Response.NeedsAction) 1 else 0 }.thenBy { it.calendarId }
}

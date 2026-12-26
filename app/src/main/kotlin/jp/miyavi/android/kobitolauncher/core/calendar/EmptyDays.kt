package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Instant
import java.time.LocalDate

/** 予定が 1 件も無い日の過ごし方（案 C「1 日をすごす」。マスター選択 2026-12-26。モック kobitolauncher-calendar-empty）。 */
enum class EmptyMood {
    /** 朝: のびをする。 */
    Morning,
    /** 昼: 今の時刻の水面に浮かぶ。 */
    Daytime,
    /** 夜・終わった日: 眠る。 */
    Night,
    /** 先の日: 笑って挨拶する。 */
    Ahead;

    companion object {
        private const val NOON_FROM = 10
        private const val NIGHT_FROM = 18

        /** [agenda] に予定があれば null。終日の予定だけの日も、空の日とはみなさない。[endHour] はその面の範囲の終わり。 */
        fun of(agenda: DayAgenda, at: Instant, today: LocalDate, endHour: Int): EmptyMood? {
            val hour = at.atZone(agenda.zone).hour
            return when {
                !agenda.isEmpty -> null
                agenda.date.isAfter(today) -> Ahead
                agenda.date.isBefore(today) || hour >= minOf(NIGHT_FROM, endHour) -> Night
                hour < NOON_FROM -> Morning
                else -> Daytime
            }
        }
    }
}

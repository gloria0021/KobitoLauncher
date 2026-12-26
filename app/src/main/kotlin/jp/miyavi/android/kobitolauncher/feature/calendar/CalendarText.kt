package jp.miyavi.android.kobitolauncher.feature.calendar

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.provider.CalendarContract
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.model.CalendarPick
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal fun clock(t: Instant, zone: ZoneId): String = t.atZone(zone).let { "%d:%02d".format(it.hour, it.minute) }

/** 日の始まりからの分（次の日に掛かる分は 24 時を超える）。 */
internal fun minuteOf(t: Instant, date: LocalDate, zone: ZoneId): Float = Duration.between(date.atStartOfDay(zone).toInstant(), t).seconds / 60f

internal fun Resources.span(minutes: Long): String {
    val h = (minutes / 60).toInt()
    val m = (minutes % 60).toInt()
    return when {
        h > 0 && m > 0 -> getString(R.string.duration_hm, h, m)
        h > 0 -> getString(R.string.duration_h, h)
        else -> getString(R.string.duration_m, m)
    }
}

/** 残りの分は切り上げる（「あと 0 分」を出さない）。 */
internal fun minutesUp(from: Instant, to: Instant): Long = ((Duration.between(from, to).seconds + 59) / 60).coerceAtLeast(0)

internal fun Resources.eventTitle(raw: String): String = raw.ifBlank { getString(R.string.calendar_untitled) }

/** ビューの名前。付けていなければ、見せ方の名前（初めの試作で作ったビューは、選び方の名前のまま）。 */
internal fun Resources.viewName(view: CalendarView): String = view.name.ifBlank {
    getString(when (view.pick) {
        CalendarPick.Primary -> R.string.calendar_view_own
        CalendarPick.All -> R.string.calendar_view_all
        else -> if (view.mode == CalendarViewMode.Timeline) R.string.calendar_mode_timeline else R.string.calendar_mode_day
    })
}

/**
 * 1 行の高さ（px）。文字を大きくする設定では、Compose は行の高さを「文字の大きさ × 比率」で決める（小さい文字ほど大きく伸びるため）。
 * lineHeight をそのまま px に直すと、実際より低くなり、文字 200% で行が重なった（コードレビュー 2026-12-26）。
 */
internal fun Density.lineOf(style: TextStyle): Float =
    if (style.fontSize.isSp && style.lineHeight.isSp) style.lineHeight.value / style.fontSize.value * style.fontSize.toPx() else style.lineHeight.toPx()

internal fun TextStyle.sized(factor: Float): TextStyle = copy(fontSize = fontSize.by(factor), lineHeight = lineHeight.by(factor))
private fun TextUnit.by(f: Float) = if (isSpecified) this * f else this

/** カレンダーのアプリで開く（ランチャーは予定を書かない）。Google カレンダーがあればそれで、無ければ端末の決めたアプリで。 */
internal object CalendarApp {
    private const val GOOGLE = "com.google.android.calendar"

    fun event(context: Context, id: Long, begin: Instant, end: Instant) = open(
        context, Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)).at(begin, end),
    )

    /** 空きを押した: その時間を入れて「予定を作成」。今いる空きは、今を 5 分単位に切り上げた時刻から。 */
    fun create(context: Context, begin: Instant, end: Instant, now: Instant) {
        val from = if (now > begin && now < end) Instant.ofEpochSecond((now.epochSecond + STEP - 1) / STEP * STEP).coerceAtMost(end) else begin
        open(context, Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).at(from, end))
    }

    fun day(context: Context, at: Instant) =
        open(context, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").also { ContentUris.appendId(it, at.toEpochMilli()) }.build()))

    private fun Intent.at(begin: Instant, end: Instant) =
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.toEpochMilli()).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.toEpochMilli())

    private fun open(context: Context, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(Intent(intent).setPackage(GOOGLE))
        } catch (_: ActivityNotFoundException) {
            runCatching { context.startActivity(intent) }
        }
    }

    private const val STEP = 300L
}

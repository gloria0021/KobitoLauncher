package jp.miyavi.android.kobitolauncher.feature.setup

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import com.materialkolor.hct.Hct
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarReader
import jp.miyavi.android.kobitolauncher.core.calendar.EventInstance
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedCache
import jp.miyavi.android.kobitolauncher.core.feed.FeedLibrary
import jp.miyavi.android.kobitolauncher.core.feed.FeedPhotos
import jp.miyavi.android.kobitolauncher.core.feed.FeedPicture
import jp.miyavi.android.kobitolauncher.core.feed.FeedPictures
import jp.miyavi.android.kobitolauncher.core.feed.FeedRepository
import jp.miyavi.android.kobitolauncher.core.feed.FeedSiteStatus
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode
import jp.miyavi.android.kobitolauncher.core.model.FeedLayout
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 準備の見本の予定（specs/006-first-run FR-021d）。端末の予定は読まない。日付は今日、時刻は 9:41 に固定する。
 */
internal class SampleCalendar(private val res: Resources, private val zone: ZoneId = ZoneId.systemDefault(), private val today: LocalDate = LocalDate.now(zone)) : CalendarReader {
    val now: Instant = today.atTime(9, 41).atZone(zone).toInstant()

    override fun granted() = true
    override fun calendars() = listOf(CalendarInfo(1, "", COLORS[0], "", "", isPrimary = true, key = "sample"))
    override fun changes(): Flow<Unit> = emptyFlow()
    override suspend fun instances(from: Instant, to: Instant, calendarIds: Set<Long>): List<EventInstance> = listOf(
        event(1, R.string.sample_event_prepare, today, LocalTime.of(9, 0), LocalTime.of(10, 30), 0),
        event(2, R.string.sample_event_lunch, today, LocalTime.of(13, 0), LocalTime.of(14, 0), 1),
        event(3, R.string.sample_event_meeting, today, LocalTime.of(15, 30), LocalTime.of(17, 0), 2),
        event(4, R.string.sample_event_lunch, today.plusDays(1), LocalTime.of(12, 0), LocalTime.of(13, 0), 1),
    ).filter { it.end > from && it.begin < to }

    private fun event(id: Long, title: Int, day: LocalDate, from: LocalTime, to: LocalTime, color: Int) =
        EventInstance(id, 1, res.getString(title), day.atTime(from).atZone(zone).toInstant(), day.atTime(to).atZone(zone).toInstant(), allDay = false, color = COLORS[color], ownColor = true)

    companion object {
        private val COLORS = intArrayOf(hue(255.0), hue(150.0), hue(10.0))
        /** 見本の設定（2 つの見せ方だけを、初めの形で）。 */
        fun settings(s: LauncherSettings) = s.copy(
            calendarEnabled = true, calendarTextScale = 100, calendarColors = emptyMap(),
            calendarViews = listOf(CalendarView("sample-timeline", mode = CalendarViewMode.Timeline), CalendarView("sample-day", mode = CalendarViewMode.Day)),
        )
    }
}

private fun hue(h: Double, tone: Double = 55.0): Int = Hct.from(h, 60.0, tone).toInt()

/**
 * 準備の見本の記事（FR-021c・d）。通信も保存もしない。写真は、このために作って同梱したものだけ。
 */
internal class SampleFeed(context: Context) : FeedLibrary {
    private val res = context.resources
    private class Sample(val title: Int, val site: Int, val photo: Int?, val minutes: Long, val body: Int? = null)
    private val samples = listOf(
        Sample(R.string.sample_article_sculpture, R.string.sample_site_art, R.drawable.sample_feed_sculpture, 23, R.string.sample_article_sculpture_body),
        Sample(R.string.sample_article_robot, R.string.sample_site_tech, R.drawable.sample_feed_robot, 60),
        Sample(R.string.sample_article_train, R.string.sample_site_travel, R.drawable.sample_feed_train, 60),
        Sample(R.string.sample_article_books, R.string.sample_site_town, null, 120),
        Sample(R.string.sample_article_bread, R.string.sample_site_kitchen, R.drawable.sample_feed_bread, 180),
        Sample(R.string.sample_article_room, R.string.sample_site_life, R.drawable.sample_feed_room, 300),
    )
    val sites = samples.mapIndexed { i, s -> FeedSite("https://sample.invalid/$i", res.getString(s.site)) }
    private val start = System.currentTimeMillis()
    override val consent: StateFlow<Boolean?> = MutableStateFlow(true)
    override val cache: StateFlow<FeedCache?> = MutableStateFlow(
        FeedCache(
            samples.mapIndexed { i, s ->
                // 並びは今の順のまま、どれも今日の記事にする（日付が変わった直後に、昨日の区切りが入らないように）
                val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val time = (start - s.minutes * 60_000L).coerceAtLeast(midnight) - i
                FeedArticle(
                    id = sites[i].url + "/a", site = sites[i].url, siteName = sites[i].name, title = res.getString(s.title), summary = s.body?.let(res::getString).orEmpty(),
                    link = sites[i].url, time = time, picture = FeedPicture(s.photo?.let { PHOTO + i }),
                )
            },
            status = sites.indices.associate { i -> sites[i].url to FeedSiteStatus(icon = ICON + i) },
            refreshedAt = start,
        ),
    )

    override val pictures = object : FeedPhotos {
        private val kept = HashMap<String, FeedPictures.Photo>()
        override fun peek(key: String) = kept[key]
        override suspend fun load(key: String): FeedPictures.Photo? = kept[key] ?: withContext(Dispatchers.IO) {
            val bitmap = when {
                key.startsWith(ICON) -> icon(key.removePrefix(ICON).toInt())
                else -> samples.getOrNull(key.removePrefix(PHOTO).toIntOrNull() ?: -1)?.photo?.let { BitmapFactory.decodeResource(res, it) }
            } ?: return@withContext null
            val top = Bitmap.createScaledBitmap(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, (bitmap.height / 5).coerceAtLeast(1)), 1, 1, true).getPixel(0, 0)
            FeedPictures.Photo(bitmap.asImageBitmap(), Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0), top)
        }?.also { kept[key] = it }
    }

    /** サイトの印: 色の違う丸に、白い点。 */
    private fun icon(i: Int): Bitmap = Bitmap.createBitmap(ICON_SIDE, ICON_SIDE, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(hue(i * 57.0 + 30.0, 60.0))
        paint.color = hue(0.0, 98.0)
        c.drawCircle(ICON_SIDE / 2f, ICON_SIDE / 2f, ICON_SIDE * 0.2f, paint)
    }

    fun settings(s: LauncherSettings) = s.copy(feedEnabled = true, feedSites = sites, feedLayout = FeedLayout.Magazine, feedMutedWords = emptyList(), feedHideRead = false, feedTranslate = false, feedFillImages = true)

    override suspend fun ready(): FeedCache = cache.value!!
    override suspend fun tend(always: Boolean) = Unit
    override suspend fun refresh(force: Boolean) = FeedRepository.Refreshed(ran = false)
    override suspend fun prepare(wanted: StateFlow<List<String>>, settings: LauncherSettings) = Unit
    override suspend fun fetchIcons(sites: List<FeedSite>) = Unit
    override suspend fun setSaved(article: FeedArticle, saved: Boolean) = Unit
    override suspend fun markRead(id: String) = Unit

    private companion object {
        const val PHOTO = "photo:"
        const val ICON = "icon:"
        const val ICON_SIDE = 96
    }
}

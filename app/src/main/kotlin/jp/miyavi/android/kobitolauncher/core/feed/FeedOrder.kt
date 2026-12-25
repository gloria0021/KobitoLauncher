package jp.miyavi.android.kobitolauncher.core.feed

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 一覧の並び（FR-013・014）。好みの推測はしない。 */
object FeedOrder {
    const val KEEP_DAYS = 7L
    private const val DAY_MS = 86_400_000L
    /** 同じサイトの記事が続いてよい数。 */
    private const val MAX_RUN = 2

    fun isFresh(a: FeedArticle, now: Long) = now - a.time < KEEP_DAYS * DAY_MS

    /** 7 日以内の、非表示にしていない記事を新しい順に。同じ記事はまとめ、同じ日の中で 1 つのサイトが続きすぎないように混ぜる。 */
    fun arrange(articles: List<FeedArticle>, sites: Set<String>, muted: List<String>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<FeedArticle> {
        val words = muted.map(FeedText::titleKey).filter { it.isNotEmpty() }
        val left = articles.asSequence()
            .filter { !it.hidden && it.site in sites && isFresh(it, now) }
            .filterNot { a -> words.isNotEmpty() && (FeedText.titleKey(a.title) + " " + FeedText.titleKey(a.summary)).let { t -> words.any { it in t } } }
            .sortedWith(compareByDescending<FeedArticle> { it.time }.thenBy { it.id })
            .distinctBy { it.id }
            .distinctBy { FeedText.titleKey(it.title).ifEmpty { it.id } }
            .toMutableList()
        // 1 つのサイトだけなら、混ぜる相手がいない
        if (left.all { it.site == left[0].site }) return left
        val out = ArrayList<FeedArticle>(left.size)
        while (left.isNotEmpty()) {
            val day = day(left[0].time, zone)
            val run = out.takeLast(MAX_RUN)
            val tired = run.size == MAX_RUN && run.all { it.site == run[0].site } && day(run[0].time, zone) == day
            val pick = if (tired && left[0].site == run[0].site) {
                left.indices.asSequence().takeWhile { day(left[it].time, zone) == day }.firstOrNull { left[it].site != run[0].site } ?: 0
            } else 0
            out += left.removeAt(pick)
        }
        return out
    }

    /** 並びを作り直さなくてよいか（画像が届いた・読んだ、だけの違い）。[words] は、ミュートの言葉があって説明の文も見るとき。 */
    fun sameOrder(a: List<FeedArticle>, b: List<FeedArticle>, words: Boolean): Boolean = a === b || a.size == b.size && a.indices.all { i ->
        val x = a[i]; val y = b[i]
        x === y || x.id == y.id && x.time == y.time && x.site == y.site && x.saved == y.saved && x.hidden == y.hidden && x.title == y.title && (!words || x.summary == y.summary)
    }

    fun day(time: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    /** カードの形。 */
    enum class Kind { Hero, Row, Word, WordAlt }

    /**
     * 「マガジン」のカードの形を、画像の有無と並びから決める（FR-021）。大きい写真は 4 つに 1 つまで（日が変わったら少し早めてよい）、
     * 写真の無い記事が続いたら、間に色の面を挟む。[kept] は、もう画面に出した記事の形（画像を待っている間に出したものは、結果が違っても形を変えない）。
     */
    fun kinds(items: List<Pair<Boolean, LocalDate>>, kept: List<Kind?> = emptyList()): List<Kind> {
        var sinceHero = Int.MAX_VALUE / 2
        var text = 0
        return items.mapIndexed { i, (picture, day) ->
            val newDay = i > 0 && items[i - 1].second != day
            val kind = kept.getOrNull(i)?.also { if (it == Kind.Hero) sinceHero = 0 } ?: when {
                picture && (sinceHero >= 4 || newDay && sinceHero >= 2) -> { sinceHero = 0; Kind.Hero }
                !picture && text % 3 == 0 -> if (text % 2 == 0) Kind.Word else Kind.WordAlt
                else -> Kind.Row
            }
            if (!picture) text++
            sinceHero++
            kind
        }
    }
}

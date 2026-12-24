package jp.miyavi.android.kobitolauncher.core.feed

import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.model.FeedSite

/**
 * 始めるときのおすすめ（FR-041）。どれも公式に配っているフィードで、2026-12-23 に全部が読めることを確かめた。
 * 黙って足しておくことはしない。はじめに選ぶ画面で、言葉ごとの 3 つ（[starters]）を選んだ状態で出す（マスター指定 2026-12-24）。
 */
object FeedCatalog {
    class Group(val title: Int, val sites: List<FeedSite>)

    val groups = listOf(
        Group(
            R.string.feed_group_phone,
            listOf(
                FeedSite("https://k-tai.watch.impress.co.jp/data/rss/1.0/ktw/feed.rdf", "ケータイ Watch", "https://k-tai.watch.impress.co.jp/"),
                FeedSite("https://rss.itmedia.co.jp/rss/2.0/mobile.xml", "ITmedia Mobile", "https://www.itmedia.co.jp/mobile/"),
                FeedSite("https://smhn.info/feed", "すまほん!!", "https://smhn.info/"),
                FeedSite("https://garumax.com/feed", "ガルマックス", "https://garumax.com/"),
                FeedSite("https://sumahodigest.com/?feed=rss2", "スマホダイジェスト", "https://sumahodigest.com/"),
                FeedSite("https://www.gsmarena.com/rss-news-reviews.php3", "GSMArena", "https://www.gsmarena.com/"),
            ),
        ),
        Group(
            R.string.feed_group_android,
            listOf(
                FeedSite("https://www.androidauthority.com/feed/", "Android Authority", "https://www.androidauthority.com/"),
                FeedSite("https://9to5google.com/feed/", "9to5Google", "https://9to5google.com/"),
                FeedSite("https://www.androidpolice.com/feed/", "Android Police", "https://www.androidpolice.com/"),
                FeedSite("https://www.androidcentral.com/feeds.xml", "Android Central", "https://www.androidcentral.com/"),
            ),
        ),
        Group(
            R.string.feed_group_apple,
            listOf(
                FeedSite("https://www.apple.com/jp/newsroom/rss-feed.rss", "Apple Newsroom", "https://www.apple.com/jp/newsroom/"),
                FeedSite("https://iphone-mania.jp/feed/", "iPhone Mania", "https://iphone-mania.jp/"),
                FeedSite("https://gori.me/feed", "gori.me", "https://gori.me/"),
                FeedSite("https://taisy0.com/feed", "気になる、記になる…", "https://taisy0.com/"),
                FeedSite("https://9to5mac.com/feed/", "9to5Mac", "https://9to5mac.com/"),
                FeedSite("https://feeds.macrumors.com/MacRumors-All", "MacRumors", "https://www.macrumors.com/"),
            ),
        ),
        Group(
            R.string.feed_group_ai,
            listOf(
                FeedSite("https://rss.itmedia.co.jp/rss/2.0/aiplus.xml", "ITmedia AI＋", "https://www.itmedia.co.jp/aiplus/"),
                FeedSite("https://techcrunch.com/category/artificial-intelligence/feed/", "TechCrunch AI", "https://techcrunch.com/category/artificial-intelligence/"),
                FeedSite("https://zenn.dev/topics/ai/feed", "Zenn AI", "https://zenn.dev/topics/ai"),
                FeedSite("https://openai.com/news/rss.xml", "OpenAI", "https://openai.com/news/"),
                FeedSite("https://deepmind.google/blog/rss.xml", "Google DeepMind", "https://deepmind.google/blog/"),
                FeedSite("https://huggingface.co/blog/feed.xml", "Hugging Face", "https://huggingface.co/blog"),
            ),
        ),
        Group(
            R.string.feed_group_tech,
            listOf(
                FeedSite("https://gigazine.net/news/rss_2.0/", "GIGAZINE", "https://gigazine.net/"),
                FeedSite("https://pc.watch.impress.co.jp/data/rss/1.0/pcw/feed.rdf", "PC Watch", "https://pc.watch.impress.co.jp/"),
                FeedSite("https://wired.jp/feed/rss", "WIRED.jp", "https://wired.jp/"),
                FeedSite("https://www.theverge.com/rss/index.xml", "The Verge", "https://www.theverge.com/"),
            ),
        ),
        Group(
            R.string.feed_group_news,
            listOf(
                FeedSite("https://news.web.nhk/n-data/conf/na/rss/cat0.xml", "NHK ニュース", "https://news.web.nhk/"),
                FeedSite("https://rss.itmedia.co.jp/rss/2.0/news_bursts.xml", "ITmedia NEWS", "https://www.itmedia.co.jp/news/"),
                FeedSite("https://feeds.bbci.co.uk/news/world/rss.xml", "BBC News", "https://www.bbc.com/news/world"),
            ),
        ),
    )

    /** はじめに選んでおく 3 つ。ニュース・AI・スマホを 1 つずつ（日本語の 3 つはマスター指定 2026-12-24）。 */
    fun starters(language: String): List<FeedSite> {
        val urls = if (language == "ja") STARTERS_JA else STARTERS_EN
        return groups.flatMap { it.sites }.filter { it.url in urls }.sortedBy { urls.indexOf(it.url) }
    }

    private val STARTERS_JA = listOf("https://news.web.nhk/n-data/conf/na/rss/cat0.xml", "https://rss.itmedia.co.jp/rss/2.0/aiplus.xml", "https://smhn.info/feed")
    private val STARTERS_EN = listOf("https://feeds.bbci.co.uk/news/world/rss.xml", "https://techcrunch.com/category/artificial-intelligence/feed/", "https://9to5google.com/feed/")
}

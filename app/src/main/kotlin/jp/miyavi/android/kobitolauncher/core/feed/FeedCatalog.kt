package jp.miyavi.android.kobitolauncher.core.feed

import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.model.FeedSite

/**
 * 始めるときのおすすめ（FR-041）。どれも公式に配っているフィードで、2026-12-23 に全部が読めることを確かめた。
 * 最初から足しておくことはしない。
 */
object FeedCatalog {
    class Group(val title: Int, val sites: List<FeedSite>)

    val groups = listOf(
        Group(
            R.string.feed_group_ai,
            listOf(
                FeedSite("https://rss.itmedia.co.jp/rss/2.0/aiplus.xml", "ITmedia AI＋", "https://www.itmedia.co.jp/aiplus/"),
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
                FeedSite("https://k-tai.watch.impress.co.jp/data/rss/1.0/ktw/feed.rdf", "ケータイ Watch", "https://k-tai.watch.impress.co.jp/"),
                FeedSite("https://wired.jp/feed/rss", "WIRED.jp", "https://wired.jp/"),
                FeedSite("https://www.theverge.com/rss/index.xml", "The Verge", "https://www.theverge.com/"),
                FeedSite("https://www.androidauthority.com/feed/", "Android Authority", "https://www.androidauthority.com/"),
            ),
        ),
        Group(
            R.string.feed_group_dev,
            listOf(
                FeedSite("https://www.publickey1.jp/atom.xml", "Publickey", "https://www.publickey1.jp/"),
                FeedSite("https://zenn.dev/feed", "Zenn", "https://zenn.dev/"),
                FeedSite("https://qiita.com/popular-items/feed.atom", "Qiita", "https://qiita.com/"),
                FeedSite("https://android-developers.googleblog.com/feeds/posts/default", "Android Developers", "https://android-developers.googleblog.com/"),
            ),
        ),
        Group(
            R.string.feed_group_science,
            listOf(
                FeedSite("https://sorae.info/feed", "sorae", "https://sorae.info/"),
                FeedSite("https://nazology.kusuguru.co.jp/feed", "ナゾロジー", "https://nazology.kusuguru.co.jp/"),
                FeedSite("https://www.nasa.gov/feed/", "NASA", "https://www.nasa.gov/"),
                FeedSite("https://www.quantamagazine.org/feed/", "Quanta Magazine", "https://www.quantamagazine.org/"),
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
        Group(
            R.string.feed_group_culture,
            listOf(
                FeedSite("https://dailyportalz.jp/feed/headline", "デイリーポータルZ", "https://dailyportalz.jp/"),
                FeedSite("https://www.dezeen.com/feed/", "Dezeen", "https://www.dezeen.com/"),
                FeedSite("https://www.thisiscolossal.com/feed/", "Colossal", "https://www.thisiscolossal.com/"),
            ),
        ),
    )
}

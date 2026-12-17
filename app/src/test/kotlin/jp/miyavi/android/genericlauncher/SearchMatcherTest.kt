package jp.miyavi.android.genericlauncher

import jp.miyavi.android.genericlauncher.core.search.SearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Test

/** contracts/rules.md の検索の表。 */
class SearchMatcherTest {
    data class A(val name: String, val hidden: Boolean = false) {
        val key = SearchMatcher.normalize(name)
    }

    private fun find(query: String, vararg apps: A) = SearchMatcher.search(apps.toList(), query, { it.key }, { it.hidden }).map { it.name }

    @Test fun table() {
        val camera = A("カメラ")
        val yt = A("YT Music")
        val settings = A("設定")
        assertEquals(listOf("カメラ"), find("カメ", camera))
        assertEquals(listOf("カメラ"), find("かめ", camera))
        assertEquals(listOf("カメラ"), find("ｶﾒ", camera))
        assertEquals(SearchMatcher.Rank.WordStart, SearchMatcher.rank(yt.key, SearchMatcher.normalize("music")))
        assertEquals(SearchMatcher.Rank.Contains, SearchMatcher.rank(camera.key, SearchMatcher.normalize("メラ")))
        assertEquals(listOf("YT Music"), find("yt", yt))
        assertEquals(listOf("設定"), find("設", settings))
        assertEquals(emptyList<String>(), find("せってい", settings))
    }

    @Test fun hiddenAppsOnlyByPrefix() {
        val mercari = A("メルカリ", hidden = true)
        assertEquals(listOf("メルカリ"), find("メル", mercari))
        assertEquals(emptyList<String>(), find("カリ", mercari))
        assertEquals(emptyList<String>(), find("music", A("YT Music", hidden = true)))
    }

    @Test fun orderPrefixThenWordThenContains() {
        val result = find("music", A("Ymusic"), A("YT Music"), A("Music Player"))
        assertEquals(listOf("Music Player", "YT Music", "Ymusic"), result)
    }

    @Test fun emptyQueryReturnsNothing() {
        assertEquals(emptyList<String>(), find("  ", A("カメラ")))
    }
}

package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.apps.AppLabels
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppLabelsTest {

    @Test
    fun unchangedNameKeepsPlainSearchKey() {
        assertEquals(SearchMatcher.normalize("Chrome"), AppLabels.searchKey("Chrome", "Chrome"))
    }

    @Test
    fun renamedAppMatchesNewNameFirstAndOriginalName() {
        val key = AppLabels.searchKey("ブラウザ", "Chrome")
        // 変えた名前は前方一致（ひらがなで打っても当たる）
        assertEquals(SearchMatcher.Rank.Prefix, SearchMatcher.rank(key, SearchMatcher.normalize("ぶら")))
        // 元の名前でも見つかる（語の頭）
        assertEquals(SearchMatcher.Rank.WordStart, SearchMatcher.rank(key, SearchMatcher.normalize("chr")))
    }

    @Test
    fun sanitizedTrimsAndDropsBlankLabels() {
        val long = "あ".repeat(LauncherSettings.APP_LABEL_MAX + 5)
        val s = LauncherSettings(appLabels = mapOf("a/a.Main" to "  メモ  ", "b/b.Main" to "   ", "c/c.Main" to long)).sanitized()
        assertEquals("メモ", s.appLabels["a/a.Main"])
        assertFalse(s.appLabels.containsKey("b/b.Main"))
        assertEquals(LauncherSettings.APP_LABEL_MAX, s.appLabels.getValue("c/c.Main").length)
    }
}

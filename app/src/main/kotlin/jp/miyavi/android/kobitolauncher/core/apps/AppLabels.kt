package jp.miyavi.android.kobitolauncher.core.apps

import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import java.text.Collator
import java.util.Locale

/**
 * ランチャーの中で変えたアプリの名前（マスター指定 2026-12-20）。アプリの索引を作るときに 1 回だけ当てるので、
 * ホーム・ドック・フォルダ・アプリ一覧・検索・バブルの全部が同じ名前になる。
 */
object AppLabels {

    /** 検索の名前と元の名前の区切り（文字でも数字でもないので、元の名前の頭は「語の頭」として当たる）。 */
    private const val SEPARATOR = '\u0000'

    /** 変えた名前で前方一致、元の名前でも語の頭で当たる検索用の名前。 */
    fun searchKey(label: String, original: String): String {
        val custom = SearchMatcher.normalize(label)
        if (label == original) return custom
        return custom + SEPARATOR + SearchMatcher.normalize(original)
    }

    /** 上書きを当てて 50 音順に並べ直す。上書きが 1 つも当たらなければ、そのまま返す。 */
    fun apply(apps: List<AppEntry>, labels: Map<String, String>): List<AppEntry> {
        if (labels.isEmpty()) return apps
        var changed = false
        val next = apps.map { entry ->
            val custom = labels["${entry.component.packageName}/${entry.component.className}"]
            if (custom == null || custom == entry.originalLabel) entry
            else {
                changed = true
                val key = searchKey(custom, entry.originalLabel)
                entry.copy(label = custom, searchKey = key, indexLetter = key.firstOrNull()?.uppercaseChar()?.toString() ?: "#")
            }
        }
        if (!changed) return apps
        val collator = Collator.getInstance(Locale.JAPANESE)
        return next.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}

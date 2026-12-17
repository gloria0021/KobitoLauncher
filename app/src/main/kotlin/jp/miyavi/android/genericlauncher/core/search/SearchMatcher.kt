package jp.miyavi.android.genericlauncher.core.search

import java.text.Normalizer
import java.util.Locale

/**
 * アプリの名前の検索（FR-005・FR-025、research R6、contracts/rules.md）。
 * 名前と入力の両方を NFKC → ひらがなをカタカナ → 英字を小文字 で揃えてから比べる。読み仮名は持たない。
 */
object SearchMatcher {

    enum class Rank { Prefix, WordStart, Contains }

    fun normalize(text: String): String {
        val nfkc = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val sb = StringBuilder(nfkc.length)
        for (ch in nfkc) {
            // ひらがな（ぁ〜ゖ）をカタカナへ
            sb.append(if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch)
        }
        return sb.toString().lowercase(Locale.ROOT).trim()
    }

    /** [name]（揃えた後）が [query]（揃えた後）にどう当たるか。当たらなければ null。 */
    fun rank(name: String, query: String): Rank? {
        if (query.isEmpty()) return null
        if (name.startsWith(query)) return Rank.Prefix
        var i = name.indexOf(query)
        while (i > 0) {
            if (!name[i - 1].isLetterOrDigit()) return Rank.WordStart
            i = name.indexOf(query, i + 1)
        }
        return if (name.contains(query)) Rank.Contains else null
    }

    /**
     * 並び: 前方一致 → 語の頭 → 途中。組の中は [items] の順（呼び出し側で 50 音順にしておく）。
     * 非表示のアプリ（[isHidden]）は前方一致の組にだけ入れる。
     */
    fun <T> search(items: List<T>, query: String, key: (T) -> String, isHidden: (T) -> Boolean): List<T> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val groups = Rank.entries.associateWith { mutableListOf<T>() }
        for (item in items) {
            val r = rank(key(item), q) ?: continue
            if (isHidden(item) && r != Rank.Prefix) continue
            groups.getValue(r) += item
        }
        return Rank.entries.flatMap { groups.getValue(it) }
    }
}

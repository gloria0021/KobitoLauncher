package jp.miyavi.android.kobitolauncher.core.apps

/**
 * アプリ一覧のピン留め（マスター指定 2026-12-22）。ピン留めしたアプリは一覧の先頭に、保存した順で並ぶ。
 * 保存は「パッケージ名/クラス名」の並び（[jp.miyavi.android.kobitolauncher.core.model.LauncherSettings.drawerPins]）。
 * 消えたアプリ・隠したアプリの分は保存に残っても一覧には出さない。
 */
object DrawerPins {
    /** 一覧の並びと、そのうち先頭に出したピン留めの「パッケージ名/クラス名」（並びの順）。 */
    data class Arranged<T>(val items: List<T>, val pinned: List<String>)

    /** [items]（50 音順）を、ピン留め（[pins] の順）→ 残り（元の順）に並べる。 */
    fun <T> arrange(items: List<T>, pins: List<String>, key: (T) -> String): Arranged<T> {
        if (pins.isEmpty()) return Arranged(items, emptyList())
        val byKey = items.associateBy(key)
        val head = pins.distinct().mapNotNull { k -> byKey[k]?.let { k to it } }
        if (head.isEmpty()) return Arranged(items, emptyList())
        val pinnedKeys = head.map { it.first }
        val pinnedSet = pinnedKeys.toHashSet()
        return Arranged(head.map { it.second } + items.filterNot { key(it) in pinnedSet }, pinnedKeys)
    }

    /** ピン留めする（末尾へ足す。もうあれば何もしない）。 */
    fun pin(pins: List<String>, key: String): List<String> = if (key in pins) pins else pins + key

    fun unpin(pins: List<String>, key: String): List<String> = pins - key

    /** 一覧に出ているピン留め [shown] の中で [key] を [index] へ動かした並び（ドラッグ中の見え方にも使う）。 */
    fun moved(shown: List<String>, key: String, index: Int): List<String> {
        val from = shown.indexOf(key)
        if (from < 0) return shown
        val rest = shown.toMutableList().apply { removeAt(from) }
        rest.add(index.coerceIn(0, rest.size), key)
        return rest
    }

    /**
     * 保存の並び [pins] を、一覧に出ている分が [shownOrder] の順になるよう並べ直す。出ていない分（隠した・今は無いアプリ）は後ろに残す
     * （入れ直したら戻るように）。
     */
    fun reorder(pins: List<String>, shownOrder: List<String>): List<String> {
        val shown = shownOrder.toHashSet()
        return shownOrder + pins.filterNot { it in shown }
    }
}

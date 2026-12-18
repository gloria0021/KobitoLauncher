package jp.miyavi.android.kobitolauncher.core.widgets

import android.content.Context

/**
 * ホームの格子の 1 セルの大きさ（px）。ホームが格子を測るたびに入れ、ウィジェットの大きさを決める所はどこもこれを使う
 * （一覧から置く・ほかのアプリの「ホームに追加」・格子の変更で詰め直す。経路ごとにセルの数が違っていた。コードレビュー 2026-12-19）。
 * ホームをまだ測っていなければ、画面の大きさから見積もる。
 */
object CellMetrics {
    @Volatile private var measured: Triple<Int, Float, Float>? = null

    /** ホームが測った格子（[cols] 列のときの 1 セルの幅と高さ）。 */
    fun update(cols: Int, rows: Int, cellW: Float, cellH: Float) {
        if (cellW > 0f && cellH > 0f) measured = Triple(cols * 100 + rows, cellW, cellH)
    }

    /** [cols] × [rows] の格子の 1 セル（幅, 高さ）。 */
    fun cell(context: Context, cols: Int, rows: Int): Pair<Float, Float> {
        measured?.let { (key, w, h) -> if (key == cols * 100 + rows) return w to h }
        val m = context.resources.displayMetrics
        return m.widthPixels / cols.toFloat() to m.heightPixels * ESTIMATED_GRID_HEIGHT / rows
    }

    /** ホームを測る前の見積もり（画面の高さのうち格子が占める割合）。 */
    private const val ESTIMATED_GRID_HEIGHT = 0.7f
}

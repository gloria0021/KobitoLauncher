package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import jp.miyavi.android.kobitolauncher.core.designsystem.CardBackdrop
import jp.miyavi.android.kobitolauncher.core.designsystem.HOME_DEPTH_SCRIM
import jp.miyavi.android.kobitolauncher.core.designsystem.drawCardBackdrop
import jp.miyavi.android.kobitolauncher.core.model.FeedEntrance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * フィード演出（マスター選択 2026-12-24。モック kobitolauncher-feed-entrance）。どれも引き出した割合と指の高さだけから形を決め、指に付く。
 * - [FeedEntrance.Rows]: 段ごとに、記事とホームの同じ高さの物が入れ替わる（案 H。[FeedWave]）
 * - [FeedEntrance.Bloom]: 指の所から花びらの形がのぞき、回りながら育って画面いっぱいに開く（案 A）
 * - [FeedEntrance.Edge]: フィードの縁が指に引っ張られてふくらみ、ホームの物を押しのける（案 C）
 *
 * 横の値は、どれも「引き出す向きが正」。右から左へ書く言語では [side] で裏返す。
 */
class FeedStage(private val wave: FeedWave, private val open: () -> Float) {
    var entrance by mutableStateOf(FeedEntrance.Rows)
    /** 画面の幅と高さ（px）、1dp の px。 */
    var width = 1f
    var height = 1f
    var dp = 1f

    /** 広い画面を開いたとき、折り目から出てくる割合（1 で出きった）。 */
    var reveal: () -> Float = { 1f }

    /** 高さ [y] の物を、折り目の側へ寄せておく量。真ん中の高さから先に出る。 */
    private fun toCrease(y: Float): Float {
        if (!beside) return 0f
        val r = reveal()
        if (r >= 1f) return 0f
        val late = kotlin.math.abs(y / height - 0.5f) * CREASE_LATE
        return (1f - smooth(late, late + 1f - CREASE_LATE / 2f, r)) * width * CREASE_FROM
    }

    /** 広い画面で、ホームの隣に並ぶ面か（[width] は面 1 つの幅）。ホームは消えずに、面の幅だけ押されて止まる。 */
    var beside by mutableStateOf(false)
    /** 並んだとき、折り目の向こうがホームか（奥の面なら、手前の面）。 */
    var meetsHome by mutableStateOf(false)
    /** 並んだ手前の面の続きとして出る、奥の面か。演出はかけず、つながった 1 枚として指に付いて滑る（マスター指定 2026-12-25）。 */
    private val follows: Boolean get() = beside && !meetsHome
    private val style: FeedEntrance get() = if (follows) FeedEntrance.Rows else entrance
    /** 高さ [y] で、入れ替わった割合。 */
    private fun row(y: Float): Float = if (follows) q else wave.at(y / height, open())

    /** 高さ [y] で、この面がホームを押す量（広い画面。面の幅まで）。 */
    fun push(y: Float): Float {
        // クッキーでは高さで変わらないので、波も見ない（見ると、毎フレーム描き直しになる）
        if (style == FeedEntrance.Bloom) return q * width
        wave.watch()
        return if (style == FeedEntrance.Rows) row(y) * width else edge(y).coerceIn(0f, width)
    }

    /** 広い画面で、[push] で動いているホームの物の様子。[start] は動いた後の左端（始まりの側から）。押し始めと着く所では元の形に戻る。 */
    fun lean(scope: GraphicsLayerScope, start: Float, y: Float, side: Float) = with(scope) {
        when (style) {
            FeedEntrance.Rows -> Unit
            FeedEntrance.Bloom -> {
                val s = 1f - 0.1f * sin(q * PI.toFloat())
                scaleX *= s; scaleY *= s
                // 形の下に入った物は、折り目の向こうへ抜けながら現れる
                alpha *= 1f - smooth(0.45f, 0.75f, q) * ((width - start) / (width * BESIDE_EMERGE)).coerceIn(0f, 1f)
            }
            FeedEntrance.Edge -> if (size.width <= width * 0.8f) {
                val p = push(y)
                val squash = (minOf(p, width - p) / (90f * dp)).coerceIn(0f, 1f)
                rotationZ = squash * (if (y < wave.lens * height) -10f else 10f) * side
                scaleX *= 1f - 0.2f * squash; scaleY *= 1f + 0.12f * squash
            }
        }
    }

    /** 形で切り抜くか（切り抜く面は、自分の後ろにぼけた壁紙を敷く）。 */
    val masked: Boolean get() = style != FeedEntrance.Rows
    private val q: Float get() = open().coerceIn(0f, 1f)

    /** 高さ [y] にあるフィードの物が、置き場所からずれる量。 */
    fun feedShift(y: Float): Float {
        wave.watch()
        return when (style) {
            FeedEntrance.Rows -> (row(y) - 1f) * width + toCrease(y)
            FeedEntrance.Bloom -> -(1f - smooth(0.42f, 0.85f, q)) * 40f * dp + toCrease(y)
            FeedEntrance.Edge -> (edge(y) - width).coerceAtMost(0f) + toCrease(y)
        }
    }

    /** 一覧の [i] 番目のカード（真ん中の高さ [y]、左右の余白 [margin]）を動かす。ほかの動きの後に重ねる。 */
    fun moveCard(scope: GraphicsLayerScope, i: Int, y: Float, margin: Float, side: Float) = with(scope) {
        when (style) {
            FeedEntrance.Rows -> translationX = feedShift(y) * side
            FeedEntrance.Bloom -> {
                wave.watch()
                val n = i.coerceAtMost(CARDS_AHEAD)
                val u = ((q - 0.16f - n * 0.05f) / (0.84f - n * 0.05f)).coerceIn(0f, 1f)
                val left = (1f - u) * (1f - u)
                translationX = (toCrease(y) - left * (60f + n * 26f) * dp) * side
                translationY += left * (wave.lens * height - y) * 0.35f
                rotationZ = left * (if (i % 2 == 0) -7f else 7f) * side
                val s = lerp(1f, 0.72f, left)
                scaleX *= s; scaleY *= s
            }
            FeedEntrance.Edge -> {
                wave.watch()
                val back = (1f - q) * i.coerceAtMost(CARDS_AHEAD) * 10f * dp
                translationX = ((edge(y) - (width - margin) - 14f * dp - back).coerceAtMost(0f) + toCrease(y)) * side
                rotationZ = ((y - wave.lens * height) / (90f * dp)).coerceIn(-5f, 5f) * sin(q * PI.toFloat()) * 0.9f * side
            }
        }
    }

    /** ホームの全体。段ごと・縁のときは、中の物が 1 つずつ動く（[moveHomeItem]）。 */
    fun moveHome(scope: GraphicsLayerScope, side: Float) = with(scope) {
        when (style) {
            FeedEntrance.Rows -> alpha *= 1f - q
            FeedEntrance.Bloom -> {
                translationX = 46f * dp * q * side
                scaleX *= 1f - 0.13f * q; scaleY *= 1f - 0.13f * q
                alpha *= 1f - smooth(0.35f, 0.95f, q)
            }
            FeedEntrance.Edge -> alpha *= 1f - smooth(0.9f, 1f, q)
        }
    }

    /** ホームの物 1 つ（左端 [left]、真ん中の高さ [y]）。 */
    fun moveHomeItem(scope: GraphicsLayerScope, left: Float, y: Float, side: Float) = with(scope) {
        // クッキーでは 1 つずつは動かないので、波も見ない（見ると、毎フレーム描き直しになる）
        if (style != FeedEntrance.Bloom) wave.watch()
        when (style) {
            FeedEntrance.Rows -> translationX = row(y) * width * side
            FeedEntrance.Bloom -> Unit
            FeedEntrance.Edge -> if (q > 0f) {
                val start = if (side > 0f) left else width - (left + size.width)
                // 押された物が次の物に重ならないよう、奥の物も間を詰めながら順に押す
                val push = (edge(y) + 12f * dp * (q * 20f).coerceAtMost(1f) + start * EDGE_PACK - start).coerceAtLeast(0f)
                val squash = (push / (90f * dp)).coerceAtMost(1f)
                // 横に長い物（ドック・検索欄）は、つぶさずに押す
                if (size.width > width * 0.8f) translationX = push * side
                else {
                    translationX = (push + squash * 10f * dp) * side
                    rotationZ = squash * (if (y < wave.lens * height) -10f else 10f) * side
                    scaleX = 1f - 0.2f * squash; scaleY = 1f + 0.12f * squash
                }
            }
        }
    }

    /** 高さ [y] での縁の位置。指の高さがいちばん前に出る。 */
    private fun edge(y: Float): Float {
        val m = sin(q * PI.toFloat())
        val d = (y - wave.lens * height) / (150f * dp)
        return q * (width + 70f * dp) - 46f * dp * m + exp(-d * d) * (118f * dp * m + wave.wobble * 150f * dp * (q * 6f).coerceAtMost(1f))
    }

    /** 切り抜く形を [path] に作る。画面いっぱいに開いていれば false（切り抜かない）。 */
    private fun shape(path: Path, size: Size, side: Float): Boolean {
        wave.watch()
        if (q >= 0.999f) return false
        path.rewind()
        fun x(v: Float) = if (side > 0f) v else size.width - v
        when (style) {
            FeedEntrance.Rows -> return false
            FeedEntrance.Bloom -> {
                val b = smooth(0f, 1f, q)
                val cx = lerp(-34f * dp, size.width / 2f, q.pow(0.8f))
                val cy = lerp(wave.lens * size.height, size.height / 2f, b * b)
                val r = 30f * dp * (q / 0.05f).coerceAtMost(1f) + hypot(size.width, size.height) / 2f * BLOOM_REACH * q.pow(1.55f)
                val depth = 0.13f * (1f - smooth(0.55f, 1f, q)) + wave.wobble * 0.12f
                for (i in 0 until BLOOM_POINTS) {
                    val t = i / BLOOM_POINTS.toFloat() * 2f * PI.toFloat()
                    val k = r * (1f + depth * cos(PETALS * t + q * 7f))
                    val px = x(cx + cos(t) * k); val py = cy + sin(t) * k
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
            }
            FeedEntrance.Edge -> {
                val far = -90f * dp
                path.moveTo(x(far), -EDGE_STEP * dp)
                var y = -EDGE_STEP * dp
                while (y < size.height + EDGE_STEP * dp) { path.lineTo(x(edge(y)), y); y += EDGE_STEP * dp }
                path.lineTo(x(edge(y)), y)
                path.lineTo(x(far), y)
            }
        }
        path.close()
        return true
    }

    /**
     * 面を形で切り抜く。形の中は、ホームを隠して、開ききったときと同じぼけた壁紙（[backdrop]。無ければ [face]）を敷く。
     * 縁は [rim] の細い線で見せ、開くにつれて消える。
     */
    fun mask(backdrop: CardBackdrop?, plain: Boolean, face: Color, veil: Color, rim: Color, side: Float): Modifier = Modifier.drawWithCache {
        val path = Path()
        val stroke = Stroke(2.5.dp.toPx())
        onDrawWithContent {
            if (!masked || !shape(path, size, side)) { drawContent(); return@onDrawWithContent }
            clipPath(path) {
                ground(backdrop, plain, face, veil, side)
                this@onDrawWithContent.drawContent()
            }
            val fade = 1f - smooth(0.3f, 0.85f, q)
            // 広い画面では、縁の線も面の中だけ（折り目の向こうへはみ出さない）
            if (fade > 0f) clipRect { drawPath(path, rim, alpha = 0.85f * fade, style = stroke) }
        }
    }

    /**
     * 透過効果を切っているときの、面の色 [color]。画面いっぱいの面は引いた割合で濃くし、並ぶ面（[beside]）は、押し出したホームの物の所までを塗る
     * （その場で濃くすると、並んだままのアイコンの上に白く被さり、折り目でまっすぐ切れた。マスター指摘 2026-12-25）。
     * [under] は奥の面が出ている間の手前の面で、奥の面との間に隙間を見せない。
     */
    fun sheet(scope: DrawScope, color: Color, side: Float, under: Boolean) = with(scope) {
        if (!beside) { drawRect(color, alpha = if (masked) 1f else q); return@with }
        fun x(v: Float) = if (side > 0f) v else size.width - v
        val from = if (under) -width else 0f
        if (masked) { drawRect(color, Offset(minOf(x(from), x(size.width)), 0f), Size(size.width - from, size.height)); return@with }
        wave.watch()
        fun front(y: Float) = x((row(y) * width).coerceIn(0f, size.width))
        // 段ごとの値を、角を立てずにつなぐ
        val step = size.height / SHEET_STEPS
        sheetPath.rewind()
        sheetPath.moveTo(x(from), 0f)
        sheetPath.lineTo(front(0f), 0f)
        for (i in 1..SHEET_STEPS) {
            val y = i * step
            sheetPath.quadraticTo(front(y - step), y - step, (front(y - step) + front(y)) / 2f, y - step / 2f)
        }
        sheetPath.lineTo(front(size.height), size.height)
        sheetPath.lineTo(x(from), size.height)
        sheetPath.close()
        drawPath(sheetPath, color)
    }
    private val sheetPath = Path()

    private fun DrawScope.ground(backdrop: CardBackdrop?, plain: Boolean, face: Color, veil: Color, side: Float) {
        when {
            plain -> Unit // 面の色は、面が自分で塗る（sheet）
            // 並ぶ面では、画面全体の壁紙のうち自分の所を敷く。開ききる前に、折り目へ向かって晴れる後ろの面（PaneDepthLayer）へ渡す
            backdrop != null && beside -> {
                val a = 1f - smooth(0.8f, 1f, q)
                if (a > 0f) clipRect {
                    inset(if (side > 0f) 0f else -width, 0f, if (side > 0f) -width else 0f, 0f) { drawCardBackdrop(backdrop, veil, a) }
                    if (backdrop.image == null) drawRect(veil, alpha = HOME_DEPTH_SCRIM * a)
                    drawRect(face, alpha = 0.35f * (1f - smooth(0.5f, 1f, q)) * a)
                }
            }
            backdrop != null -> { drawCardBackdrop(backdrop, veil); drawRect(face, alpha = 0.35f * (1f - smooth(0.5f, 1f, q))) }
            // ぼかせないとき（省電力モードなど）: 開ききるまでに消して、暗くした壁紙に渡す
            else -> drawRect(face, alpha = 1f - smooth(0.7f, 1f, q))
        }
    }

    private companion object {
        /** 折り目から出てくるときの、上下の端の遅れと、始まりの場所（面の幅に対する割合）。 */
        const val CREASE_LATE = 0.6f
        const val CREASE_FROM = 0.5f
        const val PETALS = 9
        const val BLOOM_POINTS = 96
        /** 開ききったときの半径（画面の対角線の半分に対する倍率）。 */
        const val BLOOM_REACH = 1.3f
        const val EDGE_STEP = 10f
        /** 並ぶ面で、折り目を抜けた物が現れきるまでの幅（面の幅に対する割合）と、面の縁をつなぐ点の数。 */
        const val BESIDE_EMERGE = 0.25f
        const val SHEET_STEPS = 24
        /** 縁に押された物どうしの間隔（元の間隔に対する割合。アイコンが重ならない詰め方）。 */
        const val EDGE_PACK = 0.7f
        /** 遅れて入るカードは、ここまで数える（下のカードほど遅れ続けないように）。 */
        const val CARDS_AHEAD = 6
    }
}

private fun smooth(from: Float, to: Float, v: Float): Float {
    val t = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

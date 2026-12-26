package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** めくりの子の色。太陽と月（[CalendarSky]）と同じく、絵文字のような固有の色で、テーマでも明暗でも変えない。 */
private object PageKidColors {
    val paper = Color.White
    val paperLow = Color(0xFFDFE5FB)
    val paperEdge = Color(0xFFB4BDE2)
    val hat = Color(0xFFFF8D7A)
    val hatLow = Color(0xFFEE5F58)
    val fold = Color(0xFFC9434A)
    val cuff = Color(0xFFFFA594)
    val cuffLow = Color(0xFFEA625F)
    val badge = Color(0xFFD23F45)
    val face = Color(0xFF2F3560)
    val cheek = Color(0xFFFF8B86)
    val tubeLow = Color(0xFFC9B9C6)
    val stripe = Color(0xFFFF9A84)
    val stripeLow = Color(0xFFB93F4A)
    val tubeBack = Color(0xFFE9DBE0)
    val tubeBackLow = Color(0xFFA996A8)
    val stripeBack = Color(0xFFC4545A)
}

/** めくりの子の様子。 */
enum class PagePose {
    /** 朝。片手を上げてのびをし、もう片手を口に添えてあくび。 */
    Stretch,
    /** うきわで浮かぶ。 */
    Float,
    /** 今の線に腰かける。 */
    Sit,
    /** 眠る。 */
    Sleep,
    /** 手を振る。 */
    Wave,
}

/**
 * めくりの子。日めくりカレンダーの 1 枚に、目深にかぶったナイトキャップと、その日の日付のワッペン。予定が無い日のカレンダーに出る
 * （EmptyDay.kt。マスター選択 2026-12-26。モック kobitolauncher-calendar-empty）。絵は全部図形で、日付だけが文字。
 */
@Stable
class PageKid internal constructor(internal val date: TextLayoutResult) {
    internal val body = Path().apply {
        moveTo(-30f, 1f); quadraticTo(-30f, -5f, -24f, -5f); lineTo(24f, -5f); quadraticTo(30f, -5f, 30f, 1f)
        lineTo(30f, 14f); quadraticTo(30f, 31f, 13f, 31f); lineTo(-13f, 31f); quadraticTo(-30f, 31f, -30f, 14f); close()
    }
    /** 帽子の布。先が揺れるので、描くたびに組む。 */
    internal val cloth = Path()
    internal val line = Path()
    internal val tubeFront = band(0f, 180f)
    internal val tubeBack = band(180f, 360f)
    internal val stripesFront = STRIPES.map { band(it, it + STRIPE) }
    internal val stripesBack = STRIPES.map { band(180f + it, 180f + it + STRIPE) }

    /** 輪の外と内の楕円の間を、角度（度）で切った帯。 */
    private fun band(from: Float, to: Float) = Path().apply {
        fun at(k: Int, rx: Float, ry: Float, dy: Float): Offset {
            val a = Math.toRadians((from + (to - from) * k / STEPS).toDouble())
            return Offset(cos(a).toFloat() * rx, RING_Y + dy + sin(a).toFloat() * ry)
        }
        for (k in 0..STEPS) at(k, RING_RX, 23f, 3f).let { if (k == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
        for (k in STEPS downTo 0) at(k, 33f, 9.5f, -2f).let { lineTo(it.x, it.y) }
        close()
    }

    companion object {
        internal const val RING_Y = 24f
        /** うきわの横の半径（設計の単位）。 */
        const val RING_RX = 56f
        private const val STEPS = 24
        private const val STRIPE = 32f
        private val STRIPES = listOf(20f, 74f, 128f)
    }
}

/** [day] は、開いている日の日付（1〜31）。文字は絵の一部なので、端末の文字の大きさに合わせて伸ばさない（ワッペンからはみ出す。日付は見出しにもある）。 */
@Composable
fun rememberPageKid(day: Int): PageKid {
    val measurer = rememberTextMeasurer()
    val family = MaterialTheme.typography.labelLarge.fontFamily
    return remember(measurer, day, family) {
        PageKid(measurer.measure(day.toString(), TextStyle(fontSize = (DATE * DATE_FINE).sp, fontWeight = FontWeight.Bold, fontFamily = family), softWrap = false, maxLines = 1, density = Density(1f, 1f)))
    }
}

/**
 * 原点が体の真ん中。単位は設計の単位（呼ぶ側が拡大する）。[swing] は手足の揺れ、[tail] は帽子の先の揺れ（どちらも -1〜1）、[ink] は寝息の色。
 * 手は、帽子の先が垂れない左側を大きく動かす（帽子の後ろから出すと、棒が刺さったように見えた。マスター指摘 2026-12-26）。
 */
fun DrawScope.pageKid(kid: PageKid, pose: PagePose, swing: Float, tail: Float, ink: Color) {
    val c = PageKidColors
    if (pose == PagePose.Sit) for ((x, k) in listOf(-10f to 2f, 10f to 3f)) limb(kid, Offset(x, 26f), Offset(x, 36f), Offset(x - k * swing, 45f))
    if (pose == PagePose.Float) {
        drawPath(kid.tubeBack, Brush.verticalGradient(listOf(c.tubeBack, c.tubeBackLow), 4f, 27f))
        kid.stripesBack.forEach { drawPath(it, c.stripeBack) }
    }
    // うきわでは、体が穴の中に入る
    val down = if (pose == PagePose.Float) 4f else 0f
    translate(0f, down) {
        translate(0f, 3.5f) { drawPath(kid.body, c.paperEdge) }
        drawPath(kid.body, Brush.verticalGradient(listOf(c.paper, c.paperLow), -5f, 31f))
        translate(0f, 10.5f) { face(pose) }
    }
    when (pose) {
        PagePose.Float -> {
            drawPath(kid.tubeFront, Brush.verticalGradient(0f to c.paper, 0.45f to c.paper, 1f to c.tubeLow, startY = 22f, endY = 50f))
            kid.stripesFront.forEach { drawPath(it, Brush.verticalGradient(0f to c.stripe, 0.45f to c.hatLow, 1f to c.stripeLow, startY = 22f, endY = 50f)) }
            drawPath(kid.line.apply { rewind(); moveTo(-47f, 25.5f); quadraticTo(-41f, 37f, -22f, 41.5f) }, c.paper, alpha = 0.85f, style = Stroke(3.6f, cap = StrokeCap.Round))
            // 腕を輪に乗せる
            for (s in listOf(-1f, 1f)) limb(kid, Offset(25f * s, 17f), Offset(36f * s, 15f), Offset(43f * s, 23f))
        }
        PagePose.Stretch -> {
            limb(kid, Offset(-27f, 15f), Offset(-46f, 12f), Offset(-46f - 2f * swing, -13f - 3f * swing))
            limb(kid, Offset(27f, 22f), Offset(20f, 25f), Offset(12f, 20f))
        }
        PagePose.Wave -> {
            limb(kid, Offset(-27f, 15f), Offset(-43f, 13f), Offset(-47f - 7f * swing, -11f - 2f * swing))
            limb(kid, Offset(27f, 18f), Offset(33f, 21f), Offset(35f, 28f))
        }
        else -> Unit
    }
    translate(0f, down + DEEP) { hat(kid, tail) }
    if (pose == PagePose.Sleep) snore(ink)
}

/** 手足。白い紙の上でも見えるように、薄い縁を付ける。 */
private fun DrawScope.limb(kid: PageKid, from: Offset, by: Offset, to: Offset) {
    val path = kid.line.apply { rewind(); moveTo(from.x, from.y); quadraticTo(by.x, by.y, to.x, to.y) }
    drawPath(path, PageKidColors.paperEdge, style = Stroke(10.5f, cap = StrokeCap.Round))
    drawPath(path, PageKidColors.paperLow, style = Stroke(8f, cap = StrokeCap.Round))
}

private fun DrawScope.face(pose: PagePose) {
    val on = PageKidColors.face
    val pen = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun curve(x: Float, y: Float, w: Float, bend: Float) = drawPath(Path().apply { moveTo(x, y); quadraticTo(x + w / 2f, y + bend, x + w, y) }, on, style = pen)
    when (pose) {
        PagePose.Sleep -> { curve(-16f, -1f, 10f, 5f); curve(6f, -1f, 10f, 5f); drawOval(on, Offset(-2.8f, 5.3f), Size(5.6f, 5.4f)) }
        PagePose.Wave -> { curve(-16f, 0f, 10f, -7f); curve(6f, 0f, 10f, -7f); drawPath(Path().apply { moveTo(-7.5f, 5f); quadraticTo(0f, 17f, 7.5f, 5f); close() }, on) }
        PagePose.Stretch -> {
            drawPath(Path().apply { moveTo(-16f, -3f); lineTo(-8f, 0f); lineTo(-16f, 3f); moveTo(16f, -3f); lineTo(8f, 0f); lineTo(16f, 3f) }, on, style = pen)
            drawOval(on, Offset(-4.5f, 3.5f), Size(9f, 11f))
        }
        else -> {
            for (x in listOf(-11f, 11f)) { drawCircle(on, 3.5f, Offset(x, -1f)); drawCircle(Color.White, 1.1f, Offset(x + 1.2f, -2.3f)) }
            curve(-6f, 6f, 12f, 7f)
        }
    }
    for (x in listOf(-18f, 18f)) drawOval(PageKidColors.cheek, Offset(x - 4.5f, 3.8f), Size(9f, 6.4f), alpha = 0.55f)
}

/** ナイトキャップ。左の縁から坂を上り、頂点からぼんぼんまで細くなり続ける。[tail] で先ほど大きく揺れる。折り返しに日付のワッペン。 */
private fun DrawScope.hat(kid: PageKid, tail: Float) {
    val c = PageKidColors
    val d = tail.coerceIn(-1.2f, 1.2f)
    fun moved(x: Float, y: Float, by: Float) = Offset(x + d * by, y - kotlin.math.abs(d) * by * 0.3f)
    val tip = moved(49f, -9f, 5f)
    val r1 = moved(30f, -53f, 1f); val r2 = moved(43f, -36f, 2.75f); val n1 = moved(39f, -22f, 3.5f)
    val cloth = kid.cloth.apply {
        rewind(); moveTo(-32f, -16f); cubicTo(-28f, -36f, -10f, -53f, 10f, -53f); cubicTo(r1.x, r1.y, r2.x, r2.y, tip.x, tip.y)
        lineTo(tip.x - 5.5f, tip.y + 2f); cubicTo(n1.x, n1.y, 36f, -28f, 27f, -33f); lineTo(32f, -16f); close()
    }
    val red = Brush.verticalGradient(listOf(c.hat, c.hatLow), -53f, -8f)
    drawPath(cloth, red)
    drawPath(cloth, red, style = Stroke(2.5f, join = StrokeJoin.Round))
    // 折れ目の影と、当たる光
    fun curve(a: Offset, b: Offset, e: Offset, color: Color, alpha: Float, width: Float) =
        drawPath(kid.line.apply { rewind(); moveTo(a.x, a.y); quadraticTo(b.x, b.y, e.x, e.y) }, color, alpha, Stroke(width, cap = StrokeCap.Round))
    curve(Offset(27f, -33f), Offset(26f, -40f), Offset(17f, -43f), c.fold, 0.6f, 2.6f)
    curve(Offset(-19f, -35f), Offset(-12f, -44f), Offset(-2f, -47f), c.paper, 0.32f, 4f)
    val ball = tip + Offset(-2f, 6f)
    drawCircle(c.paper, 9f, ball)
    curve(ball + Offset(-4.5f, 4.6f), ball + Offset(0f, 8.2f), ball + Offset(4.5f, 4.6f), c.paperEdge, 0.7f, 1.8f)
    curve(Offset(-30f, -16.5f), Offset(0f, -29f), Offset(30f, -16.5f), c.cuffLow, 1f, 14f)
    curve(Offset(-30f, -17.5f), Offset(0f, -30f), Offset(30f, -17.5f), c.cuff, 1f, 11.5f)
    val badge = Rect(-10f, -32.5f, 10f, -13.5f)
    drawRoundRect(c.paper, badge.topLeft, badge.size, CornerRadius(5.5f))
    drawRoundRect(c.badge, badge.topLeft, badge.size, CornerRadius(5.5f), style = Stroke(1.6f))
    translate(badge.center.x, badge.center.y) {
        scale(1f / DATE_FINE, 1f / DATE_FINE, Offset.Zero) { drawText(kid.date, c.badge, Offset(-kid.date.size.width / 2f, -kid.date.size.height / 2f)) }
    }
}

/** 寝息。帽子のすぐ右上に、大きくなる 3 つの z（離すと画面の端で切れた。マスター指摘 2026-12-26）。 */
private fun DrawScope.snore(ink: Color) {
    for ((at, w) in listOf(Offset(37f, -31f) to 5.5f, Offset(44f, -41f) to 7f, Offset(52f, -53f) to 9f))
        drawPath(Path().apply { moveTo(at.x, at.y - w); lineTo(at.x + w, at.y - w); lineTo(at.x, at.y); lineTo(at.x + w, at.y) }, ink, style = Stroke(w * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** 日付の大きさ（設計の単位）と、拡大しても粗くならないように大きく測る倍率。 */
private const val DATE = 13f
private const val DATE_FINE = 4f
/** 帽子をかぶる深さ。折り返しが目のすぐ上に来る（マスター選択 2026-12-26）。 */
private const val DEEP = 15f

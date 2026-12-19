package jp.miyavi.android.kobitolauncher.core.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * ウィジェットの後ろに透過効果を敷く所（ホストビューの中の px）と、その形。
 * 丸・雲形などの背景を持つウィジェット（Pixel の時計・天気）で、四角の面と背景の形の 2 つの縁が出ないよう、
 * 面を背景の形で切り抜く（マスター指摘 2026-12-18）。
 */
class WidgetBacking(val bounds: RectF, val shape: BackingShape)

sealed interface BackingShape {
    /** 背景が四角いっぱい（形で切り抜かない。角丸はランチャーのウィジェットの形）。 */
    data object Full : BackingShape
    /** 背景の絵が透明（面を敷かない）。 */
    data object Empty : BackingShape
    /** 背景の形（ALPHA_8。[bounds] の大きさに引き伸ばして使う。不透明な所が 255 になるようそろえてある）。 */
    class Shaped(val mask: Bitmap) : BackingShape
}

/**
 * 背景のビュー [bg] の絵（背景の Drawable と、背景いっぱいの画像。Glance は背景を画像で持つ）から形を写し取る。
 * 透過効果のために下げた不透明度は数えない（写しを不透明にして描く）。ウィジェットが更新されたときだけ作る（動きの間には作らない）。
 */
internal fun backgroundShape(bg: View, parts: List<View>): BackingShape {
    val w = bg.width
    val h = bg.height
    if (w <= 0 || h <= 0) return BackingShape.Full
    val scale = minOf(1f, MASK_MAX_SIDE / max(w, h).toFloat())
    val mw = max(1, (w * scale).roundToInt())
    val mh = max(1, (h * scale).roundToInt())
    val bmp = Bitmap.createBitmap(mw, mh, Bitmap.Config.ALPHA_8)
    val canvas = Canvas(bmp)
    val sx = mw / w.toFloat()
    val sy = mh / h.toFloat()
    // 写しが取れず、透過効果で薄めた絵をそのまま描いたとき（透明でも形が無いとは言い切れない）
    var unsure = false
    // 背景のビュー自身の絵か、分けて持つ子の絵（子は背景のビューの直下なので left/top がそのまま位置）
    for (part in parts) {
        val d = part.background ?: continue
        val copy = opaqueCopy(d, part)
        if (copy == null) unsure = true
        canvas.drawLayer(mw, mh, sx, sy) {
            if (part !== bg) translate(part.left.toFloat(), part.top.toFloat())
            // 写しが取れなければ元の絵を描く（背景の絵の大きさは持ち主のビューいっぱいなので、元の大きさは変わらない）
            (copy ?: d).apply { setBounds(0, 0, part.width, part.height) }.draw(this)
        }
    }
    if (bg is ViewGroup) {
        for (i in 0 until bg.childCount) {
            val child = bg.getChildAt(i)
            // 不透明度は ImageView の imageAlpha で下げているので、絵そのものは元の濃さ
            if (child is ImageView && child.width >= bg.width - 1 && child.height >= bg.height - 1) {
                // 写真（Bitmap）は中身なので形に数えない
                val d = child.drawable?.takeIf { it !is android.graphics.drawable.BitmapDrawable } ?: continue
                canvas.drawLayer(mw, mh, sx, sy) {
                    translate((child.left + child.paddingLeft).toFloat(), (child.top + child.paddingTop).toFloat())
                    concat(child.imageMatrix)
                    d.draw(this)
                }
            }
        }
    }
    return normalize(bmp, unsure)
}

/**
 * 絵を 1 枚ずつ別の板に描き、その絵の一番濃い所を 255 にそろえてから重ねる。全体でそろえると、不透明な縁の線と半透明の面
 * （ColorOS の世界時計）で面が薄い形になり、透過効果が半分しか敷かれなかった（2026-12-19）。
 */
private fun Canvas.drawLayer(mw: Int, mh: Int, sx: Float, sy: Float, draw: Canvas.() -> Unit) {
    val layer = Bitmap.createBitmap(mw, mh, Bitmap.Config.ALPHA_8)
    Canvas(layer).apply { scale(sx, sy); draw() }
    stretchToPeak(layer)
    drawBitmap(layer, 0f, 0f, null)
    layer.recycle()
}

/** 一番濃い所を 255 にそろえ、そろえる前の一番濃い値を返す（半透明の色で塗った背景も形として使う）。 */
private fun stretchToPeak(bmp: Bitmap): Int {
    val buf = ByteBuffer.allocate(bmp.rowBytes * bmp.height)
    bmp.copyPixelsToBuffer(buf)
    val bytes = buf.array()
    var peak = 0
    for (b in bytes) peak = max(peak, b.toInt() and 0xFF)
    if (peak in 1..254) {
        for (i in bytes.indices) bytes[i] = ((bytes[i].toInt() and 0xFF) * 255 / peak).toByte()
        buf.rewind()
        bmp.copyPixelsFromBuffer(buf)
    }
    return peak
}

private fun opaqueCopy(d: Drawable, owner: View): Drawable? =
    d.constantState?.newDrawable(owner.resources)?.mutate()?.also { it.alpha = 255 }

/** 四角いっぱいなら Full、何も無ければ Empty、それ以外は形。 */
private fun normalize(bmp: Bitmap, unsure: Boolean): BackingShape {
    if (stretchToPeak(bmp) == 0) {
        bmp.recycle()
        return if (unsure) BackingShape.Full else BackingShape.Empty
    }
    val last = bmp.width - 1
    val bottom = bmp.height - 1
    val corners = listOf(bmp.getPixel(0, 0), bmp.getPixel(last, 0), bmp.getPixel(0, bottom), bmp.getPixel(last, bottom))
    if (corners.all { android.graphics.Color.alpha(it) * FULL_DENOMINATOR >= 255 * FULL_NUMERATOR }) {
        bmp.recycle()
        return BackingShape.Full
    }
    return BackingShape.Shaped(bmp)
}

/** 形の絵の長い辺の上限（px）。大きいウィジェットでも 1 枚が数百 KB に収まる。 */
private const val MASK_MAX_SIDE = 720f

/** 四隅がこの割合（一番濃い所に対して）以上なら四角いっぱいとみなす。 */
private const val FULL_NUMERATOR = 98
private const val FULL_DENOMINATOR = 100

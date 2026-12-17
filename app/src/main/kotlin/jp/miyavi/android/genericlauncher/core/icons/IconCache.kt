package jp.miyavi.android.genericlauncher.core.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import jp.miyavi.android.genericlauncher.core.designsystem.LEGACY_ICON_SCALE
import jp.miyavi.android.genericlauncher.core.designsystem.path
import jp.miyavi.android.genericlauncher.core.model.IconShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** アイコンを描く条件。色はテーマアイコンのときだけ使う（primaryContainer の台に onPrimaryContainer の線）。 */
data class IconSpec(
    val shape: IconShape,
    val themed: Boolean,
    val sizePx: Int,
    val themedBackground: Int,
    val themedForeground: Int,
)

/**
 * アイコンの絵（research R5）。形で切り抜き、形を持たない古いアイコンは白い台に 70% で載せる。
 * 描いた絵はメモリ（LRU）とキャッシュのフォルダ（PNG）に置き、動きの間には作らない（AGENTS.md 2.8）。
 */
class IconCache(context: Context) {
    private val dir = File(context.cacheDir, "icons").apply { mkdirs() }
    private val memory = object : LruCache<String, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun peek(key: String, spec: IconSpec): ImageBitmap? = memory.get(cacheKey(key, spec))

    /** [key] はアプリ・ショートカットごとに一意で、版が変われば変わる文字列。 */
    suspend fun get(key: String, spec: IconSpec, drawable: suspend () -> Drawable?): ImageBitmap? {
        val ck = cacheKey(key, spec)
        memory.get(ck)?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(dir, ck.hashCode().toUInt().toString(16) + ".png")
            val fromDisk = if (file.exists()) runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() else null
            val bitmap = fromDisk ?: drawable()?.let { d ->
                withContext(Dispatchers.Default) { render(d, spec) }.also { bmp ->
                    runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
            }
            bitmap?.asImageBitmap()?.also { memory.put(ck, it) }
        }
    }

    /** 形・テーマが変わったら古い絵を捨てる。 */
    fun clear() {
        memory.evictAll()
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun cacheKey(key: String, spec: IconSpec) =
        "$key|${spec.shape}|${spec.themed}|${spec.sizePx}|${if (spec.themed) "${spec.themedBackground}/${spec.themedForeground}" else ""}"

    companion object {
        private const val MEMORY_BYTES = 24 * 1024 * 1024
        /** 形を持たない古いアイコンの台。アプリのアイコンの見た目の一部なので、テーマの色ではなく白（今の Pixel Launcher と同じ）。 */
        private const val LEGACY_PLATE = 0xFFFFFFFF.toInt()

        fun render(drawable: Drawable, spec: IconSpec): Bitmap {
            val s = spec.sizePx
            val content = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(content)
            if (drawable is AdaptiveIconDrawable) {
                val mono = drawable.monochrome
                if (spec.themed && mono != null) {
                    canvas.drawColor(spec.themedBackground)
                    mono.setTint(spec.themedForeground)
                    drawLayer(canvas, mono, s)
                } else {
                    drawable.background?.let { drawLayer(canvas, it, s) }
                    drawable.foreground?.let { drawLayer(canvas, it, s) }
                }
            } else {
                canvas.drawColor(LEGACY_PLATE)
                val inset = (s * (1f - LEGACY_ICON_SCALE) / 2f).toInt()
                drawable.setBounds(inset, inset, s - inset, s - inset)
                drawable.draw(canvas)
            }
            // 縁をなめらかにするため、切り抜きは clipPath ではなく形のマスクで行う
            val mask = Bitmap.createBitmap(s, s, Bitmap.Config.ALPHA_8)
            Canvas(mask).drawPath(spec.shape.path(s.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG))
            canvas.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            mask.recycle()
            return content
        }

        /** アダプティブアイコンの層は、見える範囲の 1.5 倍で描く（各辺 25% はみ出す）。 */
        private fun drawLayer(canvas: Canvas, layer: Drawable, s: Int) {
            val extra = s / 4
            layer.setBounds(-extra, -extra, s + extra, s + extra)
            layer.draw(canvas)
        }
    }
}

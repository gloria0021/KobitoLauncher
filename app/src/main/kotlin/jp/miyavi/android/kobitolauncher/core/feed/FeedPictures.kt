package jp.miyavi.android.kobitolauncher.core.feed

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.sqrt

/** 記事の画像。画面に要る大きさへ縮めて手元に持ち（FR-018）、載せる値打ちの無いものを見分ける（FR-019）。 */
class FeedPictures(private val dir: File) {
    /** 縮めた絵と、その特徴。 */
    class Look(val key: String, val solid: Boolean, val edge: IntArray, val inner: IntArray)

    private val memory = object : LruCache<String, ImageBitmap>(MEMORY_KB) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    fun has(key: String) = file(key).exists()

    fun peek(key: String): ImageBitmap? = memory.get(key)

    /** 手元の絵を読む。無ければ（端末が片付けた）null。 */
    suspend fun load(key: String): ImageBitmap? = memory.get(key) ?: withContext(Dispatchers.IO) {
        // もう縮めてあるので、そのまま読む
        runCatching { BitmapFactory.decodeFile(file(key).path)?.asImageBitmap() }.getOrNull()?.also { memory.put(key, it) }
    }

    /** 受け取った画像を縮めて手元に置く。絵として読めない・小さすぎるものは null。 */
    fun keep(url: String, bytes: ByteArray): Look? = runCatching {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = minOf(1f, MAX_WIDTH / info.size.width.toFloat(), MAX_HEIGHT / info.size.height.toFloat())
            if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
        if (bitmap.width < MIN_SIDE || bitmap.height < MIN_SIDE) return null
        val key = name(url)
        dir.mkdirs()
        val temp = File.createTempFile("incoming", null, dir)
        temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
        temp.renameTo(file(key))
        look(key, bitmap)
    }.getOrNull()

    /** [keep] に無いファイルを消す。 */
    fun prune(used: Set<String>) {
        dir.listFiles()?.forEach { if (it.name !in used) it.delete() }
    }

    fun trimMemory() = memory.evictAll()

    private fun file(key: String) = File(dir, key)

    companion object {
        private const val MEMORY_KB = 24 * 1024
        private const val MAX_WIDTH = 1080f
        private const val MAX_HEIGHT = 1440f
        /** これより小さい絵は、印や追跡用とみなす。 */
        private const val MIN_SIDE = 120
        private const val QUALITY = 82
        private const val SW = 32
        private const val SH = 18
        private const val SOLID_SPREAD = 9.0
        private const val SAME_EDGE = 12.0
        private const val SAME_INNER = 1.5
        /** 縁の色がほとんど 1 色（白い背景の図など）なら、型の判定に使わない。 */
        private const val PLAIN_EDGE = 6.0
        const val EDGES_KEPT = 6

        fun name(url: String): String = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

        internal fun look(key: String, bitmap: Bitmap): Look {
            val small = Bitmap.createScaledBitmap(bitmap, SW, SH, true)
            val px = IntArray(SW * SH)
            small.getPixels(px, 0, SW, 0, 0, SW, SH)
            val edge = ArrayList<Int>()
            val inner = ArrayList<Int>()
            for (y in 0 until SH) for (x in 0 until SW) {
                val c = px[y * SW + x]
                val to = if (y == 0 || y == SH - 1 || x == 0 || x == SW - 1) edge else inner
                to += c shr 16 and 0xFF; to += c shr 8 and 0xFF; to += c and 0xFF
            }
            val all = (edge + inner).toIntArray()
            return Look(key, spread(all) < SOLID_SPREAD, edge.toIntArray(), inner.toIntArray())
        }

        /** 色の散らばり（赤・緑・青それぞれの標準偏差の平均）。 */
        private fun spread(v: IntArray): Double = (0..2).map { ch ->
            var n = 0; var sum = 0.0; var sq = 0.0
            for (i in ch until v.size step 3) { n++; sum += v[i]; sq += v[i].toDouble() * v[i] }
            sqrt((sq / n - (sum / n) * (sum / n)).coerceAtLeast(0.0))
        }.average()

        private fun distance(a: IntArray, b: IntArray): Double = if (a.size != b.size || a.isEmpty()) Double.MAX_VALUE else a.indices.sumOf { abs(a[it] - b[it]) }.toDouble() / a.size

        /**
         * このサイトの画像は、どれも同じ型（見出しを文字にしただけ）か。ほかの 2 枚以上と縁がほとんど同じで、中身は違うとき。
         * 実際のフィードで、Zenn は縁の違いが 0、写真を使う 4 サイトは 60 以上だった（2026-12-23）。
         */
        fun isTemplate(looks: List<Look>, known: List<String>): Boolean {
            val past = known.mapNotNull(::unpack)
            val all = looks.map { it.edge to it.inner } + past
            if (all.size < 3) return false
            val hits = all.count { (edge, inner) ->
                spread(edge) >= PLAIN_EDGE && all.count { (e, i) -> e !== edge && distance(edge, e) < SAME_EDGE && distance(inner, i) > SAME_INNER } >= 2
            }
            return hits * 2 > all.size
        }

        fun pack(l: Look): String = (l.edge + l.inner).joinToString("") { "%02x".format(it) }

        private fun unpack(s: String): Pair<IntArray, IntArray>? = runCatching {
            val v = IntArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16) }
            val n = (SW * 2 + (SH - 2) * 2) * 3
            v.copyOfRange(0, n) to v.copyOfRange(n, v.size)
        }.getOrNull()
    }
}

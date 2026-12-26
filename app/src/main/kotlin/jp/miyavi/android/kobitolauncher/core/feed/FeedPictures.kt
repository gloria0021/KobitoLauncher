package jp.miyavi.android.kobitolauncher.core.feed

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 記事の画像。画面に要る大きさへ縮めて手元に持ち（FR-018）、載せる値打ちの無いものを見分ける（FR-019）。
 * ふだんは [dir]（端末が片付けてよいキャッシュの場所）に、保存した記事の画像だけ [savedDir]（勝手に消えない場所）に置く（[arrange]。FR-018b）。
 */
class FeedPictures(private val dir: File, private val savedDir: File) : FeedPhotos {
    /** 縮めた絵と、その特徴。 */
    class Look(val key: String, val solid: Boolean, val edge: IntArray, val inner: IntArray)

    /** 読んだ画像。[mean] は全体の、[top] は上の端の平均の色（上に載る文字と、ステータスバーの印の明暗を決める）。 */
    class Photo(val image: ImageBitmap, val mean: Int, val top: Int)

    private val memory = object : LruCache<String, Photo>(MEMORY_KB) {
        override fun sizeOf(key: String, value: Photo) = value.image.width * value.image.height * 4 / 1024
    }

    fun has(key: String) = file(key).exists()

    /** 手元にある絵の名前の全部。 */
    @Synchronized
    fun names(): Set<String> = listOf(dir, savedDir).flatMapTo(HashSet()) { it.list()?.asList().orEmpty() }

    override fun peek(key: String): Photo? = memory.get(key)

    /** 手元の絵を読む。無ければ（端末が片付けた）null。 */
    override suspend fun load(key: String): Photo? = memory.get(key) ?: withContext(Dispatchers.IO) {
        // もう縮めてあるので、そのまま読む
        // 読む間に置き場所が移ることがあるので、無ければもう 1 回だけ探す
        fun read() = runCatching { BitmapFactory.decodeFile(file(key).path)?.let(::photo) }.getOrNull()
        (read() ?: read())?.also { memory.put(key, it) }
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
        if (!put(key, bitmap, Bitmap.CompressFormat.WEBP_LOSSY, QUALITY)) return null
        look(key, bitmap)
    }.getOrNull()

    /**
     * サイトのアイコンを、丸く切って使える形にして手元に置く。粗いもの・絵として読めないものは null。後ろが抜けた細い印は、
     * 明るいカードでも暗いカードでも見えるように、印と反対の明るさの台に載せる。
     */
    fun keepIcon(url: String, bytes: ByteArray): String? = runCatching {
        val source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, _, _ -> decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
        if (minOf(source.width, source.height) < ICON_MIN || maxOf(source.width, source.height) > minOf(source.width, source.height) * 1.2f) return null
        val small = Bitmap.createScaledBitmap(source, ICON_LOOK, ICON_LOOK, true)
        val n = ICON_LOOK
        val px = IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
        val solid = px.filter { Color.alpha(it) > 127 }
        if (solid.isEmpty()) return null
        // 台の色: 後ろの抜けた印には反対の明るさ、縁が 1 色の絵はその色、縁まで絵が続くもの（写真など）は無し
        val bare = solid.size < px.size * ICON_FILLED
        val edge = px.filterIndexed { k, c -> (k / n == 0 || k / n == n - 1 || k % n == 0 || k % n == n - 1) && Color.alpha(c) > 127 }
        val plate = when {
            bare -> if (solid.sumOf { ColorUtils.calculateLuminance(it) } / solid.size > ICON_PALE) Color.DKGRAY else Color.WHITE
            edge.isEmpty() -> null
            else -> Color.rgb(edge.map(Color::red).sorted()[edge.size / 2], edge.map(Color::green).sorted()[edge.size / 2], edge.map(Color::blue).sorted()[edge.size / 2])
                .takeIf { main -> edge.count { apart(it, main) < ICON_SAME } >= edge.size * 0.6f }
        }
        // 印がいちばん外へ出ている所が、丸の内側に収まるように縮める（丸く切って文字を欠かさない）
        val reach = if (plate == null) 0f else px.indices.maxOf { k ->
            if (Color.alpha(px[k]) <= 127 || !bare && apart(px[k], plate) < ICON_SAME) 0f else kotlin.math.hypot(k % n + 0.5f - n / 2f, k / n + 0.5f - n / 2f) / (n / 2f)
        }
        val fit = if (bare) 0.8f else 0.92f
        val inset = if (reach > fit) ICON_SIDE * (1f - fit / reach) / 2f else 0f
        val out = Bitmap.createBitmap(ICON_SIDE, ICON_SIDE, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        if (plate != null) canvas.drawColor(plate)
        canvas.drawBitmap(source, null, android.graphics.RectF(inset, inset, ICON_SIDE - inset, ICON_SIDE - inset), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG))
        val key = name(url) + ICON_MARK
        dir.mkdirs()
        if (!put(key, out, Bitmap.CompressFormat.PNG, 100)) return null
        key
    }.getOrNull()

    /** 書ききれなかった絵（空きが無いなど）は残さない。 */
    private fun put(key: String, bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): Boolean {
        val temp = File.createTempFile("incoming", null, dir)
        val done = runCatching { temp.outputStream().use { bitmap.compress(format, quality, it) } && temp.renameTo(File(dir, key)) }.getOrDefault(false)
        if (!done) temp.delete()
        return done
    }

    /**
     * 置き場所をそろえる。[saved]（保存した記事の画像）は勝手に消えない場所へ、保存を外したものはキャッシュの場所へ戻す。
     * どの記事も使っていない（[used] に無い）ものは消す。届いたばかりのもの（[now] から [JUST_ARRIVED_MS] 以内）は、
     * まだ記事に結び付いていないだけかもしれないので残し、次に見る。
     */
    @Synchronized
    fun arrange(used: Set<String>, saved: Set<String>, now: Long) {
        savedDir.listFiles()?.forEach { if (it.name !in saved) move(it, dir) }
        dir.listFiles()?.forEach {
            if (it.name in saved) move(it, savedDir)
            else if (it.name !in used && now - it.lastModified() > JUST_ARRIVED_MS) it.delete()
        }
    }

    /** 2 つの場所は、端末によっては名前の付け替えで移せない（容量の数え方が違う）。そのときは写してから消す。 */
    private fun move(from: File, to: File) {
        to.mkdirs()
        val target = File(to, from.name)
        if (from.renameTo(target)) return
        val temp = File(to, from.name + ".moving")
        if (runCatching { from.copyTo(temp, overwrite = true).renameTo(target) }.getOrDefault(false)) from.delete() else temp.delete()
    }

    fun trimMemory() = memory.evictAll()

    private fun file(key: String) = File(savedDir, key).takeIf { it.exists() } ?: File(dir, key)

    companion object {
        private const val MEMORY_KB = 24 * 1024
        private const val JUST_ARRIVED_MS = 10 * 60_000L
        private const val MAX_WIDTH = 1080f
        private const val MAX_HEIGHT = 1440f
        /** これより小さい絵は、印や追跡用とみなす。 */
        private const val MIN_SIDE = 120
        private const val QUALITY = 82
        /** サイトのアイコン: 手元に置く一辺と、これより粗ければ使わない一辺、台を敷くかを決める値。 */
        private const val ICON_SIDE = 128
        private const val ICON_MIN = 32
        private const val ICON_LOOK = 48
        private const val ICON_SAME = 60
        /** アイコンのファイルの名前の終わり。作り方を変えたら変える（前の作り方の絵は取り直す）。 */
        private const val ICON_MARK = "c"

        fun isIcon(key: String) = key.endsWith(ICON_MARK)

        private fun apart(a: Int, b: Int) = abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))
        private const val ICON_FILLED = 0.7f
        private const val ICON_PALE = 0.75
        private const val SW = 32
        private const val SH = 18
        private const val SOLID_SPREAD = 9.0
        private const val SAME_EDGE = 12.0
        private const val SAME_INNER = 1.5
        /** 縁の色がほとんど 1 色（白い背景の図など）なら、型の判定に使わない。 */
        private const val PLAIN_EDGE = 6.0
        const val EDGES_KEPT = 6
        /** 同じ型かを見分けるのに要る枚数。 */
        const val JUDGED_BY = 3

        fun name(url: String): String = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

        internal fun photo(bitmap: Bitmap): Photo {
            val px = IntArray(SW * SH)
            Bitmap.createScaledBitmap(bitmap, SW, SH, true).getPixels(px, 0, SW, 0, 0, SW, SH)
            fun mean(n: Int) = Color.rgb((0 until n).sumOf { Color.red(px[it]) } / n, (0 until n).sumOf { Color.green(px[it]) } / n, (0 until n).sumOf { Color.blue(px[it]) } / n)
            return Photo(bitmap.asImageBitmap(), mean = mean(px.size), top = mean(SW * 2))
        }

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
            if (all.size < JUDGED_BY) return false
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

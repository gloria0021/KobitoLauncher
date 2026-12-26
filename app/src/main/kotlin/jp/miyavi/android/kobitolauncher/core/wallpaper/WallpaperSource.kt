package jp.miyavi.android.kobitolauncher.core.wallpaper

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * 透過効果に使う壁紙の状態（research R1）。ランチャーはシステムの壁紙の絵を読まない（読むには「すべてのファイルへのアクセス」が要り、
 * その許可があると決済アプリが開かなかった。2026-12-18）。代わりに、ランチャーで選んだ画像を手元に持ち、同じ画像をシステムの壁紙にも
 * 設定する（案 A。マスター選択 2026-12-18）。手元の画像がシステムの今の壁紙と同じ（壁紙の ID が一致）ときだけ Ready。
 */
sealed interface WallpaperState {
    data object Unknown : WallpaperState
    data class Ready(val bitmap: ImageBitmap, val id: Int) : WallpaperState
    data class Unavailable(val reason: Reason) : WallpaperState
    enum class Reason {
        /** ランチャーで壁紙を選んでいない。 */
        NotChosen,
        /** ランチャーの外（壁紙とスタイルなど）で壁紙が変わった。 */
        ChangedOutside,
        LiveWallpaper,
        ReadFailed,
    }
}

/** 状態の決め方だけ（端末に触れない。単体テストの対象）。 */
object WallpaperRules {
    fun decide(hasImage: Boolean, savedId: Int?, systemId: Int, isLive: Boolean): WallpaperState.Reason? = when {
        isLive -> WallpaperState.Reason.LiveWallpaper
        !hasImage || savedId == null -> WallpaperState.Reason.NotChosen
        savedId != systemId -> WallpaperState.Reason.ChangedOutside
        else -> null
    }
}

/** 付属の壁紙（specs/006-first-run FR-006a）。並びの順（マスター指定 2026-12-26）。先頭は、準備で初めに選んでおくもの。 */
enum class BundledWallpaper(@androidx.annotation.DrawableRes val image: Int, @androidx.annotation.StringRes val title: Int) {
    /** ベタ塗りの円と弧（Pixel 11 Pro の本体の Olive に合わせた緑。初めは青と白だった。マスター選択 2026-12-26）。 */
    Sage(jp.miyavi.android.kobitolauncher.R.drawable.wallpaper_sage, jp.miyavi.android.kobitolauncher.R.string.wallpaper_sage),
    Olive(jp.miyavi.android.kobitolauncher.R.drawable.wallpaper_olive, jp.miyavi.android.kobitolauncher.R.string.wallpaper_olive),
    Glow(jp.miyavi.android.kobitolauncher.R.drawable.wallpaper_glow, jp.miyavi.android.kobitolauncher.R.string.wallpaper_glow),
}

/** ランチャーで選べる壁紙。 */
sealed interface WallpaperChoice {
    data class Bundled(val wallpaper: BundledWallpaper) : WallpaperChoice
    data class Photo(val uri: Uri) : WallpaperChoice
}

/** ランチャーで選んだ壁紙をどこに設定するか。 */
enum class WallpaperTarget { Home, HomeAndLock }

/** 壁紙の色（許可は要らない）。ランチャーで選んでいない壁紙のときの、設定の見本の背景に使う。 */
data class WallpaperLook(
    val primary: Int, val secondary: Int, val tertiary: Int,
    /** 上に黒い文字を載せて読める明るさか（端末の判断）。 */
    val bright: Boolean = false,
)

class WallpaperSource(private val context: Context, private val scope: CoroutineScope) {
    private val manager = WallpaperManager.getInstance(context)
    private val dir = File(context.filesDir, "wallpaper")
    private val imageFile = File(dir, "home.jpg")
    private val idFile = File(dir, "system-id")
    private val _state = MutableStateFlow<WallpaperState>(WallpaperState.Unknown)
    val state: StateFlow<WallpaperState> = _state
    /** 試しに見せている壁紙（端末の壁紙はまだ変えていない）。 */
    private val trial = MutableStateFlow<Trial?>(null)
    private class Trial(val choice: WallpaperChoice, val ready: WallpaperState.Ready)
    /** 今ホームに見せる壁紙。試している間はその絵、いつもは [state]。 */
    val shown: kotlinx.coroutines.flow.Flow<WallpaperState> = kotlinx.coroutines.flow.combine(_state, trial) { s, t -> t?.ready ?: s }.distinctUntilChanged()
    /** 試している壁紙（無ければ null）。 */
    val tried: kotlinx.coroutines.flow.Flow<WallpaperChoice?> = trial.map { it?.choice }.distinctUntilChanged()
    private val turn = kotlinx.coroutines.sync.Mutex()
    private var trials = 0
    private val _look = MutableStateFlow(readLook())
    val look: StateFlow<WallpaperLook?> = _look
    private var job: Job? = null

    init {
        manager.addOnColorsChangedListener({ _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                _look.value = readLook()
                refresh()
            }
        }, Handler(Looper.getMainLooper()))
        refresh(force = true)
    }

    /** 前に調べたシステムの壁紙の ID。 */
    private var checkedId: Int? = null

    /** 壁紙の ID が変わったときだけ読み直す（ホームが前面に戻るたびに呼んでよい）。 */
    fun refresh(force: Boolean = false) {
        val id = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        if (!force && checkedId == id) return
        checkedId = id
        job?.cancel()
        job = scope.launch {
            _state.value = withContext(Dispatchers.IO) { read(id) }
        }
    }

    /**
     * [choice] を、端末の壁紙を変えずにホームへ見せる。null なら元の壁紙に戻す（FR-006d）。読めなかったら false（見えている壁紙はそのまま）。
     * 続けて選び替えたら、最後のものだけが残る。
     */
    suspend fun preview(choice: WallpaperChoice?): Boolean {
        val mine = ++trials
        if (choice == null) { trial.value = null; return true }
        // 設定している途中（[commit]）の試しは終わると外れるので、終わってから見る
        if (!committing && trial.value?.choice == choice) return true
        return turn.withLock {
            if (mine != trials || trial.value?.choice == choice) return@withLock true
            val image = withContext(Dispatchers.IO) { runCatching { cut(choice) }.getOrNull() } ?: return@withLock false
            // 番号は、端末の壁紙の番号と重ならない負の数（絵が替わったことの見分けにだけ使う）
            if (mine == trials) trial.value = Trial(choice, WallpaperState.Ready(image.asImageBitmap(), -mine))
            true
        }
    }

    /** 今ホームに試しに見せている壁紙。読めなかったときに、選んだ印をここへ戻す。 */
    val trying: WallpaperChoice? get() = trial.value?.choice

    /**
     * [choice] を、手元に保存して端末の壁紙にする。成功したら true。失敗したら元の壁紙に戻す。
     * まだ読み込んでいる途中でも、読み終わりを待ってその絵を設定する（選んですぐ決めると、設定されない・前に試した絵が設定されることがあった。
     * コードレビュー 2026-12-26）。
     */
    suspend fun commit(choice: WallpaperChoice, target: WallpaperTarget): Boolean {
        // ここまでに頼まれた試しは、もう出さない。設定している間に頼まれた試しは、終わってから出す
        trials++
        return turn.withLock { committing = true; try { set(choice, target) } finally { committing = false } }
    }

    private var committing = false

    private suspend fun set(choice: WallpaperChoice, target: WallpaperTarget): Boolean {
        val image = trial.value?.takeIf { it.choice == choice }?.ready?.bitmap
            ?: withContext(Dispatchers.IO) { runCatching { cut(choice).asImageBitmap() }.getOrNull() }
        val id = image?.let { withContext(Dispatchers.IO) { runCatching { store(it.asAndroidBitmap(), choice, target) }.getOrNull() } }
        if (id != null) {
            // 見えている絵をそのまま引き継ぐ（読み直すと、同じ絵がもう一度広がって出る）
            job?.cancel()
            checkedId = id
            _state.value = WallpaperState.Ready(image, id)
        }
        trial.value = null
        if (id == null) refresh(force = true)
        return id != null
    }

    /**
     * 選んだ画像を、画面の高さに合わせて縮め、横は画面の [PARALLAX_WIDTH] 倍（付属の絵は [BUNDLED_WIDTH] 倍）までに切る（真ん中を残す）。
     */
    private fun cut(choice: WallpaperChoice): Bitmap {
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val screenW = bounds.width()
        val screenH = bounds.height()
        // 折りたたみは、表紙と内側で画面の形が大きく違う。どちらでも足りるように、正方形に近い広さまで残す
        val folds = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
        val from = when (choice) {
            is WallpaperChoice.Bundled -> ImageDecoder.createSource(context.resources, choice.wallpaper.image)
            is WallpaperChoice.Photo -> ImageDecoder.createSource(context.contentResolver, choice.uri)
        }
        val source = ImageDecoder.decodeBitmap(from) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // 大きすぎる写真は、読みながら縮める（画面の高さ以上は要らない）
            val scale = maxOf(screenH.toFloat() / info.size.height, screenW.toFloat() / info.size.width)
            if (scale < 1f) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
        }
        val scale = maxOf(screenH.toFloat() / source.height, screenW.toFloat() / source.width)
        val scaledW = (source.width * scale).roundToInt()
        // 付属の絵は構図が決まっているので、ページ送りで動く分を少しだけにする（1 ページ目は左端が見えるので、広く残すと構図が左へ寄る）
        val wide = if (choice is WallpaperChoice.Bundled) BUNDLED_WIDTH else PARALLAX_WIDTH
        val outW = scaledW.coerceIn(screenW, maxOf((screenW * wide).roundToInt(), if (folds) screenH else 0))
        val out = Bitmap.createBitmap(outW, screenH, Bitmap.Config.ARGB_8888)
        val dx = (outW - scaledW) / 2f
        val dy = (screenH - source.height * scale) / 2f
        Canvas(out).drawBitmap(
            source, null,
            android.graphics.RectF(dx, dy, dx + scaledW, dy + source.height * scale),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        source.recycle()
        return out
    }

    /**
     * [out] を手元に保存してから同じ絵をシステムの壁紙にし、新しい壁紙の ID を返す。
     * 一時ファイルへ書き出し、OS への設定が成功してから手元の絵と壁紙の ID を一組で入れ替える
     * （先に上書きしていて、OS への設定が失敗すると、ホームと OS の壁紙が食い違っていた。コードレビュー 2026-12-19）
     */
    private fun store(out: Bitmap, choice: WallpaperChoice, target: WallpaperTarget): Int {
        dir.mkdirs()
        val staged = File(dir, STAGED_NAME)
        try {
            // 付属の絵は、暗い所のなめらかな移り変わりに縞が出ないよう、劣化しない形で持つ（読むときは中身で見分けるので、名前はそのまま）
            val (format, quality) = if (choice is WallpaperChoice.Bundled) Bitmap.CompressFormat.PNG to 100 else Bitmap.CompressFormat.JPEG to JPEG_QUALITY
            staged.outputStream().use { check(out.compress(format, quality, it)) { "compress" } }
            val which = when (target) {
                WallpaperTarget.Home -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.HomeAndLock -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            manager.setBitmap(out, null, true, which)
            check(staged.renameTo(imageFile)) { "rename" }
            val id = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
            idFile.writeText(id.toString())
            return id
        } finally {
            staged.delete()
        }
    }

    private fun savedId(): Int? = runCatching { idFile.readText().trim().toInt() }.getOrNull()

    private fun isLive(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        manager.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM) != null
    } else {
        manager.wallpaperInfo != null
    }

    private fun read(id: Int): WallpaperState {
        WallpaperRules.decide(imageFile.exists(), savedId(), id, isLive())?.let { return WallpaperState.Unavailable(it) }
        return runCatching {
            val bmp = BitmapFactory.decodeFile(imageFile.path) ?: error("decode")
            WallpaperState.Ready(bmp.asImageBitmap(), id)
        }.getOrElse { WallpaperState.Unavailable(WallpaperState.Reason.ReadFailed) }
    }

    private fun readLook(): WallpaperLook? = runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()?.toLook()

    private fun WallpaperColors.toLook(): WallpaperLook {
        val p = primaryColor.toArgb()
        return WallpaperLook(p, secondaryColor?.toArgb() ?: p, tertiaryColor?.toArgb() ?: secondaryColor?.toArgb() ?: p, colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0)
    }

    companion object {
        /** 壁紙の横幅の上限（画面の幅の倍数）。ページ送りで少し動く分だけ残す。 */
        private const val PARALLAX_WIDTH = 1.5f
        /** 付属の壁紙の横幅（画面の幅の倍数）。 */
        private const val BUNDLED_WIDTH = 1.1f
        private const val JPEG_QUALITY = 95
        /** OS に設定する前の一時ファイル。 */
        private const val STAGED_NAME = "home.staged.jpg"

        /**
         * 壁紙のぼかし（壁紙の調整 0〜10。research R19）。半分の大きさにして GPU のガウスぼかし（RenderEffect）を 1 回だけ掛け、
         * 元の大きさへなめらかに戻す。毎フレームは計算しない。
         * 以前は縮めて引き伸ばすだけで、ブロック状のギザギザが出ていた（マスター指摘 2026-12-18）。
         */
        fun blurred(source: ImageBitmap, level: Int): ImageBitmap {
            if (level <= 0) return source
            val original = source.asAndroidBitmap()
            val w = (original.width / BLUR_DOWNSCALE).coerceAtLeast(1)
            val h = (original.height / BLUR_DOWNSCALE).coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(original, w, h, true)
            val radius = level * BLUR_RADIUS_PER_LEVEL / BLUR_DOWNSCALE
            val soft = runCatching { gpuBlur(small, radius) }.getOrNull() ?: boxBlur(small, radius.roundToInt())
            if (soft !== small) small.recycle()
            val out = Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(soft, null, Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            soft.recycle()
            return out.asImageBitmap()
        }

        /**
         * アプリ一覧の後ろの、ぼかし済みの壁紙（1 回だけ作る）。開く割合で重ねる濃さだけを変えるので、毎フレームはぼかさない
         * （毎フレーム半径を変えてぼかすと、120Hz で間に合わなかった。マスター指摘 2026-12-18）。
         * ぼけた絵は細部が無いので 1/4 の大きさで持ち、描くときに引き伸ばす。先に GPU へ送っておく。
         */
        fun depthBlurred(source: ImageBitmap, radiusPx: Float): ImageBitmap = softened(source, radiusPx, DEPTH_DOWNSCALE, 1f)

        /**
         * カレンダーとフィードの後ろの壁紙（1 回だけ作る）。輪郭が溶けるまで強くぼかし、混ざってくすむ分だけ色を少し濃くする
         * （案 C。マスター選択 2026-12-26）。細部がまったく無いので、[depthBlurred] よりさらに小さく持つ。
         */
        fun sideBlurred(source: ImageBitmap, radiusPx: Float): ImageBitmap = softened(source, radiusPx, SIDE_DOWNSCALE, SIDE_SATURATION)

        private fun softened(source: ImageBitmap, radiusPx: Float, downscale: Int, saturation: Float): ImageBitmap {
            val original = source.asAndroidBitmap()
            val w = (original.width / downscale).coerceAtLeast(1)
            val h = (original.height / downscale).coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(original, w, h, true)
            val small = if (saturation == 1f) scaled else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { out ->
                val paint = Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(saturation) }) }
                Canvas(out).drawBitmap(scaled, 0f, 0f, paint)
                if (scaled !== original) scaled.recycle()
            }
            val radius = (radiusPx / downscale).coerceAtLeast(1f)
            val soft = runCatching { gpuBlur(small, radius) }.getOrNull() ?: boxBlur(small, radius.roundToInt())
            if (soft !== small) small.recycle()
            soft.prepareToDraw()
            return soft.asImageBitmap()
        }

        private const val DEPTH_DOWNSCALE = 4
        private const val SIDE_DOWNSCALE = 8
        private const val SIDE_SATURATION = 1.15f

        /** 縮めてからぼかす割合。 */
        private const val BLUR_DOWNSCALE = 2
        /** 段 1 つあたりのぼかしの半径（元の大きさの px）。 */
        private const val BLUR_RADIUS_PER_LEVEL = 8f

        /** GPU のガウスぼかし。端は伸ばす（CLAMP）ので、縁が暗くならない。 */
        private fun gpuBlur(src: Bitmap, radius: Float): Bitmap {
            val w = src.width
            val h = src.height
            val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
            val renderer = HardwareRenderer()
            val node = RenderNode("wallpaperBlur")
            try {
                renderer.setSurface(reader.surface)
                node.setPosition(0, 0, w, h)
                node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
                val canvas = node.beginRecording()
                canvas.drawBitmap(src, 0f, 0f, null)
                node.endRecording()
                renderer.setContentRoot(node)
                renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
                reader.acquireNextImage().use { image ->
                    val buffer = image.hardwareBuffer ?: error("no buffer")
                    buffer.use {
                        val hw = Bitmap.wrapHardwareBuffer(it, ColorSpace.get(ColorSpace.Named.SRGB)) ?: error("no bitmap")
                        return hw.copy(Bitmap.Config.ARGB_8888, false).also { hw.recycle() }
                    }
                }
            } finally {
                node.discardDisplayList()
                renderer.destroy()
                reader.close()
            }
        }

        /** GPU が使えないときの代わり。箱型のぼかしを 3 回重ねてガウスに近づける（端は伸ばす）。 */
        internal fun boxBlur(src: Bitmap, radius: Int): Bitmap {
            val w = src.width
            val h = src.height
            val r = radius.coerceIn(1, maxOf(w, h))
            var a = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
            var b = IntArray(w * h)
            repeat(3) {
                boxPass(a, b, w, h, r, horizontal = true)
                boxPass(b, a, w, h, r, horizontal = false)
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(a, 0, w, 0, 0, w, h) }
        }

        private fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
            val lines = if (horizontal) h else w
            val len = if (horizontal) w else h
            val window = 2 * r + 1
            for (line in 0 until lines) {
                fun at(i: Int): Int {
                    val c = i.coerceIn(0, len - 1)
                    return if (horizontal) src[line * w + c] else src[c * w + line]
                }
                var sa = 0; var sr = 0; var sg = 0; var sb = 0
                for (i in -r..r) {
                    val p = at(i)
                    sa += p ushr 24; sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF
                }
                for (i in 0 until len) {
                    val o = if (horizontal) line * w + i else i * w + line
                    dst[o] = ((sa / window) shl 24) or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
                    val add = at(i + r + 1)
                    val sub = at(i - r)
                    sa += (add ushr 24) - (sub ushr 24)
                    sr += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                    sg += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                    sb += (add and 0xFF) - (sub and 0xFF)
                }
            }
        }
    }
}

/** 省電力モード（代わりの面に切り替える条件の 1 つ。FR-016）。 */
class PowerSaveMonitor(context: Context) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val _powerSave = MutableStateFlow(power.isPowerSaveMode)
    val powerSave: StateFlow<Boolean> = _powerSave

    init {
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { _powerSave.value = power.isPowerSaveMode }
        }, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
    }
}

/**
 * 端末の「壁紙とスタイル」（色・ロック画面・時計）を開く。Pixel・AOSP の壁紙アプリだけ（Launcher3 と同じ ACTION_SET_WALLPAPER）。
 * ほかのメーカーは同じ呼び出しで壁紙を選ぶだけの画面が開き、ランチャーの壁紙と入り口が 2 系統になるので null（出さない。
 * ColorOS で壁紙の選択が開いた。マスター指摘 2026-12-20）。
 */
fun Context.styleIntent(): Intent? {
    val base = Intent(Intent.ACTION_SET_WALLPAPER)
        // Launcher3 と同じ。ピッカーが「ランチャーから開いた」と分かるようにする
        .putExtra("com.android.wallpaper.LAUNCH_SOURCE", "app_launched_launcher")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return STYLE_PICKER_PACKAGES.firstOrNull { pkg -> packageManager.queryIntentActivities(Intent(base).setPackage(pkg), 0).isNotEmpty() }
        ?.let { base.setPackage(it) }
}

private val STYLE_PICKER_PACKAGES = listOf("com.google.android.apps.wallpaper", "com.android.wallpaper")

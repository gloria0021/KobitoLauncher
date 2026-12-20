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

/** ランチャーで選んだ壁紙をどこに設定するか。 */
enum class WallpaperTarget { Home, HomeAndLock }

/** 壁紙の色（許可は要らない）。ランチャーで選んでいない壁紙のときの、設定の見本の背景に使う。 */
data class WallpaperLook(val primary: Int, val secondary: Int, val tertiary: Int)

class WallpaperSource(private val context: Context, private val scope: CoroutineScope) {
    private val manager = WallpaperManager.getInstance(context)
    private val dir = File(context.filesDir, "wallpaper")
    private val imageFile = File(dir, "home.jpg")
    private val idFile = File(dir, "system-id")
    private val _state = MutableStateFlow<WallpaperState>(WallpaperState.Unknown)
    val state: StateFlow<WallpaperState> = _state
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

    // 描画中の参照を壊さないよう recycle せず、次の onStart で読み直す。
    fun trimMemory() {
        job?.cancel()
        checkedId = null
        _state.value = WallpaperState.Unknown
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
     * 選んだ画像を壁紙にする。画面の高さに合わせて縮め、横は画面の [PARALLAX_WIDTH] 倍までに切り（真ん中を残す）、
     * 手元に保存してから同じ絵をシステムの壁紙にする。成功したら true。
     */
    suspend fun apply(uri: Uri, target: WallpaperTarget): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            val screenW = bounds.width()
            val screenH = bounds.height()
            val source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // 大きすぎる写真は、読みながら縮める（画面の高さ以上は要らない）
                val scale = maxOf(screenH.toFloat() / info.size.height, screenW.toFloat() / info.size.width)
                if (scale < 1f) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
            val scale = maxOf(screenH.toFloat() / source.height, screenW.toFloat() / source.width)
            val scaledW = (source.width * scale).roundToInt()
            val outW = scaledW.coerceIn(screenW, (screenW * PARALLAX_WIDTH).roundToInt())
            val out = Bitmap.createBitmap(outW, screenH, Bitmap.Config.ARGB_8888)
            val dx = (outW - scaledW) / 2f
            val dy = (screenH - source.height * scale) / 2f
            Canvas(out).drawBitmap(
                source, null,
                android.graphics.RectF(dx, dy, dx + scaledW, dy + source.height * scale),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
            )
            source.recycle()
            // 一時ファイルへ書き出し、OS への設定が成功してから手元の絵と壁紙の ID を一組で入れ替える
            // （先に上書きしていて、OS への設定が失敗すると、ホームと OS の壁紙が食い違っていた。コードレビュー 2026-12-19）
            dir.mkdirs()
            val staged = File(dir, STAGED_NAME)
            try {
                staged.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                val which = when (target) {
                    WallpaperTarget.Home -> WallpaperManager.FLAG_SYSTEM
                    WallpaperTarget.HomeAndLock -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                manager.setBitmap(out, null, true, which)
                check(staged.renameTo(imageFile)) { "rename" }
                idFile.writeText(manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM).toString())
            } finally {
                staged.delete()
                out.recycle()
            }
            true
        }.getOrDefault(false).also { refresh(force = true) }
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
        return WallpaperLook(p, secondaryColor?.toArgb() ?: p, tertiaryColor?.toArgb() ?: secondaryColor?.toArgb() ?: p)
    }

    companion object {
        /** 壁紙の横幅の上限（画面の幅の倍数）。ページ送りで少し動く分だけ残す。 */
        private const val PARALLAX_WIDTH = 1.5f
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
        fun depthBlurred(source: ImageBitmap, radiusPx: Float): ImageBitmap {
            val original = source.asAndroidBitmap()
            val w = (original.width / DEPTH_DOWNSCALE).coerceAtLeast(1)
            val h = (original.height / DEPTH_DOWNSCALE).coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(original, w, h, true)
            val radius = (radiusPx / DEPTH_DOWNSCALE).coerceAtLeast(1f)
            val soft = runCatching { gpuBlur(small, radius) }.getOrNull() ?: boxBlur(small, radius.roundToInt())
            if (soft !== small) small.recycle()
            soft.prepareToDraw()
            return soft.asImageBitmap()
        }

        private const val DEPTH_DOWNSCALE = 4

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
 * 端末の「壁紙とスタイル」を開く。標準の ACTION_SET_WALLPAPER を、受け手を 1 つに絞って送る（ホームの長押しのメニューと設定から）。
 * 1. Pixel・AOSP の壁紙アプリ（com.google.android.apps.wallpaper → com.android.wallpaper）
 * 2. それ以外の端末は、受け手のうち端末に初めから入っているアプリ（Galaxy・Xiaomi などのメーカーの壁紙／テーマのアプリ）。
 *    ライブ壁紙の一覧（livepicker）は壁紙全体の画面ではないので除く。名前に wallpaper・theme を含むアプリを先に取る
 *    （ColorOS は先にギャラリーの「壁紙に設定」が見つかり、壁紙とスタイル com.oplus.wallpapers が開かなかった。マスター指摘 2026-12-19）
 * 3. それも無ければ選ぶ画面
 */
fun Context.wallpaperPickerIntent(): Intent {
    val base = Intent(Intent.ACTION_SET_WALLPAPER)
        // Launcher3 と同じ。ピッカーが「ランチャーから開いた」と分かるようにする
        .putExtra("com.android.wallpaper.LAUNCH_SOURCE", "app_launched_launcher")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val pm = packageManager
    val picker = WALLPAPER_PICKER_PACKAGES.firstOrNull { pkg ->
        pm.queryIntentActivities(Intent(base).setPackage(pkg), 0).isNotEmpty()
    }
        ?: pm.queryIntentActivities(base, 0).filter { info ->
            val app = info.activityInfo.applicationInfo
            app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 && info.activityInfo.packageName != LIVE_PICKER_PACKAGE
        }.minByOrNull { info -> if (STYLE_HINTS.any { it in info.activityInfo.packageName }) 0 else 1 }?.activityInfo?.packageName
    return if (picker != null) base.setPackage(picker) else Intent.createChooser(base, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

private val WALLPAPER_PICKER_PACKAGES = listOf("com.google.android.apps.wallpaper", "com.android.wallpaper")
private val STYLE_HINTS = listOf("wallpaper", "theme")
private const val LIVE_PICKER_PACKAGE = "com.android.wallpaper.livepicker"

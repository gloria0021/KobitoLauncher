package jp.miyavi.android.genericlauncher.core.wallpaper

import android.app.WallpaperManager
import android.os.Build
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.ImageReader
import android.hardware.HardwareBuffer
import android.graphics.Shader
import android.graphics.RenderNode
import android.graphics.RenderEffect
import android.graphics.PixelFormat
import android.graphics.HardwareRenderer
import android.graphics.ColorSpace
import android.graphics.Canvas
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.Paint
import android.graphics.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 壁紙の状態（data-model.md、contracts/rules.md）。 */
sealed interface WallpaperState {
    data object Unknown : WallpaperState
    data class Ready(val bitmap: ImageBitmap, val id: Int) : WallpaperState
    data class Unavailable(val reason: Reason) : WallpaperState
    enum class Reason { NoPermission, LiveWallpaper, ReadFailed }
}

/** 状態の移り方だけ（端末に触れない。単体テストの対象）。 */
object WallpaperRules {
    fun decide(hasPermission: Boolean, isLive: Boolean, readOk: Boolean): WallpaperState.Reason? = when {
        !hasPermission -> WallpaperState.Reason.NoPermission
        isLive -> WallpaperState.Reason.LiveWallpaper
        !readOk -> WallpaperState.Reason.ReadFailed
        else -> null
    }

    /** ID が変わったら古い絵は使わない（読み直すまで代わりの面。US2-7）。 */
    fun needsReload(current: WallpaperState, newId: Int, hasPermission: Boolean): Boolean = when (current) {
        is WallpaperState.Ready -> !hasPermission || current.id != newId
        is WallpaperState.Unavailable -> current.reason != WallpaperState.Reason.NoPermission || hasPermission
        WallpaperState.Unknown -> true
    }
}

/**
 * 壁紙を読み、画面の高さに縮めた 1 枚だけを持つ（research R1、憲章 V）。読めないときは Unavailable。
 * 読み込みは裏で行い、ホームの最初の表示を待たせない（憲章 I）。
 */
class WallpaperSource(private val context: Context, private val scope: CoroutineScope) {
    private val manager = WallpaperManager.getInstance(context)
    private val _state = MutableStateFlow<WallpaperState>(WallpaperState.Unknown)
    val state: StateFlow<WallpaperState> = _state
    private var job: Job? = null

    init {
        manager.addOnColorsChangedListener({ _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) refresh()
        }, Handler(Looper.getMainLooper()))
        refresh(force = true)
    }

    fun hasPermission(): Boolean = Environment.isExternalStorageManager()

    /** 壁紙の ID か許可が変わったときだけ読み直す（ホームが前面に戻るたびに呼んでよい）。 */
    fun refresh(force: Boolean = false) {
        val id = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        if (!force && !WallpaperRules.needsReload(_state.value, id, hasPermission())) return
        if (_state.value is WallpaperState.Ready) _state.value = WallpaperState.Unknown
        job?.cancel()
        job = scope.launch {
            _state.value = withContext(Dispatchers.IO) { read(id) }
        }
    }

    private fun read(id: Int): WallpaperState {
        val permission = hasPermission()
        // ホーム画面の壁紙を見る。FLAG を取る形は Android 14 から（13 は引数なし＝ホーム画面の壁紙）
        val live = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM) != null
        } else {
            manager.wallpaperInfo != null
        }
        WallpaperRules.decide(permission, live, readOk = true)?.let { return WallpaperState.Unavailable(it) }
        val drawable = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) manager.getDrawable(WallpaperManager.FLAG_SYSTEM) else manager.drawable
        }.getOrNull()
            ?: return WallpaperState.Unavailable(WallpaperState.Reason.ReadFailed)
        return runCatching {
            val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            val screenH = bounds.height()
            val screenW = bounds.width()
            val iw = drawable.intrinsicWidth.coerceAtLeast(1)
            val ih = drawable.intrinsicHeight.coerceAtLeast(1)
            // 画面の高さに合わせる。横は最大で画面 3 枚分（大きな画像を抱えない）
            val scale = maxOf(screenH.toFloat() / ih, screenW.toFloat() / iw)
            val w = (iw * scale).roundToInt().coerceAtMost(screenW * 3)
            val h = (ih * scale).roundToInt()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, (iw * scale).roundToInt(), h)
            drawable.draw(Canvas(bmp))
            WallpaperState.Ready(bmp.asImageBitmap(), id)
        }.getOrElse { WallpaperState.Unavailable(WallpaperState.Reason.ReadFailed) }
    }

    companion object {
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
 *    ライブ壁紙の一覧（livepicker）は壁紙全体の画面ではないので除く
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
        ?: pm.queryIntentActivities(base, 0).firstOrNull { info ->
            val app = info.activityInfo.applicationInfo
            app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 && info.activityInfo.packageName != LIVE_PICKER_PACKAGE
        }?.activityInfo?.packageName
    return if (picker != null) base.setPackage(picker) else Intent.createChooser(base, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

private val WALLPAPER_PICKER_PACKAGES = listOf("com.google.android.apps.wallpaper", "com.android.wallpaper")
private const val LIVE_PICKER_PACKAGE = "com.android.wallpaper.livepicker"

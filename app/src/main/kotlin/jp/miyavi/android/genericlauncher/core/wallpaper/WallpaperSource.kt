package jp.miyavi.android.genericlauncher.core.wallpaper

import android.app.WallpaperManager
import android.os.Build
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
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
        /** 弱いぼかし（壁紙の調整 0〜10。research R19）。縮めて戻す 1 回きりの処理で、毎フレームは計算しない。 */
        fun blurred(source: ImageBitmap, level: Int): ImageBitmap {
            if (level <= 0) return source
            val original = source.asAndroidBitmap()
            val factor = 2 + level * 2
            val small = Bitmap.createScaledBitmap(original, (original.width / factor).coerceAtLeast(1), (original.height / factor).coerceAtLeast(1), true)
            val out = Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(small, null, Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG))
            small.recycle()
            return out.asImageBitmap()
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

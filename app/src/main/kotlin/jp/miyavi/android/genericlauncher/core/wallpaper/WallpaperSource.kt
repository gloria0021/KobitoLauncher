package jp.miyavi.android.genericlauncher.core.wallpaper

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 壁紙の色（許可は要らない）。ランチャーは壁紙の絵を読まない（research R1）。
 * Android 14 から壁紙の絵を読めるのは「すべてのファイルへのアクセス」だけで、その許可があると
 * 決済アプリ（PayPay）が開かなくなった（マスター指摘 2026-12-18）。壁紙のぼかしは OS のウィンドウぼかしに任せ（WindowBlur.kt）、
 * ここでは設定の見本の背景に使う色だけを持つ。
 */
data class WallpaperLook(val primary: Int, val secondary: Int, val tertiary: Int)

class WallpaperSource(context: Context) {
    private val manager = WallpaperManager.getInstance(context)
    private val _look = MutableStateFlow(read())
    val look: StateFlow<WallpaperLook?> = _look

    init {
        manager.addOnColorsChangedListener({ _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) _look.value = read()
        }, Handler(Looper.getMainLooper()))
    }

    private fun read(): WallpaperLook? = runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()?.toLook()

    private fun WallpaperColors.toLook(): WallpaperLook {
        val p = primaryColor.toArgb()
        return WallpaperLook(p, secondaryColor?.toArgb() ?: p, tertiaryColor?.toArgb() ?: secondaryColor?.toArgb() ?: p)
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

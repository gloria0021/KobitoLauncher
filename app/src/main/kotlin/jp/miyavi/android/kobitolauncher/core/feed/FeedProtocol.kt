package jp.miyavi.android.kobitolauncher.core.feed

import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.RemoteException

/**
 * Neo Feed（com.saulhdev.neofeed）との取り決め（research R22）。Launcher3 の左端の面（`com.android.launcher3.WINDOW_OVERLAY`）の
 * つなぎ方で、相手は自分の窓をホームの窓の上に出し、こちらは指の位置だけを送る。
 *
 * 番号は Neo Feed 1.9.0・2.0.0 の実物に合わせる。Google の AIDL とは「閉じる」が違う（Google は 6、Neo Feed は 16）ので、
 * AIDL から作らずに自分で書く。どれも返事を待たない（ホームを止めない。憲章 I）。
 */
object FeedProtocol {
    const val PACKAGE = "com.saulhdev.neofeed"
    /** 入手先（Play ストアには無いので、公式の配布ページ）。 */
    const val DOWNLOAD_URL = "https://github.com/NeoApplications/Neo-Feed/releases/latest"
    const val ACTION = "com.android.launcher3.WINDOW_OVERLAY"
    const val OVERLAY = "com.google.android.libraries.launcherclient.ILauncherOverlay"
    const val CALLBACK = "com.google.android.libraries.launcherclient.ILauncherOverlayCallback"

    const val START_SCROLL = 1
    const val SCROLL = 2
    const val END_SCROLL = 3
    const val CLOSE_GOOGLE = 6
    const val ATTACH = 14
    const val CLOSE = 16

    const val CALLBACK_PROGRESS = 1
    const val CALLBACK_STATUS = 2

    /** 状態の値のうち「左端の面が使える」の印。 */
    private const val STATUS_ATTACHED = 1

    /** 左端の面として出す（client_options）。 */
    private const val OPTION_MINUS_ONE = 1

    /** 相手は app://パッケージ:uid の組を、呼び出し元の uid と照らして確かめる。 */
    fun intent(packageName: String, uid: Int): Intent = Intent(ACTION)
        .setPackage(PACKAGE)
        .setData(Uri.parse("app://$packageName:$uid?v=7&cv=9"))

    fun startScroll(remote: IBinder) = send(remote, START_SCROLL)
    fun scroll(remote: IBinder, progress: Float) = send(remote, SCROLL) { writeFloat(progress) }
    fun endScroll(remote: IBinder) = send(remote, END_SCROLL)

    /** ホームの窓に結び付ける。[args] は layout_params（窓の印）と configuration。 */
    fun attach(remote: IBinder, args: Bundle, callback: IBinder) = send(remote, ATTACH) {
        args.putInt("client_options", OPTION_MINUS_ONE)
        writeInt(1)
        args.writeToParcel(this, 0)
        writeStrongBinder(callback)
    }

    /**
     * 閉じる。今の Neo Feed は 16 で閉じ、6 は読み捨てる。Neo Feed が Google の番号に直したら 6 で閉じ、
     * 16 は「ホームが見えている」の知らせ（害は無い）になる。どちらでも閉じるよう両方を送る。
     */
    fun close(remote: IBinder, animate: Boolean) {
        val options = if (animate) 1 else 0
        send(remote, CLOSE) { writeInt(options) }
        send(remote, CLOSE_GOOGLE) { writeInt(options) }
    }

    private inline fun send(remote: IBinder, code: Int, write: Parcel.() -> Unit = {}): Boolean {
        val data = Parcel.obtain()
        return try {
            data.writeInterfaceToken(OVERLAY)
            data.write()
            remote.transact(code, data, null, IBinder.FLAG_ONEWAY)
        } catch (_: RemoteException) {
            // 相手が落ちた。切れた知らせ（onServiceDisconnected）の方で片付ける
            false
        } finally {
            data.recycle()
        }
    }

    /** 相手からの知らせ。バインダーのスレッドで呼ばれる。 */
    abstract class Callback : Binder() {
        init { attachInterface(null, CALLBACK) }

        /** 面が出ている割合（0 = 閉じている、1 = 開ききった）。 */
        abstract fun onProgress(progress: Float)
        abstract fun onAttached(attached: Boolean)

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean = when (code) {
            CALLBACK_PROGRESS -> {
                data.enforceInterface(CALLBACK)
                val value = data.readFloat()
                if (!value.isNaN()) onProgress(value.coerceIn(0f, 1f))
                true
            }
            CALLBACK_STATUS -> {
                data.enforceInterface(CALLBACK)
                onAttached(data.readInt() and STATUS_ATTACHED != 0)
                true
            }
            else -> super.onTransact(code, data, reply, flags)
        }
    }
}

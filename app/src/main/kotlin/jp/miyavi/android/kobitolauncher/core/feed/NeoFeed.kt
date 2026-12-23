package jp.miyavi.android.kobitolauncher.core.feed

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * ホームの 1 ページ目の左に出す Neo Feed（マスター指定 2026-12-23）。記事の取得も描画も Neo Feed が行い、ランチャーは通信しない。
 * 設定がオフの間はつながない（既定オフ）。画面の処理からだけ呼ぶ。
 *
 * つなぎは 2 本持つ。[keep] はオンの間ずっと（優先度は上げない）: 切ると相手は窓を片付けないままサービスを終えるので、
 * 記事を読んで戻るたびに窓が増えてしまう。[front] はホームが見えている間だけ、相手を前面と同じ速さで動かす。
 */
class NeoFeed(private val activity: Activity) : FeedSurface {
    /** 相手の用意ができていて、引き出せる。 */
    override var ready by mutableStateOf(false)
        private set

    private val progressState = mutableFloatStateOf(0f)
    /** 出ている割合（0〜1）。毎フレーム変わるので graphicsLayer などのラムダの中で読む。 */
    override val progress: Float get() = progressState.floatValue

    private val main = Handler(Looper.getMainLooper())
    private var enabled = false
    private var night: Boolean? = null
    /** 閉じたら窓を作り直す。 */
    private var stale = false
    private var started = false
    private var destroyed = false
    private var remote: IBinder? = null
    private var callback: FeedProtocol.Callback? = null
    private var keep: Link? = null
    private var front: Link? = null

    fun setEnabled(value: Boolean) {
        if (enabled == value) return
        enabled = value
        if (value) { if (started) connect() } else disconnect()
    }

    /** 面の明暗（後ろに透ける壁紙で読める方）。Neo Feed の「テーマ」が端末に従う設定のときだけ効く。 */
    fun setNight(value: Boolean) {
        if (night == value) return
        night = value
        attachWhenClosed()
    }

    fun onStart() {
        started = true
        if (enabled) connect()
        // Neo Feed の背景の濃さは、窓を作るときにしか読まれない。Neo Feed の画面へ行って戻ったら作り直す。
        // 面が開いている（記事から戻った）ときは、読んでいた所を失わないよう、閉じてから
        if (visited || progress > 0f) { visited = false; attachWhenClosed() }
    }

    fun onStop() {
        started = false
        front?.unbind()
        front = null
    }

    fun onDestroy() {
        destroyed = true
        disconnect()
    }

    private fun attachWhenClosed() {
        if (progress > 0f) stale = true else attach()
    }

    /** 窓ができた・画面の構成が変わった: 今の窓に結び付け直す（開いていれば相手が開いたまま作り直す）。 */
    fun attach() {
        val target = remote ?: return
        stale = false
        val window = activity.window
        if (window.peekDecorView()?.isAttachedToWindow != true) return
        val params = WindowManager.LayoutParams().apply {
            copyFrom(window.attributes)
            token = window.attributes.token
            // Neo Feed の背景を透かしたとき、後ろのホームと壁紙が見えるように
            format = PixelFormat.TRANSLUCENT
            // ホームの窓の後ろをぼかす・暗くする指定は、上に重なる窓に引き継がない
            flags = flags and (WindowManager.LayoutParams.FLAG_BLUR_BEHIND or WindowManager.LayoutParams.FLAG_DIM_BEHIND).inv()
        }
        val args = Bundle().apply {
            putParcelable("layout_params", params)
            putParcelable("configuration", Configuration(activity.resources.configuration).apply {
                night?.let { uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or if (it) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO }
            })
        }
        FeedProtocol.attach(target, args, Listener().also { callback = it })
    }

    override fun startScroll() { remote?.let(FeedProtocol::startScroll) }
    override fun scrollTo(progress: Float) { remote?.let { FeedProtocol.scroll(it, progress.coerceIn(0f, 1f)) } }
    // どちらへ止まるかは、相手が自分で速さを測って決める
    override fun endScroll(velocity: Float) { remote?.let(FeedProtocol::endScroll) }

    /** 開いていれば閉じる。開いていたかを返す。 */
    override fun close(animate: Boolean): Boolean {
        val target = remote ?: return false
        if (progress <= 0f) return false
        FeedProtocol.close(target, animate)
        return true
    }

    private fun connect() {
        if (keep == null) keep = Link(activity.applicationContext, KEEP_FLAGS, main = true).takeIf { it.bind() }
        if (keep != null && front == null) front = Link(activity, FRONT_FLAGS, main = false).takeIf { it.bind() }
    }

    private fun disconnect() {
        front?.unbind()
        front = null
        keep?.unbind()
        keep = null
        lost()
    }

    private fun lost() {
        remote = null
        callback = null
        ready = false
        progressState.floatValue = 0f
    }

    private inner class Listener : FeedProtocol.Callback() {
        @Volatile private var latest = 0f
        // 溜まった分は飛ばして、最新の位置だけを画面に当てる
        private val apply = Runnable {
            if (callback !== this) return@Runnable
            progressState.floatValue = latest
            if (latest <= 0f && stale) main.postDelayed({ if (callback === this && stale && progress <= 0f) attach() }, REATTACH_DELAY_MS)
        }

        override fun onProgress(progress: Float) {
            latest = progress
            main.removeCallbacks(apply)
            main.post(apply)
        }

        override fun onAttached(attached: Boolean) {
            main.post { if (callback === this) ready = attached }
        }
    }

    private inner class Link(private val context: Context, private val flags: Int, private val main: Boolean) : ServiceConnection {
        private var bound = false

        fun bind(): Boolean {
            val ok = runCatching { context.bindService(FeedProtocol.intent(context.packageName, Process.myUid()), this, flags) }.getOrDefault(false)
            bound = true
            // つながらなくても、登録は外す（入っていない・無効。次にホームが見えたときに試し直す）
            if (!ok) unbind()
            return ok
        }

        fun unbind() {
            if (!bound) return
            bound = false
            runCatching { context.unbindService(this) }
        }

        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (!main || !bound || destroyed) return
            remote = service
            attach()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            // 相手が落ちた（窓も一緒に消える）。つなぎは残っているので、OS が起こし直したらまた結び付ける
            if (main && bound) lost()
        }

        override fun onBindingDied(name: ComponentName) = drop(retry = true)

        // 相手がこちらを受け付けない: つなぎ直しても同じなので、次にホームが見えるまで待つ
        override fun onNullBinding(name: ComponentName) = drop(retry = false)

        /** Neo Feed が更新・削除された、または断られた。両方のつなぎを作り直す。 */
        private fun drop(retry: Boolean) {
            if (!bound) return
            disconnect()
            if (retry && enabled && started && !destroyed) connect()
        }
    }

    companion object {
        /** Neo Feed の画面を開いた（背景の濃さが変わったかもしれない）。設定の画面からも立てる。 */
        var visited = false

        /** 閉じた直後にまた引き出したときに、作り直しと重ならないように待つ。 */
        private const val REATTACH_DELAY_MS = 500L

        /** 記事を押したときに、相手がブラウザなどを開けるようにする（Android 14 から、つなぐ側が認めないと止められる）。 */
        private val ALLOW_STARTS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Context.BIND_ALLOW_ACTIVITY_STARTS else 0
        private val KEEP_FLAGS = Context.BIND_AUTO_CREATE or Context.BIND_WAIVE_PRIORITY or ALLOW_STARTS
        private val FRONT_FLAGS = Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT or ALLOW_STARTS
    }
}

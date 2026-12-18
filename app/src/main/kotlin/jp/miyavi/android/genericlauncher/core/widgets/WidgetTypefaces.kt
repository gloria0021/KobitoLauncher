package jp.miyavi.android.genericlauncher.core.widgets

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import androidx.core.provider.FontRequest
import androidx.core.provider.FontsContractCompat
import jp.miyavi.android.genericlauncher.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * ウィジェットに当てるフォント（View の Typeface）。ランチャーの文字と同じく、Google Play 開発者サービスの
 * フォントの提供元に名前を渡して取る（ランチャーは通信しない。憲章 IV 2.2.0）。取れた物はアプリの中で使い回す。
 */
object WidgetTypefaces {
    /** 内蔵のフォント（太字は元の太さに合わせて合成する）。 */
    private val BUILTIN = mapOf("LINE Seed JP" to R.font.line_seed_jp_regular)

    private val cache = HashMap<String, Typeface>()
    private val failed = HashSet<String>()

    fun peek(name: String): Typeface? = cache[name]

    /** 取れなければ null（端末のフォントのまま）。 */
    suspend fun get(context: Context, name: String): Typeface? {
        cache[name]?.let { return it }
        // 内蔵のフォント（LINE Seed JP）は APK から読む
        BUILTIN[name]?.let { res ->
            return runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, res) }.getOrNull()?.also { cache[name] = it }
        }
        if (name in failed) return null
        val request = FontRequest(
            "com.google.android.gms.fonts",
            "com.google.android.gms",
            "name=$name",
            R.array.com_google_android_gms_fonts_certs,
        )
        return suspendCancellableCoroutine { cont ->
            FontsContractCompat.requestFont(
                context.applicationContext,
                request,
                object : FontsContractCompat.FontRequestCallback() {
                    override fun onTypefaceRetrieved(typeface: Typeface) {
                        cache[name] = typeface
                        if (cont.isActive) cont.resume(typeface)
                    }

                    override fun onTypefaceRequestFailed(reason: Int) {
                        failed += name
                        if (cont.isActive) cont.resume(null)
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }
    }
}

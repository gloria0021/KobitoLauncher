package jp.miyavi.android.genericlauncher.core.designsystem

import android.content.Context
import androidx.core.provider.FontRequest
import androidx.core.provider.FontsContractCompat
import jp.miyavi.android.genericlauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** フォントを使えるか（一覧の各行に出す。マスター指定 2026-12-18: 失敗するフォントを一覧の時点で分かるように）。 */
enum class FontStatus {
    /** APK に入っている。 */
    Builtin,
    /** 取得元に問い合わせ中。 */
    Checking,
    /** 取得元から取れる（一度取った物は端末に残る）。 */
    Available,
    /** この端末の取得元には無い（Google Fonts にあっても、取得元の一覧に入っていない）。 */
    NotFound,
    /** 今は取れない（ネットにつながっていない・取得元が使えない）。あとで取れることがある。 */
    Unavailable,
}

/**
 * 取得元（Google Play 開発者サービス）にフォントを問い合わせて、使えるかを確かめる。見えている行だけ問い合わせ、結果はアプリの中で覚える。
 * 「取れる」が返った時点でフォントは端末に残るので、選んだときにすぐ描ける。
 */
object FontAvailability {
    private val known = ConcurrentHashMap<String, FontStatus>()

    fun peek(name: String): FontStatus? = if (name in BuiltinFonts) FontStatus.Builtin else known[name]

    suspend fun check(context: Context, name: String): FontStatus {
        peek(name)?.let { if (it != FontStatus.Unavailable) return it }
        val status = withContext(Dispatchers.IO) {
            runCatching {
                val request = FontRequest(
                    "com.google.android.gms.fonts",
                    "com.google.android.gms",
                    googleFontQuery(name),
                    R.array.com_google_android_gms_fonts_certs,
                )
                val result = FontsContractCompat.fetchFonts(context.applicationContext, null, request)
                when {
                    result.statusCode != FontsContractCompat.FontFamilyResult.STATUS_OK -> FontStatus.Unavailable
                    result.fonts.isEmpty() -> FontStatus.NotFound
                    else -> when (result.fonts.first().resultCode) {
                        FontsContractCompat.Columns.RESULT_CODE_OK -> FontStatus.Available
                        FontsContractCompat.Columns.RESULT_CODE_FONT_NOT_FOUND,
                        FontsContractCompat.Columns.RESULT_CODE_MALFORMED_QUERY -> FontStatus.NotFound
                        else -> FontStatus.Unavailable
                    }
                }
            }.getOrDefault(FontStatus.Unavailable)
        }
        known[name] = status
        return status
    }
}

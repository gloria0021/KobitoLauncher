package jp.miyavi.android.kobitolauncher.core.designsystem

import android.content.Context
import androidx.core.provider.FontRequest
import androidx.core.provider.FontsContractCompat
import jp.miyavi.android.kobitolauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** フォントを使えるか（一覧の各行に出す。マスター指定 2026-12-18: 失敗するフォントを一覧の時点で分かるように）。 */
enum class FontStatus {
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

    /**
     * 問い合わせは 1 つずつ。見えている行を一度に問い合わせると、数 MB ある日本語のフォントを 10 個同時に取りに行き、どれも取得元の
     * 答えの期限（10 秒）に間に合わず「今は取れない」になっていた（マスター指摘 2026-12-19。端末のログで確認）。
     */
    private val one = Mutex()

    fun peek(name: String): FontStatus? = known[name]

    suspend fun check(context: Context, name: String): FontStatus = one.withLock {
        peek(name)?.let { if (it != FontStatus.Unavailable) return@withLock it }
        // 期限切れでも取得元は裏で取り続けるので、取れなければもう 1 回だけ問い合わせる（2 回目は取れた物を返すことが多い）
        var status = fetch(context, name)
        if (status == FontStatus.Unavailable) status = fetch(context, name)
        known[name] = status
        status
    }

    private suspend fun fetch(context: Context, name: String): FontStatus =
        withContext(Dispatchers.IO) {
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
}

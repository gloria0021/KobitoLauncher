package jp.miyavi.android.genericlauncher.core.designsystem

import android.util.Log
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import jp.miyavi.android.genericlauncher.R
import kotlinx.coroutines.CoroutineExceptionHandler

// ランチャーの文字のフォント（マスター指定 2026-12-18。案 A）。Google Fonts の名前を Google Play 開発者サービスのフォントの
// 提供元に頼んで取る（ダウンロード可能なフォント）。ランチャー自身は通信しない（INTERNET 権限は使わない。憲章 IV）。
// 取れるまで・取れないときは端末のフォントで描く。一度取ったフォントは端末に残る。

/** Google Play 開発者サービスのフォントの提供元。 */
val GoogleFontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

/**
 * 選べるフォント（日本語が読めるものを先に。英字だけのフォントは、日本語の文字は端末のフォントで描かれる）。
 * [builtin] は APK に入れたフォント（取得に頼らず必ず使える）。
 */
data class FontChoice(val name: String, val japanese: Boolean, val builtin: Boolean = false)

/**
 * APK に入れたフォント（マスター指定 2026-12-18。LINE Seed JP は Google Fonts にあるが、端末の取得元から取れなかった）。
 * ライセンスは assets/licenses/line-seed-jp-OFL.md（SIL OFL 1.1）。
 */
val BuiltinFonts: Map<String, FontFamily> = mapOf(
    "LINE Seed JP" to FontFamily(
        androidx.compose.ui.text.font.Font(R.font.line_seed_jp_regular, FontWeight.Normal),
        androidx.compose.ui.text.font.Font(R.font.line_seed_jp_regular, FontWeight.Medium),
        androidx.compose.ui.text.font.Font(R.font.line_seed_jp_bold, FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(R.font.line_seed_jp_bold, FontWeight.Bold),
    ),
)

/** 名前のフォント。内蔵のフォントならそれ、ほかは Google Fonts から取る。 */
fun fontFamilyFor(name: String): FontFamily = BuiltinFonts[name] ?: googleFontFamily(name)

/** 取得のときの問い合わせ（Compose の Google Fonts と同じ書き方。状態の確かめにも使う）。 */
fun googleFontQuery(name: String): String = "name=$name&weight=400&italic=0&besteffort=true"

val FontCatalog: List<FontChoice> = listOf(
    // 日本語（Google Fonts の日本語のフォント全部。よく使う読みやすいものを先に、あとは名前の順。2026-12-18 時点）
    "Noto Sans JP", "M PLUS Rounded 1c", "Zen Maru Gothic", "Zen Kaku Gothic New", "BIZ UDPGothic",
    "IBM Plex Sans JP", "M PLUS 2", "Murecho", "Kiwi Maru", "Klee One", "Noto Serif JP", "Shippori Mincho",
    "Aoboshi One", "BIZ UDGothic", "BIZ UDMincho", "BIZ UDPMincho", "Cherry Bomb One", "Chokokutai", "Darumadrop One",
    "Dela Gothic One", "DotGothic16", "Hachi Maru Pop", "Hina Mincho", "Kaisei Decol", "Kaisei HarunoUmi",
    "Kaisei Opti", "Kaisei Tokumin", "Kapakana", "Kosugi", "Kosugi Maru", "M PLUS 1", "M PLUS 1 Code", "M PLUS 1p",
    "M PLUS U", "Mochiy Pop One", "Mochiy Pop P One", "Monomaniac One", "New Tegomin", "Palette Mosaic", "Potta One",
    "Rampart One", "Reggae One", "Rock 3D", "RocknRoll One", "Sawarabi Gothic", "Sawarabi Mincho", "Shippori Antique",
    "Shippori Antique B1", "Shippori Mincho B1", "Shizuru", "Slackside One", "Stick", "Train One", "Tsukimi Rounded",
    "WDXL Lubrifont JP N", "Yomogi", "Yuji Boku", "Yuji Hentaigana Akari", "Yuji Hentaigana Akebono", "Yuji Mai",
    "Yuji Syuku", "Yusei Magic", "Zen Antique", "Zen Antique Soft", "Zen Kaku Gothic Antique", "Zen Kurenaido",
    "Zen Old Mincho",
).map { FontChoice(it, japanese = true) }.let { listOf(FontChoice("LINE Seed JP", japanese = true, builtin = true)) + it } + listOf(
    // 英字だけ
    "Roboto", "Roboto Flex", "Inter", "Figtree", "Outfit", "Manrope", "Plus Jakarta Sans", "DM Sans", "Lexend", "Rubik",
    "Nunito", "Quicksand", "Poppins", "Montserrat", "Space Grotesk", "Work Sans", "Lato", "Open Sans", "Noto Sans",
).map { FontChoice(it, japanese = false) }

/** 名前のフォント。1 つの太さだけ頼み、太字は合成する（太さを持たないフォントで取得に失敗しないように）。 */
fun googleFontFamily(name: String): FontFamily =
    FontFamily(Font(googleFont = GoogleFont(name), fontProvider = GoogleFontProvider, weight = FontWeight.Normal))

/** フォントの取得の失敗はアプリを止めず、端末のフォントのままにする。 */
val FontLoadErrorHandler = CoroutineExceptionHandler { _, e -> Log.w("LauncherFonts", "font load failed: ${e.javaClass.simpleName}") }

/** M3 の文字の階層はそのまま、フォントだけ差し替える。 */
fun Typography.withFamily(family: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = family)
    return Typography(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

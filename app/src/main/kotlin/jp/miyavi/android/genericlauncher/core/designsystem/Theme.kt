package jp.miyavi.android.genericlauncher.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.createFontFamilyResolver
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.rememberDynamicColorScheme
import jp.miyavi.android.genericlauncher.core.model.ColorTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Material 3 Expressive（AGENTS.md 2.1）。色はテーマ（ダイナミック・標準・カスタム）から作る。ダイナミックは API 33 以上なので常に使える。
 * 動きは Expressive のスキーム（位置・大きさは少し弾み、色・不透明度は弾まない）。
 */
val LauncherMotionScheme: MotionScheme = MotionScheme.expressive()

/** 画面全体が動くもの（ページの止まり方・シートを離した後）。行き過ぎない標準のスキーム（AGENTS.md 2.8 の 5）。 */
val LargeMotionScheme: MotionScheme = MotionScheme.standard()

/** 「標準」の種の色。Monochrome なので色相・彩度は使われない（無彩色の配色。透過効果も色を持たない）。 */
private val StandardSeed = Color(0xFF808080)

/** カスタムの色の初期値。 */
val DefaultCustomSeed = Color(0xFF6750A4)

/** 淡い種の色でも補助の面（secondaryContainer）を背景と見分けられるよう、そこだけ上げるコントラスト。 */
private const val CUSTOM_SECONDARY_CONTRAST = 0.5

/**
 * ランチャーの色（SumahoClaw の Theme.kt と同じ作り）。ダイナミック＝壁紙の色、標準＝無彩色、カスタム＝選んだ色から作る。
 * 透過効果の色味（Glass.kt の glassTint）は primary から作るので、テーマに合わせて色が付く。
 */
@Composable
fun LauncherTheme(
    theme: ColorTheme = ColorTheme.Dynamic,
    customSeedArgb: Int? = null,
    /** Google Fonts の名前。null は端末のフォント（Fonts.kt）。 */
    fontFamily: String? = null,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val scheme = colorSchemeFor(theme, customSeedArgb, dark)
    val base = MaterialTheme.typography
    val typography = remember(fontFamily, base) { if (fontFamily == null) base else base.withFamily(googleFontFamily(fontFamily)) }
    // 通知ドットの色: ダイナミック・カスタムはテーマの色（primary）、標準は赤（error）（マスター指定 2026-12-18）
    val badge = when (theme) {
        ColorTheme.Standard -> BadgeColors(scheme.error, scheme.onError)
        ColorTheme.Dynamic, ColorTheme.Custom -> BadgeColors(scheme.primary, scheme.onPrimary)
    }
    // フォントの取得に失敗してもアプリを止めない（端末のフォントのまま）
    val context = LocalContext.current
    val resolver = remember(context) { createFontFamilyResolver(context, FontLoadErrorHandler) }
    CompositionLocalProvider(LocalFontFamilyResolver provides resolver, LocalBadgeColors provides badge) {
        MaterialTheme(
            colorScheme = scheme,
            motionScheme = LauncherMotionScheme,
            typography = typography,
            content = content,
        )
    }
}

/** 通知ドットの色（テーマごと）。 */
@Immutable
data class BadgeColors(val container: Color, val content: Color)

val LocalBadgeColors = staticCompositionLocalOf { BadgeColors(Color(0xFFB3261E), Color.White) }

@Composable
private fun colorSchemeFor(theme: ColorTheme, customSeedArgb: Int?, dark: Boolean): ColorScheme = when (theme) {
    ColorTheme.Dynamic -> {
        val context = LocalContext.current
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    ColorTheme.Standard -> {
        val mono = rememberDynamicColorScheme(seedColor = StandardSeed, isDark = dark, style = PaletteStyle.Monochrome)
        remember(mono, dark) { withStandardError(mono, dark) }
    }
    ColorTheme.Custom -> {
        val seed = customSeedArgb?.let(::Color) ?: DefaultCustomSeed
        val base = rememberDynamicColorScheme(seedColor = seed, isDark = dark, style = PaletteStyle.Fidelity)
        val contrasted = rememberDynamicColorScheme(seedColor = seed, isDark = dark, style = PaletteStyle.Fidelity, contrastLevel = CUSTOM_SECONDARY_CONTRAST)
        remember(base, contrasted) { base.copy(secondaryContainer = contrasted.secondaryContainer, onSecondaryContainer = contrasted.onSecondaryContainer) }
    }
}

/** 標準は無彩色だが、エラー（通知の件数など）だけは標準の赤を残す。 */
private fun withStandardError(mono: ColorScheme, dark: Boolean): ColorScheme {
    val standard = if (dark) darkColorScheme() else lightColorScheme()
    return mono.copy(error = standard.error, onError = standard.onError, errorContainer = standard.errorContainer, onErrorContainer = standard.onErrorContainer)
}

/**
 * 壁紙の上に直接載る名前の色（ホーム・背景なしのドック）。壁紙はテーマの面ではないので、Pixel のホームと同じ白に
 * 弱い影（LabelShadow）を付けて読ませる。テーマの定義なのでここでだけ色を書く。
 */
val OnWallpaper = Color(0xFFFFFFFF)

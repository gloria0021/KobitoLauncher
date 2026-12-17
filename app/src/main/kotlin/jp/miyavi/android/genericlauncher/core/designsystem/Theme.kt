package jp.miyavi.android.genericlauncher.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Material 3 Expressive（AGENTS.md 2.1）。色は壁紙から作る Dynamic Color だけ（API 33 以上なので常に使える）。
 * 動きは Expressive のスキーム（位置・大きさは少し弾み、色・不透明度は弾まない）。
 */
val LauncherMotionScheme: MotionScheme = MotionScheme.expressive()

/** 画面全体が動くもの（ページの止まり方・シートを離した後）。行き過ぎない標準のスキーム（AGENTS.md 2.8 の 5）。 */
val LargeMotionScheme: MotionScheme = MotionScheme.standard()

@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
        motionScheme = LauncherMotionScheme,
        content = content,
    )
}

/**
 * 壁紙の上に直接載る名前の色（ホーム・背景なしのドック）。壁紙はテーマの面ではないので、Pixel のホームと同じ白に
 * 弱い影（LabelShadow）を付けて読ませる。テーマの定義なのでここでだけ色を書く。
 */
val OnWallpaper = Color(0xFFFFFFFF)

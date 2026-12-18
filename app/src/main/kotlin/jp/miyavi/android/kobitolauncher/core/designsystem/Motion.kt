package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.ui.unit.dp
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * アプリ一覧を開ききったときのホームの奥行き（Pixel と同じく、少し縮んで奥へ下がり、ぼけながら薄くなる）。
 * どれも開く割合にそのまま比例させる（別の動きを持たない。AGENTS.md 2.8）。
 */
const val HOME_DEPTH_SCALE = 0.94f

/** ダークのときに壁紙へ重ねる scrim の不透明度（固定。マスター指定 2026-12-18）。 */
const val WALLPAPER_DIM_DARK = 0.3f

/** 壁紙を描けないとき（システムの壁紙のまま）の、ぼかしの代わりの暗さ。 */
const val HOME_DEPTH_SCRIM = 0.35f

/**
 * アプリを開くとき、ホームが奥へ下がる量（Pixel と同じ奥行き。開いたアプリは押したアイコン・ウィジェットから手前へ広がる）。
 * 戻ってきたときは、ここから元の大きさへ戻る。
 */
const val LAUNCH_DEPTH_SCALE = 0.92f
const val LAUNCH_DEPTH_FADE = 0.4f
/** 押したウィジェットが手前へ迫る大きさと、画面の真ん中へ寄る割合。 */
const val LAUNCH_WIDGET_SCALE = 1.12f
const val LAUNCH_WIDGET_PULL = 0.35f
/** 押してから、アプリが開かなかったとみなすまでの時間（ホームを元へ戻す）。 */
const val LAUNCH_SETTLE_MS = 700L
/**
 * アイコンが画面の中央へ飛び込む動き（案 A。LaunchFlight.kt）。行き先は画面いっぱい（[LAUNCH_FLIGHT_TARGET]。角は画面の角の丸み）、
 * 真ん中のアイコンは [LAUNCH_FLIGHT_ICON_GROW] 倍まで大きくなり、進み具合が [LAUNCH_FLIGHT_FADE_FROM] を越えたら消えて OS の窓に引き継ぐ。
 * 実機の録画（2026-12-18）では、OS の窓は押してから約 120ms で画面いっぱいのまま透けて重なり始め、約 250ms で覆いきった。
 * 前の値（画面の 86%、弾むばね）では、四角が画面の 45% のうちに窓に覆われ「中央から四角が出るだけ」に見えた。
 * そこで弾まない速いばね（標準のスキームの fastSpatialSpec）で、窓が覆いきる前に画面いっぱいへ届かせる。
 */
const val LAUNCH_FLIGHT_TARGET = 1f
const val LAUNCH_FLIGHT_ICON_GROW = 1.8f
const val LAUNCH_FLIGHT_FADE_FROM = 0.9f

/**
 * アイコンが飛び始めてから、アプリを開くまでの時間（マスター承認 2026-12-18。「待たせない」の例外、試し）。
 * 速いばねだと心地よさが無かった（マスター指摘）ので、アイコンは Expressive のゆったりしたばね（約 400ms）で広げ、
 * OS の窓（開いてから約 250ms で覆いきる）が、アイコンが広がりきる頃に重なるよう、この分だけ開くのを遅らせる。
 */
const val LAUNCH_FLIGHT_LEAD_MS = 150L

/** スワイプで開くとき、元のアイコンが上へ弾む高さと、弾みはじめてから開くまで（マスター指定 2026-12-18）。 */
val SWIPE_BOUNCE_HEIGHT = 14.dp
const val SWIPE_BOUNCE_LEAD_MS = 120L

/** ゆったり広げるばね（M3 Expressive の空間の既定より少し柔らかく、弾みは少し）。 */
const val LAUNCH_FLIGHT_DAMPING = 0.82f
const val LAUNCH_FLIGHT_STIFFNESS = 260f

/** ウィジェットを押してから、この時間のうちにホームが隠れたら「ウィジェットからアプリを開いた」とみなす。 */
const val WIDGET_LAUNCH_WINDOW_MS = 600L

/** アイコンを持ち上げたときの大きさ（AGENTS.md 2.8）。 */
const val DRAG_LIFT_SCALE = 1.1f

/** フォルダの台になったアイコンの大きさ。 */
const val FOLDER_TARGET_SCALE = 1.15f

/** 押したときに少し縮む大きさ。 */
const val PRESS_SCALE = 0.94f

/** アプリ一覧を離したとき、この割合より開いていれば開く（速さが小さいとき）。 */
const val SHEET_OPEN_THRESHOLD = 0.5f

/** この速さ（px/秒、dp 換算前）より速く払えば、位置によらず払った向きへ。 */
const val FLING_VELOCITY_DP = 600f

/** 重ねてからフォルダの台になるまでの時間。触感の場面（AGENTS.md 2.11）。 */
const val FOLDER_HOVER_MS = 350L

/** ドラッグ中に端で止めてから隣のページへ送るまでの時間。 */
const val PAGE_FLIP_DELAY_MS = 600L

/** 下へのスワイプで通知を開くまでの距離（dp）。 */
const val SWIPE_DOWN_DP = 48f

/** 端末の「アニメーションを削除」（再生時間スケール 0）か。移動の動きを省く（FR-047）。 */
fun Context.animationsRemoved(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

@Composable
fun rememberAnimationsRemoved(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.animationsRemoved() }
}

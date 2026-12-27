package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/**
 * アプリ一覧を開ききったときのホームの奥行き（Pixel と同じく、少し縮んで奥へ下がり、ぼけながら薄くなる）。
 * どれも開く割合にそのまま比例させる（別の動きを持たない。AGENTS.md 2.8）。
 */
const val HOME_DEPTH_SCALE = 0.94f

/** ダークのときに壁紙へ重ねる scrim の不透明度（固定。マスター指定 2026-12-18）。 */
const val WALLPAPER_DIM_DARK = 0.3f

/** ライトのとき、アプリ一覧を開くほど後ろの壁紙を暗くする濃さ（白い壁紙で名前が読めなかった。10・15・20・30% を見比べて決めた。マスター選択 2026-12-26）。 */
const val DRAWER_DIM_LIGHT = 0.15f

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
/** ウィジェットを重ねてスタックの台になったとき、台が沈む大きさ。 */
const val STACK_TARGET_SCALE = 0.94f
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

/** 開閉する面を、指を使わずに置いたとき、この割合より開いていれば「開いている」とみなす。 */
const val SHEET_OPEN_THRESHOLD = 0.5f

/** アプリ一覧・フィード・カレンダー・ホームのページは、つかんだ所からこの割合だけ動かして離せば、開く・閉じる・送る（半分・2 割・12% と軽くしてきた。マスター指定 2026-12-27）。 */
const val PANE_PULL = 0.06f

/** この速さ（dp/秒）より速く払えば、アプリ一覧と、ドックからのページ送りは、動かした量によらず払った向きへ。 */
const val PANE_FLING_VELOCITY_DP = 200f

/**
 * 開くか戻るかの境（これ以上開いていれば開く）。[start] はつかんだときの開き具合、[opened] はそのとき開いていた・開く途中だったか。
 * 動いている途中でつかんで、そのまま離したら元の行き先へ続く。端の近くでつかんだら、近い側へ。
 */
fun paneBorder(start: Float, opened: Boolean): Float =
    if (opened) (start - PANE_PULL).coerceIn(PANE_PULL, 1f - PANE_PULL) else (start + PANE_PULL).coerceIn(PANE_PULL, 1f - PANE_PULL)

/** ホームを出してから、アプリ一覧を画面の下に先に組んでおくまでの間（最初の表示・動きと重ねない）。 */
const val DRAWER_PREPARE_DELAY_MS = 800L

/** この速さ（px/秒、dp 換算前）より速く払えば、位置によらず払った向きへ。 */
const val FLING_VELOCITY_DP = 600f

/** 重ねてからフォルダの台になるまでの時間。触感の場面（AGENTS.md 2.11）。 */
const val FOLDER_HOVER_MS = 350L

/**
 * フォルダの列（SlideRow.kt。specs/004-smart-folder）: なぞらずに離したときに開いたままにしておく時間と、後ろのホームが奥へ引いて薄くなる量。
 * 戻ってきたフォルダは [FOLDER_SLIDE_LAND] の勢いで弾む。
 */
const val FOLDER_SLIDE_STAY_MS = 2600L
/** 小のフォルダに指を置いてから、中のアプリが広がるまで。端末の長押し（0.4〜0.5 秒）では待たされた。0.15・0.2・0.25 秒を実機で比べて決めた（マスター指定 2026-12-25）。 */
const val FOLDER_PAD_WAIT_MS = 150L
const val FOLDER_SLIDE_HOME_FADE = 0.6f
const val FOLDER_SLIDE_HOME_SCALE = 0.95f
const val FOLDER_SLIDE_LAND = 3f

/** ドラッグ中に端で止めてから隣のページへ送るまでの時間。 */
const val PAGE_FLIP_DELAY_MS = 600L

/** フィード: 奥へ沈むカードが縮む量・暗くなる量と、上へ残る量（specs/002-original-feed FR-037）。 */
const val FEED_SINK_SHRINK = 0.12f
const val FEED_SINK_DIM = 0.42f
val FEED_SINK_RISE = 18.dp
/** 沈みきるまでの長さの下限（背の低い行でも、同じ深さに見えるように）。 */
val FEED_SINK_MIN = 120.dp
/**
 * フィードとホームが段ごとに入れ替わる波（案 H。マスター選択 2026-12-24。FeedWave.kt）。
 * 指の高さから [FEED_WAVE_NEAR] までは指にぴったり付き、そこから [FEED_WAVE_REACH] まで離れるほど遅れて（最大で面の幅の [FEED_WAVE_DELAY]）、
 * ばねで追いかける。遅れを大きく・ばねを柔らかくしすぎると、離した後に遠い段だけが長く残って重く見える（全部が止まるまで約 0.54 秒かかっていたのを
 * 約 0.24 秒に。マスター指摘 2026-12-27）。距離は画面の高さに対する割合。[FEED_WAVE_LENS] は、つかみ直した高さへ寄る速さ。
 */
const val FEED_WAVE_NEAR = 0.14f
const val FEED_WAVE_REACH = 0.6f
const val FEED_WAVE_DELAY = 0.1f
const val FEED_WAVE_STIFF_NEAR = 1800f
const val FEED_WAVE_STIFF_FAR = 800f
const val FEED_WAVE_DAMPING = 0.85f
const val FEED_WAVE_LENS = 14f
/** 決まる所を越えたときに、花びらと縁が弾むばねと、はじく強さ（1 秒あたり）。 */
const val FEED_WOBBLE_STIFFNESS = 420f
const val FEED_WOBBLE_DAMPING = 0.32f
const val FEED_WOBBLE_KICK = 6f
/**
 * 訳の演出（TranslatingText.kt）。訳が一文字ずつ出る速さ（1 秒あたりの文字。長い文でも [FEED_TYPING_LONGEST] 秒で出きるように速める）と、
 * 帯の上を光が流れる速さ（1 秒あたりの回数）。文字を打つ・光が流れるのは一定の速さで見せるもので、ばねの「動き」ではない。
 */
const val FEED_TYPING_PER_SECOND = 30f
const val FEED_TYPING_LONGEST = 1.8f
const val FEED_SHIMMER_PER_SECOND = 0.87f
/** 引いて更新が決まる量・触感の 1 段・これ以上は引けない量。 */
val FEED_PULL_THRESHOLD = 84.dp
val FEED_PULL_STEP = 28.dp
val FEED_PULL_MAX = 300.dp
/** 記事を閉じる・サイトを開くのが決まる量。 */
val FEED_READER_CLOSE = 120.dp
val FEED_READER_LIFT = 84.dp

/** 下へのスワイプで通知を開くまでの距離（dp）。 */
const val SWIPE_DOWN_DP = 48f

/** 端末の「アニメーションを削除」（再生時間スケール 0）か。移動の動きを省く（FR-047）。 */
val LocalAnimationsRemoved = compositionLocalOf { false }

@Composable
fun rememberAnimationsRemoved(): Boolean = LocalAnimationsRemoved.current

/**
 * 読んだ記事を隠す・戻す動き（FeedFold.kt。強めのばねも実機で試し、普通の弾みで少しゆっくりにした。マスター指定 2026-12-25）。カードは [FEED_FOLD_KICK]（倍/秒）で一瞬ふくらんでから縮み、
 * 隙間は軽く弾むばねで詰まる。続けて消えるものは [FEED_FOLD_STAGGER_MS] ずつ遅らせる。
 */
const val FEED_FOLD_KICK = 2.6f
const val FEED_FOLD_CARD_STIFFNESS = 335f
const val FEED_FOLD_CARD_DAMPING = 0.9f
const val FEED_FOLD_STIFFNESS = 245f
const val FEED_FOLD_GAP_DAMPING = 0.62f
const val FEED_FOLD_OPEN_DAMPING = 0.72f
const val FEED_FOLD_STAGGER_MS = 55L

/**
 * 未読が無くなったときの積み上げ（FeedDone.kt。マスター選択 2026-12-26）。下の 3 枚は少しずつ遅れて落ち、最後の 1 枚は読んだ記事が縮んだ所から落ちる。
 * てっぺんに星が乗って、[FEED_DONE_SWAY]（度/秒）でゆれ始める。
 */
const val FEED_DONE_STAGGER_MS = 70L
const val FEED_DONE_LAST_MS = 260L
const val FEED_DONE_STAR_MS = 620L
const val FEED_DONE_WORDS_MS = 760L
const val FEED_DONE_STIFFNESS = 180f
const val FEED_DONE_DAMPING = 0.68f
const val FEED_DONE_SWAY = 130f

/** 広い画面を開ききったとき、折り目から走る弾みの大きさ（dp）と、広がる速さ（ばねの硬さ。行き過ぎない）。 */
const val CREASE_WAVE_DP = 9f
const val CREASE_WAVE_STIFFNESS = 28f

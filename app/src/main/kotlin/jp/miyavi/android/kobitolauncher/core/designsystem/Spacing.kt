package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 4dp の格子（AGENTS.md 2.4）。数値の正はこのファイル。 */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object Dimens {
    /** アイコンの基準の大きさ（設定の 70〜130% を掛ける）。 */
    val iconBase = 56.dp
    val iconLabelGap = 4.dp
    val screenHorizontal = 16.dp
    /** ドックの上下の余白。 */
    val dockVerticalPadding = 12.dp
    val searchPillHeight = 56.dp
    val searchPillToDock = 12.dp
    val minTouchTarget = 48.dp
    val actionIcon = 18.dp
    val smallIcon = 16.dp
    val checkIcon = 12.dp
    val cornerBadge = 28.dp
    val chevronRadius = 20.dp
    val drawerCellPadding = 28.dp
    /** アプリ一覧のピン留めの段と、その下の 50 音順の間（改行して少し空ける）。 */
    val drawerPinnedGap = 8.dp
    /** ピン留めの棚の角丸（M3 の extraLarge と同じ）と、最後の段の段差の角丸（large と同じ）。 */
    val pinTrayCorner = 28.dp
    val pinTrayStepCorner = 16.dp
    /** 棚をセルの端から内へ寄せる量（横・縦）。 */
    val pinTrayInsetX = 2.dp
    val pinTrayInsetY = 4.dp
    /** 棚の左上の角に載せるピンの印（クッキーの大きさと、中のピン）。 */
    val pinTrayBadge = 28.dp
    val pinTrayBadgeGlyph = 16.dp
    /** 印を棚の角から内へずらす量（角の真ん中では画面の端に寄りすぎた。マスター指摘 2026-12-27）。 */
    val pinTrayBadgeInset = 6.dp
    /** 件数の文字はアイコンの大きさで変えない（AGENTS.md 2.9）。 */
    /** アプリ一覧の持ち手の上の余白。 */
    val sheetHandleArea = 24.dp
    val pageIndicatorDot = 6.dp
    val fastScrollerWidth = 24.dp
    /** スクロールバーのつまみ（ふだん／つかんだとき）の太さと長さ、頭文字のクッキーの大きさ（案 A）。 */
    val fastScrollerThumb = 4.dp
    val fastScrollerThumbGrabbed = 10.dp
    val fastScrollerThumbLength = 40.dp
    val fastScrollerThumbLengthGrabbed = 52.dp
    val fastScrollerBubble = 56.dp
    val folderTileGap = 2.dp
    /** フィード: 一覧の左右の余白・上に残る見出しの高さ・サムネイル・印の大きさ。 */
    val feedSide = 12.dp
    val feedBar = 56.dp
    val feedThumbWidth = 122.dp
    val feedThumbHeight = 86.dp
    val feedSiteMark = 20.dp
    val feedSavedBadge = 32.dp
    val feedLoader = 56.dp
    /** 未読が無くなったときの絵の高さ。 */
    val feedDone = 232.dp
    /** ウィジェットの大きさを変える取っ手。 */
    val resizeHandle = 20.dp
    /** 大きさを変える枠の縁の線。 */
    val resizeFrameStroke = 2.dp
    /** ドラッグ中に端で隣のページへ送る幅。 */
    val pageEdgeZone = 28.dp
}

/** 壁紙の上に直接載る名前の影（AGENTS.md 2.3）。色は scrim、ここでは強さと形だけ。 */
object LabelShadow {
    const val ALPHA = 0.55f
    val offset = Offset(0f, 1.5f)
    const val BLUR = 6f
}

/** 件数の文字の大きさ（固定。AGENTS.md 2.9）。 */
val BadgeTextSize = 12.sp

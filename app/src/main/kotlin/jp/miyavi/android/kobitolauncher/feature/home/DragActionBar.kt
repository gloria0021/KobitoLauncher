package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import android.content.pm.ApplicationInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.menuSpec

/** 端末に初めから入っていて、更新もしていないアプリは消せない。 */
fun AppEntry.isUninstallable(): Boolean {
    val flags = info.applicationInfo.flags
    return flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
}

/** 同じ利用者のアプリで、ランチャー自身でなければ、バブルと画面分割で開ける（どちらも、ほかの利用者のアプリは名指しで開けない）。 */
internal fun AppEntry.opensInWindow(ownPackage: String): Boolean = user == android.os.Process.myUserHandle() && component.packageName != ownPackage

/** ツールバーのボタンの高さ（押せる所 48dp 以上）。 */
private val BUTTON_HEIGHT = 52.dp
/** ボタンの外側の角（ピルの半分）と、つながった内側の角。 */
private val OUTER_CORNER = 26.dp
private val INNER_CORNER = 8.dp
/** ツールバーの面の内側の余白と、ボタンどうしの間（M3 Expressive のつながったボタンの間）。 */
private val TOOLBAR_PADDING = 5.dp
private val BUTTON_GAP = 3.dp
/** ツールバーの上端（ステータスバーを隠した所）。 */
private val TOOLBAR_TOP = 6.dp
/** 指が乗ったとみなす範囲を、ボタンの下へ広げる量（ボタンより下を持っていても狙える）。 */
private val HIT_SLOP_BELOW = 28.dp

/**
 * 持ち上げたときの置き場（案 B「浮かぶツールバー」。マスター選択 2026-12-18）。M3 Expressive のつながったボタンの群れが上から弾んで降り、
 * ふだんは印だけ。指が乗ったボタンだけが横へ伸びて名前を出し、丸い形と強い色に変わる（形と色で置ける位置を示す。AGENTS.md 2.2）。
 * 色の役割: ピン留めは secondary、非表示は primary、アンインストールと「ホームから外す」は error（危ない操作）。
 * アプリ一覧から: ピン留め（済みなら外す。2026-12-22）・隠す（検索から持ち出した非表示のアプリなら表示に戻す。2026-12-22）・アンインストール（アプリ設定は長押しのメニューにある。2027-01-02）、群れの右に独立したキャンセル。ホーム・ドック・フォルダから: 「ホームから外す」の × だけ（ロック中は出さない）。
 * 指の位置は DragController が見て、ここは見た目と位置の報告だけ。
 */
@Composable
fun DragActionBar(drag: DragController, entry: AppEntry?, removable: Boolean, pinned: Boolean, hidden: Boolean, modifier: Modifier = Modifier) {
    // 持ち上げたときの状態で出し続ける（落として変わった瞬間に、名前が逆の操作へ変わって見えないように）
    val wasPinned = remember(entry?.component, drag.isActive) { pinned }
    val wasHidden = remember(entry?.component, drag.isActive) { hidden }
    val origin = drag.origin
    val fromDrawer = origin == DragOrigin.Drawer && entry != null
    val fromHome = removable && (origin is DragOrigin.Page || origin is DragOrigin.Dock || origin is DragOrigin.Folder)
    val show = drag.isActive && !drag.pending && !drag.warping && (fromDrawer || fromHome)
    val showing by rememberUpdatedState(show)
    val uninstallable = remember(entry) { entry?.isUninstallable() == true }
    val actions = remember(uninstallable, fromDrawer) {
        if (!fromDrawer) listOf(DragAction.Remove) else buildList {
            add(DragAction.Pin)
            add(DragAction.Hide)
            if (uninstallable) add(DragAction.Uninstall)
        }
    }
    // アプリ一覧から持ち出したときだけ、群れの右に独立したキャンセルのピル（何もせずにやめる。マスター指定 2026-12-20）
    val cancelable = fromDrawer
    LaunchedEffect(show) { if (!show) drag.geometry.actionTargets = emptyMap() }
    // 置き場を出している間はステータスバーを隠し、その場所を使う（時計やアイコンと重ならない。マスター指摘 2026-12-18）
    val view = LocalView.current
    DisposableEffect(show) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (show) controller?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { if (show) controller?.show(WindowInsetsCompat.Type.statusBars()) }
    }
    val motion = MaterialTheme.motionScheme
    val density = LocalDensity.current
    AnimatedVisibility(
        visible = show,
        modifier = modifier.fillMaxWidth(),
        // 上から弾んで降りる（Expressive の空間のばね）。消えるときは速く上へ
        enter = slideInVertically(motion.defaultSpatialSpec()) { -it * 2 } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.fastSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec()),
        label = "dragActionBar",
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = TOOLBAR_TOP),
            horizontalArrangement = Arrangement.spacedBy(CANCEL_GAP, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Top,
        ) {
            val barSpec = menuSpec()
            val band = rememberGlassBand()
            Row(
                Modifier
                    .glassPanel(barSpec, RoundedCornerShape(OUTER_CORNER + TOOLBAR_PADDING), band)
                    .padding(TOOLBAR_PADDING)
                    .animateContentSize(motion.defaultSpatialSpec()),
                horizontalArrangement = Arrangement.spacedBy(BUTTON_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 印の明暗は、面の後ろに実際に見える色で決める（マスター指摘 2026-12-19）
                GlassInk(barSpec, band) {
                actions.forEachIndexed { index, action ->
                    ToolbarSlot(
                        action = action,
                        pinned = wasPinned,
                        hidden = wasHidden,
                        active = drag.target == DropTarget.Action(action),
                        first = index == 0,
                        last = index == actions.lastIndex,
                        solo = actions.size == 1,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            if (!showing) return@onGloballyPositioned
                            // 指の当たりは、ボタンの間の半分ずつと、下へ少し広げる（隣と隙間なく、狙いやすく）
                            val b = coords.boundsInRoot()
                            // 端の外側は面の余白まで（キャンセルのピルとの間には広げない）
                            val half = with(density) { (BUTTON_GAP / 2).toPx() + TOOLBAR_PADDING.toPx() * if (index == 0 || index == actions.lastIndex) 1 else 0 }
                            val hit = Rect(b.left - half, 0f, b.right + half, b.bottom + with(density) { HIT_SLOP_BELOW.toPx() })
                            drag.geometry.actionTargets = drag.geometry.actionTargets + (action to hit)
                        },
                    )
                }
                }
            }
            if (cancelable) {
                val cancelBand = rememberGlassBand()
                Box(
                    Modifier
                        .glassPanel(barSpec, RoundedCornerShape(OUTER_CORNER + TOOLBAR_PADDING), cancelBand)
                        .padding(TOOLBAR_PADDING)
                        .animateContentSize(motion.defaultSpatialSpec()),
                ) {
                    GlassInk(barSpec, cancelBand) {
                        ToolbarSlot(
                            action = DragAction.Cancel,
                            pinned = false,
                            hidden = false,
                            active = drag.target == DropTarget.Action(DragAction.Cancel),
                            first = true,
                            last = true,
                            solo = false,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                if (!showing) return@onGloballyPositioned
                                val b = coords.boundsInRoot()
                                val half = with(density) { TOOLBAR_PADDING.toPx() }
                                val hit = Rect(b.left - half, 0f, b.right + half, b.bottom + with(density) { HIT_SLOP_BELOW.toPx() })
                                drag.geometry.actionTargets = drag.geometry.actionTargets + (DragAction.Cancel to hit)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** ツールバーの 1 つ。ふだんは印だけ、乗ったら横へ伸びて名前と丸い形・強い色。 */
@Composable
private fun ToolbarSlot(action: DragAction, pinned: Boolean, hidden: Boolean, active: Boolean, first: Boolean, last: Boolean, solo: Boolean, modifier: Modifier) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val (icon, label) = when (action) {
        DragAction.Pin -> if (pinned) R.drawable.ic_huge_pin_off to R.string.menu_unpin else R.drawable.ic_huge_pin to R.string.menu_pin
        DragAction.Hide -> if (hidden) R.drawable.ic_huge_view to R.string.unhide else R.drawable.ic_huge_view_off to R.string.menu_hide
        DragAction.Uninstall -> R.drawable.ic_huge_delete to R.string.menu_uninstall
        DragAction.Remove -> R.drawable.ic_huge_close to R.string.menu_remove
        DragAction.Cancel -> R.drawable.ic_huge_close to R.string.cancel
    }
    val (hot, onHot) = when (action) {
        DragAction.Pin -> colors.secondary to colors.onSecondary
        DragAction.Hide -> colors.primary to colors.onPrimary
        DragAction.Uninstall, DragAction.Remove -> colors.error to colors.onError
        // キャンセルは何も起きないので、役割の色ではなく中立の強い色
        DragAction.Cancel -> colors.inverseSurface to colors.inverseOnSurface
    }
    // 1 つだけ（ホームから削除）のときは、何の置き場か初めから分かるよう、役割の色の淡い面に印と名前を出しておく。
    // 指が乗ると強い色に変わり、少し膨らんで × が回る（ただの文字に見えていた。マスター指摘 2026-12-19）
    val idle = if (solo) colors.errorContainer else colors.onSurface.copy(alpha = IDLE_ALPHA)
    val onIdle = if (solo) colors.onErrorContainer else colors.onSurface
    val container by animateColorAsState(if (active) hot else idle, motion.defaultEffectsSpec(), label = "toolbarSlotContainer")
    val content by animateColorAsState(if (active) onHot else onIdle, motion.defaultEffectsSpec(), label = "toolbarSlotContent")
    // 膨らみは拡大ではなく大きさで（拡大すると面の切り抜きから端がはみ出して切れた。マスター指摘 2026-12-20）
    val grow by animateDpAsState(if (solo && active) SOLO_ACTIVE_GROW else 0.dp, motion.fastSpatialSpec(), label = "toolbarSlotGrow")
    val spin by animateFloatAsState(if (solo && active) SOLO_ICON_TURN else 0f, motion.defaultSpatialSpec(), label = "toolbarSlotSpin")
    // つながった形: 両端の外側は丸く、内側は小さな角。乗ったボタンは全部丸くなる（形の変化で示す）
    val start by animateDpAsState(if (active || first) OUTER_CORNER else INNER_CORNER, motion.fastSpatialSpec(), label = "toolbarSlotStart")
    val end by animateDpAsState(if (active || last) OUTER_CORNER else INNER_CORNER, motion.fastSpatialSpec(), label = "toolbarSlotEnd")
    val pad by animateDpAsState(if (active) ACTIVE_PADDING else IDLE_PADDING, motion.fastSpatialSpec(), label = "toolbarSlotPadding")
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    Row(
        modifier
            .height(BUTTON_HEIGHT + grow.coerceAtLeast(0.dp))
            .widthIn(min = BUTTON_HEIGHT)
            .clip(shape)
            .background(container)
            .padding(horizontal = (pad + grow).coerceAtLeast(0.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), contentDescription = stringResource(label), tint = content, modifier = Modifier.size(ICON_SIZE).graphicsLayer { rotationZ = spin })
        AnimatedVisibility(
            visible = active || solo,
            enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            label = "toolbarSlotLabel",
        ) {
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                color = content,
                maxLines = 1,
                modifier = Modifier.padding(start = Spacing.s),
            )
        }
    }
}

/** ふだんのボタンの面の濃さ（onSurface を薄く重ねる）。 */
private const val IDLE_ALPHA = 0.08f
private val ICON_SIZE = 20.dp
/** 1 つだけの置き場に指が乗ったときの膨らみ（高さと左右の余白に足す）と、× の回る角度。 */
private val SOLO_ACTIVE_GROW = 4.dp
/** 群れとキャンセルのピルの間。 */
private val CANCEL_GAP = 8.dp
private const val SOLO_ICON_TURN = 90f
private val IDLE_PADDING: Dp = 16.dp
private val ACTIVE_PADDING: Dp = 20.dp

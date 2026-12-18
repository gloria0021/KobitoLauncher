@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package jp.miyavi.android.genericlauncher.feature.home

import android.content.pm.ApplicationInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import jp.miyavi.android.genericlauncher.R
import jp.miyavi.android.genericlauncher.core.apps.AppEntry
import jp.miyavi.android.genericlauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.genericlauncher.core.designsystem.Dimens
import jp.miyavi.android.genericlauncher.core.designsystem.Spacing
import jp.miyavi.android.genericlauncher.core.designsystem.commonSpec
import jp.miyavi.android.genericlauncher.core.designsystem.glassSurface
import jp.miyavi.android.genericlauncher.core.designsystem.menuSpec

/** 端末に初めから入っていて、更新もしていないアプリは消せない。 */
fun AppEntry.isUninstallable(): Boolean {
    val flags = info.applicationInfo.flags
    return flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
}

/** 置き場の高さの下限。ふだんはステータスバーの高さに収め、一番上の列にかぶせない。 */
private val SLOT_MIN_HEIGHT = 28.dp
/** × の置き場の幅の下限。 */
private val REMOVE_SLOT_MIN_WIDTH = 160.dp
/** 指が乗った置き場の大きさ。 */
private const val SLOT_ACTIVE_SCALE = 1.06f

/**
 * 持ち上げたときの置き場（ステータスバーの所。一番上の列にかぶせない。マスター指定 2026-12-18）。
 * アプリ一覧から: 一覧の長押しはドラッグだけでメニューを出さないので、隠す・アプリ情報・アンインストールはここへ落として行う。
 * ホーム・ドック・フォルダから: 「ホームから外す」の × だけ（長押しのメニューからは外した。マスター指定 2026-12-18）。
 * 置ける位置は強い色で示す（AGENTS.md 2.2）。指の位置は DragController が見て、ここは見た目と位置の報告だけ。
 */
@Composable
fun DragActionBar(drag: DragController, entry: AppEntry?, removable: Boolean, modifier: Modifier = Modifier) {
    val origin = drag.origin
    val fromDrawer = origin == DragOrigin.Drawer && entry != null
    // ホーム・ドック・フォルダから持ち上げたときは「ホームから外す」の × だけ（配置のロック中は出さない）
    val fromHome = removable && (origin is DragOrigin.Page || origin is DragOrigin.Dock || origin is DragOrigin.Folder)
    val show = drag.isActive && !drag.pending && (fromDrawer || fromHome)
    val showing by rememberUpdatedState(show)
    val uninstallable = remember(entry) { entry?.isUninstallable() == true }
    val actions = remember(uninstallable, fromDrawer) {
        if (!fromDrawer) listOf(DragAction.Remove) else buildList {
            add(DragAction.Hide)
            add(DragAction.AppInfo)
            if (uninstallable) add(DragAction.Uninstall)
        }
    }
    LaunchedEffect(show) { if (!show) drag.geometry.actionTargets = emptyMap() }
    // 置き場を出している間はステータスバーを隠し、その場所を置き場に使う（時計やアイコンと重ならず、一番上の列もふさがない。
    // マスター指摘 2026-12-18）。ホームの余白は隠しても変わらない値（statusBarsIgnoringVisibility）で取っている
    val view = LocalView.current
    DisposableEffect(show) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (show) controller?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { if (show) controller?.show(WindowInsetsCompat.Type.statusBars()) }
    }
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = show,
        modifier = modifier,
        enter = slideInVertically(motion.defaultSpatialSpec()) { -it } + fadeIn(motion.defaultEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec()),
        label = "dragActionBar",
    ) {
        val statusBar = with(LocalDensity.current) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }
        Row(
            Modifier
                .fillMaxWidth()
                .height(maxOf(statusBar, SLOT_MIN_HEIGHT))
                .padding(horizontal = Dimens.screenHorizontal, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
        ) {
            actions.forEach { action ->
                DropSlot(
                    action = action,
                    active = drag.target == DropTarget.Action(action),
                    // × だけのときは真ん中の小さなピル（指で狙いやすい幅は取る）
                    modifier = Modifier
                        .then(if (actions.size > 1) Modifier.weight(1f) else Modifier.widthIn(min = REMOVE_SLOT_MIN_WIDTH))
                        .onGloballyPositioned { coords ->
                            if (showing) drag.geometry.actionTargets = drag.geometry.actionTargets + (action to coords.boundsInRoot())
                        },
                )
            }
        }
    }
}

@Composable
private fun DropSlot(action: DragAction, active: Boolean, modifier: Modifier) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(percent = 50)
    val highlight by animateFloatAsState(if (active) 1f else 0f, if (active) motion.defaultEffectsSpec() else motion.fastEffectsSpec(), label = "dropSlotHighlight")
    val scale by animateFloatAsState(if (active) SLOT_ACTIVE_SCALE else 1f, motion.fastSpatialSpec(), label = "dropSlotScale")
    val content by animateColorAsState(if (active) colors.onPrimaryContainer else colors.onSurface, motion.defaultEffectsSpec(), label = "dropSlotContent")
    val (icon, label) = when (action) {
        DragAction.Hide -> R.drawable.ic_huge_view_off to R.string.menu_hide
        DragAction.AppInfo -> R.drawable.ic_huge_app_info to R.string.menu_app_info
        DragAction.Uninstall -> R.drawable.ic_huge_delete to R.string.menu_uninstall
        DragAction.Remove -> R.drawable.ic_huge_close to R.string.menu_remove
    }
    Box(
        modifier
            .fillMaxHeight()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .glassSurface(menuSpec(), shape),
        contentAlignment = Alignment.Center,
    ) {
        // 置ける位置の強い色（形は枠そのもの。色が無くても大きさで分かる）
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = highlight }.background(colors.primaryContainer, shape))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = Spacing.s)) {
            Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelMedium,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Spacing.xs),
            )
        }
    }
}

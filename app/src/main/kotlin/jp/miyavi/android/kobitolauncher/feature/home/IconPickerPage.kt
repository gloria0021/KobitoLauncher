package jp.miyavi.android.kobitolauncher.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.kobitolauncher.core.icons.IconPack
import jp.miyavi.android.kobitolauncher.core.icons.IconPackInfo
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.IconOverride
import jp.miyavi.android.kobitolauncher.feature.drawer.SearchField
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * アイコンを選ぶページ（アプリ設定のシートの中。マスター指定 2026-12-20）。上に「写真から選ぶ」と「元のアイコンに戻す」のピル、
 * パックが 2 つ以上あればパックの切り替え、検索欄、パックの絵の格子（このアプリに当たる絵を先頭に）。
 * 選んでもページは戻らない（見出しのアイコンが変わるのを見せる。スワイプの選択と同じ）。選んだ絵は丸い枠とチェックで示す。
 */
@Composable
fun IconPickerPage(
    entry: AppEntry,
    current: IconOverride?,
    globalPack: String?,
    spec: IconSpec,
    under: Color?,
    gridMaxHeight: Dp,
    onPick: (IconOverride?) -> Unit,
) {
    val context = LocalContext.current
    val app = context.launcherApp
    val scope = rememberCoroutineScope()
    val packs by produceState<List<IconPackInfo>?>(null) { value = withContext(Dispatchers.IO) { app.iconPacks.installed() } }
    var browsing by rememberSaveable { mutableStateOf(current?.pack ?: globalPack) }
    val browse = browsing?.takeIf { name -> packs?.any { it.packageName == name } == true } ?: packs?.firstOrNull()?.packageName
    val pack by produceState<IconPack?>(null, browse) { value = browse?.let { withContext(Dispatchers.IO) { app.iconPacks.load(it) } } }
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    var photoFailed by remember { mutableStateOf(false) }
    val toggle = withToggleHaptics { }
    val key = "${entry.component.packageName}/${entry.component.className}"
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val stamp = app.iconSource.saveImage(key, uri)
            photoFailed = stamp == null
            if (stamp != null) { toggle(true); onPick(IconOverride(image = stamp)) }
        }
    }
    val p = pack?.takeIf { it.info.packageName == browse }
    val names by androidx.compose.runtime.key(p, entry.component) {
        produceState(emptyList<String>(), query) {
            if (p != null) value = withContext(Dispatchers.Default) {
                p.searchDrawables(entry.component, query)
            }
        }
    }
    Column {
        // 写真から選ぶ・元に戻す（中身に合わせた幅で左寄せ）
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.l),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item(key = "photo") {
                PillButton(R.drawable.ic_huge_image, stringResource(R.string.app_settings_icon_photo), emphasized = true) {
                    photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            if (current != null) item(key = "reset") {
                PillButton(R.drawable.ic_huge_arrow_left, stringResource(R.string.app_settings_icon_reset), emphasized = false) {
                    toggle(false)
                    onPick(null)
                }
            }
        }
        if (photoFailed) Text(
            stringResource(R.string.app_settings_icon_photo_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        )
        val list = packs
        when {
            list == null -> Unit
            list.isEmpty() -> Text(
                stringResource(R.string.app_settings_icon_no_pack),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.l),
            )
            else -> {
                if (list.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Spacing.l),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        modifier = Modifier.padding(top = Spacing.m),
                    ) {
                        items(list, key = { it.packageName }) { info ->
                            PackChip(info.label, selected = info.packageName == browse) {
                                if (info.packageName != browse) {
                                    toggle(true)
                                    browsing = info.packageName
                                }
                            }
                        }
                    }
                }
                SearchField(
                    query = query,
                    onQuery = { query = it },
                    focus = focus,
                    onSubmit = {},
                    hint = stringResource(R.string.app_settings_icon_search),
                    modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
                    under = under,
                )
                if (p != null) {
                    val suggested = p.drawableNameFor(entry.component)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(GRID_CELL),
                        modifier = Modifier.heightIn(max = gridMaxHeight),
                        contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        items(names, key = { it }) { name ->
                            val selected = current?.pack == p.info.packageName && current.drawable == name
                            PackIconCell(
                                pack = p,
                                name = name,
                                spec = spec,
                                selected = selected,
                                suggested = name == suggested,
                            ) {
                                if (!selected) {
                                    toggle(true)
                                    onPick(IconOverride(pack = p.info.packageName, drawable = name))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 印と名前の横長のピル。[emphasized] はテーマの色の面。 */
@Composable
private fun PillButton(icon: Int, label: String, emphasized: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container = if (emphasized) colors.primaryContainer else colors.surfaceContainerHighest
    val content = if (emphasized) colors.onPrimaryContainer else colors.onSurface
    Row(
        Modifier
            .heightIn(min = Dimens.minTouchTarget)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(Dimens.actionIcon))
        Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
}

/** パックの切り替え。選んだものは丸くなって色が付き、チェック（色と形の両方）。 */
@Composable
private fun PackChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val corner by animateDpAsState(if (selected) Dimens.minTouchTarget / 2 else CHIP_CORNER, motion.fastSpatialSpec(), label = "packChipCorner")
    val container by animateColorAsState(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, motion.defaultEffectsSpec(), label = "packChipColor")
    Row(
        Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = Dimens.minTouchTarget)
            .clip(RoundedCornerShape(corner))
            .background(container)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (selected) Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(Dimens.smallIcon))
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.onSecondaryContainer else colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 格子の 1 つ。絵はアイコンと同じ形・同じ描き方（キャッシュに置き、動きの間には作らない）。 */
@Composable
private fun PackIconCell(pack: IconPack, name: String, spec: IconSpec, selected: Boolean, suggested: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val cache = context.launcherApp.icons
    val key = "packicon:${pack.info.packageName}@${pack.version}/$name"
    val image by produceState<ImageBitmap?>(cache.peek(key, spec), key, spec) {
        value = cache.get(key, spec) { pack.drawable(name) }
    }
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val ring by animateColorAsState(
        when {
            selected -> colors.primary
            suggested -> colors.outlineVariant
            else -> Color.Transparent
        },
        motion.defaultEffectsSpec(),
        label = "packIconRing",
    )
    val description = if (suggested) stringResource(R.string.app_settings_icon_suggested) else name.replace('_', ' ')
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(CELL_CORNER))
            .border(RING_WIDTH, ring, RoundedCornerShape(CELL_CORNER))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = description }
            .padding(Spacing.s),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        if (selected) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(CHECK_SIZE).background(colors.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(Dimens.checkIcon))
            }
        }
    }
}

private val CHIP_CORNER = 10.dp
private val GRID_CELL = 64.dp
private val CELL_CORNER = 20.dp
private val RING_WIDTH = 2.dp
private val CHECK_SIZE = 20.dp

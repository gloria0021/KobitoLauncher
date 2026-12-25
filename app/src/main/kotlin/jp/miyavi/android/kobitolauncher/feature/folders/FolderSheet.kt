package jp.miyavi.android.kobitolauncher.feature.folders

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.feature.home.FolderSizeButtons
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.PaddingValues
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.feature.home.LargeFolder
import jp.miyavi.android.kobitolauncher.feature.home.FolderCover
import androidx.compose.runtime.derivedStateOf
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.glassPanel
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberBoundsRef
import jp.miyavi.android.kobitolauncher.core.designsystem.trackBounds
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.ReportWindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.backdropBlur
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.GlassInk
import jp.miyavi.android.kobitolauncher.core.designsystem.glassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.onGlass
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberGlassBand
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import jp.miyavi.android.kobitolauncher.core.model.ShortcutItem
import jp.miyavi.android.kobitolauncher.feature.home.FOLDER_PAGE_SIZE
import jp.miyavi.android.kobitolauncher.feature.home.FolderGeometry
import jp.miyavi.android.kobitolauncher.feature.home.PageIndicator
import jp.miyavi.android.kobitolauncher.feature.home.HomeUiState
import jp.miyavi.android.kobitolauncher.feature.home.ItemTile
import jp.miyavi.android.kobitolauncher.feature.home.labelHeightFor
import jp.miyavi.android.kobitolauncher.feature.home.labelStyle
import jp.miyavi.android.kobitolauncher.feature.home.rememberAppIcon
import jp.miyavi.android.kobitolauncher.feature.home.rememberShortcutVisual
import kotlin.math.roundToInt

/**
 * ガラスのフォルダ（US9、research R18）。フォルダの位置から広がって開き、閉じるとその位置へ縮む。
 * 面の大きさと位置は layout の中で補間し（毎フレームの再構成をしない）、後ろは開く割合でぼかす。
 */
@Composable
fun FolderSheet(
    folder: FolderItem,
    origin: Rect,
    open: Boolean,
    state: HomeUiState,
    spec: IconSpec,
    hiddenLeafId: Long?,
    /** 並べ替えのドラッグで置こうとしている番号（見せる並びをその場で変える）。 */
    dropIndex: Int? = null,
    onClosed: () -> Unit,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onLaunch: (LeafItem, Rect) -> Unit,
    onLongPress: (LeafItem, Rect, Offset) -> Unit,
    onGeometry: (FolderGeometry?) -> Unit,
    /** フォルダ設定から始める（読み上げの操作）。 */
    startInSettings: Boolean = false,
    /** 大きさを変えられる（ドックのフォルダ・配置のロック中は出さない）。 */
    canResize: Boolean = false,
    /** 大きさを選んだ。変えられるなら true（フォルダを閉じてから、ホームの上で変わる）。 */
    onSize: (Boolean) -> Boolean = { false },
    /** 高さの無い所（卓上の形の、折り目の下）。横に広く並べて、段を減らす。 */
    low: Boolean = false,
) {
    val motion = MaterialTheme.motionScheme
    val removed = rememberAnimationsRemoved()
    val progress = remember(folder.id) { Animatable(0f) }
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    // フォルダ設定（編集ボタン。マスター指定 2026-12-24）。同じ面の高さが変わり、中のアイコンと入れ替わる
    var editing by remember(folder.id) { mutableStateOf(startInSettings) }
    val edit = remember(folder.id) { Animatable(if (startInSettings) 1f else 0f) }
    LaunchedEffect(editing) { (if (editing) 1f else 0f).let { if (removed) edit.snapTo(it) else edit.animateTo(it, LargeMotionScheme.defaultSpatialSpec()) } }
    BackHandler(enabled = open && editing) { onRename(name); editing = false }
    LaunchedEffect(open) {
        val target = if (open) 1f else 0f
        // どう閉じても（戻る・ホームボタン）、打った名前は残す
        if (!open && name != folder.name) onRename(name)
        // 開くのも閉じるのも、行き過ぎないゆっくりのばね（ヌルっと開いてぬるっと閉じる。大きい面は弾ませない。AGENTS.md 2.8 の 5。
        // 弾むばねでは元の大きさを越えて縮み、空のガラスが止まって見えた。マスター指摘 2026-12-19）
        if (removed) progress.snapTo(target) else progress.animateTo(target, LargeMotionScheme.slowSpatialSpec())
        if (!open) onClosed()
    }
    val shape = MaterialTheme.shapes.extraLarge as? RoundedCornerShape ?: RoundedCornerShape(28.dp)
    // 1 ページ 12 個。超えたら横へめくる（マスター指定 2026-12-18）。9 個までは 3 列、それより多ければ 4 列 × 3 行
    val cols = if (low) folder.contents.size.coerceIn(4, 6) else if (folder.contents.size > 9) 4 else 3
    // 並べ替えの途中は、持ち上げたアイコンを置こうとしている所へ移した並びで見せる（離すと同じ並びで確定する）
    val shown = remember(folder.contents, hiddenLeafId, dropIndex) {
        val from = folder.contents.indexOfFirst { it.id == hiddenLeafId }
        if (from < 0 || dropIndex == null) folder.contents
        else folder.contents.toMutableList().apply { add(dropIndex.coerceIn(0, lastIndex), removeAt(from)) }
    }
    val pages = shown.chunked(FOLDER_PAGE_SIZE).ifEmpty { listOf(emptyList()) }
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val style = labelStyle(state.settings.home, shadow = false)
    val labelH = labelHeightFor(style)
    val iconSize = 56.dp * (state.settings.home.iconScale / 100f).coerceAtMost(1.1f)
    val cellH = iconSize + labelH + 20.dp
    val density = LocalDensity.current

    // 後ろの壁紙は開く割合で OS がぼかす（ページの中身は backdropBlur）
    ReportWindowDepth { progress.value }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .backdropBlur()
                .pointerInput(Unit) { detectTapGestures { onRename(name); onDismiss() } },
        )
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val panelW = (maxWidth - 48.dp).coerceAtMost(if (low) 640.dp else 360.dp)
            // 高さは一番多いページ（最初のページ）に合わせ、ページを送っても変えない
            val rows = (pages.first().size + cols - 1) / cols
            val dots = if (pages.size > 1) FOLDER_DOTS_HEIGHT else 0.dp
            val panelH = (FOLDER_HEADER + Spacing.l + cellH * rows.coerceAtLeast(1) + dots + Spacing.l * 2).coerceAtMost(maxHeight - if (low) 32.dp else 96.dp)
            val settingsH = FOLDER_HEADER + Spacing.l * 2 + if (canResize) FOLDER_SETTINGS_FULL else FOLDER_SETTINGS_NAME
            val fullW = with(density) { panelW.toPx() }
            val gridPx = with(density) { panelH.toPx() }
            val settingsPx = with(density) { settingsH.toPx() }
            val screenW = with(density) { maxWidth.toPx() }
            val screenH = with(density) { maxHeight.toPx() }
            // 文字と点の明暗は、面の後ろに実際に見える色で決める（ライトで暗い壁紙の上で沈んだ。マスター指摘 2026-12-19）
            val panelSpec = commonSpec(CommonOpacity.folder)
            val band = rememberGlassBand()
            // 並べ替えのドラッグに格子を伝える。格子の場所はどのページも同じで、何番目からかは
            // 行き先のページでその場で読む（ページ送りの途中で離しても、送った先で置く）
            val gridRef = rememberBoundsRef()
            fun reportGrid() {
                val b = gridRef.value
                if (b.isEmpty) return
                onGeometry(
                    FolderGeometry(
                        folderId = folder.id,
                        grid = b,
                        cols = cols,
                        cell = Size(b.width / cols, with(density) { cellH.toPx() }),
                        count = folder.contents.size,
                        startOf = { pager.targetPage * FOLDER_PAGE_SIZE },
                        flip = { dir ->
                            val next = pager.targetPage + dir
                            (next in 0 until pager.pageCount).also { ok ->
                                if (ok) scope.launch { pager.animateScrollToPage(next) }
                            }
                        },
                    ),
                )
            }
            // 面の厚み（影）は開ききってから付ける。大きさが毎フレーム変わる間は影の絵を毎フレーム焼き直して重くなる
            val settled by remember { derivedStateOf { progress.value >= 0.999f } }
            // 影は開ききってから、ふわっと出す（急に出ると下側がちらついて見えた。マスター指摘 2026-12-21）
            val liftFade = remember(folder.id) { Animatable(0f) }
            val liftSpec = motion.defaultEffectsSpec<Float>()
            LaunchedEffect(settled) { if (settled) liftFade.animateTo(1f, liftSpec) else liftFade.snapTo(0f) }
            LaunchedEffect(settled, open, folder.contents.size, cols) { if (settled && open) reportGrid() }
            // フォルダの位置（origin）から、画面の中央の大きさ（full）へ。面・中身・表紙が同じ矩形を使う
            fun rectAt(p: Float): Rect {
                val fullH = lerp(gridPx, settingsPx, edit.value)
                val w = lerp(origin.width.coerceAtLeast(1f), fullW, p)
                val h = lerp(origin.height.coerceAtLeast(1f), fullH, p)
                val x = lerp(origin.left, (screenW - fullW) / 2f, p)
                val y = lerp(origin.top, (screenH - fullH) / 2f, p)
                return Rect(Offset(x, y), Size(w, h))
            }
            // 面: 中身を持たない 1 枚だけが大きさを変える
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .layout { measurable, constraints ->
                        val r = rectAt(progress.value)
                        val placeable = measurable.measure(Constraints.fixed(r.width.roundToInt(), r.height.roundToInt()))
                        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(r.left.roundToInt(), r.top.roundToInt()) }
                    }
                    // 開いた面は、表紙が広がるのに合わせて濃くなる（閉じる終わりは表紙だけが残り、元のフォルダとぴったり重なる）
                    .graphicsLayer { alpha = (progress.value / FOLDER_PANEL_FADE).coerceIn(0f, 1f) }
                    // 厚みは開ききってから描く。部品の並びは変えない（変えると透過効果が作り直され、開ききった瞬間に背景がちらついた）
                    .glassSurface(panelSpec, shape, depthWhen = { settled }, liftAlpha = { liftFade.value })
                    .glassBand(band),
            )
            // 中身: 開いたときの大きさで 1 回だけ並べ、描く所で面の幅に合わせて縮め、面の外を切り抜く。大きさを毎フレーム変えて
            // 並べ直していたので、開閉の間ずっと格子と文字を測り直していた（アプリ設定のシートと同じ直し方。レビュー 2026-12-22）
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .requiredSize(panelW, maxOf(panelH, settingsH))
                    .graphicsLayer {
                        val r = rectAt(progress.value)
                        val k = r.width / fullW
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = k
                        scaleY = k
                        translationX = r.left
                        translationY = r.top
                        alpha = (progress.value / FOLDER_PANEL_FADE).coerceIn(0f, 1f)
                    }
                    .drawWithContent {
                        val r = rectAt(progress.value)
                        clipRect(bottom = r.height / (r.width / fullW)) { this@drawWithContent.drawContent() }
                    }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                GlassInk(panelSpec, band) {
                    Column(Modifier.graphicsLayer { alpha = ((progress.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }.padding(Spacing.l)) {
                        Box(Modifier.fillMaxWidth().height(FOLDER_HEADER), contentAlignment = Alignment.Center) {
                            val settling by remember { derivedStateOf { edit.value > 0f } }
                            if (settling) Text(
                                stringResource(R.string.folder_settings), style = MaterialTheme.typography.titleMedium.onGlass(), color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.graphicsLayer { alpha = (edit.value * 2f - 1f).coerceIn(0f, 1f); translationY = (1f - edit.value) * FOLDER_SHIFT.toPx() },
                            )
                            if (!editing) BasicTextField(
                                value = name,
                                onValueChange = { name = it.take(FOLDER_NAME_MAX) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleMedium.onGlass().copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { onRename(name) }),
                                // 右の編集ボタンとぶつからない幅で、真ん中にそろえる
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.minTouchTarget)
                                    .graphicsLayer { alpha = (1f - edit.value * 2f).coerceIn(0f, 1f) },
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.Center) {
                                        if (name.isEmpty()) Text(stringResource(R.string.folder_unnamed), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium.onGlass())
                                        inner()
                                    }
                                },
                            )
                            FolderEditButton(editing, Modifier.align(Alignment.CenterEnd)) { if (editing) onRename(name); editing = !editing }
                        }
                        Box {
                        val grid by remember { derivedStateOf { edit.value < 0.99f } }
                        Column(Modifier.graphicsLayer { alpha = if (grid) (1f - edit.value * 1.8f).coerceIn(0f, 1f) else 0f; translationY = edit.value * FOLDER_SHIFT.toPx() }) {
                        HorizontalPager(
                            state = pager,
                            userScrollEnabled = !editing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cellH * rows.coerceAtLeast(1))
                                .onGloballyPositioned {
                                    gridRef.coordinates = it
                                    if (open && progress.value > 0.99f) reportGrid()
                                },
                            verticalAlignment = Alignment.Top,
                            key = { it },
                        ) { index ->
                            Column(Modifier.fillMaxSize()) {
                                pages[index].chunked(cols).forEach { row ->
                                    Row(Modifier.fillMaxWidth()) {
                                        row.forEach { leaf ->
                                            Box(Modifier.weight(1f).height(cellH), contentAlignment = Alignment.Center) {
                                                FolderTile(leaf, state, spec, iconSize, cellH, leaf.id == hiddenLeafId, onLaunch, onLongPress)
                                            }
                                        }
                                        repeat(cols - row.size) { Box(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        if (pages.size > 1) {
                            Box(Modifier.fillMaxWidth().height(FOLDER_DOTS_HEIGHT), contentAlignment = Alignment.Center) {
                                PageIndicator(pager)
                            }
                        }
                        }
                        val settingsShown by remember { derivedStateOf { edit.value > 0f } }
                        if (settingsShown || editing) FolderSettings(
                            name, { name = it.take(FOLDER_NAME_MAX) }, { onRename(name) }, folder.large, canResize,
                            onSize = { if (onSize(it)) { onRename(name); onDismiss(); true } else false },
                            // 入れ替わる間も、下の格子に指を渡さない
                            Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } }
                                .graphicsLayer { alpha = (edit.value * 1.8f - 0.8f).coerceIn(0f, 1f); translationY = (1f - edit.value) * FOLDER_SHIFT.toPx() },
                        )
                        }
                    }
                }
            }
            // フォルダの表紙（ホームにあったのと同じ絵）。開くときはこれが広がりながら薄れて開いた面に変わり、閉じるときは開いた面が
            // 縮みながらこれに戻る。1 つのフォルダが形を変えて見える（ホームの元のフォルダは開いている間は隠す。マスター指摘 2026-12-19）
            val coverW = with(density) { origin.width.coerceAtLeast(1f).toDp() }
            val coverH = with(density) { origin.height.coerceAtLeast(1f).toDp() }
            // 見えている間だけ置く（開ききった面の上で指を取らない。切り替わるときだけ組み直す）
            val showCover by remember { derivedStateOf { progress.value < FOLDER_COVER_FADE } }
            if (showCover) Box(
                Modifier
                    .align(Alignment.TopStart)
                    .requiredSize(coverW, coverH)
                    .graphicsLayer {
                        val p = progress.value
                        val r = rectAt(p)
                        val k = minOf(r.width / origin.width.coerceAtLeast(1f), r.height / origin.height.coerceAtLeast(1f))
                        scaleX = k
                        scaleY = k
                        translationX = r.center.x - size.width / 2f
                        translationY = r.center.y - size.height / 2f
                        alpha = (1f - p / FOLDER_COVER_FADE).coerceIn(0f, 1f)
                    },
            ) {
                    if (folder.large) {
                        LargeFolder(
                            folder = folder, state = state, spec = spec, inset = PaddingValues(0.dp),
                            iconLimit = Dimens.iconBase * (state.settings.home.iconScale / 100f), mergeTarget = false,
                            onLaunch = { _, _ -> }, onOpen = {}, onLongPress = { _, _ -> },
                        )
                    } else {
                        FolderCover(folder, state, spec, coverW)
                    }
            }
        }
    }
}

@Composable
private fun FolderTile(
    leaf: LeafItem,
    state: HomeUiState,
    spec: IconSpec,
    iconSize: androidx.compose.ui.unit.Dp,
    cellH: androidx.compose.ui.unit.Dp,
    hidden: Boolean,
    onLaunch: (LeafItem, Rect) -> Unit,
    onLongPress: (LeafItem, Rect, Offset) -> Unit,
) {
    val bounds = rememberBoundsRef()
    var pressed by remember { mutableStateOf(false) }
    val (image, label, badge, disabled) = jp.miyavi.android.kobitolauncher.feature.home.rememberLeafVisual(leaf, state, spec)
    ItemTile(
        image = image,
        label = label,
        iconSize = iconSize,
        style = labelStyle(state.settings.home, shadow = false).onGlass(),
        showLabel = true,
        labelColor = MaterialTheme.colorScheme.onSurface,
        shape = state.settings.iconShape,
        badge = badge,
        badgeStyle = state.settings.badgeStyle,
        dimmed = disabled,
        pressed = pressed,
        // 後ろの面がもう透過効果なので、台は色味だけ（スクロールでも描き直さない）
        plate = if (spec.glass) jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate.Frosted else jp.miyavi.android.kobitolauncher.core.designsystem.IconPlate.None,
        modifier = Modifier
            .size(width = iconSize + 32.dp, height = cellH)
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .trackBounds(bounds)
            .pointerInput(leaf.id) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { onLaunch(leaf, bounds.value) },
                    onLongPress = { p -> pressed = false; bounds.value.let { b -> onLongPress(leaf, b, b.topLeft + p) } },
                )
            },
    )
}

/** 編集ボタン。押すとテーマの強い色の角丸の四角と決定の印に変わり、もう一度押すと戻る（色だけでなく形でも分かる）。 */
@Composable
private fun FolderEditButton(editing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val turn by animateFloatAsState(if (editing) 1f else 0f, motion.fastSpatialSpec(), label = "folderEditTurn")
    val face by animateColorAsState(if (editing) colors.primary else colors.onSurface.copy(alpha = FOLDER_FIELD_ALPHA), motion.fastEffectsSpec(), label = "folderEditFace")
    val corner = lerp(Dimens.minTouchTarget.value / 2f, FOLDER_EDIT_CORNER.value, turn.coerceIn(0f, 1f)).dp
    Box(
        modifier.size(Dimens.minTouchTarget).clip(RoundedCornerShape(corner)).background(face)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 鉛筆と決定の印が、回りながら入れ替わる
        Icon(painterResource(R.drawable.ic_huge_edit), contentDescription = if (editing) null else stringResource(R.string.folder_edit), tint = LocalContentColor.current, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn * 90f; alpha = (1f - turn * 2f).coerceIn(0f, 1f) })
        Icon(painterResource(R.drawable.ic_huge_check), contentDescription = if (editing) stringResource(R.string.folder_rename_done) else null, tint = colors.onPrimary, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = (turn - 1f) * 90f; alpha = (turn * 2f - 1f).coerceIn(0f, 1f) })
    }
}

/** フォルダ設定の中身: 名前と、大きさ（小・大）。 */
@Composable
private fun FolderSettings(name: String, onName: (String) -> Unit, onDone: () -> Unit, large: Boolean, canResize: Boolean, onSize: (Boolean) -> Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalLauncherHaptics.current
    val small = MaterialTheme.typography.labelMedium.onGlass()
    // 選んだ方を見せてから閉じる
    var picked by remember(large) { mutableStateOf(large) }
    Column(modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
        Text(stringResource(R.string.folder_name_hint), style = small, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = Spacing.m, bottom = Spacing.xs))
        BasicTextField(
            value = name, onValueChange = onName, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.onGlass().copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone(); defaultKeyboardAction(ImeAction.Done) }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(Modifier.height(FOLDER_FIELD).background(colors.onSurface.copy(alpha = FOLDER_FIELD_ALPHA), CircleShape).padding(horizontal = Spacing.xl), contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Text(stringResource(R.string.folder_unnamed), style = MaterialTheme.typography.bodyLarge.onGlass(), color = colors.onSurfaceVariant)
                    inner()
                }
            },
        )
        if (canResize) {
            Text(stringResource(R.string.folder_size), style = small, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = Spacing.m, top = Spacing.l, bottom = Spacing.xs))
            FolderSizeButtons(picked) { to -> if (onSize(to)) { picked = to; haptics.toggle(to) } }
        }
    }
}

private val FOLDER_HEADER = 48.dp
private val FOLDER_FIELD = 52.dp
private const val FOLDER_FIELD_ALPHA = 0.08f
private val FOLDER_EDIT_CORNER = 14.dp
/** フォルダ設定の中身の高さ（名前だけ・大きさも）。 */
private val FOLDER_SETTINGS_NAME = 84.dp
private val FOLDER_SETTINGS_FULL = 172.dp
/** 中身が入れ替わるときに、上下へずれる量。 */
private val FOLDER_SHIFT = 16.dp
private const val FOLDER_NAME_MAX = 40

/** フォルダのページの点の行の高さ。 */
private val FOLDER_DOTS_HEIGHT = 20.dp

/** 開く割合がここまでの間に、表紙が薄れて開いた面が濃くなる（入れ替わる）。 */
private const val FOLDER_COVER_FADE = 0.45f
private const val FOLDER_PANEL_FADE = 0.35f

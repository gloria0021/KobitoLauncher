package jp.miyavi.android.kobitolauncher.feature.home

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.runtime.produceState
import jp.miyavi.android.kobitolauncher.core.designsystem.PRESS_SCALE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.CommonOpacity
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.LargeMotionScheme
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.ReportWindowDepth
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.backdropBlur
import jp.miyavi.android.kobitolauncher.core.designsystem.commonSpec
import jp.miyavi.android.kobitolauncher.core.designsystem.glassSurface
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberAnimationsRemoved
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.widgets.LauncherAppWidgetHostView
import jp.miyavi.android.kobitolauncher.feature.widgets.widgetShape
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * スタックを編集（案「その場で広げる」。マスター選択 2026-12-20）。スタックが元の場所から縦に並ぶカードの束に広がり、
 * カードを長押しして上下に動かすと並べ替え、左上の − で消す。外を押す・「戻る」で束に戻る。
 * カードは置いてあるウィジェットの描画の記録（後ろに隠していたものも）。ホームの中身は OS のぼかしの奥へ下がる。
 */
@Composable
fun StackEditor(
    stack: WidgetItem,
    /** 置いてあるスタックの場所（ルートの座標。カードはここから広がり、ここへ戻る）。 */
    from: Rect,
    onReorder: (List<Long>) -> Unit,
    onDelete: (WidgetItem) -> Unit,
    onUnstack: (WidgetItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val spatial = LargeMotionScheme.defaultSpatialSpec<Float>()
    val removed = rememberAnimationsRemoved()
    val haptics = LocalLauncherHaptics.current
    val progress = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf<Long?>(null) }
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (removed) progress.snapTo(1f) else progress.animateTo(1f, spatial) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            if (removed) progress.snapTo(0f) else progress.animateTo(0f, spatial)
            onDismiss()
        }
    }
    PredictiveBackHandler(enabled = !closing && leaving == null) { events ->
        try {
            events.collect { e -> progress.snapTo(1f - e.progress * BACK_PEEK) }
            close()
        } catch (e: CancellationException) {
            progress.animateTo(1f, spatial)
            throw e
        }
    }
    ReportWindowDepth { progress.value }

    val members = stack.members
    // 並べ替えの途中の並び（指を離したら保存する）
    val ids = members.map { it.id }
    val order = remember(ids.toSet()) { ids.toMutableStateList() }
    LaunchedEffect(ids) { leaving = null }
    var dragging by remember { mutableStateOf<Long?>(null) }

    var dragSlot by remember { mutableFloatStateOf(0f) }
    val up = stringResource(R.string.widget_move_up)
    val down = stringResource(R.string.widget_move_down)
    val lifts = remember { mutableMapOf<Long, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val gap = with(density) { Spacing.l.toPx() }
        val n = members.size
        val touch = with(density) { Dimens.minTouchTarget.toPx() }
        val scale = stackCardScale(screenW, screenH, from.width, from.height, gap, touch, n)
        val cardW = from.width * scale
        val cardH = from.height * scale
        val scroll = rememberScrollState()
        val margin = screenH * (1f - EDIT_HEIGHT_FRACTION) / 2f
        val pitch = maxOf(cardH, touch) + gap
        val contentH = pitch * n - gap
        val top0 = maxOf(margin, (screenH - contentH) / 2f)
        val left = (screenW - cardW) / 2f
        fun slotTop(slot: Float) = top0 + slot * pitch - scroll.value

        /** その位置にあるカード（並びの順）。 */
        fun cardAt(at: androidx.compose.ui.geometry.Offset): Long? {
            val slot = kotlin.math.floor((at.y - slotTop(0f)) / pitch).toInt()
            val inCard = at.x in left..(left + cardW) && slot in 0 until n && at.y - slotTop(slot.toFloat()) in 0f..cardH
            return if (inCard) order.getOrNull(slot) else null
        }
        // 後ろ: カードの外を押すと閉じる。カードを長押しして上下に動かすと並べ替え（指は動かない後ろで拾う。
        // 動くカードの上で拾うと、カードが動いた分だけ指の動きが減って遅れる）
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .backdropBlur()
                .pointerInput(order, scale, screenH) {
                    detectTapGestures { at -> if (leaving == null && cardAt(at) == null) close() }
                }
                .pointerInput(order, scale, screenH, removed) {
                    var id: Long? = null
                    var startSlot = 0
                    var before = emptyList<Long>()
                    var dy = 0f
                    var edge = 0f
                    var autoScroll: kotlinx.coroutines.Job? = null
                    fun move(picked: Long, delta: Float) {
                        dy += delta
                        dragSlot = (startSlot + dy / pitch).coerceIn(0f, (n - 1).toFloat())
                        val to = dragSlot.roundToInt()
                        val now = order.indexOf(picked)
                        if (now >= 0 && to != now) order.add(to, order.removeAt(now))
                    }
                    fun scrollAtEdge(picked: Long, y: Float) {
                        edge = stackScrollEdge(y, screenH, touch)
                        if (edge == 0f) {
                            autoScroll?.cancel()
                        } else if (autoScroll?.isActive != true && scroll.maxValue > 0) {
                            autoScroll = scope.launch {
                                var last = withFrameNanos { it }
                                while (id == picked && edge != 0f) {
                                    val now = withFrameNanos { it }
                                    val delta = scroll.scrollBy(edge * screenH * ((now - last) / 1_000_000_000f))
                                    if (delta == 0f) break
                                    move(picked, delta)
                                    last = now
                                }
                            }
                        }
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at ->
                            id = if (closing || leaving != null) null else cardAt(at)
                            val picked = id ?: return@detectDragGesturesAfterLongPress
                            haptics.grab()
                            dragging = picked
                            before = order.toList()
                            startSlot = order.indexOf(picked)
                            dragSlot = startSlot.toFloat()
                            dy = 0f
                            scope.launch { lifts[picked]?.animateTo(EDIT_LIFT_SCALE, LargeMotionScheme.fastSpatialSpec()) }
                        },
                        onDrag = { change, delta ->
                            val picked = id ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            move(picked, delta.y)
                            scrollAtEdge(picked, change.position.y)
                        },
                        onDragEnd = {
                            val picked = id ?: return@detectDragGesturesAfterLongPress
                            haptics.drop()
                            autoScroll?.cancel()
                            id = null
                            dragging = null
                            scope.launch { lifts[picked]?.animateTo(1f, LargeMotionScheme.fastSpatialSpec()) }
                            if (order != before) onReorder(order.toList())
                        },
                        onDragCancel = {
                            val picked = id ?: return@detectDragGesturesAfterLongPress
                            autoScroll?.cancel()
                            id = null
                            order.clear()
                            order.addAll(before)
                            dragging = null
                            scope.launch { lifts[picked]?.animateTo(1f, LargeMotionScheme.fastSpatialSpec()) }
                        },
                    )
                }
                .verticalScroll(scroll, enabled = contentH > screenH - 2 * margin && !closing && leaving == null),
        ) {
            Spacer(Modifier.height(with(density) { (contentH + 2 * margin).toDp() }))
        }
        val cardSpec = commonSpec(CommonOpacity.menu)
        val shape = widgetShape()
        val inset = with(density) { Spacing.xs.toPx() }
        members.forEach { m ->
            key(m.id) {
                val slot = order.indexOf(m.id)
                val slotAnim = remember { Animatable(slot.toFloat()) }
                LaunchedEffect(if (dragging == m.id) -1 else slot, removed) {
                    if (dragging == m.id) snapshotFlow { dragSlot }.collect { slotAnim.snapTo(it) }
                    else if (removed) slotAnim.snapTo(slot.toFloat())
                    else slotAnim.animateTo(slot.toFloat(), LargeMotionScheme.defaultSpatialSpec())
                }
                // 画面外のカードは近づくまで描画の記録・ラベル取得・ガラスの描画を省く。
                val nearby by remember(slotAnim, pitch, top0, screenH) {
                    derivedStateOf { slotTop(slotAnim.value) in -2 * pitch..(screenH + pitch) }
                }
                if (nearby || dragging == m.id) {
                    val node = remember(m.appWidgetId) { LauncherAppWidgetHostView.record(m.appWidgetId) }
                    val lift = remember { lifts.getOrPut(m.id) { Animatable(1f) } }
                    val context = LocalContext.current
                    val name by produceState(m.provider.substringBefore('/'), m.appWidgetId) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { context.launcherApp.widgets.info(m.appWidgetId)?.loadLabel(context.packageManager) }
                                .getOrNull() ?: m.provider.substringBefore('/')
                        }
                    }
                    val presence = remember { Animatable(1f) }
                    fun leave(action: (WidgetItem) -> Unit) {
                        if (leaving != null || closing || dragging != null) return
                        leaving = m.id
                        scope.launch {
                            if (!removed) {
                                val collapse = if (n == 2) launch { progress.animateTo(0f, spatial) } else null
                                presence.animateTo(0f, fade)
                                collapse?.join()
                            }
                            action(m)
                        }
                    }
                    // カード: 元の大きさのまま置き、描く所で元の場所から並びの場所へ動かす（再構成しない）
                    Box(
                        Modifier
                            .zIndex(if (dragging == m.id) 2f else 1f)
                            .size(with(density) { from.width.toDp() }, with(density) { from.height.toDp() })
                            .graphicsLayer {
                                val p = progress.value
                                alpha = presence.value
                                transformOrigin = TransformOrigin(0f, 0f)
                                val s = (1f + (scale - 1f) * p) * lift.value
                                scaleX = s
                                scaleY = s
                                translationX = from.left + (left - from.left) * p - (lift.value - 1f) * cardW / 2f
                                translationY = from.top + (slotTop(slotAnim.value) - from.top) * p - (lift.value - 1f) * cardH / 2f
                            }
                            .semantics {
                                contentDescription = name
                                fun shift(delta: Int): Boolean {
                                    val fromIndex = order.indexOf(m.id)
                                    val to = fromIndex + delta
                                    if (fromIndex < 0 || to !in order.indices || closing || leaving != null || dragging != null) return false
                                    order.add(to, order.removeAt(fromIndex))
                                    onReorder(order.toList())
                                    return true
                                }
                                customActions = buildList {
                                    if (slot > 0) add(CustomAccessibilityAction(up) { shift(-1) })
                                    if (slot < n - 1) add(CustomAccessibilityAction(down) { shift(1) })
                                }
                            }
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = progress.value }
                                .glassSurface(cardSpec, shape),
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val n0 = node ?: return@drawBehind
                                    translate(inset, inset) {
                                        drawIntoCanvas { c -> if (c.nativeCanvas.isHardwareAccelerated) c.nativeCanvas.drawRenderNode(n0) }
                                    }
                                },
                        )
                    }
                    // 角のボタン（縮めずに置いて押せる大きさを保つ）: 左上は消す、右上はスタックから外してホームの空きへ（マスター指定 2026-12-20）
                    val cardTopLeft = {
                        val p = progress.value
                        androidx.compose.ui.geometry.Offset(
                            from.left + (left - from.left) * p,
                            from.top + (slotTop(slotAnim.value) - from.top) * p,
                        )
                    }
                    val buttonAlpha = { if (dragging == m.id) 0f else progress.value * presence.value }
                    // 細長いウィジェットでも左右のタッチ領域を重ねない。
                    val buttonInset = minOf(inset * scale + touch / 4f, (cardW - touch) / 2f)
                    CornerButton(
                        at = { touchPx -> cardTopLeft() + androidx.compose.ui.geometry.Offset(buttonInset - touchPx / 2f, inset * scale - touchPx / 4f) },
                        alpha = buttonAlpha,
                        enabled = !closing && leaving == null && dragging == null,
                        icon = R.drawable.ic_huge_minus_sign,
                        description = stringResource(R.string.widget_stack_delete, name),
                        face = MaterialTheme.colorScheme.error,
                        ink = MaterialTheme.colorScheme.onError,
                        onClick = { leave(onDelete) },
                    )
                    CornerButton(
                        at = { touchPx -> cardTopLeft() + androidx.compose.ui.geometry.Offset(cardW - buttonInset - touchPx / 2f, inset * scale - touchPx / 4f) },
                        alpha = buttonAlpha,
                        enabled = !closing && leaving == null && dragging == null,
                        icon = R.drawable.ic_huge_arrow_up_right,
                        description = stringResource(R.string.widget_stack_unstack, name),
                        face = MaterialTheme.colorScheme.primary,
                        ink = MaterialTheme.colorScheme.onPrimary,
                        onClick = { leave(onUnstack) },
                    )
                }
            }
        }
    }
}

/** カードの角の丸いボタン（位置は描く所で読む）。 */
@Composable
private fun CornerButton(
    at: (touchPx: Float) -> androidx.compose.ui.geometry.Offset,
    alpha: () -> Float,
    enabled: Boolean,
    icon: Int,
    description: String,
    face: androidx.compose.ui.graphics.Color,
    ink: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) PRESS_SCALE else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "stackActionScale")
    val touch = Dimens.minTouchTarget
    Box(
        Modifier
            .zIndex(3f)
            .offset { at(touch.toPx()).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
            .size(touch)
            .graphicsLayer { this.alpha = alpha() }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(Dimens.cornerBadge).graphicsLayer { scaleX = scale; scaleY = scale }.background(face, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = description, tint = ink, modifier = Modifier.size(Dimens.actionIcon))
        }
    }
}

/** 予測型「戻る」で引いたときに、束へ戻りかける割合。 */
private const val BACK_PEEK = 0.1f
/** カードの束が使う画面の高さと幅の割合。 */
private const val EDIT_HEIGHT_FRACTION = 0.78f
private const val EDIT_WIDTH_FRACTION = 0.86f
/** 並べ替えで持ち上げたカードの大きさ。 */
private const val EDIT_LIFT_SCALE = 1.04f

internal fun stackCardScale(screenW: Float, screenH: Float, width: Float, height: Float, gap: Float, touch: Float, count: Int): Float {
    val fit = (screenH * EDIT_HEIGHT_FRACTION - gap * (count - 1)) / (height * count)
    val minimum = maxOf(touch * 2 / width, touch / height)
    return minOf(1f, screenW * EDIT_WIDTH_FRACTION / width, maxOf(minimum, fit))
}


// 端のタッチ領域に入った深さに比例して、毎秒最大1画面分送る。
internal fun stackScrollEdge(y: Float, height: Float, edge: Float): Float =
    ((y - (height - edge)).coerceAtLeast(0f) + (y - edge).coerceAtMost(0f)).div(edge).coerceIn(-1f, 1f)

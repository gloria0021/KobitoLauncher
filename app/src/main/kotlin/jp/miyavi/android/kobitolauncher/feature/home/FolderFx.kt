package jp.miyavi.android.kobitolauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_TARGET_SCALE
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LeafItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * フォルダの出入りの動き（マスター指定 2026-12-22。AGENTS.md 2.8）。配置は離した瞬間に確定し、ここは見え方だけを持つ。
 * - 生まれる: 重ねた相手がその場で縮んで中の 1 つ目になり、まわりに板が広がる（[birthOf] 0 → 1）
 * - 入る・出る: フォルダがごくんと弾む（[gulpOf]）
 * - ほどける: 残り 1 つになったら、板が消えながら中のアプリが元の大きさへ戻る（[meltOf] 1 → 0）
 */
@Stable
class FolderFx(
    private val scope: CoroutineScope,
    private val drag: DragController,
    private val spatial: () -> FiniteAnimationSpec<Float>,
    private val fast: () -> FiniteAnimationSpec<Float>,
) {
    class Melt(val was: FolderItem) { val progress = Animatable(1f) }

    private val births = mutableStateMapOf<Long, Animatable<Float, AnimationVector1D>>()
    private val gulps = mutableStateMapOf<Long, Animatable<Float, AnimationVector1D>>()
    private val melts = mutableStateMapOf<Long, Melt>()

    fun birthOf(folderId: Long) = births[folderId]
    fun gulpOf(folderId: Long) = gulps[folderId]
    fun meltOf(leafId: Long) = melts[leafId]

    /** 持ち上げている・吸い込まれている途中のアプリ（フォルダの中の絵は、着くまで見せない）。 */
    val flying: Long? get() = drag.item?.id

    /** フォルダ [folderId] から外へ持ち出しているアプリ（残りが詰まって見える）。中で並べ替えている間は null。 */
    fun takenFrom(folderId: Long): Long? =
        drag.item?.id?.takeIf { (drag.origin as? DragOrigin.Folder)?.folderId == folderId && !drag.pending && drag.target !is DropTarget.FolderSlot }

    /** 離して配置が [before] から [after] に変わった。生まれた・ほどけたフォルダの動きを始める。 */
    fun onCommit(before: HomeLayout, after: HomeLayout, draggedId: Long, origin: DragOrigin, target: DropTarget) {
        if (target is DropTarget.Merge && GridPlacement.findItem(before, target.targetId) is LeafItem) {
            after.allItems().filterIsInstance<FolderItem>().firstOrNull { f -> f.contents.any { it.id == draggedId } }?.let { born(it.id) }
        }
        val folderId = (origin as? DragOrigin.Folder)?.folderId ?: return
        val was = GridPlacement.findItem(before, folderId) as? FolderItem ?: return
        val left = was.contents.singleOrNull { it.id != draggedId } ?: return
        if (after.allItems().any { it.id == left.id }) melt(left, was)
    }

    private fun born(folderId: Long) {
        val birth = Animatable(0f)
        // 台として膨らんだ大きさのまま始まり、アプリが飛び込んだら [gulp] で戻る
        val gulp = Animatable(FOLDER_TARGET_SCALE)
        births[folderId] = birth
        gulps[folderId] = gulp
        scope.launch {
            birth.animateTo(1f, spatial())
            births.remove(folderId)
            if (!gulp.isRunning) settle(folderId, gulp, 0f)
        }
    }

    private fun melt(left: LeafItem, was: FolderItem) {
        val melt = Melt(was.copy(contents = listOf(left)))
        melts[left.id] = melt
        scope.launch {
            melt.progress.animateTo(0f, spatial())
            if (melts[left.id] === melt) melts.remove(left.id)
        }
    }

    /** フォルダを [kick]（倍/秒）の勢いで弾ませる。正は膨らむ（入った）、負は縮む（出た）。 */
    fun gulp(folderId: Long, kick: Float) {
        val gulp = gulps.getOrPut(folderId) { Animatable(1f) }
        scope.launch { settle(folderId, gulp, kick) }
    }

    private suspend fun settle(folderId: Long, gulp: Animatable<Float, AnimationVector1D>, kick: Float) {
        gulp.animateTo(1f, fast(), initialVelocity = kick)
        if (gulps[folderId] === gulp) gulps.remove(folderId)
    }

    companion object {
        /** 入ったとき・出たときの弾みの勢い。大のフォルダは大きいので控えめに。 */
        const val GULP_IN = 4f
        const val GULP_OUT = -3f
        const val LARGE_FACTOR = 0.35f
    }
}

val LocalFolderFx = staticCompositionLocalOf<FolderFx?> { null }

package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.core.store.BackupCodec
import jp.miyavi.android.kobitolauncher.feature.home.DragOrigin
import jp.miyavi.android.kobitolauncher.feature.home.DropRules
import jp.miyavi.android.kobitolauncher.feature.home.DropTarget
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import jp.miyavi.android.kobitolauncher.feature.home.stackOffset
import jp.miyavi.android.kobitolauncher.feature.home.stackScrollEdge
import jp.miyavi.android.kobitolauncher.feature.home.stackCardScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetStackTest {
    private fun widget(id: Long, x: Int = 0, y: Int = 0, span: Span = Span(2, 2), provider: String = "p$id/C") =
        WidgetItem(id, id.toInt() + 100, provider, Cell(x, y), span)

    private fun page(vararg items: WidgetItem) = HomeLayout(pages = listOf(Page(1, items.toList())), nextId = 10)

    @Test fun dropOnSameSizeWidgetMakesStack() {
        val layout = page(widget(1), widget(2, 2, 0))
        val next = DropRules.apply(layout, widget(2, 2, 0), DragOrigin.Page(0, Cell(2, 0)), DropTarget.Merge(0, null, 1), 4, 6)!!
        val stack = next.pages[0].items.single() as WidgetItem
        assertEquals(listOf(1L, 2L), stack.members.map { it.id })
        assertEquals(Cell(0, 0), stack.stack.single().cell)
    }

    @Test fun differentSizeIsRejected() {
        val layout = page(widget(1), widget(2, 2, 0, Span(2, 1)))
        assertNull(DropRules.apply(layout, widget(2, 2, 0, Span(2, 1)), DragOrigin.Page(0, Cell(2, 0)), DropTarget.Merge(0, null, 1), 4, 6))
    }

    @Test fun removingMembersPromotesAndUnwraps() {
        val stack = WidgetItem.stackOf(listOf(widget(1), widget(2), widget(3)), widget(1))!!
        val layout = page(stack)
        // 先頭を外すと次が先頭に
        val a = GridPlacement.mapWidget(layout, 1) { null }.pages[0].items.single() as WidgetItem
        assertEquals(listOf(2L, 3L), a.members.map { it.id })
        // 1 つになればただのウィジェット
        val b = GridPlacement.mapWidget(page(a), 3) { null }.pages[0].items.single() as WidgetItem
        assertEquals(2L, b.id)
        assertEquals(emptyList<WidgetItem>(), b.stack)
    }

    @Test fun unstackPlacesMemberInEmptyCell() {
        val layout = page(WidgetItem.stackOf(listOf(widget(1), widget(2)), widget(1))!!)
        val items = GridPlacement.unstack(layout, 2, 4, 6).pages[0].items
        assertEquals(2, items.size)
        assertEquals(Cell(2, 0), items.first { it.id == 2L }.cell)
    }

    @Test fun uninstallRemovesOnlyThatMember() {
        val layout = page(WidgetItem.stackOf(listOf(widget(1, provider = "a/C"), widget(2, provider = "b/C")), widget(1))!!)
        val next = GridPlacement.removePackage(layout, "a") { it.provider.substringBefore('/') }
        assertEquals(2L, (next.pages[0].items.single() as WidgetItem).id)
    }

    @Test fun resizeKeepsMembersSameSize() {
        val stack = WidgetItem.stackOf(listOf(widget(1), widget(2)), widget(1))!!.resized(Span(3, 2))
        assertEquals(listOf(Span(3, 2), Span(3, 2)), stack.members.map { it.span })
    }

    @Test fun backupKeepsStackAndUnbindsAll() {
        val layout = page(WidgetItem.stackOf(listOf(widget(1, provider = "a/C"), widget(2, provider = "gone/C"), widget(3, provider = "c/C")), widget(1))!!)
        val text = BackupCodec.encode(layout, emptySet(), LauncherSettings(), now = 1)
        val ok = BackupCodec.decode(text, 0, hasWidgetProvider = { !it.startsWith("gone") }) { _, _ -> true } as BackupCodec.Result.Ok
        val stack = ok.layout.pages[0].items.single() as WidgetItem
        assertEquals(listOf(1L, 3L), stack.members.map { it.id })
        assertEquals(true, stack.members.all { it.unbound })
        assertEquals(2, ok.widgets)
        assertEquals(1, ok.skipped)
    }

    @Test fun manyCardsKeepEnoughRoomForTwoActions() {
        for (count in listOf(2, 8, 50)) {
            val scale = stackCardScale(360f, 320f, 240f, 160f, 16f, 48f, count)
            assertEquals(true, 240f * scale >= 96f && 160f * scale >= 48f && scale <= 1f)
        }
    }

    @Test fun scrollOnlyNearEdges() {
        val speeds = listOf(-10f, 24f, 200f, 376f, 420f).map { stackScrollEdge(it, 400f, 48f) }
        assertEquals(listOf(-1f, -0.5f, 0f, 0.5f, 1f), speeds)
    }

    @Test fun offsetWrapsAround() {
        // 3 枚で最後（2）を見ている: 次（下）は最初の 0
        assertEquals(1f, stackOffset(0, 2f, 3), 1e-4f)
        assertEquals(-1f, stackOffset(1, 2f, 3), 1e-4f)
        // 2 枚で半分まで上へ: 見ていた 0 は上へ、1 は下から
        assertEquals(-0.5f, stackOffset(0, 0.5f, 2), 1e-4f)
        assertEquals(0.5f, stackOffset(1, 0.5f, 2), 1e-4f)
        // 2 枚で半分まで下へ: 1 は上から
        assertEquals(-0.5f, stackOffset(1, -0.5f, 2), 1e-4f)
    }
}

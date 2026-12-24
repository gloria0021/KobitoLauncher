package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayViewBuilderTest {

    /** タイトルの所（分）を [t] にしたときの置き方を、タイトルごとに。 */
    private fun places(m: DayViewModel, t: Float) =
        m.blocks.zip(DayViewBuilder.layout(m.blocks, t)).associate { (b, p) -> b.slice.instance.title to p }

    private fun assertPlace(p: BlockPlacement, left: Float, right: Float, overlay: Boolean) {
        assertEquals("left", left, p.left, 0.001f)
        assertEquals("right", right, p.right, 0.001f)
        assertEquals("overlay", overlay, p.overlay)
    }

    @Test fun `空いた列が無くても、タイトルを過ぎた帯の列があれば列を足さずに重ねる`() {
        // 12/17 の形: B 14:00-20:00、C 14:30-17:00（B のタイトルにかかる）、D 15:30-17:00（C のタイトルにかかるが B のタイトルは過ぎた）
        val m = DayViewBuilder.build(
            agenda(ev("B", at(14), at(20)), ev("C", at(14, 30), at(17), calendarId = 2), ev("D", at(15, 30), at(17)), ev("E", at(18, 45), at(20, 45))),
            8, 21, at(7),
        )
        places(m, 80f).let {
            // 列は 2 本のまま（B と C は半分ずつ）、D は B の列の上に少し寄せて重ねる
            assertPlace(it.getValue("B"), 0f, 0.5f, overlay = false)
            assertPlace(it.getValue("C"), 0.5f, 1f, overlay = false)
            assertPlace(it.getValue("D"), DayViewBuilder.OVERLAY_INDENT, 0.5f, overlay = true)
            assertPlace(it.getValue("E"), 0.5f, 1f, overlay = false)
        }
    }

    @Test fun `重ねた組にいても、下に帯が無い帯には縁を付けない`() {
        // A 9:00-10:15 の上に B 10:00-12:00 を重ね、C 10:20-11:00 は B のタイトルにかかるので B の組に並べる。C の下の A はもう終わっている
        val m = DayViewBuilder.build(agenda(ev("A", at(9), at(10, 15)), ev("B", at(10), at(12)), ev("C", at(10, 20), at(11), calendarId = 2)), 8, 21, at(7))
        places(m, 30f).let {
            assertFalse(it.getValue("A").overlay)
            assertTrue(it.getValue("B").overlay)
            assertFalse(it.getValue("C").overlay)
            assertTrue(it.getValue("C").left > it.getValue("B").left)
        }
    }

    @Test fun `上に重なる帯の始まりまでを、見えている長さにする`() {
        // 12/16 の形: A 15:05-17:05、B 16:45-18:45 が A の上に寄せて重なる。C は横に重ならない
        val m = DayViewBuilder.build(agenda(ev("A", at(15, 5), at(17, 5)), ev("B", at(16, 45), at(18, 45)), ev("C", at(19), at(20))), 8, 21, at(7))
        val ps = DayViewBuilder.layout(m.blocks, 80f)
        val v = DayViewBuilder.visibleMinutes(m.blocks, ps)
        assertTrue(ps[1].overlay)
        assertEquals(100, v[0])
        assertEquals(null, v[1])
        assertEquals(null, v[2])
    }

    @Test fun `US2-1 範囲の始まりからの分で位置と長さを持つ`() {
        val m = DayViewBuilder.build(agenda(ev("A", at(10), at(12))), 8, 21, at(7))
        val b = m.blocks.single()
        assertEquals(120, b.startMinute)
        assertEquals(240, b.endMinute)
        assertEquals(13 * 60, m.totalMinutes)
        assertPlace(DayViewBuilder.layout(m.blocks, 30f).single(), 0f, 1f, overlay = false)
    }

    @Test fun `US2-2 タイトルにかかる時刻に始まる予定は横に並べ、十分あとなら少しずらして重ねる`() {
        val m = DayViewBuilder.build(agenda(ev("A", at(10), at(12)), ev("B", at(11), at(12, 30), calendarId = 2)), 8, 21, at(7))
        assertEquals(listOf("A", "B"), m.blocks.map { it.slice.instance.title })
        // タイトルの所が 90 分: B は A のタイトルにかかるので並べる
        places(m, 90f).let {
            assertPlace(it.getValue("A"), 0f, 0.5f, overlay = false)
            assertPlace(it.getValue("B"), 0.5f, 1f, overlay = false)
        }
        // 30 分: A のタイトルは見えているので、B を少しずらして重ねる
        places(m, 30f).let {
            assertPlace(it.getValue("A"), 0f, 1f, overlay = false)
            assertPlace(it.getValue("B"), DayViewBuilder.OVERLAY_INDENT, 1f, overlay = true)
        }
    }

    @Test fun `同じ時刻に始まる予定は等しい幅で横に並ぶ`() {
        val m = DayViewBuilder.build(agenda(ev("1", at(13), at(14)), ev("2", at(13), at(14)), ev("3", at(13), at(14, 30))), 8, 21, at(7))
        val p = places(m, 40f)
        // 長い方が先（左）
        assertPlace(p.getValue("3"), 0f, 1 / 3f, overlay = false)
        val rest = listOf(p.getValue("1"), p.getValue("2")).sortedBy { it.left }
        assertPlace(rest[0], 1 / 3f, 2 / 3f, overlay = false)
        assertPlace(rest[1], 2 / 3f, 1f, overlay = false)
    }

    @Test fun `空いた列は使い回し、空いている横の場所には重ねずに置く`() {
        // A 9:00〜12:00 と B 9:30〜10:00 は並べる。C 10:30 は B の空けた右半分に重ねずに入る
        val m = DayViewBuilder.build(
            agenda(ev("A", at(9), at(12)), ev("B", at(9, 30), at(10)), ev("C", at(10, 30), at(11)), ev("D", at(14), at(15))),
            8, 21, at(7),
        )
        val p = places(m, 45f)
        assertPlace(p.getValue("A"), 0f, 0.5f, overlay = false)
        assertPlace(p.getValue("B"), 0.5f, 1f, overlay = false)
        assertPlace(p.getValue("C"), 0.5f, 1f, overlay = false)
        assertPlace(p.getValue("D"), 0f, 1f, overlay = false)
    }

    @Test fun `重ねた予定にさらに重ねるときは、その左端から少しずらす`() {
        // 出勤 10:30〜17:15、自宅 16:00〜19:00、六甲道 17:45〜18:15（どれも前の予定のタイトルにかからない）
        val m = DayViewBuilder.build(
            agenda(ev("出勤", at(10, 30), at(17, 15)), ev("自宅", at(16), at(19)), ev("六甲道", at(17, 45), at(18, 15))),
            8, 21, at(7),
        )
        val p = places(m, 40f)
        assertPlace(p.getValue("出勤"), 0f, 1f, overlay = false)
        assertPlace(p.getValue("自宅"), DayViewBuilder.OVERLAY_INDENT, 1f, overlay = true)
        assertPlace(p.getValue("六甲道"), DayViewBuilder.OVERLAY_INDENT * 2, 1f, overlay = true)
    }

    @Test fun `12月13日の並び - どの予定も、先に置いた予定のタイトルを隠さない`() {
        // マスターの 12/13（日）の「仕事」グループ（Google カレンダーの日ビューと見比べた並び）
        val m = DayViewBuilder.build(
            agenda(
                ev("第2週", at(9, 45), at(16, 30)),
                ev("鍵開け", at(10), at(10, 30)),
                ev("初級", at(10, 15), at(12, 15)),
                ev("名谷", at(10, 15), at(12, 15)),
                ev("上級", at(10, 30), at(12)),
                ev("名谷2", at(12, 45), at(14, 30)),
                ev("中級", at(13), at(14, 30)),
                ev("上級2", at(13), at(14, 30)),
                ev("プログラミング", at(13), at(14)),
                ev("講座", at(15), at(17)),
                ev("予約", at(15, 30), at(17)),
                ev("自宅", at(16, 15), at(19, 15)),
                ev("体験", at(17, 30), at(19)),
                ev("定例", at(20), at(21)),
            ),
            8, 21, at(7),
        )
        val t = 45f
        val ps = DayViewBuilder.layout(m.blocks, t)
        val bs = m.blocks
        for (i in bs.indices) for (j in 0 until i) {
            val a = bs[j]; val b = bs[i]
            val timeOverlap = b.startMinute < maxOf(a.endMinute.toFloat(), a.startMinute + t / 2) && a.startMinute < b.endMinute
            val sideOverlap = ps[i].left < ps[j].right - 0.001f && ps[j].left < ps[i].right - 0.001f
            if (timeOverlap && sideOverlap) {
                // 重ねてよいのは、先の予定のタイトルの所より後に始まるときだけ。重ねた帯は先の帯の左端より右から
                assertTrue("${b.slice.instance.title} が ${a.slice.instance.title} のタイトルを隠す", b.startMinute >= a.startMinute + t)
                assertTrue(ps[i].overlay)
                assertTrue(ps[i].left > ps[j].left)
            }
        }
        val p = places(m, t)
        // 午前の 5 件は列を分けて並べ、鍵開けと上級は同じ列を使い回す
        assertEquals(p.getValue("鍵開け").left, p.getValue("上級").left, 0.001f)
        assertFalse(p.getValue("初級").overlay)
        // 体験は自宅の左の空きに、重ねずに置く
        assertFalse(p.getValue("体験").overlay)
        assertTrue(p.getValue("体験").right <= p.getValue("自宅").left + 0.001f)
        // 定例は一人で全幅
        assertPlace(p.getValue("定例"), 0f, 1f, overlay = false)
    }

    @Test fun `短い予定は 1 行ぶんの長さとみなし、次の予定が上に重ならない`() {
        // 10:00〜10:05 の直後 10:05 に始まる予定は、短い予定のタイトルを隠さないよう並べる
        val m = DayViewBuilder.build(agenda(ev("電話", at(10), at(10, 5)), ev("会議", at(10, 5), at(11))), 8, 21, at(7))
        val p = places(m, 40f)
        assertTrue(p.getValue("会議").left >= p.getValue("電話").right - 0.001f)
    }

    @Test fun `US2-3 範囲の前から続く予定は端で切る`() {
        val b = DayViewBuilder.build(agenda(ev("送り", at(7), at(9))), 8, 21, at(7)).blocks.single()
        assertEquals(0, b.startMinute)
        assertEquals(60, b.endMinute)
        assertTrue(b.cutTop)
        assertFalse(b.cutBottom)
    }

    @Test fun `US2-4 範囲の外だけの予定は前後の件数になる`() {
        val m = DayViewBuilder.build(agenda(ev("早朝", at(6), at(7)), ev("夜", at(22), at(23)), ev("ちょうど終わり", at(7), at(8))), 8, 21, at(7))
        assertTrue(m.blocks.isEmpty())
        assertEquals(2, m.beforeCount)
        assertEquals(1, m.afterCount)
    }

    @Test fun `US2-5 今が範囲の中なら位置の割合、外なら null`() {
        val a = agenda(ev("A", at(10), at(11)))
        assertEquals(0.5f, DayViewBuilder.build(a, 8, 20, at(14)).nowFraction!!, 0.0001f)
        assertNull(DayViewBuilder.build(a, 8, 20, at(21)).nowFraction)
        assertNull(DayViewBuilder.build(a, 8, 20, at(14 + 24)).nowFraction)
    }

    @Test fun `範囲 0〜24 では日をまたぐ予定の終わりを切る`() {
        val b = DayViewBuilder.build(agenda(ev("夜更かし", at(23), at(25))), 0, 24, at(7)).blocks.single()
        assertEquals(23 * 60, b.startMinute)
        assertEquals(24 * 60, b.endMinute)
        assertTrue(b.cutBottom)
    }
}

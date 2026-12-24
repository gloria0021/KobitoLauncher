package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarLabelsTest {
    private fun cal(id: Long, name: String) = CalendarInfo(id, name, 0, "me@example.com", "com.google", false)

    @Test fun `メールアドレスの表示名は @ の前だけにする`() {
        assertEquals("taro.yamada", CalendarLabels.label("taro.yamada@gmail.com"))
        assertEquals("家族", CalendarLabels.label(" 家族 "))
    }

    @Test fun `グループのカレンダーが 1 つなら名前を出さない`() {
        assertTrue(CalendarLabels.forGroup(listOf(cal(1, "自分"), cal(2, "家族")), setOf(1)).isEmpty())
    }

    @Test fun `グループのカレンダーが 2 つ以上なら、グループの分だけ名前を出す`() {
        val labels = CalendarLabels.forGroup(listOf(cal(1, "a@x.jp"), cal(2, "家族"), cal(3, "仕事")), setOf(1, 2))
        assertEquals(mapOf(1L to "a", 2L to "家族"), labels)
    }
}

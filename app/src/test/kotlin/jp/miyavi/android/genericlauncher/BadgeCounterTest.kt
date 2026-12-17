package jp.miyavi.android.genericlauncher

import jp.miyavi.android.genericlauncher.core.badges.BadgeCounter
import jp.miyavi.android.genericlauncher.core.badges.NotificationSnapshot
import jp.miyavi.android.genericlauncher.core.designsystem.badgeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** contracts/rules.md の件数の表。 */
class BadgeCounterTest {
    private fun n(pkg: String = "a", number: Int = 0, summary: Boolean = false, ongoing: Boolean = false, badge: Boolean = true, content: Boolean = true) =
        NotificationSnapshot(pkg, number, summary, ongoing, badge, content)

    @Test fun table() {
        assertEquals(mapOf("a" to 1), BadgeCounter.count(listOf(n())))
        assertEquals(mapOf("a" to 12), BadgeCounter.count(listOf(n(number = 12))))
        assertEquals(emptyMap<String, Int>(), BadgeCounter.count(listOf(n(summary = true))))
        assertEquals(emptyMap<String, Int>(), BadgeCounter.count(listOf(n(ongoing = true))))
        assertEquals(emptyMap<String, Int>(), BadgeCounter.count(listOf(n(badge = false))))
        assertEquals(emptyMap<String, Int>(), BadgeCounter.count(listOf(n(content = false))))
    }

    @Test fun sumsPerPackage() {
        assertEquals(mapOf("a" to 3, "b" to 5), BadgeCounter.count(listOf(n(), n(), n(), n("b", 5), n("b", summary = true))))
    }

    @Test fun display() {
        assertNull(badgeText(0))
        assertEquals("1", badgeText(1))
        assertEquals("99", badgeText(99))
        assertEquals("99+", badgeText(100))
    }
}

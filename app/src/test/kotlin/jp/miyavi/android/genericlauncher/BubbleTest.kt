package jp.miyavi.android.genericlauncher

import android.content.ComponentName
import android.content.Intent
import jp.miyavi.android.genericlauncher.feature.home.bubbleIntent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BubbleTest {
    @Test fun directTargetDoesNotForceSeparateTask() {
        val target = ComponentName("sample", "sample.Main")
        val intent = bubbleIntent(target)
        assertEquals(target, intent.component)
        assertTrue(intent.hasCategory(Intent.CATEGORY_LAUNCHER))
        assertEquals(0, intent.flags)
    }

    @Test fun pendingIntentIdentitySeparatesActivitiesButReusesSameTarget() {
        val a = ComponentName("sample", "sample.A")
        val b = ComponentName("sample", "sample.B")
        assertTrue(bubbleIntent(a).filterEquals(bubbleIntent(a)))
        assertFalse(bubbleIntent(a).filterEquals(bubbleIntent(b)))
    }
}

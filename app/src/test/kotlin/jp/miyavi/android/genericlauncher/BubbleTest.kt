package jp.miyavi.android.genericlauncher

import android.content.ComponentName
import android.content.Intent
import jp.miyavi.android.genericlauncher.feature.home.bubbleIntent
import jp.miyavi.android.genericlauncher.feature.home.refusalGate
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

    /** 断られた理由: 会話のバブルがオフなら会話の設定へ、それ以外は設定では直せない（通知カテゴリには案内しない）。 */
    @Test fun refusalPointsToTheRealSetting() {
        assertEquals("Conversation", refusalGate(conversationBubbleOff = true, isConversation = null, canBubble = null))
        // 大きさを変えられないアプリも canBubble は false。会話の設定へは送らない
        assertEquals("Refused", refusalGate(false, isConversation = true, canBubble = false))
        assertEquals("NotConversation", refusalGate(false, isConversation = false, canBubble = true))
        assertEquals("Refused", refusalGate(false, isConversation = true, canBubble = true))
        assertEquals("Refused", refusalGate(false, null, null))
    }
}

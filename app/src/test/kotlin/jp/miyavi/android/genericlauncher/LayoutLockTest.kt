package jp.miyavi.android.genericlauncher

import jp.miyavi.android.genericlauncher.feature.home.LayoutLock
import jp.miyavi.android.genericlauncher.feature.home.LayoutLock.Action
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutLockTest {
    @Test fun unlockedAllowsEverything() {
        Action.entries.forEach { assertTrue(LayoutLock.allows(false, it)) }
    }

    @Test fun lockedBlocksEditing() {
        listOf(Action.Move, Action.Add, Action.Remove, Action.Resize, Action.CreateFolder).forEach { assertFalse(LayoutLock.allows(true, it)) }
        listOf(Action.Launch, Action.OpenMenu, Action.AppInfo, Action.PinRequest).forEach { assertTrue(LayoutLock.allows(true, it)) }
    }
}

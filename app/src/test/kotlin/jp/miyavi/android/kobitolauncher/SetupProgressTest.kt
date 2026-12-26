package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.setup.SetupProgress
import jp.miyavi.android.kobitolauncher.core.setup.SetupStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SetupProgressTest {
    @get:Rule val dir = TemporaryFolder()
    private val file get() = File(dir.root, "first-run")
    private val used get() = File(dir.root, "launcher.preferences_pb")
    private fun open() = SetupProgress(file, used)

    @Test fun startsOnAFreshInstall() = assertEquals(SetupStep.Wallpaper, open().step.value)

    @Test fun neverShowsToPeopleWhoAlreadyUseIt() {
        used.writeText("x")
        assertNull(open().step.value)
        // 上げた人の端末には、何も書かない
        assertFalse(file.exists())
    }

    @Test fun continuesFromWhereItStopped() {
        open().go(SetupStep.Feed)
        // 準備の途中で設定が保存されていても、続きから
        used.writeText("x")
        assertEquals(SetupStep.Feed, open().step.value)
    }

    @Test fun comesUpEvenIfItStoppedRightAway() {
        open(); used.writeText("x")
        assertEquals(SetupStep.Wallpaper, open().step.value)
    }

    @Test fun finishesOnlyOnce() {
        val a = open(); a.finish(); a.go(SetupStep.Tips)
        assertNull(a.step.value)
        assertNull(open().step.value)
    }

    @Test fun aBrokenRecordDoesNotTrapAnyone() { file.writeText("???"); assertNull(open().step.value) }
}

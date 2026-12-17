package jp.miyavi.android.genericlauncher

import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperRules
import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperState
import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperState.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** contracts/rules.md の壁紙の状態の表。 */
class WallpaperStateTest {
    @Test fun decide() {
        assertNull(WallpaperRules.decide(hasPermission = true, isLive = false, readOk = true))
        assertEquals(Reason.NoPermission, WallpaperRules.decide(false, false, true))
        assertEquals(Reason.LiveWallpaper, WallpaperRules.decide(true, true, true))
        assertEquals(Reason.ReadFailed, WallpaperRules.decide(true, false, false))
    }

    @Test fun reloadOnlyWhenNeeded() {
        val ready = WallpaperState.Ready(FakeImage, id = 7)
        assertFalse(WallpaperRules.needsReload(ready, newId = 7, hasPermission = true))
        assertTrue(WallpaperRules.needsReload(ready, newId = 8, hasPermission = true))
        assertTrue(WallpaperRules.needsReload(ready, newId = 7, hasPermission = false))
        val noPermission = WallpaperState.Unavailable(Reason.NoPermission)
        assertFalse(WallpaperRules.needsReload(noPermission, 7, hasPermission = false))
        assertTrue(WallpaperRules.needsReload(noPermission, 7, hasPermission = true))
    }
}

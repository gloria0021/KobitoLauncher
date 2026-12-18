package jp.miyavi.android.genericlauncher

import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperRules
import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperState.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 透過効果に使う壁紙の状態（research R1）。手元の画像がシステムの今の壁紙と同じときだけ使う。 */
class WallpaperStateTest {
    @Test fun readyOnlyWhenSameWallpaper() {
        assertNull(WallpaperRules.decide(hasImage = true, savedId = 7, systemId = 7, isLive = false))
    }

    @Test fun notChosen() {
        assertEquals(Reason.NotChosen, WallpaperRules.decide(hasImage = false, savedId = null, systemId = 7, isLive = false))
        assertEquals(Reason.NotChosen, WallpaperRules.decide(hasImage = true, savedId = null, systemId = 7, isLive = false))
    }

    @Test fun changedOutsideTheLauncher() {
        assertEquals(Reason.ChangedOutside, WallpaperRules.decide(hasImage = true, savedId = 7, systemId = 8, isLive = false))
    }

    @Test fun liveWallpaperWins() {
        assertEquals(Reason.LiveWallpaper, WallpaperRules.decide(hasImage = true, savedId = 7, systemId = 7, isLive = true))
    }
}

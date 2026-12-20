package jp.miyavi.android.kobitolauncher

import android.util.Xml
import android.content.ComponentName
import android.content.res.Resources
import jp.miyavi.android.kobitolauncher.core.icons.IconPack
import jp.miyavi.android.kobitolauncher.core.icons.IconPackInfo
import jp.miyavi.android.kobitolauncher.core.designsystem.SystemIconMask
import jp.miyavi.android.kobitolauncher.core.icons.IconPackFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
class IconPackFilterTest {
    private fun parser(xml: String): XmlPullParser = Xml.newPullParser().apply { setInput(xml.reader()) }

    @Test
    fun searchKeepsOnlyMatchingNamesAndPromotesSuggestionOnce() {
        val filter = IconPackFilter.parse(parser("""<resources><item component="ComponentInfo{pkg/.Main}" drawable="my_app"/></resources>"""))
        val pack = IconPack(IconPackInfo("test", "Test"), 1, Resources.getSystem(), filter, listOf("other", "my_app"))
        val app = ComponentName("pkg", "pkg.Main")
        assertEquals(listOf("my_app", "other"), pack.searchDrawables(app, ""))
        assertEquals(listOf("my_app"), pack.searchDrawables(app, "ＭＹ app"))
        assertEquals(listOf("other"), pack.searchDrawables(app, "other"))
    }

    @Test
    fun parsesComponentsAndComposeRules() {
        val xml = """
            <resources>
              <iconback img1="back_a" img2="back_b"/>
              <iconmask img1="mask"/>
              <iconupon img1="upon"/>
              <scale factor="0.8"/>
              <item component="ComponentInfo{com.android.chrome/com.google.android.apps.chrome.Main}" drawable="chrome"/>
              <item component="ComponentInfo{com.example/.MainActivity}" drawable="example"/>
              <item component="ComponentInfo{com.android.chrome/com.google.android.apps.chrome.Main}" drawable="chrome_alt"/>
              <item component=":BROKEN" drawable="x"/>
            </resources>
        """.trimIndent()
        val f = IconPackFilter.parse(parser(xml))
        assertEquals("chrome", f.components["com.android.chrome/com.google.android.apps.chrome.Main"])
        assertEquals("example", f.components["com.example/com.example.MainActivity"])
        assertEquals(2, f.components.size)
        assertEquals(listOf("back_a", "back_b"), f.backs)
        assertEquals("mask", f.mask)
        assertEquals("upon", f.upon)
        assertEquals(0.8f, f.scale, 0.0001f)
    }

    @Test
    fun componentKeyRejectsMalformed() {
        assertNull(IconPackFilter.componentKey("ComponentInfo{nope}"))
        assertNull(IconPackFilter.componentKey("ComponentInfo{pkg/}"))
    }

    @Test
    fun drawableListKeepsOrderWithoutDuplicates() {
        val xml = """<resources><category title="A"/><item drawable="b"/><item drawable="a"/><item drawable="b"/></resources>"""
        assertEquals(listOf("b", "a"), IconPackFilter.parseDrawableList(parser(xml)))
    }

    @Test
    fun systemMaskCornerIsInRange() {
        assertTrue(SystemIconMask.cornerFraction in 0f..0.5f)
    }
}

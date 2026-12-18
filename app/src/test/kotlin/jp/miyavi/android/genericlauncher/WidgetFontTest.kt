package jp.miyavi.android.genericlauncher

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TextAppearanceSpan
import android.text.style.TypefaceSpan
import android.widget.TextView
import org.robolectric.RuntimeEnvironment
import jp.miyavi.android.genericlauncher.core.widgets.LauncherAppWidgetHostView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** ウィジェットのカスタムフォント: Glance のように文字の中に太さ・フォントの指定を持つ文字にも、上から重ねて当てる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetFontTest {
    private fun spans(tv: TextView): List<TypefaceSpan> {
        val t = tv.text as Spanned
        return t.getSpans(0, t.length, TypefaceSpan::class.java).filter { it.typeface != null }
    }

    @Test
    fun overridesGlanceStyleSpansAndRestores() {
        val context = RuntimeEnvironment.getApplication()
        val host = LauncherAppWidgetHostView(context)
        val tv = TextView(context)
        host.addView(tv)
        val text = SpannableString("予定")
        text.setSpan(TextAppearanceSpan("sans-serif-medium", Typeface.BOLD, -1, null, null), 0, text.length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
        tv.text = text
        val custom = Typeface.create("serif", Typeface.NORMAL)

        host.customTypeface = custom
        assertEquals(1, spans(tv).size)
        assertTrue(spans(tv).first().typeface!!.weight >= 600)

        host.customTypeface = null
        assertEquals(0, spans(tv).size)
    }
}

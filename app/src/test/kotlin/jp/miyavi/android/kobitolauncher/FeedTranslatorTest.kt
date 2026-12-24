package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.ai.LocalModel
import jp.miyavi.android.kobitolauncher.core.ai.ModelStatus
import jp.miyavi.android.kobitolauncher.core.ai.ModelTrouble
import jp.miyavi.android.kobitolauncher.core.feed.FeedArticle
import jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator
import jp.miyavi.android.kobitolauncher.core.feed.FeedWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** 端末の中の AI の代わり。訳は「訳:」を付けるだけ。 */
class FakeModel(var now: ModelStatus = ModelStatus.Ready, var answer: (String) -> String = { "訳:" + it.substringAfter("\n\n") }) : LocalModel {
    /** 閉じている間は答えない（訳している途中の画面を見るため）。 */
    val gate = kotlinx.coroutines.flow.MutableStateFlow(true)
    val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    /** 閉じている間は、使えるかを答えない。 */
    val slow = kotlinx.coroutines.flow.MutableStateFlow(true)
    override suspend fun status(): ModelStatus { slow.first { it }; return now }
    override suspend fun download(progress: (Long, Long?) -> Unit) { progress(0, 2_700_000_000); progress(900_000_000, 2_700_000_000); now = ModelStatus.Ready }
    override suspend fun generate(prompt: String, maxTokens: Int): String { asked += prompt; gate.first { it }; return answer(prompt) }
    override fun close() = Unit
}

@RunWith(RobolectricTestRunner::class)
class FeedTranslatorTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(Dispatchers.Default)
    private fun article(i: Int, title: String, summary: String = "") = FeedArticle("id$i", "s", "Site", title, summary, "https://x.example/$i", 0)
    private val english = article(1, "Pixel 11 gets a new camera mode", "It works at night.\nIt is fast.")
    private val japanese = article(2, "折りたたむ太陽電池が登場", "朝の光が差し込む窓辺で。")
    private fun translator(m: LocalModel) = FeedTranslator(app, scope, m, { setOf("id1", "id2") }, { "en" })

    @Before fun clean() { app.filesDir.resolve("feed-words.json").delete() }

    @Test fun onlyOtherLanguagesAndOnlyOnce() = runBlocking {
        val m = FakeModel()
        val t = translator(m).apply { check(); titles("ja-JP") { listOf(english, japanese) } }
        assertEquals("訳:" + english.title, t.usable(english, "ja-JP")?.title)
        assertNull("日本語の記事は訳さない", t.usable(japanese, "ja-JP"))
        assertEquals(1, m.asked.size)
        // 作り直しても、手元の訳を使う。見出しが変わったら訳し直す
        val again = translator(m).apply { check(); titles("ja-JP") { listOf(english) } }
        assertEquals(1, m.asked.size)
        assertEquals("訳:" + english.title, again.usable(english, "ja-JP")?.title)
        assertNull(again.usable(english.copy(title = "Changed"), "ja-JP"))
        assertNull("言語が変わったら使わない", again.usable(english, "fr"))
    }

    @Test fun bodyKeepsTheTitleAndParagraphs() = runBlocking {
        val t = translator(FakeModel()).apply { check(); titles("ja") { listOf(english) } }
        val parts = mutableListOf<String>()
        t.body(english, "ja") { parts += it }
        assertEquals("訳:It works at night.\nIt is fast.", parts.last())
        assertEquals("訳:" + english.title, t.usable(english, "ja")?.title)
        assertEquals(parts.last(), t.usable(english, "ja")?.body)
    }

    @Test fun stopsWhenTheModelIsNotAvailableNow() = runBlocking {
        val m = FakeModel(answer = { throw ModelTrouble.Later() })
        val t = translator(m).apply { check(); titles("ja") { listOf(english, article(1, "Another headline")) } }
        assertEquals("続けて頼まない", 1, m.asked.size)
        m.answer = { "訳" }
        t.titles("ja") { listOf(english) }
        assertEquals("次に開いたら続きから", "訳", t.usable(english, "ja")?.title)
    }

    /** 見えている所が変わったら、次はそこから。読んでいる記事の本文は、残りの見出しより先。 */
    @Test fun visibleFirstAndBodiesBeforeTitles() = runBlocking {
        val m = FakeModel()
        val all = List(4) { article(it + 1, "Headline number ${it + 1}", "Body ${it + 1}.") }
        val t = FeedTranslator(app, scope, m, { null }, { "en" }).apply { check() }
        var order = all
        m.gate.value = false
        val titles = scope.launch { t.titles("ja") { order } }
        withTimeout(5000) { while (m.asked.size < 1) delay(5) }
        order = listOf(all[3], all[0], all[1], all[2])
        val body = scope.launch { t.body(all[2], "ja") { } }
        withTimeout(5000) { t.working.first { FeedTranslator.bodyKey("id3") in it } }
        delay(50)
        m.gate.value = true
        withTimeout(5000) { titles.join(); body.join() }
        assertEquals(listOf("Headline number 1", "Body 3.", "Headline number 4", "Headline number 2", "Headline number 3"), m.asked.map { it.substringAfter("\n\n") })
    }

    /** モデルの用意の前に開いた記事も、用意ができたら本文が訳される。 */
    @Test fun bodyWaitsForTheModel() = runBlocking {
        val m = FakeModel(ModelStatus.Downloading)
        val t = translator(m).apply { check() }
        val watch = scope.launch { t.watch() }
        var body = ""
        val job = scope.launch { t.body(english, "ja") { body = it } }
        delay(100)
        assertTrue(m.asked.isEmpty())
        m.now = ModelStatus.Ready
        withTimeout(8000) { job.join() }
        watch.cancel()
        assertTrue(body.startsWith("訳:"))
    }

    /** オンにしたら、前の結果を当てにせず確かめ直す。訳そうとして使えなかったときも、モデルが無くなっていれば気づく。 */
    @Test fun noticesThatTheModelIsGone() = runBlocking {
        val m = FakeModel()
        val t = translator(m).apply { check() }
        assertEquals(FeedTranslator.State.Ready, t.state.value)
        m.now = ModelStatus.Downloadable; m.slow.value = false
        val job = scope.launch { t.recheck() }
        withTimeout(5000) { t.state.first { it == FeedTranslator.State.Checking } }
        m.slow.value = true
        withTimeout(5000) { job.join() }
        assertEquals(FeedTranslator.State.NeedsModel, t.state.value)
        // 一時的に確かめられないだけなら、前に分かっていたまま
        m.now = ModelStatus.Ready; t.recheck(); m.now = ModelStatus.Unknown; t.recheck()
        assertEquals(FeedTranslator.State.Ready, t.state.value)
        m.now = ModelStatus.Downloadable; m.answer = { throw ModelTrouble.Later() }
        assertEquals(false, t.titles("ja") { listOf(english) })
        assertEquals(FeedTranslator.State.NeedsModel, t.state.value)
    }

    @Test fun downloadsTheModel() = runBlocking {
        val m = FakeModel(ModelStatus.Downloadable)
        val t = translator(m)
        t.titles("ja") { listOf(english) }
        t.check()
        assertEquals(FeedTranslator.State.NeedsModel, t.state.value)
        assertTrue("取得するまで何も頼まない", m.asked.isEmpty())
        t.download()
        withTimeout(5000) { t.state.first { it == FeedTranslator.State.Ready } }
        m.now = ModelStatus.Unsupported
        assertEquals(FeedTranslator.State.Unsupported, translator(m).apply { check() }.state.value)
    }

    @Test fun languagesAndAnswers() {
        assertEquals("ja", FeedWords.byLetters("新しいPixelのカメラ"))
        assertEquals("ko", FeedWords.byLetters("새로운 카메라 기능"))
        assertNull(FeedWords.byLetters("New camera"))
        assertTrue(FeedWords.differs("en", "New camera", "ja-JP"))
        assertTrue("分からなくても、文字が違えば訳す", FeedWords.differs(null, "New camera", "ja"))
        assertEquals(false, FeedWords.differs(null, "日経平均続落", "ja"))
        assertEquals(false, FeedWords.differs(null, "Muse", "en"))
        assertEquals(false, FeedWords.differs("en-US", "New camera", "en-GB"))
        assertEquals("新しいカメラ", FeedWords.line("\n**「新しいカメラ」**\n説明", "New camera"))
        assertEquals("「Muse」が「Pixel」に対応", FeedWords.line("「Muse」が「Pixel」に対応", "Muse now supports Pixel"))
        assertNull(FeedWords.line("  \n ", "New camera"))
        assertNull(FeedWords.line("あ".repeat(200), "New camera"))
        val long = "One sentence here. ".repeat(80).trim()
        val parts = FeedWords.split("$long\nShort.", 500)
        assertTrue(parts.all { it.length <= 500 })
        assertEquals((long + "Short.").replace(" ", ""), parts.joinToString("").replace(" ", "").replace("\n", ""))
    }
}

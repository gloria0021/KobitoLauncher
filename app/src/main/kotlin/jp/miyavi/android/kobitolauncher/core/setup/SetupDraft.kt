package jp.miyavi.android.kobitolauncher.core.setup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import jp.miyavi.android.kobitolauncher.core.wallpaper.BundledWallpaper
import jp.miyavi.android.kobitolauncher.core.wallpaper.WallpaperChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 準備で選んでいる途中の壁紙（specs/006-first-run）。端末の壁紙を変えるのは準備の終わりの 1 回だけなので、それまでに画面が作り直されても、
 * アプリが終わっても、選んだものを続きから出せるように持つ。写真は、読む許しがアプリの終わりで切れるので写しを置く。準備が終わったら消す。
 */
class SetupDraft(private val dir: File, private val resolver: ContentResolver) {
    /**
     * [touched] は、透過効果を自分で選んだか（選ぶまでは壁紙に合わせてぼかしをオンにする）。
     * [suggested] は、初めから選んであるだけで、まだ本人が選んでも「次へ」で受け入れてもいないか。このままスキップしたら壁紙は変えない。
     */
    data class Kept(val choice: WallpaperChoice? = null, val touched: Boolean = false, val suggested: Boolean = false)

    private val file = File(dir, NAME)
    private val turn = Mutex()
    private var now: Kept? = null
    /** 頼まれた回と、書き終わった回。書き終わるまでは、離れても [now] を捨てない。 */
    private var asked = 0
    private var written = 0
    private var left = false

    /** 選んでいるもの。小さなファイルを 1 つ読むだけ。まだ書いている途中なら、その中身。 */
    fun read(): Kept { left = false; return now ?: load().also { now = it } }

    private fun forget() { if (left && written == asked) now = null }

    private fun load(): Kept {
        val lines = runCatching { file.readLines() }.getOrNull() ?: return START
        val name = lines.getOrNull(1).orEmpty()
        val choice = when {
            name.startsWith(PHOTO) -> File(dir, name).takeIf { it.isFile }?.let { WallpaperChoice.Photo(Uri.fromFile(it)) }
            else -> BundledWallpaper.entries.firstOrNull { it.name == name }?.let { WallpaperChoice.Bundled(it) }
        }
        return Kept(choice, lines.getOrNull(0) == TOUCHED, lines.getOrNull(2) == SUGGESTED)
    }

    /** 残す。続けて呼んだら、最後のものだけを書く。 */
    suspend fun keep(kept: Kept) = last(kept) {
        val name = when (val c = kept.choice) {
            null -> ""
            is WallpaperChoice.Bundled -> c.wallpaper.name
            is WallpaperChoice.Photo -> copied(c.uri)
        }
        val next = File(dir, "$NAME.next")
        next.writeText((if (kept.touched) TOUCHED else "") + "\n" + name + "\n" + if (kept.suggested) SUGGESTED else "")
        check(next.renameTo(file)) { "rename" }
        photos().forEach { if (it.name != name) it.delete() }
    }

    private suspend fun last(kept: Kept, write: () -> Unit) {
        now = kept
        val mine = ++asked
        turn.withLock {
            if (mine != asked) return
            if (withContext(Dispatchers.IO) { runCatching(write).isSuccess }) written = mine
            forget()
        }
    }

    private var copiedFrom: Pair<Uri, String>? = null

    /** 写真の写しの名前。同じ写真なら写し直さない。 */
    private fun copied(uri: Uri): String {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return File(uri.path!!).name
        copiedFrom?.let { (from, name) -> if (from == uri && File(dir, name).isFile) return name }
        val to = File(dir, PHOTO + System.nanoTime())
        try {
            checkNotNull(resolver.openInputStream(uri)) { "photo" }.use { input -> to.outputStream().use { input.copyTo(it) } }
        } catch (e: Exception) {
            to.delete()
            throw e
        }
        copiedFrom = uri to to.name
        return to.name
    }

    /** 準備から離れた。次に開いたときは、残したものから始める（写真は写しのほうを使う）。書いている途中なら、書き終わってから忘れる。 */
    fun leave() { left = true; forget() }

    /** 準備が終わった。 */
    suspend fun clear() = last(Kept()) { file.delete(); photos().forEach { it.delete() } }

    private fun photos() = dir.listFiles { f -> f.name.startsWith(PHOTO) }.orEmpty()

    companion object {
        private const val NAME = "first-run-wallpaper"
        private const val PHOTO = "first-run-photo-"
        private const val TOUCHED = "touched"
        private const val SUGGESTED = "suggested"
        /** 準備の始まり。付属の先頭の壁紙を選んでおく（マスター指定 2026-12-26）。 */
        val START = Kept(WallpaperChoice.Bundled(BundledWallpaper.entries.first()), suggested = true)
        fun of(context: Context) = SetupDraft(context.noBackupFilesDir, context.contentResolver)
    }
}

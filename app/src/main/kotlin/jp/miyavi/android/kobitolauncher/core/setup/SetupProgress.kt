package jp.miyavi.android.kobitolauncher.core.setup

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** はじめての起動の「準備」の画面（並びの順。specs/006-first-run）。 */
enum class SetupStep { Wallpaper, Calendar, Feed, Gestures, Tips }

/**
 * 準備の進み。端末ごとに持ち、OS のバックアップにもランチャーのバックアップにも入れない（FR-031）。
 *
 * 新しく入れた端末かは、進みのファイル [file] も、設定の保存 [used] も無いことで決める。どちらもファイルの有無を見るだけなので、
 * 2 回目からのホームの表示を遅らせない（FR-032）。設定の保存を読み終わるのを待つと、ホームが一瞬見えてから準備に替わる。
 */
class SetupProgress(private val file: File, used: File) {
    private val _step = MutableStateFlow(first(used))
    /** 今の画面。終わっていれば null。 */
    val step: StateFlow<SetupStep?> = _step

    private fun first(used: File): SetupStep? = when {
        file.exists() -> runCatching { file.readText().trim() }.getOrNull()?.let { name -> SetupStep.entries.firstOrNull { it.name == name } }
        // 前の版から使っている人・別の端末から引き継いだ人には出さない（FR-011）
        used.exists() -> null
        // 途中で終わっても次に続きから出せるよう、始めたことをすぐ残す
        else -> SetupStep.entries.first().also(::write)
    }

    fun go(to: SetupStep) { if (_step.value != null && _step.value != to) { _step.value = to; write(to) } }

    fun finish() { if (_step.value != null) { _step.value = null; write(null) } }

    private fun write(step: SetupStep?) { runCatching { file.writeText(step?.name ?: DONE) } }

    companion object {
        private const val DONE = "done"
        fun of(context: Context) = SetupProgress(File(context.noBackupFilesDir, "first-run"), File(context.filesDir, "datastore/launcher.preferences_pb"))
    }
}

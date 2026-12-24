package jp.miyavi.android.kobitolauncher.core.feed

import android.util.AtomicFile
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import java.io.File
import java.io.IOException

/** 手元に 1 つのファイルで持つもの（記事・訳）。書くのは 1 つずつで、書けなかったら（空きが無いなど）前の中身を残す。 */
internal class KeptFile<T>(file: File, private val serializer: KSerializer<T>) {
    private val file = AtomicFile(file)
    private val turn = Mutex()

    /** 無い・読めないなら null。 */
    suspend fun read(): T? = turn.withLock {
        withContext(Dispatchers.IO) { runCatching { LauncherJson.decodeFromString(serializer, file.readFully().decodeToString()) }.getOrNull() }
    }

    /** [value] は順番が来てから読む（待っている間に変わったら、新しいほうを書く）。書けたかを返す。 */
    suspend fun write(value: () -> T): Boolean = turn.withLock {
        withContext(Dispatchers.IO) {
            val bytes = LauncherJson.encodeToString(serializer, value()).encodeToByteArray()
            try {
                val out = file.startWrite()
                try { out.write(bytes); file.finishWrite(out); true } catch (e: IOException) { file.failWrite(out); false }
            } catch (_: IOException) {
                false
            }
        }
    }
}

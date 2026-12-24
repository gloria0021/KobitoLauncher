package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/*
 * フィードの通信と翻訳は、面が開いていて、ホームが前にある間だけ動かす（FR-010。憲章 V）。先に組んでおいた面・閉じた面・
 * ほかのアプリの後ろにある面・上の面に覆われた面では、始めず、続けない。
 */

/** 開ききったら [work] を始め、開き具合が [until] まで戻るか、ホームを離れたら止める。開き直したら、また始める。 */
internal suspend fun LifecycleOwner.whileOpen(feed: SidePanel, until: Float = 0f, work: suspend () -> Unit) = repeatOnLifecycle(Lifecycle.State.RESUMED) {
    var on = false
    snapshotFlow { feed.shown }.map { v -> on = v >= 1f || on && v > until; on }.distinctUntilChanged().collectLatest { if (it) work() }
}

/** 押した・引いたことで始める [work]。終わる前に閉じるか、ホームを離れたら止めて null。 */
internal suspend fun <T : Any> LifecycleOwner.unlessClosed(feed: SidePanel, work: suspend () -> T): T? = coroutineScope {
    val job = async { work() }
    val closed = launch { snapshotFlow { feed.shown <= 0f }.first { it }; job.cancel() }
    val left = launch { lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.RESUMED) }; job.cancel() }
    try {
        job.await()
    } catch (_: CancellationException) {
        currentCoroutineContext().ensureActive()
        null
    } finally {
        closed.cancel(); left.cancel()
    }
}

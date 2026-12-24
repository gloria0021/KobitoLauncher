package jp.miyavi.android.kobitolauncher.core.ai

import android.content.Context
import com.google.mlkit.common.MlKit
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Candidate
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.withTimeoutOrNull

/** 端末の中の AI の用意。[Unknown] は、確かめられなかった（AICore が古い・一時的な失敗）。 */
enum class ModelStatus { Unsupported, Downloadable, Downloading, Ready, Unknown }

/** 文を作れなかった理由。[Later] は今は使えない（電池の割り当て・裏にいる）ので、次に開いたときに試す。 */
sealed class ModelTrouble : Exception() {
    class Busy : ModelTrouble()
    class Later : ModelTrouble()
    class Refused : ModelTrouble()
}

/** 端末の中の AI。中身を外へ送らない（憲章 IV）。 */
interface LocalModel {
    suspend fun status(): ModelStatus
    /** モデルの取得を頼む。取得するのは AICore で、ランチャーを離れても続く。 */
    suspend fun download(progress: (bytes: Long, total: Long?) -> Unit)
    /** 途中で切れた答えは [ModelTrouble.Refused]。 */
    suspend fun generate(prompt: String, maxTokens: Int): String
    /** AICore とのつながりを放す（次に使うときに、またつなぐ）。 */
    fun close()
}

/**
 * Gemini Nano（ML Kit の Prompt API。AICore が動かす）。選び方は Gerbil（~/Dev/workspace/boards の NanoSummaryClient）と同じで、
 * 試験版 → 安定版 → 版を指定しない既定の順に、すぐ使えるものを取る（AICore の設定によって、版を指定すると見つからない）。
 */
class NanoModel(private val context: Context) : LocalModel {
    private fun make() = listOf(
        lazy { client(ModelReleaseStage.PREVIEW) },
        lazy { client(ModelReleaseStage.STABLE) },
        lazy { start(); Generation.getClient() },
    )
    private var clients = make()
    private var chosen: GenerativeModel? = null

    // ML Kit は起動のときに自分で始まる作りなので、マニフェストで止めて、使うときに始める（憲章 I・IV）
    private fun start() = synchronized(LOCK) { if (!started) { MlKit.initialize(context.applicationContext); started = true } }

    private fun client(stage: Int): GenerativeModel {
        start()
        return Generation.getClient(generationConfig { modelConfig = modelConfig { releaseStage = stage; preference = ModelPreference.FULL } })
    }

    override suspend fun status(): ModelStatus {
        val found = clients.map { c ->
            val s = check(c)
            if (s == ModelStatus.Ready) { chosen = c.value; return s }
            c to s
        }
        // すぐ使えるものが無い: 取得中 → 取得できる の順
        for (want in listOf(ModelStatus.Downloading, ModelStatus.Downloadable)) found.firstOrNull { it.second == want }?.let { chosen = it.first.value; return want }
        chosen = null
        return if (found.all { it.second == ModelStatus.Unsupported }) ModelStatus.Unsupported else ModelStatus.Unknown
    }

    private suspend fun check(c: Lazy<GenerativeModel>): ModelStatus = try {
        when (c.value.checkStatus()) {
            FeatureStatus.AVAILABLE -> ModelStatus.Ready
            FeatureStatus.DOWNLOADING -> ModelStatus.Downloading
            FeatureStatus.DOWNLOADABLE -> ModelStatus.Downloadable
            else -> ModelStatus.Unsupported
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GenAiException) {
        if (e.errorCode in UNSUPPORTED) ModelStatus.Unsupported else ModelStatus.Unknown
    } catch (_: Exception) {
        ModelStatus.Unknown
    }

    private suspend fun model(): GenerativeModel = chosen ?: run { status(); chosen ?: throw ModelTrouble.Later() }

    override suspend fun download(progress: (Long, Long?) -> Unit) {
        var total: Long? = null
        model().download().collectUntilQuiet(DOWNLOAD_QUIET_MS) {
            when (it) {
                is DownloadStatus.DownloadStarted -> { total = it.bytesToDownload.takeIf { n -> n > 0 }; progress(0, total) }
                is DownloadStatus.DownloadProgress -> progress(it.totalBytesDownloaded, total)
                is DownloadStatus.DownloadFailed -> throw it.e
                else -> Unit
            }
        }
    }

    override suspend fun generate(prompt: String, maxTokens: Int): String {
        try {
            val answer = model().generateContent(generateContentRequest(TextPart(prompt)) { maxOutputTokens = maxTokens }).candidates.firstOrNull() ?: throw ModelTrouble.Refused()
            if (answer.finishReason == Candidate.FinishReason.MAX_TOKENS) throw ModelTrouble.Refused()
            return answer.text
        } catch (e: GenAiException) {
            throw when (e.errorCode) {
                GenAiException.ErrorCode.BUSY -> ModelTrouble.Busy()
                GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED, GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED,
                GenAiException.ErrorCode.NOT_AVAILABLE, GenAiException.ErrorCode.NEEDS_SYSTEM_UPDATE, GenAiException.ErrorCode.AICORE_INCOMPATIBLE,
                -> ModelTrouble.Later()
                else -> ModelTrouble.Refused()
            }
        }
    }

    override fun close() { clients.forEach { if (it.isInitialized()) it.value.close() }; clients = make(); chosen = null }

    private companion object {
        val LOCK = Any()
        var started = false
        const val DOWNLOAD_QUIET_MS = 120_000L
        /** 「この端末・この版には無い」（606 は AICore が返す FEATURE_NOT_FOUND）。 */
        val UNSUPPORTED = setOf(GenAiException.ErrorCode.NOT_SUPPORTED, GenAiException.ErrorCode.NOT_AVAILABLE, 606)
    }
}

/** 知らせが [quietMs] 途切れたら、待つのをやめる（取得そのものは AICore が続ける）。 */
private suspend fun <T> Flow<T>.collectUntilQuiet(quietMs: Long, onEvent: (T) -> Unit) = coroutineScope {
    val events = produceIn(this)
    try {
        while (true) {
            val e = withTimeoutOrNull(quietMs) { events.receiveCatching() } ?: break
            if (e.isClosed) { e.exceptionOrNull()?.let { throw it }; break }
            onEvent(e.getOrThrow())
        }
    } finally {
        events.cancel()
    }
}

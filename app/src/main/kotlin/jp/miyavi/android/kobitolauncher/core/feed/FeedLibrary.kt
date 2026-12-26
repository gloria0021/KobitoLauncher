package jp.miyavi.android.kobitolauncher.core.feed

import androidx.compose.runtime.staticCompositionLocalOf
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import kotlinx.coroutines.flow.StateFlow

/** 用意した画像の出どころ。 */
interface FeedPhotos {
    /** もう読めている画像（無ければ null）。 */
    fun peek(key: String): FeedPictures.Photo?
    suspend fun load(key: String): FeedPictures.Photo?
}

/**
 * フィードの面が使う、記事の出どころ。ふだんは [FeedRepository]。準備の見本（specs/006-first-run）では、通信も保存もしない作り物に
 * 差し替えて、同じ面をそのまま動かす。
 */
interface FeedLibrary {
    val pictures: FeedPhotos
    val consent: StateFlow<Boolean?>
    val cache: StateFlow<FeedCache?>
    suspend fun ready(): FeedCache
    suspend fun tend(always: Boolean = false)
    suspend fun refresh(force: Boolean): FeedRepository.Refreshed
    suspend fun prepare(wanted: StateFlow<List<String>>, settings: LauncherSettings)
    suspend fun fetchIcons(sites: List<FeedSite>)
    suspend fun setSaved(article: FeedArticle, saved: Boolean)
    suspend fun markRead(id: String)
}

/** 面の中の部品が読む画像の出どころ。null ならふだんの [FeedRepository.pictures]。 */
val LocalFeedPhotos = staticCompositionLocalOf<FeedPhotos?> { null }

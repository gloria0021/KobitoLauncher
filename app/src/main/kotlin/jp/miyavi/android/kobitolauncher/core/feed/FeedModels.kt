package jp.miyavi.android.kobitolauncher.core.feed

import kotlinx.serialization.Serializable

/** 1 つの記事（specs/002-original-feed）。[id] は記事の場所を正規化したもの。[site] は `FeedSite.url`。 */
@Serializable
data class FeedArticle(
    val id: String,
    val site: String,
    /** サイトを外した後も、保存した記事に名前を出せるように持つ。 */
    val siteName: String,
    val title: String,
    /** 配られた文（文字だけ）。無ければ、記事のページの短い説明で補う。 */
    val summary: String = "",
    val link: String,
    val time: Long,
    /** フィードの中にあった画像の場所。 */
    val feedImage: String? = null,
    val saved: Boolean = false,
    val read: Boolean = false,
    /** 画像の用意の結果。null はまだ調べていない（一覧では、画像の場所に光が流れる）。 */
    val picture: FeedPicture? = null,
    /** [summary] は、記事のページの説明で補ったもの（決まり文句だと分かったら外す）。 */
    val added: Boolean = false,
    /** 利用者が一覧から消した（マスター指定 2026-12-25）。7 日で片付くまで覚えておき、更新でまた出さない。保存していれば、保存の一覧には残る。 */
    val hidden: Boolean = false,
)

/**
 * 用意した画像。[key] は手元のファイルの名前（null は画像なし）。[fromPage] は記事のページから補ったもの。
 * [retry] は、圏外・設定などで調べられなかっただけなので、次の更新で試し直す。
 */
@Serializable
data class FeedPicture(val key: String? = null, val fromPage: Boolean = false, val retry: Boolean = false)

/** サイトごとの更新の様子。 */
@Serializable
data class FeedSiteStatus(
    val etag: String? = null,
    val lastModified: String? = null,
    val lastOk: Long = 0,
    val failures: Int = 0,
    /** 画像の縁の特徴（新しいもの順）。見出しを文字にしただけの画像を見分ける（[FeedPictures]）。 */
    val edges: List<String> = emptyList(),
    /** このサイトのどの記事のページにも書いてある決まり文句（新しいもの順）。説明には使わない。 */
    val stock: List<String> = emptyList(),
    /** このサイトの画像は、どれも同じ型（見出しの文字だけ）だった。 */
    val template: Boolean = false,
    /** サイトのアイコンの手元のファイルの名前（取れなければ null）と、最後に調べた時刻。 */
    val icon: String? = null,
    val iconAt: Long = 0,
    /** フィードが知らせている、サイトのページ。 */
    val home: String? = null,
)

/** 手元に持つフィードの全部（1 つのファイル。設定ではないのでバックアップには入れない）。 */
@Serializable
data class FeedCache(
    val articles: List<FeedArticle> = emptyList(),
    val status: Map<String, FeedSiteStatus> = emptyMap(),
    val refreshedAt: Long = 0,
)

/** フィードの面をホームから引き出す相手（オリジナルと Neo Feed で共通）。 */
interface FeedSurface {
    /** 引き出せる。 */
    val ready: Boolean
    /** 出ている割合（0〜1）。毎フレーム変わるので graphicsLayer などのラムダの中で読む。 */
    val progress: Float
    fun startScroll()
    fun scrollTo(progress: Float)
    /** 離した。[velocity] は開く向きが正（面の幅 / 秒）。 */
    fun endScroll(velocity: Float)
    /** 開いていれば閉じる。開いていたかを返す。 */
    fun close(animate: Boolean): Boolean
}

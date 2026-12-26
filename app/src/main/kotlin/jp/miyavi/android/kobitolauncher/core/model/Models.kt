package jp.miyavi.android.kobitolauncher.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 起動できるアプリの識別子。`user` は UserManager のシリアル番号（本ランチャーは自分のプロファイルだけを扱う）。 */
@Serializable
data class AppKey(val packageName: String, val className: String, val user: Long = 0)

@Serializable
data class Cell(val x: Int, val y: Int)

@Serializable
data class Span(val w: Int = 1, val h: Int = 1)

/** ホーム・ドック・フォルダに置く要素（data-model.md）。 */
@Serializable
sealed interface HomeItem {
    val id: Long
    val cell: Cell
    val span: Span get() = Span()
    fun moved(to: Cell): HomeItem
}

/** フォルダに入れられる要素（アプリとショートカット）。 */
@Serializable
sealed interface LeafItem : HomeItem

@Serializable
@SerialName("app")
data class AppItem(override val id: Long, val app: AppKey, override val cell: Cell = Cell(0, 0)) : LeafItem {
    override fun moved(to: Cell) = copy(cell = to)
}

@Serializable
@SerialName("shortcut")
data class ShortcutItem(
    override val id: Long,
    val packageName: String,
    val shortcutId: String,
    val user: Long = 0,
    override val cell: Cell = Cell(0, 0),
) : LeafItem {
    override fun moved(to: Cell) = copy(cell = to)
}

@Serializable
@SerialName("widget")
data class WidgetItem(
    override val id: Long,
    val appWidgetId: Int,
    /** 提供元の `ComponentName.flattenToString()`。 */
    val provider: String,
    override val cell: Cell,
    override val span: Span,
    /** 使っていない（台は常に敷く。2026-12-18）。古い保存・バックアップを読めるように残す。 */
    val glassPlate: Boolean = true,
    /** 重ねたほかのウィジェット（スタック。上下のスワイプで切り替え、最後の次は最初に戻る。同じ大きさだけ。マスター指定 2026-12-20）。 */
    val stack: List<WidgetItem> = emptyList(),
) : HomeItem {
    override fun moved(to: Cell) = copy(cell = to)

    /** スタックの全部（先頭が自分）。1 つだけならスタックではない。 */
    val members: List<WidgetItem> get() = if (stack.isEmpty()) listOf(this) else listOf(copy(stack = emptyList())) + stack

    /** 大きさを変える（スタックは全部そろえる）。 */
    fun resized(span: Span) = copy(span = span, stack = stack.map { it.copy(span = span) })

    /** まだ結び付けていない（バックアップから戻した）か。ホームに戻ったときに結び直す。 */
    val unbound: Boolean get() = appWidgetId < 0

    companion object {
        /** 結び付ける前の ID（バックアップから戻した直後）。 */
        const val UNBOUND = -1

        /** [members] を 1 つのスタックにまとめる（場所と大きさは [at] のもの）。空なら null、1 つならただのウィジェット。 */
        fun stackOf(members: List<WidgetItem>, at: WidgetItem): WidgetItem? {
            val flat = members.flatMap { it.members }
            val head = flat.firstOrNull() ?: return null
            return head.copy(cell = at.cell, span = at.span, stack = flat.drop(1).map { it.copy(cell = at.cell, span = at.span) })
        }
    }
}

@Serializable
@SerialName("folder")
data class FolderItem(
    override val id: Long,
    val name: String = "",
    val contents: List<LeafItem>,
    override val cell: Cell = Cell(0, 0),
    /** 大（2×2。中のアプリを直接開ける）。小は 1×1。ドックでは小だけ（マスター指定 2026-12-18）。 */
    val large: Boolean = false,
) : HomeItem {
    override val span: Span get() = if (large) LARGE_SPAN else Span()
    override fun moved(to: Cell) = copy(cell = to)

    companion object {
        val LARGE_SPAN = Span(2, 2)
    }
}

@Serializable
data class Page(val id: Long, val items: List<HomeItem> = emptyList())

/** ホームの配置。ドックの要素の位置は `dock` の番号（`cell` は使わない）。 */
@Serializable
data class HomeLayout(
    val version: Int = 1,
    val pages: List<Page> = listOf(Page(1)),
    val dock: List<HomeItem?> = List(4) { null },
    /** 新しい要素の番号の元。 */
    val nextId: Long = 2,
) {
    fun allItems(): Sequence<HomeItem> = pages.asSequence().flatMap { it.items } + dock.asSequence().filterNotNull()

    /** ページのウィジェットを、スタックの中も含めて 1 つずつ。 */
    fun widgets(): Sequence<WidgetItem> = pages.asSequence().flatMap { it.items }.filterIsInstance<WidgetItem>().flatMap { it.members }
}

enum class SurfaceKind { None, Blur, Glass }
enum class GlassKind { Glass, Blur }
/**
 * アプリのアイコンの形（マスター指定 2026-12-20）。通常はアプリの絵のまま（アダプティブアイコンは端末の形、
 * 形を持たない絵やアイコンパックの絵は切り抜かずにそのまま）。サークル・スクエアはその形にそろえる。
 */
enum class IconShape { Normal, Circle, Square }

/**
 * 1 つのアプリのアイコンの差し替え（マスター指定 2026-12-20）。[pack] と [drawable] ならアイコンパックの中の絵、
 * [image] なら写真から選んだ絵（手元のファイル。値は保存した時刻で、絵が変わったことの印。バックアップには入れない）。
 */
@Serializable
data class IconOverride(val pack: String? = null, val drawable: String? = null, val image: Long? = null)

/** アイコンの見た目（マスター指定 2026-12-18）。通常はアプリの色、ミニマルはテーマの色、透過効果はガラスの台に印だけを載せる。 */
/**
 * アイコンの見た目。AI Era はアプリの絵のまま、色ごとの部分に同じ色のグラデーションと柔らかい明かりをかける
 * （マスター指定 2026-12-20。[jp.miyavi.android.kobitolauncher.core.icons.AiEraTone]）。一時期あった「くすみ」（Muted）の保存は AI Era として読む。
 */
@Serializable
enum class IconStyle {
    Normal,
    Minimal,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.json.JsonNames("Muted")
    AiEra,
    Glass,
}
enum class BadgeStyle { Count, Dot, None }

/** ドック・アプリ一覧の背景（FR-039）。 */
@Serializable
data class SurfaceStyle(
    val kind: SurfaceKind,
    /** 0〜10。 */
    val strength: Int,
    /** 0〜48dp。 */
    val cornerDp: Int,
    /** 0〜100%。 */
    val opacity: Int,
)

/** アイコンと名前の大きさ（ホームとドックで別。FR-037・038）。 */
@Serializable
data class ItemAppearance(
    /** 70〜130%。 */
    val iconScale: Int = 100,
    /** 80〜130%。 */
    val labelScale: Int = 100,
    val showLabel: Boolean = true,
)

@Serializable
data class HapticSettings(
    val grab: Boolean = true,
    val drop: Boolean = true,
    val threshold: Boolean = true,
    val detent: Boolean = true,
    val toggle: Boolean = true,
)

/** ランチャーの色（マスター指定 2026-12-18）。透過効果の色味もここから作る。 */
@Serializable
enum class ColorTheme { Dynamic, Standard, Custom }

/** ダークモード（マスター指定 2026-12-18）。自動は端末の設定に従う。 */
@Serializable
enum class DarkMode { Auto, Light, Dark }

/**
 * フィードの出どころ。オリジナル（ランチャーが自分で作る。specs/002-original-feed）に固定で、設定では選べない（マスター指定 2026-12-24）。
 * Neo Feed につなぐコードは残してある（[LauncherSettings.neoFeedOffered]）。
 */
@Serializable
enum class FeedSource { Original, NeoFeed }

/** フィードの表示方法。マガジンは大小の緩急、リストは小さな行だけ（マスター選択 2026-12-23）。 */
@Serializable
enum class FeedLayout { Magazine, List }

/** フィード/カレンダーのアニメーション: ホームから隣の面への出方（マスター選択 2026-12-24）。標準（段ごとに入れ替わる）・クッキー（形が開く）・流体（弾む縁で押し出す）。 */
@Serializable
enum class FeedEntrance { Rows, Bloom, Edge }

/** カレンダーのビューの見せ方。タイムラインは 1 本の線、日ビューは時刻の目盛り。 */
@Serializable
enum class CalendarViewMode { Timeline, Day }

/**
 * ビューに出すカレンダーの選び方。初めは [Visible]（カレンダーのアプリで表示にしてあるもの。マスター選択 2026-12-24）で、設定で 1 つでも触ると [Chosen]。
 * [Primary] と [All] は、初めの試作で作ったビューを読むために残す。
 */
@Serializable
enum class CalendarPick { Primary, All, Chosen, Visible }

/** カレンダーのビュー 1 つ（上下のスワイプで切り替える）。[calendars] は CalendarInfo.key。[name] が空なら、見せ方の名前を出す。 */
@Serializable
data class CalendarView(
    val id: String,
    val name: String = "",
    val mode: CalendarViewMode = CalendarViewMode.Timeline,
    val pick: CalendarPick = CalendarPick.Visible,
    val calendars: Set<String> = emptySet(),
    val startHour: Int = 8,
    val endHour: Int = 21,
    /** 日ビューの時刻と罫線を何時間ごとに出すか（1〜3）。 */
    val gridHours: Int = 2,
)

/** 登録したサイト。[url] はフィードの場所（これで見分ける）、[home] はサイトの場所。 */
@Serializable
data class FeedSite(val url: String, val name: String, val home: String? = null)

@Serializable
data class LauncherSettings(
    val colorTheme: ColorTheme = ColorTheme.Dynamic,
    /** ランチャーの明暗。ウィジェットもこの明暗で描かれる（アプリ単位の夜のモード）。 */
    val darkMode: DarkMode = DarkMode.Auto,
    /** ランチャーの文字のフォント（Google Fonts の名前）。null は端末のフォント（マスター指定 2026-12-18）。 */
    val fontFamily: String? = null,
    /** カスタムの種の色（ARGB）。まだ選んでいなければ null。 */
    val customSeedArgb: Int? = null,
    /**
     * 透過効果を使うか。オフならどの面も透かさず、Android 標準の M3 の面の色でベタ塗りする。
     * 壁紙の「壁紙をぼかす」はそのまま効く（マスター指定 2026-12-21）。新しく入れたときはオフ（[FRESH_INSTALL]）。
     * ここの既定（オン）は、項目の無い前の版の保存を読むためのもの。
     */
    val translucency: Boolean = true,
    val glassKind: GlassKind = GlassKind.Glass,
    /** 透過効果の強さ（0〜10）。全部の面（ドック・アプリ一覧を含む）で共通（マスター指定 2026-12-18）。 */
    /** ガラスの強さ（0〜10。既定 8。マスター指定 2026-12-18）。 */
    val glassStrength: Int = DEFAULT_GLASS_KIND_STRENGTH,
    /** ぼかしの強さ（0〜10。既定 5。種類ごとに覚える。マスター指定 2026-12-18）。 */
    val blurKindStrength: Int = DEFAULT_BLUR_KIND_STRENGTH,
    /**
     * 使っていない（種類ごとに固定。Glass.kt の fixedCommonOpacity）。古い保存を読めるように残す。
     * 共通の面（検索のピル・メニュー・フォルダ・シート）の不透明度（%）。メニューの値で、ほかの面は決めた比のまま一緒に変わる
     * （既定 80 で AGENTS.md 2.7 の表どおり。マスター指定 2026-12-18）。
     */
    val glassOpacity: Int = DEFAULT_GLASS_OPACITY,
    /** 透過効果の不透明度（%。メニューの値。種類ごと。マスター指定 2026-12-18）。 */
    val glassKindOpacity: Int = DEFAULT_GLASS_KIND_OPACITY,
    val blurKindOpacity: Int = DEFAULT_BLUR_KIND_OPACITY,
    val iconShape: IconShape = IconShape.Circle,
    /** 古い保存を読むために残す（[iconStyle] が無いときだけ使う）。 */
    val themedIcons: Boolean = false,
    /** アイコンの見た目。null は古い保存（[themedIcons] から決める）。 */
    val iconStyle: IconStyle? = null,
    /**
     * アイコンの適用範囲が「ホームのみ」か。アプリ一覧は、見た目（ミニマルなど）だけ通常にする。形はいつもホームと同じ
     * （既定は「全て」。マスター指定 2026-12-24。一度、形も含めたが、見た目だけに戻した）。
     */
    val drawerPlainIcons: Boolean = false,
    val badgeStyle: BadgeStyle = BadgeStyle.Count,
    val columns: Int = 4,
    val rows: Int = 6,
    val home: ItemAppearance = ItemAppearance(),
    val dockSize: Int = 4,
    val dock: ItemAppearance = ItemAppearance(showLabel = false),
    val dockSurface: SurfaceStyle = SurfaceStyle(SurfaceKind.Glass, strength = 6, cornerDp = 28, opacity = 20),
    /**
     * ドックの背景（面）を描くか。オフならアイコンを壁紙の上にそのまま並べる。検索のピルの面は残す（マスター指定 2026-12-21）。
     * 新しく入れたときはオフ（[FRESH_INSTALL]）。ここの既定（オン）は、項目の無い前の版の保存を読むためのもの。
     */
    val dockBackground: Boolean = true,
    val drawerSurface: SurfaceStyle = SurfaceStyle(SurfaceKind.Blur, strength = 8, cornerDp = 28, opacity = 60),
    val layoutLocked: Boolean = false,
    val haptics: HapticSettings = HapticSettings(),
    val wallpaperDim: Int = 0,
    val wallpaperBlur: Int = 0,
    val dimOnlyInDark: Boolean = false,
    /** ホームのドックの下の検索欄（マスター指定 2026-12-18）。 */
    val showSearchPill: Boolean = true,
    /** ウィジェットの背景を 50% にして、後ろに透過効果を見せる（マスター指定 2026-12-18）。 */
    val widgetTranslucent: Boolean = true,
    /** ウィジェットの文字にも、選んだフォント（[fontFamily]）を当てる（既定オフ。マスター指定 2026-12-18）。 */
    val widgetCustomFont: Boolean = false,
    /** そのときのウィジェットの背景の不透明度（%。0〜100、既定 50。マスター指定 2026-12-18）。 */
    val widgetOpacity: Int = 50,
    /** ページを送ると壁紙も横にずれる（マスター指定 2026-12-18）。 */
    val wallpaperScroll: Boolean = true,
    /**
     * アプリのアイコンを上へスワイプしたときに開く別のアプリ（キーは「パッケージ名/クラス名」。マスター指定 2026-12-18）。
     * 割り当てたアイコンは、上へのスワイプでアプリ一覧ではなくそのアプリを開く。
     */
    val swipeApps: Map<String, AppKey> = emptyMap(),
    /**
     * アプリの名前の上書き（キーは「パッケージ名/クラス名」。マスター指定 2026-12-20）。ランチャーの中だけで変わり、
     * ホーム・ドック・フォルダ・アプリ一覧・検索の全部に効く。元の名前でも検索できる（[jp.miyavi.android.kobitolauncher.core.apps.AppLabels]）。
     */
    val appLabels: Map<String, String> = emptyMap(),
    /**
     * アプリ一覧の先頭にピン留めしたアプリ（「パッケージ名/クラス名」。並びの順。マスター指定 2026-12-22）。
     * 並びは [jp.miyavi.android.kobitolauncher.core.apps.DrawerPins] で作る。
     */
    val drawerPins: List<String> = emptyList(),
    /** 全部のアイコンに当てるアイコンパック（パッケージ名。null はアプリのアイコン。マスター指定 2026-12-20）。 */
    val iconPack: String? = null,
    /** アプリごとのアイコンの差し替え（キーは「パッケージ名/クラス名」）。全体のパックより先に当てる。 */
    val iconOverrides: Map<String, IconOverride> = emptyMap(),
    /** ホームの 1 ページ目の左にフィードを出すか（既定オフ。マスター指定 2026-12-23）。 */
    val feedEnabled: Boolean = false,
    val feedSource: FeedSource = FeedSource.Original,
    /** 登録したサイト（並びの順。バックアップに入る。通信の許可は端末ごとなので入れない。LauncherStore の feedConsent）。 */
    val feedSites: List<FeedSite> = emptyList(),
    val feedLayout: FeedLayout = FeedLayout.Magazine,
    val feedEntrance: FeedEntrance = FeedEntrance.Rows,
    /** フィードに画像が無い記事を、記事のページの共有用の画像と説明で補う（マスター指定 2026-12-23）。 */
    val feedFillImages: Boolean = true,
    val feedMutedWords: List<String> = emptyList(),
    /** 読んだ記事を一覧に出さない（フィードの目のボタン。既定オフ。マスター指定 2026-12-25）。保存した記事だけを見ているときは効かない。 */
    val feedHideRead: Boolean = false,
    /** 端末の言語でない記事を、端末の中の AI で訳す（対応機種だけ。既定オフ。マスター指定 2026-12-24）。 */
    val feedTranslate: Boolean = false,
    /** ホームの隣にカレンダーを出すか（既定オフ。端末の許可が無ければ、オンでも出ない）。 */
    val calendarEnabled: Boolean = false,
    /** フィードの手前（ホームのすぐ隣）に出すか。オフならフィードの奥（マスター指定 2026-12-24。既定オン）。 */
    val calendarBeforeFeed: Boolean = true,
    val calendarViews: List<CalendarView> = DEFAULT_CALENDAR_VIEWS,
    /** 予定の文字の大きさ（80〜130%）と、日ビューの予定の角丸（0〜12dp）。 */
    val calendarTextScale: Int = 100,
    val calendarCorner: Int = 6,
    /** 変えたカレンダーの色（鍵は CalendarInfo.key、値は ARGB）。 */
    val calendarColors: Map<String, Int> = emptyMap(),
    val gestureNotifications: Boolean = false,
    val gestureDoubleTapLock: Boolean = false,
) {
    companion object {
        /** 初めのビュー。同じ予定を、2 つの見せ方で（名前は見せ方の名前になる）。[FRESH_INSTALL] が使うので、それより先に作る。 */
        val DEFAULT_CALENDAR_VIEWS = listOf(
            CalendarView("timeline", mode = CalendarViewMode.Timeline),
            CalendarView("day", mode = CalendarViewMode.Day),
        )
        /** Neo Feed を使えるようにするか。オフの間は、前に選んでいた人もオリジナルに読み替える。試験だけがオンにする。 */
        @kotlin.jvm.Volatile var neoFeedOffered = false
        /**
         * 新しく入れたときの設定（透過効果オフ。オンにして初めて使う。ドックの背景もオフ。マスター指定 2026-12-21）。
         * 前の版から上げた人は、保存に無い項目をクラスの既定（どちらもオン）で読むので見た目が変わらない。
         * 透過効果の種類は、オンにしたときにぼかしから始まる（マスター指定 2026-12-26。クラスの既定はガラスのまま）。
         */
        val FRESH_INSTALL = LauncherSettings(translucency = false, dockBackground = false, glassKind = GlassKind.Blur)
        /** 以前 APK に入れていたフォントの名前（保存に残っていたら端末のフォントに戻す）。 */
        const val REMOVED_BUILTIN_FONT = "LINE Seed JP"
        val COLUMNS = 4..6
        val ROWS = 6..8
        val DOCK_SIZE = 4..6
        val ICON_SCALE = 70..130
        val LABEL_SCALE = 80..130
        val STRENGTH = 0..10
        val CORNER = 0..48
        val OPACITY = 0..100
        const val DEFAULT_GLASS_OPACITY = 80
        /** 種類ごとの不透明度の既定（今まで固定にしていた値）。 */
        const val DEFAULT_GLASS_KIND_OPACITY = 10
        const val DEFAULT_BLUR_KIND_OPACITY = 30
        /** 種類ごとの強さの既定（マスター指定 2026-12-18: ガラス 8・10%、ぼかし 5・30%）。 */
        const val DEFAULT_GLASS_KIND_STRENGTH = 8
        const val DEFAULT_BLUR_KIND_STRENGTH = 5
        val WALLPAPER_DIM = 0..60
        val WALLPAPER_BLUR = 0..10
        const val FEED_SITES_MAX = 100
        const val CALENDAR_VIEWS_MAX = 6
        const val CALENDAR_NAME_MAX = 20
        val CALENDAR_CORNER = 0..12
        val CALENDAR_GRID = 1..3
        const val FEED_NAME_MAX = 60
        /** アプリの名前の上書きの長さの上限。 */
        const val APP_LABEL_MAX = 40
    }

    /** 範囲の外の値（古いバックアップなど）を丸める。 */
    /** 壁紙のシートで決めるもの（透過効果のオン・オフと種類・強さ・不透明度、壁紙のぼかし）だけを [from] から移す。 */
    fun withLookOf(from: LauncherSettings) = copy(
        translucency = from.translucency, glassKind = from.glassKind,
        glassStrength = from.glassStrength, blurKindStrength = from.blurKindStrength,
        glassKindOpacity = from.glassKindOpacity, blurKindOpacity = from.blurKindOpacity,
        wallpaperBlur = from.wallpaperBlur,
    )

    /** 今の種類の透過効果の強さ（0〜10）。 */
    val commonStrength: Int get() = if (glassKind == GlassKind.Glass) glassStrength else blurKindStrength

    /** 今の種類の透過効果の不透明度（%）。 */
    val commonOpacity: Int get() = if (glassKind == GlassKind.Glass) glassKindOpacity else blurKindOpacity

    /** 今のアイコンの見た目（古い保存は「ミニマルアイコン」のスイッチから）。 */
    val effectiveIconStyle: IconStyle get() = iconStyle ?: if (themedIcons) IconStyle.Minimal else IconStyle.Normal

    /** アプリ一覧のアイコンの見た目（形は、いつもホームと同じ [iconShape]）。 */
    val drawerIconStyle: IconStyle get() = if (drawerPlainIcons) IconStyle.Normal else effectiveIconStyle

    fun sanitized(): LauncherSettings = copy(
        feedSource = if (neoFeedOffered) feedSource else FeedSource.Original,
        // 内蔵していた LINE Seed JP は外した（マスター指定 2026-12-19）。選んでいたら端末のフォントに戻す
        fontFamily = fontFamily?.takeUnless { it == REMOVED_BUILTIN_FONT },
        glassStrength = glassStrength.coerceIn(STRENGTH),
        blurKindStrength = blurKindStrength.coerceIn(STRENGTH),
        glassOpacity = glassOpacity.coerceIn(OPACITY),
        glassKindOpacity = glassKindOpacity.coerceIn(OPACITY),
        blurKindOpacity = blurKindOpacity.coerceIn(OPACITY),
        widgetOpacity = widgetOpacity.coerceIn(OPACITY),
        columns = columns.coerceIn(COLUMNS),
        rows = rows.coerceIn(ROWS),
        dockSize = dockSize.coerceIn(DOCK_SIZE),
        home = home.sanitized(),
        dock = dock.sanitized(),
        dockSurface = dockSurface.sanitized(allowNone = true),
        drawerSurface = drawerSurface.sanitized(allowNone = false),
        wallpaperDim = wallpaperDim.coerceIn(WALLPAPER_DIM),
        wallpaperBlur = wallpaperBlur.coerceIn(WALLPAPER_BLUR),
        appLabels = appLabels.mapValues { it.value.trim().take(APP_LABEL_MAX) }.filterValues { it.isNotEmpty() },
        drawerPins = drawerPins.distinct(),
        feedSites = feedSites.filter { it.url.startsWith("https://") }.distinctBy { it.url }.take(FEED_SITES_MAX).map { it.copy(name = it.name.trim().take(FEED_NAME_MAX).ifEmpty { it.url }) },
        calendarViews = calendarViews.distinctBy { it.id }.take(CALENDAR_VIEWS_MAX).map { it.sanitized() }.ifEmpty { DEFAULT_CALENDAR_VIEWS },
        calendarTextScale = calendarTextScale.coerceIn(LABEL_SCALE),
        calendarCorner = calendarCorner.coerceIn(CALENDAR_CORNER),
        feedMutedWords = feedMutedWords.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
    )
}

private fun CalendarView.sanitized(): CalendarView {
    val from = startHour.coerceIn(0, 23)
    return copy(name = name.trim().take(LauncherSettings.CALENDAR_NAME_MAX), startHour = from, endHour = endHour.coerceIn(from + 1, 24), gridHours = gridHours.coerceIn(LauncherSettings.CALENDAR_GRID))
}

private fun ItemAppearance.sanitized() = copy(
    iconScale = iconScale.coerceIn(LauncherSettings.ICON_SCALE),
    labelScale = labelScale.coerceIn(LauncherSettings.LABEL_SCALE),
)

private fun SurfaceStyle.sanitized(allowNone: Boolean) = copy(
    kind = if (!allowNone && kind == SurfaceKind.None) SurfaceKind.Blur else kind,
    strength = strength.coerceIn(LauncherSettings.STRENGTH),
    cornerDp = cornerDp.coerceIn(LauncherSettings.CORNER),
    opacity = opacity.coerceIn(LauncherSettings.OPACITY),
)

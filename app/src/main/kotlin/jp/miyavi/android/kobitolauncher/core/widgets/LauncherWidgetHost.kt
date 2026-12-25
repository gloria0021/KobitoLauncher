package jp.miyavi.android.kobitolauncher.core.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Process

/** アプリごとにまとめたウィジェットの一覧（選ぶ画面用）。 */
/**
 * アプリごとのウィジェット。名前と検索に使う形は一覧を作るときに 1 回だけ用意する（入力のたびに画面の処理の中で
 * 取り直していた。コードレビュー 2026-12-19）。
 */
data class WidgetProviderGroup(
    val packageName: String,
    val appLabel: String,
    val providers: List<AppWidgetProviderInfo>,
    /** ウィジェットの名前（提供元の `flattenToString()` → 名前）。 */
    val labels: Map<String, String> = emptyMap(),
    /** 検索に使う形（アプリ名と、ウィジェットごとの名前）。 */
    val appKey: String = "",
    val keys: Map<String, String> = emptyMap(),
)

/**
 * ウィジェットを置く・描く・消す（research R7）。ホストの ID は 1 つ。
 * 許可（BIND_APPWIDGET）はシステムだけのものなので、結び付けられないときは利用者に許可を求める画面を通す。
 */
class LauncherWidgetHost(private val context: Context) {
    private val manager = AppWidgetManager.getInstance(context)
    val host: AppWidgetHost = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
            LauncherAppWidgetHostView(context)
    }

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun deleteId(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    /** 確認なしで結び付けられれば true。false なら ACTION_APPWIDGET_BIND で許可を求める。 */
    fun bindIfAllowed(id: Int, provider: ComponentName): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, Process.myUserHandle(), provider, null)

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    fun createView(viewContext: Context, id: Int): LauncherAppWidgetHostView? {
        val info = info(id) ?: return null
        return host.createView(viewContext, id, info) as? LauncherAppWidgetHostView
    }

    fun providerGroups(): List<WidgetProviderGroup> {
        val pm = context.packageManager
        return manager.getInstalledProvidersForProfile(Process.myUserHandle())
            .groupBy { it.provider.packageName }
            .map { (pkg, list) ->
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                val labels = list.associate { it.provider.flattenToString() to it.loadLabel(pm) }
                WidgetProviderGroup(
                    pkg, label, list.sortedBy { labels[it.provider.flattenToString()] },
                    labels = labels,
                    appKey = jp.miyavi.android.kobitolauncher.core.search.SearchMatcher.normalize(label),
                    keys = labels.mapValues { jp.miyavi.android.kobitolauncher.core.search.SearchMatcher.normalize(it.value) },
                )
            }
            .sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.JAPANESE)) { it.appLabel })
    }

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    companion object {
        private const val HOST_ID = 1024
    }
}

/**
 * 長押しを拾うホストビュー。ウィジェットの中のボタンより先に長押しを見て、成立したら子への入力を取り消す
 * （ドラッグとメニューはランチャーが扱う）。
 */
class LauncherAppWidgetHostView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: ((x: Float, y: Float) -> Unit)? = null
    /** 押した（長押し・スクロールでない）。 */
    var onTap: (() -> Unit)? = null
    private var movedBeyondSlop = false

    /**
     * 「ウィジェットに透過効果を適用する」（マスター指定 2026-12-18）。ウィジェットの背景（android:id/background。
     * Android 12 以降の作法、Glance の appWidgetBackground も同じ）だけを不透明度 50% にし、文字やアイコンは変えない。
     */
    var translucent: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            applyTranslucency()
        }

    /** 透過効果のときの背景の不透明度（0〜255）。 */
    var translucentAlpha: Int = DEFAULT_TRANSLUCENT_ALPHA
        set(value) {
            val v = value.coerceIn(0, 255)
            if (field == v) return
            field = v
            applyTranslucency()
        }

    /**
     * 「カスタムフォントを適用」（マスター指定 2026-12-18）。ウィジェットの中の文字の部品（TextView）のフォントだけを差し替える。
     * 太さ・斜体はウィジェットが決めたまま残す。null なら元のフォントに戻す。文字を絵で描くウィジェットには効かない。
     */
    var customTypeface: android.graphics.Typeface? = null
        set(value) {
            if (field === value) return
            field = value
            applyFont(force = true)
        }

    /** 中身が組み直された・スクロールで行が足されたときに、新しい文字の部品へ当てる。 */
    private val fontObserver = android.view.ViewTreeObserver.OnGlobalLayoutListener { applyFont(force = false) }
    private val scrollObserver = android.view.ViewTreeObserver.OnScrollChangedListener { applyFont(force = false) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached.add(this)
        viewTreeObserver.addOnGlobalLayoutListener(fontObserver)
        viewTreeObserver.addOnScrollChangedListener(scrollObserver)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(trigger)
        attached.remove(this)
        viewTreeObserver.removeOnGlobalLayoutListener(fontObserver)
        viewTreeObserver.removeOnScrollChangedListener(scrollObserver)
        super.onDetachedFromWindow()
    }

    /**
     * 窓の座標 ([x], [y]) の下で、ウィジェットの中の部品がその向きにまだスクロールできるか（[direction] は正なら下の中身へ、
     * 負なら上の中身へ）。できるならスワイプはウィジェットに渡し、できなければランチャーのジェスチャーにする（Pixel と同じ）。
     */
    private fun scrollsAt(x: Float, y: Float, direction: Int): Boolean {
        if (!isShown) return false
        val loc = IntArray(2)
        getLocationInWindow(loc)
        if (x < loc[0] || y < loc[1] || x >= loc[0] + width || y >= loc[1] + height) return false
        return scrollableUnder(this, x, y, direction, loc)
    }

    private fun scrollableUnder(view: android.view.View, x: Float, y: Float, direction: Int, loc: IntArray): Boolean {
        view.getLocationInWindow(loc)
        if (!view.isShown || x < loc[0] || y < loc[1] || x >= loc[0] + view.width || y >= loc[1] + view.height) return false
        if (view.canScrollVertically(direction)) return true
        if (view is android.view.ViewGroup) for (i in view.childCount - 1 downTo 0) {
            if (scrollableUnder(view.getChildAt(i), x, y, direction, loc)) return true
        }
        return false
    }


    /** [force] でなければ、まだ当てていない部品だけ（毎回全部を当て直さない）。 */
    private fun applyFont(force: Boolean) {
        val custom = customTypeface
        if (custom == null && !force) return
        walkText(this) { tv ->
            val original = tv.getTag(TAG_ORIGINAL_TYPEFACE) as? android.graphics.Typeface
                ?: (tv.typeface ?: android.graphics.Typeface.DEFAULT).also { tv.setTag(TAG_ORIGINAL_TYPEFACE, it) }
            val applied = tv.getTag(TAG_FONT_APPLIED)
            if (custom == null) {
                if (applied != null) {
                    tv.typeface = original
                    // 文字に重ねたフォントの指定を外す
                    (tv.text as? android.text.Spanned)?.let { text ->
                        if (text.getSpans(0, text.length, FontMark::class.java).isNotEmpty()) tv.text = withoutFontMarks(text)
                    }
                }
                tv.setTag(TAG_FONT_APPLIED, null)
                return@walkText
            }
            val text = tv.text
            val spanned = text as? android.text.Spanned
            val marked = spanned != null && spanned.getSpans(0, spanned.length, FontMark::class.java).isNotEmpty()
            if (!force && applied === custom && (spanned == null || marked || !hasFontSpans(spanned))) return@walkText
            // 元の太さと斜体を保つ（見出しの太字などはそのまま）
            tv.typeface = android.graphics.Typeface.create(custom, original.weight.coerceIn(1, 1000), original.isItalic)
            tv.setTag(TAG_FONT_APPLIED, custom)
            // Glance などは文字の中に太さ・フォントの指定（TextAppearanceSpan・TypefaceSpan）を持ち、部品のフォントを上書きする。
            // その上から、同じ太さのフォントの指定を重ねる（後から足した指定が勝つ）
            if (spanned != null && hasFontSpans(spanned)) tv.text = withFont(withoutFontMarks(spanned), custom)
        }
    }

    private fun hasFontSpans(text: android.text.Spanned): Boolean =
        text.getSpans(0, text.length, android.text.style.TextAppearanceSpan::class.java).isNotEmpty() ||
            text.getSpans(0, text.length, android.text.style.TypefaceSpan::class.java).any { it !is FontMark } ||
            text.getSpans(0, text.length, android.text.style.StyleSpan::class.java).isNotEmpty()

    private fun withFont(text: android.text.Spanned, custom: android.graphics.Typeface): CharSequence {
        val out = android.text.SpannableString(text)
        fun mark(start: Int, end: Int, weight: Int, italic: Boolean) {
            if (start >= end) return
            out.setSpan(FontMark(android.graphics.Typeface.create(custom, weight.coerceIn(1, 1000), italic)), start, end, android.text.Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
        }
        for (span in text.getSpans(0, text.length, android.text.style.TextAppearanceSpan::class.java)) {
            val bold = span.textStyle and android.graphics.Typeface.BOLD != 0
            val weight = if (span.textFontWeight > 0) span.textFontWeight else if (bold) BOLD_WEIGHT else NORMAL_WEIGHT
            mark(text.getSpanStart(span), text.getSpanEnd(span), weight, span.textStyle and android.graphics.Typeface.ITALIC != 0)
        }
        for (span in text.getSpans(0, text.length, android.text.style.StyleSpan::class.java)) {
            val bold = span.style and android.graphics.Typeface.BOLD != 0
            val weight = if (span.fontWeightAdjustment != 0) NORMAL_WEIGHT + span.fontWeightAdjustment else if (bold) BOLD_WEIGHT else NORMAL_WEIGHT
            mark(text.getSpanStart(span), text.getSpanEnd(span), weight, span.style and android.graphics.Typeface.ITALIC != 0)
        }
        for (span in text.getSpans(0, text.length, android.text.style.TypefaceSpan::class.java)) {
            if (span is FontMark) continue
            mark(text.getSpanStart(span), text.getSpanEnd(span), span.typeface?.weight ?: NORMAL_WEIGHT, span.typeface?.isItalic == true)
        }
        return out
    }

    private fun withoutFontMarks(text: android.text.Spanned): android.text.Spanned {
        val marks = text.getSpans(0, text.length, FontMark::class.java)
        if (marks.isEmpty()) return text
        val out = android.text.SpannableString(text)
        marks.forEach(out::removeSpan)
        return out
    }

    /** こちらで重ねたフォントの指定（見分けるための印）。 */
    private class FontMark(typeface: android.graphics.Typeface) : android.text.style.TypefaceSpan(typeface)

    private fun walkText(view: android.view.View, block: (android.widget.TextView) -> Unit) {
        if (view is android.widget.TextView) block(view)
        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) walkText(view.getChildAt(i), block)
    }

    /** 背景の位置（このビューの中の px）と形。見つからなければ null。透過効果を背景とぴったり同じ所・同じ形に敷くために使う。 */
    var onBackgroundBounds: ((WidgetBacking?) -> Unit)? = null
    private var reportedBounds: android.graphics.RectF? = null
    /**
     * 形を写し取ったときの背景の絵の印（背景のビュー・その背景の絵・背景いっぱいの画像の絵・大きさ）。中身の文字だけの更新
     * （時計など）では変わらないので、そのときは写し直さない（毎回 UI スレッドで約 1MB を使っていた。コードレビュー 2026-12-18）。
     */
    private var shapeSignature: List<Any?>? = null

    override fun updateAppWidget(remoteViews: android.widget.RemoteViews?) {
        super.updateAppWidget(remoteViews)
        // 中身が組み直されると背景の不透明度とフォントも元に戻るので、毎回かけ直す
        post { val bg = backgroundView(); applyTranslucency(bg); applyFont(force = false); roundCorners(bg) }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // 大きさに合わせた別のレイアウトへの組み直し（updateAppWidgetSize）は updateAppWidget を通らないので、
        // 背景のビューが入れ替わっていたらここでかけ直す（かけ直さず、ときどき元の濃さに戻っていた。2026-12-18）
        val bg = backgroundView()
        if (bg !== appliedTo) applyTranslucency(bg) else reportBackgroundBounds(bg)
        roundCorners(bg)
    }

    /** 角を丸めて切り抜く所（このビューの中の px）。丸めないなら空。 */
    private val rounded = android.graphics.RectF()
    private val roundedPath = android.graphics.Path()
    private val measured = android.graphics.Rect()

    /**
     * 角ばったまま出すウィジェットを、システムのウィジェットの角丸に切り抜く（AOSP のホームと同じ決まり。ColorOS の天気・テーマストアは自分では丸めず、
     * OPPO のホームが丸めるのに任せている。マスター指摘 2026-12-25）。背景が無ければ中身の全体を丸める。
     * 背景（android:id/background）に clipToOutline を付けたウィジェットは、自分で丸めているので触らない。[bg] は [backgroundView] で見つけた背景。
     */
    private fun roundCorners(bg: android.view.View?) {
        val target = if (bg?.id == android.R.id.background && bg.clipToOutline) null else bg ?: getChildAt(0)
        val r = measured.apply { set(0, 0, target?.width ?: 0, target?.height ?: 0) }
        if (target != null) offsetDescendantRectToMyCoords(target, r)
        if (r.left.toFloat() == rounded.left && r.top.toFloat() == rounded.top && r.right.toFloat() == rounded.right && r.bottom.toFloat() == rounded.bottom) return
        rounded.set(r)
        val radius = resources.getDimension(android.R.dimen.system_app_widget_background_radius)
        roundedPath.rewind()
        roundedPath.addRoundRect(rounded, radius, radius, android.graphics.Path.Direction.CW)
        invalidate()
    }

    /** ビューの輪郭ではなくここで切り抜く（スタックの編集のカード [record] にも効くように）。 */
    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        if (rounded.isEmpty) return super.dispatchDraw(canvas)
        val saved = canvas.save()
        canvas.clipPath(roundedPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(saved)
    }

    /** 透過効果をかけた背景のビュー（入れ替わりを見分ける）。 */
    private var appliedTo: android.view.View? = null

    /** 大きさが変わったときだけ伝える（同じ大きさで何度も伝えると、そのたびに中身を組み直していた）。 */
    private var lastSize: android.util.SizeF? = null

    fun setSizeIfChanged(size: android.util.SizeF) {
        if (size == lastSize) return
        lastSize = size
        updateAppWidgetSize(android.os.Bundle(), listOf(size))
    }

    /**
     * ウィジェットの背景のビュー。Android 12 以降の作法（android:id/background）を先に探し、無ければ
     * ウィジェットのほぼ全面を覆って背景を持つビューを外側から探す（古い作りのウィジェット。
     * Google カレンダーの予定リストなどは id を付けていなかった。2026-12-18）。
     */
    private fun backgroundView(): android.view.View? {
        findViewById<android.view.View>(android.R.id.background)?.let { return it }
        if (width <= 0 || height <= 0) return null
        val content = getChildAt(0)?.takeIf { childCount == 1 } ?: this
        var level: List<android.view.View> = (0 until childCount).map(::getChildAt)
        repeat(BACKGROUND_SEARCH_DEPTH) {
            level.firstOrNull { (coversMost(it, this) && (it.background != null || tiles(it) != null)) || (coversMost(it, content) && paintedImage(it)) }?.let { return it }
            level = level.filter { coversMost(it, content) }.flatMap { v -> if (v is android.view.ViewGroup) (0 until v.childCount).map(v::getChildAt) else emptyList() }
        }
        return null
    }

    /** 背景の絵を持つビュー。背景のビュー自身と、背景を分けて持つ子（[tiles]）。 */
    private fun backgroundParts(bg: android.view.View): List<android.view.View> =
        listOfNotNull(bg.takeIf { it.background != null }) + tiles(bg).orEmpty()

    /**
     * 背景を子に分けて敷き詰めているとき、その子たち。ColorOS の世界時計は、外の背景は透明の塗りに縁の線だけで、
     * 面は上の時刻の帯と下の都市の一覧が別々に持つ（外の縁の線の形にだけ透過効果を敷き、面は薄まらなかった。マスター指摘 2026-12-19）。
     */
    private fun tiles(v: android.view.View): List<android.view.View>? {
        if (v !is android.view.ViewGroup) return null
        val parts = (0 until v.childCount).map(v::getChildAt)
            .filter { it.visibility == android.view.View.VISIBLE && it.background != null }
        val area = parts.sumOf { it.width.toLong() * it.height }
        return parts.takeIf { it.isNotEmpty() && area >= v.width.toLong() * v.height * TILE_FRACTION }
    }

    /**
     * 背景を、全面の画像に描いた図形で持つ（Glance。Google のスナップショットは android:id/background の印も無い。マスター指摘 2026-12-19）。
     * 写真（Bitmap）は中身なので背景とみなさない。
     */
    private fun paintedImage(v: android.view.View): Boolean = v is android.view.ViewGroup && (0 until v.childCount).any { i ->
        val c = v.getChildAt(i)
        c is android.widget.ImageView && c.width >= v.width - 1 && c.height >= v.height - 1 &&
            c.drawable.let { it is android.graphics.drawable.GradientDrawable || it is android.graphics.drawable.ColorDrawable || it is android.graphics.drawable.ShapeDrawable }
    }

    /**
     * [ref] のほぼ全面を覆うか。背景の絵を持つビューは枠で測る。図形の画像（Glance）だけは中身（ただ 1 つの子）で測る
     * （スナップショットは中身が枠より小さく真ん中に置かれる。枠より小さい写真のウィジェットまで背景とみなさないよう、ほかは枠のまま。2026-12-19）。
     */
    private fun coversMost(v: android.view.View, ref: android.view.View): Boolean =
        v.visibility == android.view.View.VISIBLE && v.width >= ref.width * COVER_FRACTION && v.height >= ref.height * COVER_FRACTION

    private fun backgroundSignature(bg: android.view.View): List<Any?> {
        val images = (bg as? android.view.ViewGroup)?.let { g ->
            (0 until g.childCount).map(g::getChildAt)
                .filter { it is android.widget.ImageView && it.width >= g.width - 1 && it.height >= g.height - 1 }
                .map { (it as android.widget.ImageView).drawable }
        }.orEmpty()
        return listOf(bg, bg.width, bg.height) + backgroundParts(bg).map { it.background } + images
    }

    private fun reportBackgroundBounds(found: android.view.View?) {
        val bg = found?.takeIf { it.width > 0 && it.height > 0 }
        val rect = bg?.let {
            val r = android.graphics.Rect(0, 0, it.width, it.height)
            offsetDescendantRectToMyCoords(it, r)
            android.graphics.RectF(r)
        }
        // 形は透過効果を敷くときだけ、背景の絵が変わったときだけ写し取る（同じフレームに何度呼ばれても 1 回）
        val signature = if (translucent && bg != null) backgroundSignature(bg) else null
        val shapeStale = signature != null && signature != shapeSignature
        if (rect == reportedBounds && !shapeStale) return
        reportedBounds = rect
        if (rect == null || bg == null) {
            shapeSignature = null
            onBackgroundBounds?.invoke(null)
            return
        }
        val shape = if (signature != null) backgroundShape(bg, backgroundParts(bg)) else BackingShape.Full
        shapeSignature = signature
        onBackgroundBounds?.invoke(WidgetBacking(rect, shape))
    }

    private fun applyTranslucency(bg: android.view.View? = backgroundView()) {
        if (bg == null) return
        appliedTo = bg
        val target = if (translucent) translucentAlpha else -1
        backgroundParts(bg).forEach { setDrawableAlpha(it.background, it, target) }
        // Glance などは背景を、背景のビューいっぱいの画像として子に持つ
        if (bg is android.view.ViewGroup) {
            for (i in 0 until bg.childCount) {
                val child = bg.getChildAt(i)
                if (child !is android.widget.ImageView) continue
                // 写真（Bitmap）は中身なので薄めない。前に薄めていたら元に戻す（Google フォトのウィジェットが半透明になった。マスター指摘 2026-12-19）
                val eligible = child.width >= bg.width - 1 && child.height >= bg.height - 1 && child.drawable !is android.graphics.drawable.BitmapDrawable
                val original = child.getTag(TAG_ORIGINAL_ALPHA) as? Int
                    ?: if (eligible) child.imageAlpha.also { child.setTag(TAG_ORIGINAL_ALPHA, it) } else continue
                child.imageAlpha = if (target < 0 || !eligible) original else original * target / 255
            }
        }
        reportBackgroundBounds(bg)
    }

    /** [target] が負なら元の不透明度に戻す。 */
    private fun setDrawableAlpha(drawable: android.graphics.drawable.Drawable?, owner: android.view.View, target: Int) {
        val d = drawable ?: return
        val original = owner.getTag(TAG_ORIGINAL_ALPHA) as? Int ?: d.alpha.also { owner.setTag(TAG_ORIGINAL_ALPHA, it) }
        // ウィジェット自身の透過（色の透明度・元の alpha）に掛け合わせる。上書きして濃くすることはない
        d.mutate().alpha = if (target < 0) original else original * target / 255
        owner.invalidate()
    }

    companion object {
        /** 窓に付いているウィジェット（ホームのスワイプがウィジェットのスクロールとぶつかるかを見る）。 */
        private val attached = java.util.Collections.newSetFromMap(java.util.WeakHashMap<LauncherAppWidgetHostView, Boolean>())

        /** 窓の座標の下に、その向きにスクロールできるウィジェットの部品があるか。 */
        fun anyScrollsAt(x: Float, y: Float, direction: Int): Boolean = attached.any { it.scrollsAt(x, y, direction) }

        /**
         * 置いてあるウィジェットの今の見た目を写す（スタックを編集するときのカード。隠している後ろのものも写せる）。
         * 同じウィジェットのビューは 2 つ作れないので、描画の記録を借りる。メインスレッドで呼ぶ。
         */
        fun record(appWidgetId: Int): android.graphics.RenderNode? {
            val view = attached.firstOrNull { it.appWidgetId == appWidgetId && it.width > 0 && it.height > 0 } ?: return null
            val node = android.graphics.RenderNode("widgetStackCard")
            node.setPosition(0, 0, view.width, view.height)
            val canvas = node.beginRecording()
            try { view.draw(canvas) } finally { node.endRecording() }
            return node
        }

        /** 背景を探す深さと、背景とみなす覆い方（ウィジェットの幅・高さに対する割合）。 */
        private const val BACKGROUND_SEARCH_DEPTH = 3
        private const val COVER_FRACTION = 0.9f
        /** 分けて持つ背景が、背景のビューの面積のこの割合以上を敷き詰めていれば背景とみなす。 */
        private const val TILE_FRACTION = 0.9f

        /** 背景の不透明度の既定（50%）。 */
        private const val DEFAULT_TRANSLUCENT_ALPHA = 128
        /** 元の不透明度を覚えておくタグ。 */
        private val TAG_ORIGINAL_ALPHA = jp.miyavi.android.kobitolauncher.R.id.widget_original_alpha
        /** 元のフォントと、当てたフォントを覚えておくタグ。 */
        private val TAG_ORIGINAL_TYPEFACE = jp.miyavi.android.kobitolauncher.R.id.widget_original_typeface
        private val TAG_FONT_APPLIED = jp.miyavi.android.kobitolauncher.R.id.widget_font_applied
        private const val NORMAL_WEIGHT = 400
        private const val BOLD_WEIGHT = 700
    }
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    // 指が動いたかは画面の座標で測る。ページ送りの間はウィジェットも指と一緒に動くので、ウィジェットの中の座標では指が止まって
    // 見え、長押しが取り消されなかった（ページを送ってすぐ戻ると「ウィジェットの設定」が出た。マスター指摘 2026-12-21）
    private var downRawX = 0f
    private var downRawY = 0f
    private val downOnScreen = IntArray(2)
    private val nowOnScreen = IntArray(2)
    private fun movedOnScreen(ev: android.view.MotionEvent): Boolean = kotlin.math.hypot(ev.rawX - downRawX, ev.rawY - downRawY) > slop

    private val trigger = Runnable {
        // ウィジェット自体が画面の上で動いていたら（ページ送り・スタックの切り替えの途中）、長押しにしない
        getLocationOnScreen(nowOnScreen)
        if (kotlin.math.hypot((nowOnScreen[0] - downOnScreen[0]).toFloat(), (nowOnScreen[1] - downOnScreen[1]).toFloat()) > slop) {
            movedBeyondSlop = true
            return@Runnable
        }
        longPressed = true
        onLongPress?.invoke(downX, downY)
        // 子に取り消しを送る
        val cancel = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; longPressed = false; movedBeyondSlop = false
                downRawX = ev.rawX; downRawY = ev.rawY
                getLocationOnScreen(downOnScreen)
                postDelayed(trigger, android.view.ViewConfiguration.getLongPressTimeout().toLong())
            }
            android.view.MotionEvent.ACTION_MOVE -> if (movedOnScreen(ev)) { movedBeyondSlop = true; removeCallbacks(trigger) }
            android.view.MotionEvent.ACTION_UP -> {
                removeCallbacks(trigger)
                if (!longPressed && !movedBeyondSlop) onTap?.invoke()
            }
            android.view.MotionEvent.ACTION_CANCEL -> removeCallbacks(trigger)
        }
        return longPressed
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP || event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            removeCallbacks(trigger)
        }
        // 中の部品が指を取らなかったとき、動きは onInterceptTouchEvent を通らずにここへ来る。ここでも動いたら長押しをやめる
        if (event.actionMasked == android.view.MotionEvent.ACTION_MOVE && movedOnScreen(event)) {
            movedBeyondSlop = true
            removeCallbacks(trigger)
        }
        return longPressed || super.onTouchEvent(event)
    }
}

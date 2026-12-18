package jp.miyavi.android.genericlauncher.core.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Process

/** アプリごとにまとめたウィジェットの一覧（選ぶ画面用）。 */
data class WidgetProviderGroup(val packageName: String, val appLabel: String, val providers: List<AppWidgetProviderInfo>)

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
                WidgetProviderGroup(pkg, label, list.sortedBy { it.loadLabel(pm) })
            }
            .sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.JAPANESE)) { it.appLabel })
    }

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    companion object {
        const val HOST_ID = 1024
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
        viewTreeObserver.addOnGlobalLayoutListener(fontObserver)
        viewTreeObserver.addOnScrollChangedListener(scrollObserver)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalLayoutListener(fontObserver)
        viewTreeObserver.removeOnScrollChangedListener(scrollObserver)
        super.onDetachedFromWindow()
    }

    /** [force] でなければ、まだ当てていない部品だけ（毎回全部を当て直さない）。 */
    private fun applyFont(force: Boolean) {
        val custom = customTypeface
        if (custom == null && !force) return
        walkText(this) { tv ->
            val applied = tv.getTag(TAG_FONT_APPLIED)
            if (!force && applied === custom) return@walkText
            val original = tv.getTag(TAG_ORIGINAL_TYPEFACE) as? android.graphics.Typeface
                ?: (tv.typeface ?: android.graphics.Typeface.DEFAULT).also { tv.setTag(TAG_ORIGINAL_TYPEFACE, it) }
            if (custom == null) {
                if (applied != null) tv.typeface = original
                tv.setTag(TAG_FONT_APPLIED, null)
            } else {
                // 元の太さと斜体を保つ（見出しの太字などはそのまま）
                tv.typeface = android.graphics.Typeface.create(custom, original.weight.coerceIn(1, 1000), original.isItalic)
                tv.setTag(TAG_FONT_APPLIED, custom)
            }
        }
    }

    private fun walkText(view: android.view.View, block: (android.widget.TextView) -> Unit) {
        if (view is android.widget.TextView) block(view)
        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) walkText(view.getChildAt(i), block)
    }

    /** 背景の位置（このビューの中の px）。見つからなければ null。透過効果を背景とぴったり同じ所に敷くために使う。 */
    var onBackgroundBounds: ((android.graphics.RectF?) -> Unit)? = null
    private var reportedBounds: android.graphics.RectF? = null

    override fun updateAppWidget(remoteViews: android.widget.RemoteViews?) {
        super.updateAppWidget(remoteViews)
        // 中身が組み直されると背景の不透明度とフォントも元に戻るので、毎回かけ直す
        post { applyTranslucency(); applyFont(force = false) }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // 大きさに合わせた別のレイアウトへの組み直し（updateAppWidgetSize）は updateAppWidget を通らないので、
        // 背景のビューが入れ替わっていたらここでかけ直す（かけ直さず、ときどき元の濃さに戻っていた。2026-12-18）
        val bg = backgroundView()
        if (bg !== appliedTo) applyTranslucency() else reportBackgroundBounds()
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
        var level: List<android.view.View> = (0 until childCount).map(::getChildAt)
        repeat(BACKGROUND_SEARCH_DEPTH) {
            level.firstOrNull { it.background != null && coversMost(it) }?.let { return it }
            level = level.filter(::coversMost).flatMap { v -> if (v is android.view.ViewGroup) (0 until v.childCount).map(v::getChildAt) else emptyList() }
        }
        return null
    }

    private fun coversMost(v: android.view.View): Boolean =
        v.visibility == android.view.View.VISIBLE && v.width >= width * COVER_FRACTION && v.height >= height * COVER_FRACTION

    private fun reportBackgroundBounds() {
        val bg = backgroundView()
        val rect = bg?.takeIf { it.width > 0 && it.height > 0 }?.let {
            val r = android.graphics.Rect(0, 0, it.width, it.height)
            offsetDescendantRectToMyCoords(it, r)
            android.graphics.RectF(r)
        }
        if (rect != reportedBounds) {
            reportedBounds = rect
            onBackgroundBounds?.invoke(rect)
        }
    }

    private fun applyTranslucency() {
        val bg = backgroundView() ?: return
        appliedTo = bg
        val target = if (translucent) translucentAlpha else -1
        setDrawableAlpha(bg.background, bg, target)
        // Glance などは背景を、背景のビューいっぱいの画像として子に持つ
        if (bg is android.view.ViewGroup) {
            for (i in 0 until bg.childCount) {
                val child = bg.getChildAt(i)
                if (child is android.widget.ImageView && child.width >= bg.width - 1 && child.height >= bg.height - 1) {
                    val original = child.getTag(TAG_ORIGINAL_ALPHA) as? Int ?: child.imageAlpha.also { child.setTag(TAG_ORIGINAL_ALPHA, it) }
                    child.imageAlpha = if (target < 0) original else original * target / 255
                }
            }
        }
        reportBackgroundBounds()
    }

    /** [target] が負なら元の不透明度に戻す。 */
    private fun setDrawableAlpha(drawable: android.graphics.drawable.Drawable?, owner: android.view.View, target: Int) {
        val d = drawable ?: return
        val original = owner.getTag(TAG_ORIGINAL_ALPHA) as? Int ?: d.alpha.also { owner.setTag(TAG_ORIGINAL_ALPHA, it) }
        // ウィジェット自身の透過（色の透明度・元の alpha）に掛け合わせる。上書きして濃くすることはない
        d.mutate().alpha = if (target < 0) original else original * target / 255
        owner.invalidate()
    }

    private companion object {
        /** 背景を探す深さと、背景とみなす覆い方（ウィジェットの幅・高さに対する割合）。 */
        const val BACKGROUND_SEARCH_DEPTH = 3
        const val COVER_FRACTION = 0.9f

        /** 背景の不透明度の既定（50%）。 */
        const val DEFAULT_TRANSLUCENT_ALPHA = 128
        /** 元の不透明度を覚えておくタグ。 */
        val TAG_ORIGINAL_ALPHA = jp.miyavi.android.genericlauncher.R.id.widget_original_alpha
        /** 元のフォントと、当てたフォントを覚えておくタグ。 */
        val TAG_ORIGINAL_TYPEFACE = jp.miyavi.android.genericlauncher.R.id.widget_original_typeface
        val TAG_FONT_APPLIED = jp.miyavi.android.genericlauncher.R.id.widget_font_applied
    }
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private val trigger = Runnable {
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
                postDelayed(trigger, android.view.ViewConfiguration.getLongPressTimeout().toLong())
            }
            android.view.MotionEvent.ACTION_MOVE -> if (kotlin.math.hypot(ev.x - downX, ev.y - downY) > slop) { movedBeyondSlop = true; removeCallbacks(trigger) }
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
        return longPressed || super.onTouchEvent(event)
    }
}

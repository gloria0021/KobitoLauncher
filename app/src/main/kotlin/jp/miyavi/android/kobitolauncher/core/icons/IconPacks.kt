package jp.miyavi.android.kobitolauncher.core.icons

import android.annotation.SuppressLint
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

/** 端末に入っているアイコンパック。 */
data class IconPackInfo(val packageName: String, val label: String)

/**
 * アイコンパックの中身（appfilter.xml の読み取り結果。端末に触れない部分は単体テストの対象）。
 * [components] は「パッケージ名/クラス名」→ 絵の名前。パックに無いアプリは [backs]・[mask]・[upon]・[scale] で合成する
 * （ADW・Nova と同じ決まり。指定が無ければアプリの絵のまま）。
 */
data class IconPackFilter(
    val components: Map<String, String>,
    val backs: List<String>,
    val mask: String?,
    val upon: String?,
    val scale: Float,
) {
    companion object {
        /** appfilter.xml を読む。<item component="ComponentInfo{パッケージ名/クラス名}" drawable="名前"/> と、合成の指定。 */
        fun parse(parser: XmlPullParser): IconPackFilter {
            val components = LinkedHashMap<String, String>()
            val backs = mutableListOf<String>()
            var mask: String? = null
            var upon: String? = null
            var scale = 1f
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    fun attr(name: String): String? = parser.getAttributeValue(null, name)?.takeIf { it.isNotBlank() }
                    fun images(): List<String> = (0 until parser.attributeCount).filter { parser.getAttributeName(it).startsWith("img") }
                        .mapNotNull { parser.getAttributeValue(it)?.takeIf { v -> v.isNotBlank() } }
                    when (parser.name) {
                        "item" -> {
                            val component = attr("component")?.let(::componentKey)
                            val drawable = attr("drawable")
                            if (component != null && drawable != null) components.putIfAbsent(component, drawable)
                        }
                        "iconback" -> backs += images()
                        "iconmask" -> mask = images().firstOrNull()
                        "iconupon" -> upon = images().firstOrNull()
                        "scale" -> scale = attr("factor")?.toFloatOrNull()?.takeIf { it > 0f && it <= 2f } ?: scale
                    }
                }
                event = parser.next()
            }
            return IconPackFilter(components, backs, mask, upon, scale)
        }

        /** "ComponentInfo{pkg/.Main}" → "pkg/pkg.Main"。形が違えば null。 */
        fun componentKey(raw: String): String? {
            val inner = raw.trim().removePrefix("ComponentInfo{").removeSuffix("}")
            val slash = inner.indexOf('/')
            if (slash <= 0 || slash == inner.lastIndex) return null
            val pkg = inner.substring(0, slash)
            val cls = inner.substring(slash + 1).let { if (it.startsWith(".")) pkg + it else it }
            return "$pkg/$cls"
        }

        /** drawable.xml の <item drawable="名前"/>（選べる絵の一覧）。 */
        fun parseDrawableList(parser: XmlPullParser): List<String> {
            val names = LinkedHashSet<String>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() }?.let(names::add)
                }
                event = parser.next()
            }
            return names.toList()
        }
    }
}

/** 読み込んだアイコンパック。絵は [Resources] から名前で引く（公開の API。パックの決まりが名前なので名前で引くしかない）。 */
class IconPack(
    val info: IconPackInfo,
    /** パックの版（更新されたら絵を描き直す）。 */
    val version: Long,
    private val resources: Resources,
    val filter: IconPackFilter,
    /** 選べる絵の名前（drawable.xml。無ければ appfilter の絵）。 */
    val drawableNames: List<String>,
) {
    private val searchKeys by lazy {
        drawableNames.map { SearchMatcher.normalize(it.replace('_', ' ')) }
    }

    fun searchDrawables(component: ComponentName, query: String): List<String> {
        val suggested = drawableNameFor(component)
        val q = SearchMatcher.normalize(query)
        val matches = if (q.isEmpty()) drawableNames else drawableNames.filterIndexed { i, _ -> searchKeys[i].contains(q) }
        if (suggested == null || (q.isNotEmpty() && suggested !in matches)) return matches
        return listOf(suggested) + matches.filterNot { it == suggested }
    }

    fun hasIcon(component: ComponentName): Boolean = componentKey(component) in filter.components

    fun drawableNameFor(component: ComponentName): String? = filter.components[componentKey(component)]

    @SuppressLint("DiscouragedApi") // アイコンパックは絵を名前で指定する決まり
    fun drawable(name: String): Drawable? = runCatching {
        val id = resources.getIdentifier(name, "drawable", info.packageName).takeIf { it != 0 }
            ?: resources.getIdentifier(name, "mipmap", info.packageName).takeIf { it != 0 }
            ?: return null
        resources.getDrawable(id, null)
    }.getOrNull()

    /** パックの絵。パックに無ければ、パックの合成の指定でアプリの絵 [original] を描き直す（指定が無ければ null＝アプリの絵のまま）。 */
    fun iconFor(component: ComponentName, original: () -> Drawable?, sizePx: Int): Drawable? {
        drawableNameFor(component)?.let { name -> drawable(name)?.let { return it } }
        if (filter.backs.isEmpty() && filter.mask == null && filter.upon == null) return null
        val base = original() ?: return null
        return compose(component, base, sizePx)
    }

    /** 台（iconback）の上に縮めたアプリの絵、型（iconmask）で抜き、上に飾り（iconupon）。 */
    private fun compose(component: ComponentName, base: Drawable, s: Int): Drawable {
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val inset = ((1f - filter.scale) * s / 2f).toInt().coerceIn(0, s / 2 - 1)
        base.setBounds(inset, inset, s - inset, s - inset)
        base.draw(canvas)
        filter.mask?.let(::drawable)?.let { mask ->
            layer(canvas, mask, s, PorterDuff.Mode.DST_OUT)
        }
        if (filter.backs.isNotEmpty()) {
            val back = filter.backs[Math.floorMod(componentKey(component).hashCode(), filter.backs.size)]
            drawable(back)?.let { layer(canvas, it, s, PorterDuff.Mode.DST_OVER) }
        }
        filter.upon?.let(::drawable)?.let { upon -> layer(canvas, upon, s, null) }
        return BitmapDrawable(resources, out)
    }

    private fun layer(canvas: Canvas, d: Drawable, s: Int, mode: PorterDuff.Mode?) {
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, s, s)
        d.draw(Canvas(bmp))
        canvas.drawBitmap(bmp, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { mode?.let { xfermode = PorterDuffXfermode(it) } })
        bmp.recycle()
    }

    private fun componentKey(c: ComponentName) = "${c.packageName}/${c.className}"
}

/**
 * 端末のアイコンパックを探して読む（マスター指定 2026-12-20）。ADW・Nova・Apex・GO の決まりのパックを見る（AndroidManifest の queries）。
 * 読んだパックは版ごとに覚える（appfilter は数千行あるので、毎回は読まない）。
 */
class IconPackRepository(private val context: Context) {
    private val cache = HashMap<String, IconPack>()

    fun installed(): List<IconPackInfo> {
        val pm = context.packageManager
        return THEME_ACTIONS.flatMap { action ->
            runCatching { pm.queryIntentActivities(Intent(action), PackageManager.ResolveInfoFlags.of(0)) }.getOrDefault(emptyList())
        }
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { pkg -> IconPackInfo(pkg, runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)) }
            .sortedBy { it.label.lowercase() }
    }

    /** パックを読む（重い。画面の処理の外で呼ぶ）。入っていなければ null。 */
    @Synchronized
    fun load(packageName: String): IconPack? {
        val pm = context.packageManager
        val version = runCatching { pm.getPackageInfo(packageName, 0).lastUpdateTime }.getOrNull() ?: return null
        cache[packageName]?.takeIf { it.version == version }?.let { return it }
        val pack = runCatching {
            val res = pm.getResourcesForApplication(packageName)
            val label = pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            val filter = xml(res, packageName, "appfilter")?.let(IconPackFilter::parse) ?: IconPackFilter(emptyMap(), emptyList(), null, null, 1f)
            val names = xml(res, packageName, "drawable")?.let(IconPackFilter::parseDrawableList)
                ?.takeIf { it.isNotEmpty() } ?: filter.components.values.distinct()
            IconPack(IconPackInfo(packageName, label), version, res, filter, names)
        }.getOrNull() ?: return null
        cache[packageName] = pack
        return pack
    }

    /** res/xml/<name>.xml か assets/<name>.xml（パックによってどちらかに置く）。 */
    @SuppressLint("DiscouragedApi") // アイコンパックの決まりのファイル名で引く
    private fun xml(res: Resources, pkg: String, name: String): XmlPullParser? {
        val id = res.getIdentifier(name, "xml", pkg)
        if (id != 0) return res.getXml(id)
        return runCatching {
            val text = res.assets.open("$name.xml").use { it.readBytes().decodeToString() }
            Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(text.reader())
            }
        }.getOrNull()
    }

    companion object {
        /** アイコンパックが名乗る決まりの動作（AndroidManifest の queries と合わせる）。 */
        val THEME_ACTIONS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme",
        )
    }
}

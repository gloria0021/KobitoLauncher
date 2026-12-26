package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeSourceSelection
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.GlassStyle
import androidx.compose.ui.graphics.luminance
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.SurfaceProfile
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.glass.material3.material3
import dev.chrisbanes.haze.hazeSource
import jp.miyavi.android.kobitolauncher.core.model.GlassKind
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.model.SurfaceKind
import jp.miyavi.android.kobitolauncher.core.model.SurfaceStyle

// ガラスとぼかしの共通部品（AGENTS.md 2.7、research R3）。Haze の API はこのファイルの外から呼ばない。
// ぼかしは低い解像度で計算する（HazePerformanceMode.Performance。ぼけた絵は細部を持たないので見た目はほぼ同じ。AGENTS.md 2.8）。

/**
 * 透かす元のキー。壁紙とページの 2 層。壁紙の層は、ランチャーで選んだ壁紙を描けるときだけある（WallpaperSource）。
 * 無いときは窓の後ろのシステムの壁紙が透け、OS がぼかす（WindowBlur.kt）。
 */
const val HAZE_KEY_WALLPAPER = "wallpaper"
const val HAZE_KEY_PAGE = "page"

/**
 * 面が透かすもの。[All] は壁紙とページ（アイコン・ウィジェット）。[WallpaperOnly] は壁紙だけ（検索欄・ウィジェットの背景。
 * 自分の上の物や、文字とぶつかるアイコンを映さない）。壁紙の層が無いとき、[WallpaperOnly] は色味だけになる。
 */
enum class GlassSource { All, WallpaperOnly }

/** 面の不透明度（0〜1）。ガラスとぼかしで別。 */
data class SurfaceOpacity(val glass: Float, val blur: Float)

/** 共通の設定に従う面の固定の不透明度（AGENTS.md 2.7）。 */
object CommonOpacity {
    val searchPill = SurfaceOpacity(glass = 0.5f, blur = 0.4f)
    val menu = SurfaceOpacity(glass = 0.8f, blur = 0.8f)
    val widgetPlate = SurfaceOpacity(glass = 0.2f, blur = 0.2f)
    val settingsSheet = SurfaceOpacity(glass = 0.9f, blur = 0.3f)
    val folder = SurfaceOpacity(glass = 0.5f, blur = 0.4f)
    /** 透過効果のアイコンの台（マスター指定 2026-12-18）。印が主役なので薄く。 */
    val iconPlate = SurfaceOpacity(glass = 0.35f, blur = 0.35f)
}

/** 透過効果のアイコンの台の敷き方。 */
enum class IconPlate {
    /** 台を敷かない（通常・ミニマル）。 */
    None,
    /** 壁紙を映すガラスの台（ホーム・ドック）。 */
    Live,
    /** 色味だけのすりガラスの台（アプリ一覧・フォルダの中。後ろの面がもう透過効果なので重ねてぼかさない。スクロールでも描き直さない）。 */
    Frosted,
}

/** 透過効果のアイコンの台。 */
fun Modifier.iconPlate(plate: IconPlate, shape: RoundedCornerShape): Modifier = composed {
    when (plate) {
        IconPlate.None -> this
        IconPlate.Live -> this
            // 透過効果のアイコンは絵に影と縁の光を持つので、面の厚みは足さない
            .glassSurface(commonSpec(CommonOpacity.iconPlate, GlassSource.WallpaperOnly), shape, depth = false)
            .then(if (LocalGlass.current.plain) Modifier else Modifier.border(ICON_RIM_WIDTH, iconRim(), shape))
        // ホームの台と同じ濃さの色味を塗るだけ（ぼかしは重ねない）。以前は色味を 45% 塗っていて、ライトでは白っぽく浮いた
        // （ホームと同じ見た目に。マスター指摘 2026-12-19）
        IconPlate.Frosted -> this
            .clip(shape)
            .background(commonSpec(CommonOpacity.iconPlate, GlassSource.WallpaperOnly).effectiveColor(), shape)
            .then(if (LocalGlass.current.plain) Modifier else Modifier.border(ICON_RIM_WIDTH, iconRim(), shape))
    }
}

/** 台の上の縁の光（上ほど明るい）。 */
@Composable
private fun iconRim(): Brush {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    val top = if (dark) c.onSurface.copy(alpha = ICON_RIM_ALPHA_DARK) else c.surfaceContainerLowest.copy(alpha = ICON_RIM_ALPHA_LIGHT)
    // 左上に強い光、右下に弱い照り返し（ガラスの厚みの縁。案 C）
    return Brush.linearGradient(
        0f to top,
        ICON_RIM_FADE to top.copy(alpha = 0f),
        (1f - ICON_RIM_FADE) to top.copy(alpha = 0f),
        1f to top.copy(alpha = top.alpha * ICON_RIM_BACK),
    )
}

private val ICON_RIM_WIDTH = 1.dp
private const val ICON_RIM_ALPHA_DARK = 0.32f
private const val ICON_RIM_ALPHA_LIGHT = 0.8f
private const val ICON_RIM_FADE = 0.4f
private const val ICON_RIM_BACK = 0.45f

/** 代わりの面の不透明度（省電力モード・強さ 0）。 */
const val FALLBACK_OPACITY = 0.85f

/** 色味（SumahoClaw 2.10 と同じ）: primary の色相で彩度 50%、scrim を 30% 混ぜ、surface の上に 20%。 */
private const val TINT_SATURATION = 0.5f
private const val TINT_DARKEN = 0.3f
private const val TINT_ALPHA = 0.2f
private const val ACHROMATIC_SATURATION = 0.08f

/**
 * 壁紙の層が無いとき（ランチャーで選んでいない壁紙）、面の下に直接見える壁紙を覆う色味の濃さ。壁紙は面の下でぼけないので、
 * 半分覆って文字とぶつからないようにする。ページの中身（アイコン）はその上にぼけて映る。
 */
private const val WALLPAPER_VEIL = 0.5f

/** ガラスの後ろの軽いぼかしの半径（すりガラス）。 */
private val GLASS_FROST_BLUR = 10.dp

/** ぼかしの強さ 10 のときの半径。 */
private val BLUR_RADIUS_MAX = 48.dp

/** アプリ一覧の不透明度がこれより低いと、名前に影を付ける（FR-039 の読みやすさ）。 */
const val DRAWER_LABEL_SHADOW_BELOW = 0.5f

/**
 * 共通の面の不透明度の既定（種類ごと）。メニューの値で、ほかの面（検索欄・フォルダ・シート）は決めた比のまま一緒に決まる。
 * 「透過効果」の不透明度のスライダーで種類ごとに変えられる（マスター指定 2026-12-18。一度固定にしたのを戻した）。
 */
fun fixedCommonOpacity(kind: GlassKind): Int = when (kind) {
    GlassKind.Glass -> LauncherSettings.DEFAULT_GLASS_KIND_OPACITY
    GlassKind.Blur -> LauncherSettings.DEFAULT_BLUR_KIND_OPACITY
}

/** 共通の透過効果の環境（種類と、見た目の強さ・不透明度）。[opacity] は今の種類の値（%）。 */
fun glassEnvironment(hazeState: HazeState?, real: Boolean, kind: GlassKind, strength: Int, wallpaper: Boolean = false, opacity: Int = fixedCommonOpacity(kind), plain: Boolean = false): GlassEnvironment =
    GlassEnvironment(hazeState, real, commonKind = kind, commonStrength = strength, commonOpacity = opacity, wallpaper = wallpaper, plain = plain)

/**
 * 面を描く環境。[real] が false（省電力モード）のときは、どの面も代わりの面で描く。
 */
@Immutable
data class GlassEnvironment(
    val hazeState: HazeState?,
    val real: Boolean,
    val commonKind: GlassKind,
    val commonStrength: Int,
    /** 共通の面の不透明度（%。LauncherSettings.glassOpacity）。 */
    val commonOpacity: Int = LauncherSettings.DEFAULT_GLASS_OPACITY,
    /** 壁紙の層（HAZE_KEY_WALLPAPER）を描いているか。 */
    val wallpaper: Boolean = false,
    /**
     * 透過効果を切っている（設定の「透過効果」のスイッチ。マスター指定 2026-12-21）。どの面も透かさず、M3 の面の色で
     * ベタ塗りする（[plainSurfaceColor]）。影・縁の光も付けない。
     */
    val plain: Boolean = false,
)

/** 透過効果を切ったときの面の色（Android 標準の、透けない M3 の面）。 */
@Composable
fun plainSurfaceColor(): Color = MaterialTheme.colorScheme.surfaceContainer

val LocalGlass = staticCompositionLocalOf { glassEnvironment(hazeState = null, real = false, kind = GlassKind.Glass, strength = LauncherSettings().glassStrength) }

/** 1 つの面の描き方。 */
@Immutable
data class SurfaceSpec(
    val kind: SurfaceKind,
    val strength: Int,
    val opacity: Float,
    val source: GlassSource = GlassSource.All,
    /** 面の色味。指定が無ければ、どの面も同じ [glassTint]（フォルダだけ違う色を使う）。 */
    val tint: Color = Color.Unspecified,
)

/** ドック・アプリ一覧の個別の設定から（FR-039）。 */
fun SurfaceStyle.toSpec(): SurfaceSpec = SurfaceSpec(kind, strength, opacity / 100f)

/**
 * 透過効果の種類と強さは「透過効果」のページの 1 つだけで決める（ドック・アプリ一覧も同じ。マスター指定 2026-12-18）。
 * 面ごとに持つのは角丸・不透明度だけ。保存に残る面ごとの種類・強さは使わない。
 */
fun SurfaceStyle.withCommon(kind: GlassKind, strength: Int): SurfaceStyle = copy(
    strength = strength,
    kind = when (kind) {
        GlassKind.Glass -> SurfaceKind.Glass
        GlassKind.Blur -> SurfaceKind.Blur
    },
)

/** ドックの面。背景をオフにしたら何も描かない（検索のピルは [withCommon] のまま面を描く。マスター指定 2026-12-21）。 */
fun LauncherSettings.dockSpec(): SurfaceSpec =
    if (dockBackground) dockSurface.withCommon(glassKind, commonStrength).toSpec() else SurfaceSpec(SurfaceKind.None, 0, 0f)

/**
 * アプリ一覧のシート（壁紙の層があるときだけ描く。無いときは面を描かず、OS が後ろの壁紙をぼかす）。
 * ガラスはぼかさないので、後ろのホームのアイコンがくっきり映って一覧のアイコンと二重に見える（マスター指摘 2026-12-18）。
 * ガラスのときは壁紙だけを映し、ぼかしのときは壁紙のぼけ（WallpaperDepthLayer）があるので面では何もしない。
 */
fun SurfaceStyle.toDrawerSpec(): SurfaceSpec =
    toSpec().copy(opacity = DRAWER_OPACITY).let { if (kind == SurfaceKind.Glass) it.copy(source = GlassSource.WallpaperOnly) else it }

/** アプリ一覧の面の不透明度。色味を塗らず、透過効果だけで見せる（スライダーは無い。マスター指定 2026-12-18）。名前には影を付ける。 */
const val DRAWER_OPACITY = 0f

/** アプリ一覧のシートの上の角丸（固定。スライダーは無い。マスター指定 2026-12-18）。 */
val DRAWER_CORNER = 48.dp

/**
 * 共通の設定（透かし方・強さ・不透明度）と、面ごとの不透明度から。設定の不透明度は既定（80%）を 1 倍として、
 * 面ごとの値を同じ比で上げ下げする（面どうしの濃さの差は保つ）。[fixed] の面（ウィジェットの背景）は変えない。
 */
@Composable
fun commonSpec(opacity: SurfaceOpacity, source: GlassSource = GlassSource.All, fixed: Boolean = false): SurfaceSpec {
    val env = LocalGlass.current
    val factor = if (fixed) 1f else env.commonOpacity / LauncherSettings.DEFAULT_GLASS_OPACITY.toFloat()
    return when (env.commonKind) {
        GlassKind.Glass -> SurfaceSpec(SurfaceKind.Glass, env.commonStrength, (opacity.glass * factor).coerceIn(0f, 1f), source)
        GlassKind.Blur -> SurfaceSpec(SurfaceKind.Blur, env.commonStrength, (opacity.blur * factor).coerceIn(0f, 1f), source)
    }
}

/**
 * 面に実際に塗られる色味（不透明度込み）。壁紙の層が無いときは、面の下の壁紙を覆う色味（[WALLPAPER_VEIL]）も重なる。
 * 上に載せる印の色を、後ろに見える色に合わせて決めるのに使う（GoogleMark）。
 */
@Composable
fun SurfaceSpec.effectiveColor(): Color {
    val env = LocalGlass.current
    val face = tint.takeOrElse { glassTint() }
    // glassSurface が実際に塗る色と同じ分け方にする（判定と描画がずれると明暗を誤る。コードレビュー 2026-12-19）
    if (env.plain && kind != SurfaceKind.None) return tint.takeOrElse { plainSurfaceColor() }
    val a = when {
        kind == SurfaceKind.None -> 0f
        !env.real || env.hazeState == null || strength <= 0 -> FALLBACK_OPACITY
        source == GlassSource.WallpaperOnly && !env.wallpaper -> opacity
        env.wallpaper -> opacity
        else -> 1f - (1f - WALLPAPER_VEIL) * (1f - opacity)
    }
    return face.copy(alpha = a.coerceIn(0f, 1f))
}

/** 色味（どの面も 1 種類）。 */
@Composable
fun glassTint(): Color {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    if (!dark) {
        // ライトは scrim を混ぜると灰色に濁ったので、白に近い面へテーマの色をわずかに足した明るいすりガラスにする（マスター指摘 2026-12-18）
        return lerp(colors.surfaceContainerLowest, nuance(colors.primary), LIGHT_TINT_HUE)
    }
    val themed = lerp(nuance(colors.primary), colors.scrim, TINT_DARKEN)
    return themed.copy(alpha = TINT_ALPHA).compositeOver(colors.surface)
}

/** ライトの色味に足すテーマの色の割合。 */
private const val LIGHT_TINT_HUE = 0.08f

private fun nuance(primary: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(primary.toArgb(), hsl)
    if (hsl[1] > ACHROMATIC_SATURATION) hsl[1] = TINT_SATURATION
    return Color(ColorUtils.HSLToColor(hsl))
}

/** 透かす元にする（ホームの壁紙・ページ）。 */
fun Modifier.glassSource(state: HazeState, key: String, zIndex: Float): Modifier = hazeSource(state, zIndex = zIndex, key = key)

/**
 * 面を描く。種類「なし」は何も塗らない（ドックだけ）。本物が使えないときは代わりの面（FR-016）。
 * 面の中身は呼び出し側で上に置く。
 */
fun Modifier.glassSurface(
    spec: SurfaceSpec,
    shape: RoundedCornerShape,
    depth: Boolean = true,
    /**
     * 面の下の影を作る時（描く所で読む）。大きさが動く間は影の絵を焼き直すと重いので、止まってから 1 回だけ焼く面（フォルダ）に使う。
     * [depth] を切り替えると部品の並びが変わり、透過効果の部品が作り直されて 1 フレーム背景が抜けた（マスター指摘 2026-12-21:
     * フォルダが開ききった瞬間に背景がちらつく）。並びは変えず、ここで切り替える。縁の光と下の陰りは軽いので、いつも描く。
     */
    depthWhen: () -> Boolean = { true },
    /** 影の濃さ（0〜1。描く所で読む）。止まってから影をふわっと出すのに使う（急に出ると、下側がちらついて見えた）。 */
    liftAlpha: () -> Float = { 1f },
): Modifier = composed {
    val env = LocalGlass.current
    val tint = spec.tint.takeOrElse { glassTint() }
    val colors = MaterialTheme.colorScheme
    val surface = colors.surface
    val state = env.hazeState
    if (spec.kind == SurfaceKind.None) return@composed this
    if (env.plain) return@composed this.clip(shape).background(spec.tint.takeOrElse { plainSurfaceColor() }, shape)
    // 壁紙に沈まないよう、下に柔らかい影を落とし、上の縁を光らせ下へ少し陰らせる（上から光が当たった厚みのある板。
    // マスター指摘 2026-12-19）。影・グラデーションはガラスの面でだけ許す（AGENTS.md 2.7）
    val dark = surface.luminance() < 0.5f
    val lifted = if (depth && spec.opacity > 0f) this.glassLift(shape, colors.scrim, dark, depthWhen, liftAlpha) else this
    val face = when {
        !env.real || state == null || spec.strength <= 0 ->
            lifted.clip(shape).background(tint.copy(alpha = FALLBACK_OPACITY), shape)
        // 壁紙だけを映す面で、壁紙の層が無いときは色味だけ
        spec.source == GlassSource.WallpaperOnly && !env.wallpaper -> lifted.clip(shape).background(tint.copy(alpha = spec.opacity), shape)
        // 壁紙の層があれば、中身の無い所は壁紙が映る。無ければ面の下の壁紙を色味で半分覆う
        spec.kind == SurfaceKind.Blur -> lifted.clip(shape).blurSurface(state, spec, tint, if (env.wallpaper) surface else tint.copy(alpha = WALLPAPER_VEIL))
        else -> lifted.refractSurface(state, spec, shape, tint, surface, if (env.wallpaper) surface else tint.copy(alpha = WALLPAPER_VEIL))
    }
    if (depth && spec.opacity > 0f) face.glassBevel(shape, colors.scrim, dark) else face
}

/**
 * 面の下の柔らかい影（面より先に描く）。影は大きさが変わったときに 1 回だけ絵（1 画素 1 バイトの濃さの絵）に焼き、
 * 面の形の内側を抜いておく。毎フレームは絵を貼るだけ（ぼかしを毎フレーム描くと、ページ送りのフレームが倍の時間に
 * なっていた。計測 2026-12-19: 中央値 21ms → 10ms）。
 */
private fun Modifier.glassLift(shape: androidx.compose.ui.graphics.Shape, scrim: Color, dark: Boolean, shown: () -> Boolean, fade: () -> Float): Modifier = composed {
    val alpha = if (dark) GLASS_SHADOW_ALPHA_DARK else GLASS_SHADOW_ALPHA_LIGHT
    val latestShown = androidx.compose.runtime.rememberUpdatedState(shown)
    val latestFade = androidx.compose.runtime.rememberUpdatedState(fade)
    // 出さない間は絵を焼かない（大きさが毎フレーム変わる間に焼き直さない）。出す時に 1 回だけ焼き、濃さは描く所で読む
    remember(shape, scrim, alpha) {
        Modifier.drawWithCache { if (latestShown.value()) bakedShadow(shape, scrim, alpha) { latestFade.value() } else onDrawBehind { } }
    }
}

private fun androidx.compose.ui.draw.CacheDrawScope.bakedShadow(
    shape: androidx.compose.ui.graphics.Shape,
    color: Color,
    alpha: Float,
    fade: () -> Float = { 1f },
): androidx.compose.ui.draw.DrawResult {
    val blur = GLASS_SHADOW_RADIUS.toPx()
    val dy = GLASS_SHADOW_Y.toPx()
    val pad = kotlin.math.ceil(blur * 2f + dy)
    val w = (size.width + pad * 2f).toInt()
    val h = (size.height + pad * 2f).toInt()
    if (size.width <= 0f || size.height <= 0f || w <= 0 || h <= 0) return onDrawBehind { }
    val path = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@bakedShadow)) }.asAndroidPath()
    val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ALPHA_8)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    canvas.translate(pad, pad + dy)
    canvas.drawPath(path, paint)
    // 面の内側は抜く（薄い面の真ん中に影が透けて汚れて見えないように）
    canvas.translate(0f, -dy)
    paint.maskFilter = null
    paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    canvas.drawPath(path, paint)
    val image = bitmap.asImageBitmap()
    val tint = androidx.compose.ui.graphics.ColorFilter.tint(color, androidx.compose.ui.graphics.BlendMode.SrcIn)
    val offset = androidx.compose.ui.geometry.Offset(-pad, -pad)
    return onDrawBehind {
        val a = alpha * fade().coerceIn(0f, 1f)
        if (a > 0f) drawImage(image, topLeft = offset, alpha = a, colorFilter = tint)
    }
}

/**
 * 面の厚みの影だけを敷く（検索欄。入力中の光と入れ替えるので、濃さ [fade] は描く所で読む）。大きさが変わったときに 1 回だけ焼く。
 * DropShadowPainter に任せていたときは、アプリ一覧を開くたびに影の絵を焼き直して引っかかった（実機の計測 2026-12-22）。
 */
@Composable
fun Modifier.glassLiftOnly(shape: androidx.compose.ui.graphics.Shape, fade: () -> Float): Modifier {
    val colors = MaterialTheme.colorScheme
    return glassLift(shape, colors.scrim, colors.surface.luminance() < 0.5f, { true }, fade)
}

/**
 * 形の外にだけ描く影・光（面の下に敷くと、薄い面の真ん中が透けて汚れて見える）。[shadows] は重ねる順に、
 * 濃さは描く所で読む（入れ替えの動きで再構成しない）。影の絵は Compose の DropShadowPainter が作って覚えておく。
 * 別の層（graphicsLayer）に入れない（層の大きさで光が切れる）。
 */
fun Modifier.outerShadow(
    shape: androidx.compose.ui.graphics.Shape,
    vararg shadows: androidx.compose.ui.graphics.shadow.Shadow,
    alphas: (Int) -> Float = { 1f },
): Modifier = composed {
    val painters = remember(shape, *shadows) { shadows.map { androidx.compose.ui.graphics.shadow.DropShadowPainter(shape, it) } }
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }
        onDrawBehind {
            clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) {
                painters.forEachIndexed { i, p ->
                    val a = alphas(i).coerceIn(0f, 1f)
                    if (a > 0f) with(p) { draw(size, alpha = a) }
                }
            }
        }
    }
}

/**
 * 面の厚み: 上の縁だけ細く光り（下へ向かって消える）、下の方はわずかに陰る。面の上・中身の下に描く（描いた絵は大きさが
 * 変わったときだけ作り直す）。
 */
private fun Modifier.glassBevel(shape: androidx.compose.ui.graphics.Shape, scrim: Color, dark: Boolean): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val stroke = GLASS_RIM_WIDTH.toPx()
    // 縁の線は内側へ半分ずらす（面を切り抜いていると、外側の半分が消える）
    val inset = androidx.compose.ui.geometry.Size((size.width - stroke).coerceAtLeast(1f), (size.height - stroke).coerceAtLeast(1f))
    val rimOutline = shape.createOutline(inset, layoutDirection, this)
    // 上は光、下は細い陰の線（明るい壁紙の上では光の線が溶けるので、下の陰の線で輪郭を残す。マスター指摘 2026-12-19）
    val rim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (dark) GLASS_RIM_ALPHA_DARK else GLASS_RIM_ALPHA_LIGHT),
        GLASS_RIM_FADE to Color.White.copy(alpha = 0f),
        GLASS_SHADE_START to scrim.copy(alpha = 0f),
        1f to scrim.copy(alpha = if (dark) GLASS_EDGE_ALPHA_DARK else GLASS_EDGE_ALPHA_LIGHT),
    )
    val shade = Brush.verticalGradient(
        GLASS_SHADE_START to Color.Transparent,
        1f to scrim.copy(alpha = if (dark) GLASS_SHADE_ALPHA_DARK else GLASS_SHADE_ALPHA_LIGHT),
    )
    onDrawBehind {
        drawOutline(outline, shade)
        translate(stroke / 2f, stroke / 2f) { drawOutline(rimOutline, rim, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)) }
    }
}

/** ページ送りで壁紙が動く量の上限（画面の幅に対する割合）。 */
private const val WALLPAPER_TRAVEL = 0.5f

/**
 * 端末が、止まっているホームの壁紙を描く倍率の目安（画面の真ん中から広げる。AOSP の値で、端末によって違う）。透過効果が映す絵の位置を、
 * 後ろに見えている端末の壁紙に近づける。画面に見せるのは端末の壁紙なので、ここが少し違っても壁紙の大きさは変わらない。
 */
private const val WALLPAPER_ZOOM = 1.1f

/** 画面の高さの割合 [v] に見えている、壁紙の絵の高さの割合（高さいっぱいに敷いたとき）。 */
fun wallpaperHeightAt(v: Float): Float = 0.5f + (v - 0.5f) / WALLPAPER_ZOOM

/**
 * 壁紙の絵（[w]×[h]）を、大きさ [screen] の画面に敷く場所。高さに合わせ、余った幅は [fraction] で送る。
 * 画面の方が横に広ければ、幅に合わせて広げて上下を切る（スマホの形で選んだ壁紙を、折りたたみの内側で出すとき）。
 */
fun wallpaperRect(w: Int, h: Int, screen: androidx.compose.ui.geometry.Size, fraction: Float): androidx.compose.ui.geometry.Rect {
    val scale = maxOf(screen.height / h, screen.width / w)
    val drawW = w * scale
    val drawH = h * scale
    // 広い画面に合わせて幅を広く残した絵でも、送る量は画面の幅の [WALLPAPER_TRAVEL] まで（ページを送るたびに大きく流れない）
    val extra = drawW - screen.width
    val left = -extra / 2f - (fraction - 0.5f) * minOf(extra, screen.width * WALLPAPER_TRAVEL)
    val top = (screen.height - drawH) / 2f
    val cx = screen.width / 2f
    val cy = screen.height / 2f
    return androidx.compose.ui.geometry.Rect(
        androidx.compose.ui.geometry.Offset(cx + (left - cx) * WALLPAPER_ZOOM, cy + (top - cy) * WALLPAPER_ZOOM),
        androidx.compose.ui.geometry.Size(drawW * WALLPAPER_ZOOM, drawH * WALLPAPER_ZOOM),
    )
}

/**
 * カードが映す、ぼかした壁紙。[image] はランチャーで選んだ壁紙のぼけた絵（アプリ一覧の後ろと同じもの）で、無ければ（端末で選んだ壁紙）窓の後ろに
 * OS がぼかした壁紙がある。[dim] は壁紙の暗さ、[veil] は文字を読ませるために絵の上に敷く色（濃さ込み）、[fraction] は壁紙の横の位置。
 */
@Immutable
class CardBackdrop(val image: androidx.compose.ui.graphics.ImageBitmap?, val dim: Float, val veil: Color = Color.Transparent, val fraction: () -> Float)

val LocalCardBackdrop = staticCompositionLocalOf<CardBackdrop?> { null }

/**
 * 重なって動くカードの透過効果の面。壁紙だけを映し、下に重なったカードは見せない（文字どうしがぶつかる）。ぼけた絵を、画面での自分の場所に合わせて
 * 貼るだけで、カードごとにぼかしを計算しない。絵が無いときは、下のカードを消して窓の後ろの壁紙を見せる。[face] は面の色（濃さ込み）、
 * [moving] は、置き場所を変えずに描く所で動かす値を読む（読んだ値が変わると貼り直す）。
 */
fun Modifier.cardGlass(backdrop: CardBackdrop, face: Color, moving: () -> Unit = {}): Modifier = composed {
    val scrim = MaterialTheme.colorScheme.scrim
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val at = remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    this.onGloballyPositioned { place[0] = it; at.value = it.positionInRoot() }.drawBehind {
        at.value
        moving()
        val veil = scrim.copy(alpha = backdrop.dim)
        val image = backdrop.image
        val c = place[0]?.takeIf { it.isAttached }
        if (image == null || c == null) {
            drawRect(face.compositeOver(backdrop.veil.compositeOver(veil)), blendMode = androidx.compose.ui.graphics.BlendMode.Src)
            return@drawBehind
        }
        val root = c.findRootCoordinates()
        val from = root.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero)
        val s = ((root.localPositionOf(c, androidx.compose.ui.geometry.Offset(size.width, 0f)).x - from.x) / size.width).takeIf { it > 0.01f } ?: 1f
        val r = wallpaperRect(image.width, image.height, androidx.compose.ui.geometry.Size(root.size.width.toFloat(), root.size.height.toFloat()), backdrop.fraction())
        clipRect {
            withTransform({ scale(1f / s, 1f / s, androidx.compose.ui.geometry.Offset.Zero); translate(r.left - from.x, r.top - from.y) }) {
                drawImage(image, dstSize = androidx.compose.ui.unit.IntSize(kotlin.math.ceil(r.width).toInt(), kotlin.math.ceil(r.height).toInt()))
            }
        }
        if (backdrop.dim > 0f) drawRect(veil)
        if (backdrop.veil.alpha > 0f) drawRect(backdrop.veil)
        drawRect(face)
    }
}

/** 面いっぱい（画面と同じ大きさ）に、[backdrop] を濃さ [alpha] で敷く。絵が無いときは、下のホームを消して窓の後ろの壁紙を見せる。 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardBackdrop(backdrop: CardBackdrop, scrim: Color, alpha: Float = 1f) {
    val veil = scrim.copy(alpha = backdrop.dim * alpha)
    val image = backdrop.image
    if (image == null) {
        // 途中の濃さでは、下のホームをその割合だけ消す
        if (alpha >= 1f) drawRect(veil, blendMode = androidx.compose.ui.graphics.BlendMode.Src)
        else { drawRect(scrim.copy(alpha = alpha), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut); drawRect(veil) }
        if (backdrop.veil.alpha > 0f) drawRect(backdrop.veil, alpha = alpha.coerceIn(0f, 1f))
        return
    }
    val r = wallpaperRect(image.width, image.height, size, backdrop.fraction())
    drawImage(image, dstOffset = androidx.compose.ui.unit.IntOffset(r.left.toInt(), r.top.toInt()), dstSize = androidx.compose.ui.unit.IntSize(kotlin.math.ceil(r.width).toInt(), kotlin.math.ceil(r.height).toInt()), alpha = alpha)
    if (backdrop.dim > 0f) drawRect(veil)
    if (backdrop.veil.alpha > 0f) drawRect(backdrop.veil, alpha = alpha.coerceIn(0f, 1f))
}

/**
 * 形が毎フレーム変わる面（フォルダの列）。[outline] の形で、透過効果ならぼけた壁紙を貼って [face] の色味を重ね、縁の光と下の陰りを付ける（[glassBevel] と同じ）。
 * 面ごとの屈折・ぼかしは形が変わるたびに作り直しになるので使わない。[backdrop] が無ければ [face] のベタ塗り。画面いっぱいの層で描く。
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFreeSurface(
    outline: androidx.compose.ui.graphics.Path, backdrop: CardBackdrop?, face: Color, scrim: Color, dark: Boolean, alpha: Float,
) {
    if (alpha <= 0f) return
    if (backdrop == null) { drawPath(outline, face, alpha = alpha); return }
    val box = outline.getBounds()
    val shade = Brush.verticalGradient(
        GLASS_SHADE_START to Color.Transparent,
        1f to scrim.copy(alpha = if (dark) GLASS_SHADE_ALPHA_DARK else GLASS_SHADE_ALPHA_LIGHT),
        startY = box.top, endY = box.bottom,
    )
    clipPath(outline) {
        // 面が薄いので、壁紙も一緒に濃くしていく（後から急に敷くと、下のホームの物がぱっと消える）
        drawCardBackdrop(backdrop, scrim, alpha.coerceAtMost(1f))
        drawRect(face, alpha = alpha)
        drawRect(shade, alpha = alpha)
    }
    val rim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (dark) GLASS_RIM_ALPHA_DARK else GLASS_RIM_ALPHA_LIGHT),
        GLASS_RIM_FADE to Color.White.copy(alpha = 0f),
        GLASS_SHADE_START to scrim.copy(alpha = 0f),
        1f to scrim.copy(alpha = if (dark) GLASS_EDGE_ALPHA_DARK else GLASS_EDGE_ALPHA_LIGHT),
        startY = box.top, endY = box.bottom,
    )
    drawPath(outline, rim, alpha = alpha, style = androidx.compose.ui.graphics.drawscope.Stroke(GLASS_RIM_WIDTH.toPx()))
}

/** 面の影（下へずらした柔らかい影）・上の縁の光・下の陰り。 */
private val GLASS_SHADOW_RADIUS = 18.dp
private val GLASS_SHADOW_Y = 6.dp
private const val GLASS_SHADOW_ALPHA_LIGHT = 0.20f
private const val GLASS_SHADOW_ALPHA_DARK = 0.34f
private val GLASS_RIM_WIDTH = 0.75.dp
private const val GLASS_RIM_ALPHA_LIGHT = 0.30f
private const val GLASS_RIM_ALPHA_DARK = 0.12f
/** 縁の光が消える所（高さの割合）。 */
private const val GLASS_RIM_FADE = 0.4f
private const val GLASS_SHADE_START = 0.55f
private const val GLASS_SHADE_ALPHA_LIGHT = 0.06f
private const val GLASS_SHADE_ALPHA_DARK = 0.14f
/** 下の縁の陰の線。 */
private const val GLASS_EDGE_ALPHA_LIGHT = 0.08f
private const val GLASS_EDGE_ALPHA_DARK = 0.16f

private fun inputOf(state: HazeState, source: GlassSource = GlassSource.All): HazeInput = when (source) {
    GlassSource.All -> HazeInput.Sources(state, HazeSourceSelection.All)
    GlassSource.WallpaperOnly -> HazeInput.Sources(state, HazeSourceSelection.All.where { it.key == HAZE_KEY_WALLPAPER })
}

private fun Modifier.blurSurface(state: HazeState, spec: SurfaceSpec, tint: Color, behind: Color): Modifier = composed {
    val radius = BLUR_RADIUS_MAX * (spec.strength.coerceIn(0, 10) / 10f)
    val style = remember(radius, tint, behind, spec.opacity) {
        HazeBlurStyle {
            // 粒（ノイズ）を足さない。既定の粒は、不透明度を下げると面の上でザラザラに見えた（マスター指摘 2026-12-18）
            noiseFactor(0f)
            blurRadius(radius)
            // 透かす元の無い所の色
            backgroundColor(behind)
            colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = spec.opacity))))
        }
    }
    hazeBlur(input = inputOf(state, spec.source), style = style, performanceMode = HazePerformanceMode.Performance)
}

/** ガラス: ぼかさず、縁の屈折で見せる（SumahoClaw 2.10 と同じ）。強さは屈折の強さ。 */
private fun Modifier.refractSurface(state: HazeState, spec: SurfaceSpec, shape: RoundedCornerShape, tint: Color, surface: Color, behind: Color): Modifier = composed {
    val colors = MaterialTheme.colorScheme
    val dark = surface.run { (red + green + blue) / 3f } < 0.5f
    val refraction = spec.strength.coerceIn(0, 10) / 10f
    val rimShadow = colors.scrim.copy(alpha = if (dark) 0.28f else 0.08f)
    val base = remember(shape, refraction, rimShadow, dark) {
        GlassStyle.clear.then {
            shape(shape)
            whitePoint(0f)
            surfaceProfile(SurfaceProfile.Squircle)
            ambientResponse(0.08f)
            // ライトは縁の光を強めて、明るい面の上でもガラスの輪郭が見えるように
            specularIntensity(if (dark) 0.4f else 0.6f)
            edgeShadow(rimShadow)
            chromaticAberrationStrength(0.12f * refraction)
            optics {
                copy(
                    refractionStrength = refraction,
                    refractionDisplacement = (refraction * 56f).dp,
                    refractionProfile = RefractionProfile.Edge((12f + 24f * refraction).dp),
                    refractionDetailIntensity = 0f,
                    // 後ろを軽くぼかす（すりガラス）。後ろのアイコンやウィジェットは形と色だけ残り、文字とぶつからない（マスター 2026-12-18）
                    blurRadius = OpticalSizeValue.Fixed(GLASS_FROST_BLUR),
                )
            }
        }
    }
    val style = base.material3(containerColor = behind, tint = tint.copy(alpha = spec.opacity))
    hazeGlass(input = inputOf(state, spec.source), style = style, performanceMode = HazePerformanceMode.Performance)
}

/**
 * 画面いっぱいのぼかし（フォルダ・ウィジェットの一覧の後ろ）。壁紙の層があれば壁紙もぼかす。無いときの壁紙は、
 * 呼び出し側が ReportWindowDepth で OS にぼかしてもらう。強さは固定で描き、開く割合は呼び出し側が
 * `graphicsLayer { alpha }` で掛ける（毎フレームの再構成を起こさない。AGENTS.md 2.8）。
 */
fun Modifier.backdropBlur(): Modifier = composed {
    val env = LocalGlass.current
    val strength = env.commonStrength.coerceAtMost(BACKDROP_STRENGTH_MAX)
    val state = env.hazeState
    val scrim = MaterialTheme.colorScheme.scrim
    if (env.plain || !env.real || state == null || strength <= 0) {
        this.background(scrim.copy(alpha = 0.35f))
    } else {
        val radius = BLUR_RADIUS_MAX * (strength.coerceIn(1, 10) / 10f)
        val style = remember(radius, scrim) {
            HazeBlurStyle {
                // 粒（ノイズ）を足さない。既定の粒は、不透明度を下げると面の上でザラザラに見えた（マスター指摘 2026-12-18）
                noiseFactor(0f)
                blurRadius(radius)
                colorEffects(listOf(HazeColorEffect.tint(scrim.copy(alpha = 0.15f))))
            }
        }
        hazeBlur(input = inputOf(state), style = style, performanceMode = HazePerformanceMode.Performance)
    }
}

/** 検索欄の面の不透明度（共通の不透明度が既定のとき）。 */
private const val SEARCH_BAR_ALPHA = 0.92f

/**
 * 検索欄（ホームのピル・アプリ一覧・ウィジェットの検索）の面の色。Pixel のホームと同じく、テーマの面の色
 * （surfaceContainerHigh）で塗る（マスター指定 2026-12-18）。下にはぼかしを敷き、共通の不透明度で一緒に薄くなる。
 */
@Composable
fun searchBarColor(): Color {
    val env = LocalGlass.current
    if (env.plain) return MaterialTheme.colorScheme.surfaceContainerHigh
    val alpha = (SEARCH_BAR_ALPHA * env.commonOpacity / LauncherSettings.DEFAULT_GLASS_OPACITY).coerceIn(0f, 1f)
    return MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
}

/** アプリ一覧の後ろ（壁紙）のぼかしの最大の半径。透過効果の強さで決まる（4 未満は 4 の値）。 */
fun drawerBackdropRadius(strength: Int): androidx.compose.ui.unit.Dp = if (strength <= 0) 0.dp else BLUR_RADIUS_MAX * (strength.coerceIn(4, 10) / 10f)

/** カレンダーとフィードの後ろのぼかしの半径。アプリ一覧の後ろの何倍も強くして、壁紙の輪郭を溶かす（案 C。マスター選択 2026-12-26）。透過効果の強さに付いて変わる。 */
fun sideBackdropRadius(strength: Int): androidx.compose.ui.unit.Dp = drawerBackdropRadius(strength) * SIDE_BLUR
private const val SIDE_BLUR = 3.8f

/** 端末で選んだ壁紙を OS にぼかしてもらうときの上限（これより大きくしても見た目は変わらず、重くなる）。 */
val SIDE_WINDOW_BLUR_MAX = 60.dp

/**
 * メニュー・ポップアップの面。後ろのアイコン・ウィジェットも映す（映さないと後ろが透けず穴に見えた）。
 * ガラスは後ろを軽くぼかすので（GLASS_FROST_BLUR）、映った物は形と色だけ残り、文字とぶつからない（マスター 2026-12-18）。
 */
@Composable
fun menuSpec(): SurfaceSpec {
    return commonSpec(CommonOpacity.menu, source = GlassSource.All)
}

/** シート背後の文字が読めなくなる程度で止める。 */
private const val BACKDROP_STRENGTH_MAX = 6

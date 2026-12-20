package jp.miyavi.android.kobitolauncher.core.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.net.Uri
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.apps.AppRepository
import jp.miyavi.android.kobitolauncher.core.model.IconOverride
import jp.miyavi.android.kobitolauncher.core.store.LauncherStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * そのときのアイコンの出どころ（マスター指定 2026-12-20）。アプリごとの差し替え → 全体のアイコンパック → アプリの絵 の順に当てる。
 * キャッシュのキーに出どころを含めるので、パックを変えると全部の絵が描き直される。
 */
class IconSourceState(
    val pack: IconPack?,
    private val overrides: Map<String, IconOverride>,
    /** 差し替えに使うパック（全体のパックと違うものを含む）。 */
    private val packs: Map<String, IconPack>,
    private val imageDir: File,
) {
    /** 中身の印（同じなら描き直さない）。 */
    val signature: String = buildString {
        append(pack?.info?.packageName).append('@').append(pack?.version)
        packs.toSortedMap().forEach { (k, v) -> append('|').append(k).append('@').append(v.version) }
        append('|').append(overrides.toSortedMap())
    }

    fun keyFor(entry: AppEntry): String {
        val base = "${entry.component.packageName}/${entry.component.className}@${entry.versionStamp}"
        val override = overrides[componentKey(entry)]
        override?.image?.let { return "$base|img:$it" }
        override?.pack?.let { p -> packs[p]?.let { return "$base|ov:$p@${it.version}/${override.drawable}" } }
        return pack?.let { "$base|pack:${it.info.packageName}@${it.version}" } ?: base
    }

    /** 描く絵（重い。画面の処理の外で呼ぶ）。 */
    fun drawable(entry: AppEntry, dpi: Int, sizePx: Int): Drawable? {
        val override = overrides[componentKey(entry)]
        override?.image?.let { imageDrawable(File(imageDir, AppIconSource.imageName(componentKey(entry))))?.let { return it } }
        override?.pack?.let { p -> override.drawable?.let { name -> packs[p]?.drawable(name)?.let { return it } } }
        val original = { entry.info.getIcon(dpi) }
        return pack?.iconFor(entry.component, original, sizePx) ?: original()
    }

    /** 差し替えているか（「元のアイコンに戻す」を出すか）。 */
    fun overridden(entry: AppEntry): IconOverride? = overrides[componentKey(entry)]

    private fun componentKey(entry: AppEntry) = "${entry.component.packageName}/${entry.component.className}"

    /**
     * 写真の絵。四角いっぱいの絵なので、アダプティブアイコンの地の層にして、どの形でも形いっぱいに切り抜く
     * （層は見える範囲の 1.5 倍で描かれるので、各辺 1/6 内側へ寄せて、見える範囲ちょうどにする）。
     */
    private fun imageDrawable(file: File): Drawable? {
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() ?: return null
        return AdaptiveIconDrawable(InsetDrawable(BitmapDrawable(null, bmp), LAYER_INSET), null)
    }

    private companion object {
        const val LAYER_INSET = 1f / 6f
    }
}

class AppIconSource(
    private val context: Context,
    scope: CoroutineScope,
    store: LauncherStore,
    apps: AppRepository,
    val packs: IconPackRepository,
) {
    private val imageDir = File(context.filesDir, "icon_overrides").apply { mkdirs() }

    /** null はまだ読んでいない（パックを読む前にアプリの絵を出して入れ替わるのを避ける）。 */
    val state: StateFlow<IconSourceState?> = combine(
        store.settings.map { it.iconPack to it.iconOverrides }.distinctUntilChanged(),
        // パックの更新・削除で読み直す（パックはランチャーに出るアプリなので、アプリの一覧が変わる）
        apps.apps,
    ) { (packName, overrides), _ ->
        val names = (listOfNotNull(packName) + overrides.values.mapNotNull { it.pack }).distinct()
        val loaded = names.mapNotNull { name -> packs.load(name)?.let { name to it } }.toMap()
        IconSourceState(packName?.let(loaded::get), overrides, loaded, imageDir)
    }.distinctUntilChanged { a, b -> a.signature == b.signature }
        .flowOn(Dispatchers.IO)
        .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    /**
     * 写真から選んだ絵を、正方形に切り取って手元に保存する（ランチャーの中だけ。外へは出さない）。
     * 返す値は保存した時刻（キャッシュのキーに入れて描き直す）。読めなければ null。
     */
    suspend fun saveImage(componentKey: String, uri: Uri): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = IMAGE_PX.toFloat() / minOf(info.size.width, info.size.height)
                if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val side = minOf(decoded.width, decoded.height)
            val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
            val file = File(imageDir, imageName(componentKey))
            file.outputStream().use { square.compress(Bitmap.CompressFormat.PNG, 100, it) }
            System.currentTimeMillis()
        }.getOrNull()
    }

    /** 写真の絵を消す（元に戻したとき）。 */
    suspend fun deleteImage(componentKey: String) = withContext(Dispatchers.IO) {
        File(imageDir, imageName(componentKey)).delete()
    }

    companion object {
        /** 写真の絵の一辺（アイコンの絵の一番大きい大きさより大きく）。 */
        private const val IMAGE_PX = 288

        fun imageName(componentKey: String): String =
            MessageDigest.getInstance("SHA-1").digest(componentKey.toByteArray()).joinToString("") { "%02x".format(it) } + ".png"
    }
}

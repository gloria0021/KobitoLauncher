package jp.miyavi.android.kobitolauncher.feature.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Settings
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page

/**
 * 初めて起動したときの配置（Pixel のホームに倣う）。ドックに電話・メッセージ・ブラウザ・カメラ、
 * ホームの一番下の行にギャラリー・Play ストア・設定・Google のアプリをまとめたフォルダ（多ければ大と小に分ける）。
 * アプリはパッケージ名を決め打ちせず、役割の既定のアプリを端末に問い合わせて選ぶ（メーカーごとに違うため）。
 */
object DefaultLayout {
    private const val PLAY_STORE = "com.android.vending"

    fun build(context: Context, apps: List<AppKey>, columns: Int, rows: Int, dockSize: Int): HomeLayout {
        val pm = context.packageManager
        fun role(intent: Intent) = rolePackage(pm, intent)
        val dock = listOf(
            role(Intent(Intent.ACTION_DIAL)),
            role(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)),
            role(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)),
            role(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
        )
        val row = listOf(
            role(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)),
            PLAY_STORE,
            role(Intent(Settings.ACTION_SETTINGS)),
        )
        return arrange(apps, dock, row, columns, rows, dockSize)
    }

    /** 既定のアプリ。既定が決まっていない（選ぶ画面になる）ときは、応えられる最初のアプリ。 */
    private fun rolePackage(pm: PackageManager, intent: Intent): String? =
        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }
            ?: pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).firstOrNull()?.activityInfo?.packageName

    /** [apps] は一覧の並び（名前順）。見つからない役割は飛ばし、同じアプリは 2 回置かない。 */
    internal fun arrange(apps: List<AppKey>, dockPackages: List<String?>, rowPackages: List<String?>, columns: Int, rows: Int, dockSize: Int): HomeLayout {
        var nextId = 2L
        val used = mutableSetOf<String>()
        fun take(pkg: String?): AppKey? = pkg?.takeIf { used.add(it) }?.let { p -> apps.firstOrNull { it.packageName == p } }

        val dockApps = dockPackages.mapNotNull(::take).take(dockSize)
        val dock: List<HomeItem?> = List(dockSize) { i -> dockApps.getOrNull(i)?.let { AppItem(nextId++, it) } }

        // 行のアプリを先に決めてから、残りの Google のアプリをまとめる。4 つ以上なら前半を大（2×2）、後半を小のフォルダに分ける
        // （大は一番下の行の上の左に置く。マスター指定 2026-12-19）。分けた後半が 1 つならフォルダにせずそのアプリ
        val rowApps = rowPackages.mapNotNull(::take).map { listOf(it) }
        val google = apps.filter { it.packageName.startsWith("com.google.") && it.packageName !in used }
        val large = if (google.size >= 4 && rows >= 3 && columns >= 2) google.take((google.size + 1) / 2) else emptyList()
        val rest = google.drop(large.size)
        val slots = rowApps + listOfNotNull(rest.takeIf { it.isNotEmpty() })
        val y = rows - 1
        fun folder(contents: List<AppKey>, cell: Cell, isLarge: Boolean) =
            FolderItem(nextId++, name = "Google", contents = contents.map { AppItem(nextId++, it) }, cell = cell, large = isLarge)
        val items = slots.take(columns).mapIndexed { x, slot ->
            if (slot.size == 1) AppItem(nextId++, slot.single(), Cell(x, y)) else folder(slot, Cell(x, y), false)
        } + listOfNotNull(large.takeIf { it.isNotEmpty() }?.let { folder(it, Cell(0, y - 2), true) })
        return HomeLayout(pages = listOf(Page(1, items)), dock = dock, nextId = nextId)
    }
}

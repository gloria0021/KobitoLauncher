package jp.miyavi.android.kobitolauncher

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import org.robolectric.Shadows.shadowOf

/** 名前とアイコンのあるアプリが端末に入っていることにする（試験だけ。LauncherActivityInfo は公開の作り方が無い）。画面を作る前に呼ぶ。 */
object FakeApps {
    const val CLASS = "Main"
    private val icons = listOf(R.drawable.ic_huge_news, R.drawable.ic_huge_bookmark, R.drawable.ic_huge_settings, R.drawable.ic_huge_layers, R.drawable.ic_huge_share, R.drawable.ic_huge_edit, R.drawable.ic_huge_plus)

    fun packageOf(name: String) = "fake.${name.hashCode().toUInt()}"

    fun install(context: Context, names: List<String>) {
        val apps = shadowOf(context.getSystemService(LauncherApps::class.java))
        names.forEachIndexed { i, label -> apps.addActivity(Process.myUserHandle(), info(context, label, icons[i % icons.size])) }
    }

    private fun info(context: Context, label: String, image: Int): LauncherActivityInfo {
        val activity = ActivityInfo().apply {
            packageName = packageOf(label); name = CLASS; nonLocalizedLabel = label; icon = image
            applicationInfo = context.applicationInfo
        }
        val internal = Class.forName("android.content.pm.LauncherActivityInfoInternal")
        val made = internal.declaredConstructors.maxBy { it.parameterCount }.let { c ->
            c.isAccessible = true
            c.newInstance(*c.parameterTypes.map { t -> when (t) { ActivityInfo::class.java -> activity; UserHandle::class.java -> Process.myUserHandle(); Boolean::class.java -> false; Int::class.java -> 0; else -> null } }.toTypedArray())
        }
        val c = LauncherActivityInfo::class.java.declaredConstructors.first { internal in it.parameterTypes }
        c.isAccessible = true
        return c.newInstance(*c.parameterTypes.map { t -> when (t) { Context::class.java -> context; UserHandle::class.java -> Process.myUserHandle(); internal -> made; else -> null } }.toTypedArray()) as LauncherActivityInfo
    }
}

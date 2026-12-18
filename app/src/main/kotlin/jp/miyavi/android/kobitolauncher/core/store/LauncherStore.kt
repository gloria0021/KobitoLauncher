package jp.miyavi.android.kobitolauncher.core.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(name = "launcher")

/**
 * ホームの配置・非表示の一覧・見た目の設定を端末の中に置く（research R10、憲章 IV）。
 * どれも JSON 1 つずつ。書き込みは操作を確定したときだけ呼ぶ。
 */
class LauncherStore(context: Context) {
    private val store = context.applicationContext.launcherDataStore

    val layout: Flow<HomeLayout> = store.data.map { decode(it[LAYOUT], HomeLayout()) }
    val settings: Flow<LauncherSettings> = store.data.map { decode(it[SETTINGS], LauncherSettings()).sanitized() }
    val hidden: Flow<Set<AppKey>> = store.data.map { decode<List<AppKey>>(it[HIDDEN], emptyList()).toSet() }

    suspend fun updateLayout(transform: (HomeLayout) -> HomeLayout) {
        store.edit { it[LAYOUT] = LauncherJson.encodeToString(transform(decode(it[LAYOUT], HomeLayout()))) }
    }

    suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        store.edit {
            val next = transform(decode(it[SETTINGS], LauncherSettings()).sanitized()).sanitized()
            it[SETTINGS] = LauncherJson.encodeToString(next)
        }
    }

    suspend fun updateHidden(transform: (Set<AppKey>) -> Set<AppKey>) {
        store.edit {
            val next = transform(decode<List<AppKey>>(it[HIDDEN], emptyList()).toSet())
            it[HIDDEN] = LauncherJson.encodeToString(next.toList())
        }
    }

    suspend fun snapshot(): Triple<HomeLayout, Set<AppKey>, LauncherSettings> {
        val prefs = store.data.first()
        return Triple(
            decode(prefs[LAYOUT], HomeLayout()),
            decode<List<AppKey>>(prefs[HIDDEN], emptyList()).toSet(),
            decode(prefs[SETTINGS], LauncherSettings()).sanitized(),
        )
    }

    /** 3 つをまとめて置き換える（バックアップの読み込み。1 回の書き込みで行うので途中で止まらない）。 */
    /**
     * 配置・非表示・設定をまとめて置き換え、置き換える前の配置を返す（1 回の保存の中で読むので、ほかの保存と食い違わない）。
     * 前のウィジェットの結び付けを外すのは、保存が成功してから（コードレビュー 2026-12-19）。
     */
    suspend fun replaceAll(layout: HomeLayout, hidden: Set<AppKey>, settings: LauncherSettings): HomeLayout {
        var previous = HomeLayout()
        store.edit {
            previous = decode(it[LAYOUT], HomeLayout())
            it[LAYOUT] = LauncherJson.encodeToString(layout)
            it[HIDDEN] = LauncherJson.encodeToString(hidden.toList())
            it[SETTINGS] = LauncherJson.encodeToString(settings.sanitized())
        }
        return previous
    }

    private inline fun <reified T> decode(raw: String?, fallback: T): T =
        raw?.let { runCatching { LauncherJson.decodeFromString<T>(it) }.getOrNull() } ?: fallback

    private companion object {
        val LAYOUT = stringPreferencesKey("layout")
        val SETTINGS = stringPreferencesKey("settings")
        val HIDDEN = stringPreferencesKey("hidden")
    }
}

/** 保存とバックアップで共通の JSON。知らない項目は無視し、既定値も書く。 */
val LauncherJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = true
}

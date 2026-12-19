package jp.miyavi.android.kobitolauncher.core.store

import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Dispatchers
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

    // 生の JSON が変わったときだけ、画面の処理の外で読む（設定だけを保存しても、配置と非表示まで読み直していた。コードレビュー 2026-12-19）
    val layout: Flow<HomeLayout> = store.data.map { it[LAYOUT] }.distinctUntilChanged()
        .map { decode(it, HomeLayout()) }.flowOn(Dispatchers.Default)
    val settings: Flow<LauncherSettings> = store.data.map { it[SETTINGS] }.distinctUntilChanged()
        .map { decode(it, LauncherSettings()).sanitized() }.flowOn(Dispatchers.Default)
    val hidden: Flow<Set<AppKey>> = store.data.map { it[HIDDEN] }.distinctUntilChanged()
        .map { decode<List<AppKey>>(it, emptyList()).toSet() }.flowOn(Dispatchers.Default)

    suspend fun updateLayout(transform: (HomeLayout) -> HomeLayout) {
        store.edit {
            val current = decode(it[LAYOUT], HomeLayout())
            val next = transform(current)
            // まだ保存が無く何も変わらないとき（起動時の詰め直し）は書かない。書くと初めての起動の配置（seedLayout）が入らなかった
            if (it[LAYOUT] != null || next != current) it[LAYOUT] = LauncherJson.encodeToString(next)
        }
    }

    /** 配置をまだ一度も保存していないとき（初めての起動）だけ、[build] の配置を入れる。 */
    suspend fun seedLayout(build: () -> HomeLayout) {
        if (store.data.first()[LAYOUT] != null) return
        val layout = build()
        store.edit { if (it[LAYOUT] == null) it[LAYOUT] = LauncherJson.encodeToString(layout) }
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

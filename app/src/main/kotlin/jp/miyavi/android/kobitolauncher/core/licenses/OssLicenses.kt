package jp.miyavi.android.kobitolauncher.core.licenses

import android.content.Context
import androidx.compose.runtime.Immutable
import jp.miyavi.android.kobitolauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** 1 つの許諾（種類の名前と全文）。 */
@Immutable
data class OssLicense(val name: String, val text: String?, val url: String?)

/** ライセンスの一覧の 1 行（ライブラリ・アイコンなど）。 */
@Immutable
data class OssEntry(val id: String, val name: String, val version: String?, val licenses: List<OssLicense>) {
    val licenseNames: String get() = licenses.joinToString(" / ") { it.name }
}

/**
 * 同梱したもののライセンス（SumahoClaw の OssLicenses と同じ作り）。ライブラリの分はビルドで依存関係から作る
 * `res/raw/aboutlibraries.json`、依存関係に出ないもの（アイコン）は `assets/licenses/` から足す。どちらも端末内にあり、通信しない。
 */
object OssLicenses {
    /** 依存関係に出ないもの。ファイルは assets/licenses/ に置く。 */
    private val bundled = listOf(
        Bundled("hugeicons", "Hugeicons (Stroke Rounded)", "MIT License", "hugeicons-MIT.md"),
    )

    /** 名前の順に並べた一覧。メインスレッドの外で読む。 */
    suspend fun load(context: Context): List<OssEntry> = withContext(Dispatchers.IO) {
        val json = context.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
        val fromDependencies = parse(Json.parseToJsonElement(json).jsonObject)
        val fromAssets = bundled.mapNotNull { b ->
            val text = runCatching { context.assets.open("licenses/${b.file}").bufferedReader().use { it.readText() } }.getOrNull()
                ?: return@mapNotNull null
            OssEntry(b.id, b.name, null, listOf(OssLicense(b.license, text, null)))
        }
        (fromDependencies + fromAssets).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /** `aboutlibraries.json`（`libraries` と、許諾の id ごとの `licenses`）を読む。 */
    internal fun parse(root: JsonObject): List<OssEntry> {
        val licenses = root["licenses"] as? JsonObject ?: JsonObject(emptyMap())
        fun license(id: String): OssLicense? {
            val obj = licenses[id] as? JsonObject ?: return null
            return OssLicense(
                name = obj.string("name")?.takeIf(String::isNotBlank) ?: id,
                text = obj.string("content")?.takeIf(String::isNotBlank),
                url = obj.string("url")?.takeIf(String::isNotBlank),
            )
        }
        return (root["libraries"] as? JsonArray).orEmpty().mapNotNull { element ->
            val lib = element as? JsonObject ?: return@mapNotNull null
            val id = lib.string("uniqueId") ?: return@mapNotNull null
            val ids = (lib["licenses"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            OssEntry(
                id = id,
                name = lib.string("name")?.takeIf(String::isNotBlank) ?: id,
                version = lib.string("artifactVersion"),
                licenses = ids.mapNotNull(::license),
            )
        }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private data class Bundled(val id: String, val name: String, val license: String, val file: String)
}

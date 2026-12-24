package jp.miyavi.android.kobitolauncher.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.feed.FeedRepository
import jp.miyavi.android.kobitolauncher.core.feed.FeedTranslator
import jp.miyavi.android.kobitolauncher.core.feed.Opml
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.feed.FeedSuggestions
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 登録したサイトの一覧（並び替え・名前・画像・削除）。押した行がその場で開く。 */
@Composable
internal fun FeedSitesList(settings: LauncherSettings, commit: (LauncherSettings) -> Unit) {
    val repo = LocalContext.current.launcherApp.feed
    val cache by repo.cache.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    // 消した直後は「元に戻す」を出す（ページにいる間）
    var undo by remember { mutableStateOf<Pair<Int, FeedSite>?>(null) }
    val sites = settings.feedSites
    fun change(next: List<FeedSite>) = commit(settings.copy(feedSites = next))
    Column(Modifier.padding(horizontal = Spacing.l)) {
        undo?.let { (at, site) ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = Spacing.s).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.inverseSurface).padding(start = Spacing.l, end = Spacing.xs).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.feed_site_removed, site.name), color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
                TextButton(onClick = { change(sites.toMutableList().apply { if (none { it.url == site.url }) add(at.coerceAtMost(size), site) }); undo = null }) {
                    Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary)
                }
            }
        }
        sites.forEachIndexed { i, site ->
            androidx.compose.runtime.key(site.url) {
                val top = if (i == 0) 24.dp else 6.dp
                val bottom = if (i == sites.lastIndex) 24.dp else 6.dp
                SiteRow(
                    site, icon = cache?.status?.get(site.url)?.icon, failures = cache?.status?.get(site.url)?.failures ?: 0, open = opened == site.url,
                    shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                    onOpen = { opened = if (opened == site.url) null else site.url },
                    onRename = { name -> if (name.isNotBlank()) change(sites.map { if (it.url == site.url) it.copy(name = name.trim()) else it }) },
                    onMove = { d -> change(sites.toMutableList().apply { add((i + d).coerceIn(0, size - 1), removeAt(i)) }) },
                    canUp = i > 0, canDown = i < sites.lastIndex,
                    onDelete = { undo = i to site; opened = null; change(sites.filterNot { it.url == site.url }) },
                )
            }
        }
        if (sites.isEmpty()) Text(stringResource(R.string.feed_sites_none), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Spacing.l))
    }
}

@Composable
private fun SiteRow(
    site: FeedSite, icon: String?, failures: Int, open: Boolean, shape: RoundedCornerShape, onOpen: () -> Unit, onRename: (String) -> Unit,
    onMove: (Int) -> Unit, canUp: Boolean, canDown: Boolean, onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    var name by remember(site.name) { mutableStateOf(site.name) }
    Column(Modifier.padding(vertical = 1.dp).fillMaxWidth().clip(shape).background(colors.surfaceContainerHigh)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 72.dp).padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            Box(Modifier.size(40.dp).background(if (failures > 0) colors.errorContainer else colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                // 続けて受け取れていないサイトは、印の形でも分かる（FR-042）
                if (failures > 0) Icon(painterResource(R.drawable.ic_huge_info), contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(20.dp))
                else if (icon != null) jp.miyavi.android.kobitolauncher.feature.feed.FeedSiteIcon(icon, Modifier.fillMaxSize().clip(CircleShape))
                else Icon(painterResource(R.drawable.ic_huge_news), contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(site.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (failures > 0) stringResource(R.string.feed_site_failing, failures) else site.url.substringAfter("://"),
                    style = MaterialTheme.typography.bodySmall, color = if (failures > 0) colors.error else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(painterResource(if (open) R.drawable.ic_huge_arrow_up else R.drawable.ic_huge_arrow_down), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        AnimatedVisibility(
            open, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()), label = "feedSite",
        ) {
            Column(Modifier.padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                OutlinedTextField(
                    name, { name = it.take(LauncherSettings.FEED_NAME_MAX) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.feed_site_name)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onRename(name); defaultKeyboardAction(ImeAction.Done) }),
                    trailingIcon = if (name != site.name && name.isNotBlank()) ({ TextButton(onClick = { onRename(name) }) { Text(stringResource(R.string.save)) } }) else null,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ onMove(-1) }, enabled = canUp) { Icon(painterResource(R.drawable.ic_huge_arrow_up), stringResource(R.string.feed_site_up), Modifier.size(20.dp)) }
                    FilledTonalIconButton({ onMove(1) }, enabled = canDown) { Icon(painterResource(R.drawable.ic_huge_arrow_down), stringResource(R.string.feed_site_down), Modifier.size(20.dp)) }
                    Box(Modifier.weight(1f))
                    FilledTonalButton(onDelete) { Icon(painterResource(R.drawable.ic_huge_delete), null, Modifier.padding(end = Spacing.s).size(18.dp)); Text(stringResource(R.string.feed_site_delete)) }
                }
            }
        }
    }
}

/** サイトを足す: アドレスから探して、見出しを確かめてから足す（FR-040）。下におすすめ。 */
@Composable
internal fun FeedAddPage(settings: LauncherSettings, commit: (LauncherSettings) -> Unit) {
    val repo = LocalContext.current.launcherApp.feed
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FeedRepository.Probe?>(null) }
    fun find() {
        if (busy || text.isBlank()) return
        busy = true; result = null
        scope.launch { try { result = repo.probe(text) } finally { busy = false } }
    }
    fun add(site: FeedSite) = commit(settings.copy(feedSites = (settings.feedSites + site).distinctBy { it.url }))
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
        OutlinedTextField(
            text, { text = it; result = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.feed_add_hint)) }, singleLine = true, shape = CircleShape,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { find() }),
            leadingIcon = { Icon(painterResource(R.drawable.ic_huge_link), null, Modifier.size(20.dp)) },
        )
        Button(::find, Modifier.fillMaxWidth().padding(top = Spacing.s).heightIn(min = 52.dp), enabled = text.isNotBlank() && !busy) {
            if (busy) @OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class) androidx.compose.material3.LoadingIndicator(Modifier.size(28.dp), color = colors.primary)
            else Text(stringResource(R.string.feed_add_find))
        }
        when (val r = result) {
            null -> Unit
            is FeedRepository.Probe.Found -> Column(Modifier.padding(top = Spacing.m).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.primaryContainer).padding(Spacing.l).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(r.site.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.onPrimaryContainer)
                r.headlines.forEach { Text("・$it", style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Spacing.xs)) }
                val has = settings.feedSites.any { it.url == r.site.url }
                Button({ add(r.site); text = ""; result = null }, Modifier.align(Alignment.End).padding(top = Spacing.m), enabled = !has) { Text(stringResource(if (has) R.string.feed_add_already else R.string.feed_add_confirm)) }
            }
            else -> Text(
                stringResource(when (r) { FeedRepository.Probe.BadAddress -> R.string.feed_add_bad; FeedRepository.Probe.Offline -> R.string.feed_add_offline; else -> R.string.feed_add_not_found }),
                color = colors.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        FeedSuggestions(settings.feedSites.mapTo(HashSet()) { it.url }, { site, on -> if (on) add(site) else commit(settings.copy(feedSites = settings.feedSites.filterNot { it.url == site.url })) })
    }
}

/** ミュートする言葉（FR-045）。 */
@Composable
internal fun FeedMutePage(settings: LauncherSettings, commit: (LauncherSettings) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun add() { if (text.isNotBlank()) commit(settings.copy(feedMutedWords = (settings.feedMutedWords + text.trim()).distinct())); text = "" }
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.feed_mute_hint)) }, singleLine = true, shape = CircleShape, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
            Button(::add, Modifier.heightIn(min = 52.dp), enabled = text.isNotBlank()) { Text(stringResource(R.string.feed_mute_add)) }
        }
        FlowRow(Modifier.padding(top = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            val removeLabel = stringResource(R.string.feed_site_delete)
            settings.feedMutedWords.forEach { word ->
                InputChip(true, { commit(settings.copy(feedMutedWords = settings.feedMutedWords - word)) }, { Text(word) }, trailingIcon = { Icon(painterResource(R.drawable.ic_huge_close), removeLabel, Modifier.size(16.dp)) })
            }
        }
    }
}

/** 一覧の取り込みと書き出し（OPML。FR-043）。返すのは、取り込む・書き出すを始める操作。 */
@Composable
internal fun rememberFeedOpml(settings: LauncherSettings, commit: (LauncherSettings) -> Unit, say: (String) -> Unit): Pair<() -> Unit, () -> Unit> {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val latest = androidx.compose.runtime.rememberUpdatedState(settings)
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytes(Opml.MAX_BYTES + 1) } }.getOrNull()?.takeIf { it.size <= Opml.MAX_BYTES }?.let { Opml.read(it.inputStream()) }
            }
            if (read == null) { say(resources.getString(R.string.feed_opml_bad)); return@launch }
            val have = latest.value.feedSites.mapTo(HashSet()) { it.url }
            val add = read.sites.filterNot { it.url in have }.take(LauncherSettings.FEED_SITES_MAX - have.size)
            commit(latest.value.copy(feedSites = latest.value.feedSites + add))
            say(resources.getString(R.string.feed_opml_done, add.size, read.sites.count { it.url in have }, read.unreadable))
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Opml.write(latest.value.feedSites).toByteArray()) } }.isSuccess }
            say(resources.getString(if (ok) R.string.feed_opml_saved else R.string.feed_opml_bad))
        }
    }
    return remember(importer, exporter) { { importer.launch(arrayOf("*/*")) } to { exporter.launch("kobitolauncher-feeds.opml") } }
}

/** 翻訳に使うモデルの用意（取得するのは AICore。接続の許可のカードと同じ形）。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedModelCard(state: FeedTranslator.State, onDownload: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val loading = state as? FeedTranslator.State.Downloading
    val checking = state == FeedTranslator.State.Checking
    val calm = loading != null || checking
    val failed = state == FeedTranslator.State.Failed
    Column(
        Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(if (calm) colors.surfaceContainerHigh else colors.tertiaryContainer).padding(Spacing.l).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        val ink = if (calm) colors.onSurface else colors.onTertiaryContainer
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            Box(Modifier.size(40.dp).background(if (calm) colors.primary else colors.tertiary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(if (failed) R.drawable.ic_huge_info else R.drawable.ic_huge_download), contentDescription = null, tint = if (calm) colors.onPrimary else colors.onTertiary, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (checking) R.string.feed_model_checking else if (loading != null) R.string.feed_model_loading else if (failed) R.string.feed_model_failed else R.string.feed_model_title), style = MaterialTheme.typography.titleMedium, color = ink)
                if (!checking) Text(stringResource(if (loading != null) R.string.feed_model_loading_summary else if (failed) R.string.feed_model_failed_summary else R.string.feed_model_summary), style = MaterialTheme.typography.bodySmall, color = ink)
            }
        }
        if (loading != null) {
            val total = loading.total
            if (total != null) {
                val part = (loading.bytes.toFloat() / total).coerceIn(0f, 1f)
                androidx.compose.material3.LinearWavyProgressIndicator(progress = { part }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.feed_model_progress, loading.bytes / 1_000_000, total / 1_000_000, (part * 100).toInt()), style = MaterialTheme.typography.bodySmall, color = ink)
            } else androidx.compose.material3.LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        } else if (checking) androidx.compose.material3.LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        else androidx.compose.material3.Button(onDownload, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(if (failed) R.string.feed_model_retry else R.string.feed_model_download)) }
    }
}

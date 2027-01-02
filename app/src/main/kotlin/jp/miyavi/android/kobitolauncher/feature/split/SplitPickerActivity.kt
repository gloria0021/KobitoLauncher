package jp.miyavi.android.kobitolauncher.feature.split

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.apps.AppEntry
import jp.miyavi.android.kobitolauncher.core.apps.AppLabels
import jp.miyavi.android.kobitolauncher.core.apps.DrawerPins
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherTheme
import jp.miyavi.android.kobitolauncher.core.designsystem.ProvideLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.search.SearchMatcher
import jp.miyavi.android.kobitolauncher.feature.drawer.SearchField
import jp.miyavi.android.kobitolauncher.feature.home.componentKey
import jp.miyavi.android.kobitolauncher.feature.home.labelStyle
import jp.miyavi.android.kobitolauncher.feature.home.opensInWindow
import jp.miyavi.android.kobitolauncher.feature.home.rememberAppIcon
import jp.miyavi.android.kobitolauncher.feature.home.rememberIconSpec
import jp.miyavi.android.kobitolauncher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/** 選ぶ一覧に出すアプリ。[shown] はアプリ一覧と同じ並び、[all] は検索の対象（非表示を含む）。 */
internal data class SplitChoices(val settings: LauncherSettings, val shown: List<AppEntry>, val all: List<AppEntry>) {
    fun matching(query: String): List<AppEntry> = SearchMatcher.normalize(query).let { q -> if (q.isEmpty()) shown else all.filter { it.searchKey.contains(q) } }
}

/**
 * 画面分割の、もう半分でアプリを選ぶ画面（FR-006e。マスター指定 2027-01-02）。
 *
 * 分割に入る公開の方法は「隣に開く」（FLAG_ACTIVITY_LAUNCH_ADJACENT）だけで、端末は応じないことがある。ホームから頼んで隣に出られなければ、
 * 全画面で出たこの画面から、先に開いたアプリをもう一度「隣に開く」（全画面のアプリからの分割は Android の資料に書かれた使い方）。
 * それでも並ばなければ、分割に対応していないと伝えて閉じる（先に開いたアプリは開いたまま）。
 */
class SplitPickerActivity : ComponentActivity() {
    private var partner: ComponentName? = null
    /** 先に開いたアプリと並べたことがある。 */
    private var paired = false
    private var picked = false
    private var retried = false
    /** 利用者がホームへ戻るなどして離れた（分割できなかったお知らせは要らない）。 */
    private var left = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val target = intent.getStringExtra(EXTRA_PARTNER)?.let(ComponentName::unflattenFromString)
        if (target == null) { finishAndRemoveTask(); return }
        partner = target
        paired = isInMultiWindowMode
        val app = launcherApp
        val choices = combine(app.apps.apps, app.store.hidden, app.store.settings) { apps, hidden, settings ->
            val away = hidden.map { componentKey(it.packageName, it.className) }.toSet()
            val all = AppLabels.apply(apps.orEmpty(), settings.appLabels).filter { it.component != target && it.opensInWindow(packageName) }
            SplitChoices(settings, DrawerPins.arrange(all.filterNot { it.componentKey() in away }, settings.drawerPins) { it.componentKey() }.items, all)
        }.flowOn(Dispatchers.Default)
        setContent {
            // 読み込むまでは描かない（テーマの色が一瞬だけ違って見えないように）
            val now by choices.collectAsStateWithLifecycle(null)
            now?.let { c ->
                LauncherTheme(c.settings.colorTheme, c.settings.customSeedArgb, c.settings.fontFamily) {
                    ProvideLauncherHaptics(c.settings.haptics) { SplitPicker(c, ::pick) }
                }
            }
        }
        lifecycleScope.launch { settle(target) }
    }

    /** 並んだかを確かめる。並んでいなければ 1 回だけやり直し、だめなら伝えて閉じる。 */
    private suspend fun settle(target: ComponentName) {
        delay(ENTER_MS)
        if (paired || picked || isInMultiWindowMode) { paired = true; return }
        retried = true
        Log.i(TAG, "not beside yet, asking again from the picker")
        runCatching { startActivity(open(target).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_NO_USER_ACTION)) }
        delay(RETRY_MS)
        if (paired || picked || isInMultiWindowMode) { paired = true; return }
        refuse()
    }

    private fun refuse() {
        Log.i(TAG, "split refused")
        Toast.makeText(applicationContext, R.string.split_refused, Toast.LENGTH_LONG).show()
        finishAndRemoveTask()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        if (isInMultiWindowMode) paired = true
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!picked) left = true
    }

    /**
     * 選んだアプリを、この画面のいる側に開く。
     *
     * この画面から普通に開くと、裏で開いたままのアプリは元の全画面のまま前に出て、分割が解けた（マスター指摘 2027-01-02）。
     * ホームから「隣に開く」と頼むと、新しいアプリも開いたままのアプリも、この画面を出したのと同じ側に移される。
     * やり直しで並んだとき（上下が逆）は、ホームから頼むと先のアプリの側に入ってしまうので、この画面から新しく開く。
     */
    private fun pick(entry: AppEntry) {
        if (picked) return
        picked = true
        val from = home?.get()?.takeIf { !retried && !it.isDestroyed }
        runCatching {
            if (from != null) from.startActivity(open(entry.component).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT))
            else startActivity(open(entry.component).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
        }.onFailure {
            picked = false
            Toast.makeText(applicationContext, R.string.split_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations || isFinishing) return
        // 選んだアプリに覆われた・離れた: 役目は終わり（この画面を残すと、履歴の組に空の画面が残る）
        if (retried && !paired && !picked && !left) refuse() else finishAndRemoveTask()
    }

    companion object {
        private const val TAG = "LauncherSplit"
        private const val EXTRA_PARTNER = "partner"
        /** 隣に並ぶまで・やり直してから並ぶまでの待ち。 */
        private const val ENTER_MS = 900L
        private const val RETRY_MS = 1500L

        /** この画面を頼んだホーム。選んだアプリも、ここから頼む（[pick]）。 */
        private var home: WeakReference<Activity>? = null

        /** アプリ一覧から開くときと同じ開き方（前から開いていれば、その続き）。 */
        internal fun open(component: ComponentName): Intent =
            Intent.makeMainActivity(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

        /** 今前に出ている [partner] の隣に、選ぶ画面を出す。 */
        internal fun beside(from: Activity, partner: ComponentName): Intent {
            home = WeakReference(from)
            return Intent(from, SplitPickerActivity::class.java)
                .putExtra(EXTRA_PARTNER, partner.flattenToString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        }
    }
}

@Composable
private fun SplitPicker(choices: SplitChoices, onPick: (AppEntry) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val settings = choices.settings
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val list = remember(choices, query) { choices.matching(query) }
    // 透過効果のアイコンは印だけの絵で、後ろの壁紙が無いここでは沈むので、アプリの絵のまま出す
    val spec = rememberIconSpec(settings.iconShape, settings.drawerIconStyle.takeIf { it != IconStyle.Glass } ?: IconStyle.Normal)
    val insets = WindowInsets.safeDrawing
    Column(
        Modifier.fillMaxSize().background(colors.surfaceContainer)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Text(
            stringResource(R.string.split_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m).semantics { heading() },
        )
        SearchField(
            query = query,
            onQuery = { query = it },
            focus = focus,
            onSubmit = { list.firstOrNull()?.let(onPick) },
            hint = stringResource(R.string.swipe_search),
            modifier = Modifier.padding(horizontal = Spacing.l),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CELL_WIDTH),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.m, end = Spacing.m, top = Spacing.m,
                bottom = Spacing.l + insets.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            items(list, key = { it.key.toString() }) { app -> SplitTile(app, spec, settings) { onPick(app) } }
            if (list.isEmpty() && query.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.search_none), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(Spacing.l))
            }
        }
    }
}

@Composable
private fun SplitTile(app: AppEntry, spec: IconSpec, settings: LauncherSettings, onClick: () -> Unit) {
    val image = rememberAppIcon(app, spec)
    val size = Dimens.iconBase * (settings.home.iconScale / 100f)
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onClick).padding(vertical = Spacing.s, horizontal = Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size)) { if (image != null) Image(image, contentDescription = null, modifier = Modifier.fillMaxSize()) }
        Spacer(Modifier.height(Dimens.iconLabelGap))
        Text(app.label, style = labelStyle(settings.home, shadow = false), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val CELL_WIDTH = 84.dp

package jp.miyavi.android.kobitolauncher.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.designsystem.Dimens
import jp.miyavi.android.kobitolauncher.core.designsystem.LocalLauncherHaptics
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.feed.FeedCatalog
import jp.miyavi.android.kobitolauncher.core.model.FeedSite
import jp.miyavi.android.kobitolauncher.feature.settings.PermissionCard
import jp.miyavi.android.kobitolauncher.feature.settings.PermissionState

/** 接続の許可のカード（FR-002・003）。設定のページと、許可する前のフィードの面の両方に出す。 */
@Composable
internal fun FeedConsentCard(allowed: Boolean, blockedByDevice: Boolean, onAllow: () -> Unit, onRevoke: () -> Unit, onOpenDevice: () -> Unit) {
    val state = when {
        !allowed -> PermissionState.Needed
        blockedByDevice -> PermissionState.Limited
        else -> PermissionState.Granted
    }
    PermissionCard(
        R.drawable.ic_huge_globe,
        stringResource(R.string.feed_consent_title),
        stringResource(R.string.feed_consent_summary),
        state,
        if (state == PermissionState.Limited) stringResource(R.string.feed_consent_blocked) else null,
        onRequest = when (state) {
            PermissionState.Needed -> onAllow
            PermissionState.Limited -> onOpenDevice
            PermissionState.Granted -> onRevoke
        },
        neededLabel = stringResource(R.string.feed_consent_needed),
        actionLabel = stringResource(R.string.feed_consent_allow),
        laterAction = stringResource(if (state == PermissionState.Limited) R.string.feed_consent_device else R.string.feed_consent_revoke),
    )
}

/** 分野ごとのおすすめ。押すと足し、もう一度押すと外す。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedSuggestions(added: Set<String>, onToggle: (FeedSite, Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalLauncherHaptics.current
    Column(modifier) {
        FeedCatalog.groups.forEach { group ->
            Text(
                stringResource(group.title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = Spacing.l, bottom = Spacing.xs).semantics { heading() },
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                group.sites.forEach { site ->
                    val on = site.url in added
                    ToggleButton(on, onCheckedChange = { haptics.toggle(it); onToggle(site, it) }, modifier = Modifier.heightIn(min = Dimens.minTouchTarget), colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface)) {
                        if (on) Icon(painterResource(R.drawable.ic_huge_check), contentDescription = null, modifier = Modifier.padding(end = Spacing.s).size(18.dp))
                        Text(site.name)
                    }
                }
            }
        }
    }
}

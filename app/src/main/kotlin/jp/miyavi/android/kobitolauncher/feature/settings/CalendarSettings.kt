package jp.miyavi.android.kobitolauncher.feature.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.R
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarLabels
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarRepository
import jp.miyavi.android.kobitolauncher.core.designsystem.Spacing
import jp.miyavi.android.kobitolauncher.core.designsystem.rememberDetentFeedback
import jp.miyavi.android.kobitolauncher.core.designsystem.withToggleHaptics
import jp.miyavi.android.kobitolauncher.core.model.CalendarPick
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.calendar.viewName
import kotlin.math.roundToInt

/** 「カレンダー」の許可のカード。Android の確認の画面を出し、もう出せないとき（2 回断った後）は端末の設定を開く。 */
@Composable
internal fun CalendarPermissionCard(granted: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    fun device() { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    val asker = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // 断られて、理由の説明も求められていなければ、次からは確認の画面が出ない
        blocked = !ok && (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) == false
        onChanged()
    }
    val open = stringResource(R.string.calendar_permission_device)
    PermissionCard(
        R.drawable.ic_huge_calendar, stringResource(R.string.calendar_permission_title),
        stringResource(if (blocked) R.string.calendar_permission_blocked else R.string.calendar_permission_summary),
        if (granted) PermissionState.Granted else PermissionState.Needed, stringResource(R.string.calendar_permission_needed).takeIf { !granted },
        onRequest = { if (granted || blocked) device() else asker.launch(Manifest.permission.READ_CALENDAR) },
        actionLabel = open.takeIf { blocked }, laterAction = open,
    )
}

/** ビューの一覧（名前・見せ方・出すカレンダー・時刻の範囲・並び）。押した行がその場で開く。最後は「ビューを追加」。 */
@Composable
internal fun CalendarViewsList(settings: LauncherSettings, calendars: List<CalendarInfo>, locked: Boolean, commit: (LauncherSettings) -> Unit) {
    val res = LocalResources.current
    val views = settings.calendarViews
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    fun change(next: List<CalendarView>) = commit(settings.copy(calendarViews = next))
    Column {
        views.forEachIndexed { i, view ->
            key(view.id) {
                ViewRow(
                    view, calendars, open = opened == view.id && !locked, shape = groupShape(i, views.size + 1), onOpen = { opened = if (opened == view.id) null else view.id },
                    onChange = { v -> change(views.map { if (it.id == v.id) v else it }) },
                    onMove = { d -> change(views.toMutableList().apply { add((i + d).coerceIn(0, size - 1), removeAt(i)) }) }, canUp = i > 0, canDown = i < views.lastIndex,
                    onDelete = if (views.size > 1) ({ opened = null; change(views.filterNot { it.id == view.id }) }) else null,
                )
            }
        }
        val full = views.size >= LauncherSettings.CALENDAR_VIEWS_MAX
        ActionRow(
            R.drawable.ic_huge_plus, stringResource(R.string.calendar_view_add),
            if (full) stringResource(R.string.calendar_view_full, LauncherSettings.CALENDAR_VIEWS_MAX) else stringResource(R.string.calendar_view_add_summary), shape = groupShape(views.size, views.size + 1),
        ) {
            if (!full) {
                val id = generateSequence(1) { it + 1 }.map { "v$it" }.first { n -> views.none { it.id == n } }
                change(views + CalendarView(id, res.getString(R.string.calendar_view_new, views.size + 1), CalendarViewMode.Day))
                opened = id
            }
        }
    }
}

@Composable
private fun ViewRow(
    view: CalendarView, calendars: List<CalendarInfo>, open: Boolean, shape: RoundedCornerShape, onOpen: () -> Unit, onChange: (CalendarView) -> Unit,
    onMove: (Int) -> Unit, canUp: Boolean, canDown: Boolean, onDelete: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val res = LocalResources.current
    val shown = remember(view, calendars) { CalendarRepository.pick(view, calendars) }
    val mode = stringResource(if (view.mode == CalendarViewMode.Timeline) R.string.calendar_mode_timeline else R.string.calendar_mode_day)
    val name = res.viewName(view)
    var text by remember(name) { mutableStateOf(name) }
    Column(Modifier.padding(horizontal = Spacing.l, vertical = 1.dp).fillMaxWidth().clip(shape).background(colors.surfaceContainerHigh)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 72.dp).padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_huge_calendar), contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.calendar_view_count, mode, shown.size), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(painterResource(if (open) R.drawable.ic_huge_arrow_up else R.drawable.ic_huge_arrow_down), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        AnimatedVisibility(
            open, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()), label = "calendarView",
        ) {
            Column(Modifier.padding(bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                fun rename() { if (text.isNotBlank()) onChange(view.copy(name = text.trim())) }
                OutlinedTextField(
                    text, { text = it.take(LauncherSettings.CALENDAR_NAME_MAX) }, Modifier.fillMaxWidth().padding(horizontal = Spacing.l), label = { Text(stringResource(R.string.calendar_view_name)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { rename(); defaultKeyboardAction(ImeAction.Done) }),
                    trailingIcon = if (text != name && text.isNotBlank()) ({ TextButton(onClick = ::rename) { Text(stringResource(R.string.save)) } }) else null,
                )
                Choice(stringResource(R.string.calendar_view_mode), listOf(CalendarViewMode.Timeline to R.string.calendar_mode_timeline, CalendarViewMode.Day to R.string.calendar_mode_day), view.mode) { onChange(view.copy(mode = it)) }
                HoursRow(view, onChange)
                // 目盛りがあるのは日ビューだけ
                AnimatedVisibility(
                    view.mode == CalendarViewMode.Day, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()), label = "calendarGrid",
                ) { TextChoice(stringResource(R.string.calendar_view_grid), LauncherSettings.CALENDAR_GRID.map { it to stringResource(R.string.duration_h, it) }, view.gridHours) { onChange(view.copy(gridHours = it)) } }
                Text(stringResource(R.string.calendar_view_calendars), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = Spacing.l))
                if (calendars.isEmpty()) Text(stringResource(R.string.calendar_none), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Spacing.l))
                calendars.forEach { c ->
                    val on = c.id in shown
                    // 1 つでも触ったら、今見えている組から選び直した形にする
                    val toggle = withToggleHaptics { add ->
                        val now = calendars.filter { it.id in shown }.mapTo(LinkedHashSet()) { it.key }
                        // 名前を付けていないビューは、選び方の名前を出している。選び直しても、見えていた名前のままにする
                        onChange(view.copy(name = view.name.ifBlank { name }, pick = CalendarPick.Chosen, calendars = if (add) now + c.key else now - c.key))
                    }
                    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = toggle).heightIn(min = 48.dp).padding(horizontal = Spacing.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        val tint = Color(c.color)
                        Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = tint, uncheckedColor = tint, checkmarkColor = if (tint.luminance() > 0.4f) Color.Black else Color.White))
                        Column(Modifier.weight(1f)) {
                            Text(CalendarLabels.label(c.name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (c.accountName != c.name) Text(c.accountName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(Modifier.padding(horizontal = Spacing.l), horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ onMove(-1) }, enabled = canUp) { Icon(painterResource(R.drawable.ic_huge_arrow_up), stringResource(R.string.feed_site_up), Modifier.size(20.dp)) }
                    FilledTonalIconButton({ onMove(1) }, enabled = canDown) { Icon(painterResource(R.drawable.ic_huge_arrow_down), stringResource(R.string.feed_site_down), Modifier.size(20.dp)) }
                    Box(Modifier.weight(1f))
                    if (onDelete != null) FilledTonalButton(onDelete) { Icon(painterResource(R.drawable.ic_huge_delete), null, Modifier.padding(end = Spacing.s).size(18.dp)); Text(stringResource(R.string.feed_site_delete)) }
                }
            }
        }
    }
}

/** 時刻の範囲。1 時間ずつ動き、動くたびに目盛りの触感。離したら保存する。 */
@Composable
private fun HoursRow(view: CalendarView, onChange: (CalendarView) -> Unit) {
    var range by remember(view.startHour, view.endHour) { mutableStateOf(view.startHour.toFloat()..view.endHour.toFloat()) }
    val from = range.start.roundToInt()
    val to = range.endInclusive.roundToInt()
    val detent = rememberDetentFeedback(from * 100 + to)
    Column(Modifier.padding(horizontal = Spacing.l)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calendar_view_hours), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.calendar_view_hours_value, from, to), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RangeSlider(
            range, { r -> if (r.endInclusive.roundToInt() - r.start.roundToInt() >= HOURS_LEAST) { range = r; detent.onValue(r.start.roundToInt() * 100 + r.endInclusive.roundToInt()) } },
            valueRange = 0f..24f, steps = 23, onValueChangeFinished = { onChange(view.copy(startHour = from, endHour = to)) },
        )
    }
}

/** 範囲の短さの下限（時間）。これより短いと、目盛りも線も読めない。 */
private const val HOURS_LEAST = 4

/** カレンダーごとの色。押した行が開き、並んだ色か、自由な色から選ぶ。 */
@Composable
internal fun CalendarColorsList(settings: LauncherSettings, calendars: List<CalendarInfo>, commit: (LauncherSettings) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf<CalendarInfo?>(null) }
    fun set(c: CalendarInfo, argb: Int?) = commit(settings.copy(calendarColors = (settings.calendarColors - setOfNotNull(c.key, c.alias)).let { if (argb == null) it else it + (c.key to argb) }))
    custom?.let { c -> CustomColorDialog(c.colorIn(settings.calendarColors) ?: c.color, onDismiss = { custom = null }) { custom = null; set(c, it or (0xFF shl 24)) } }
    if (calendars.isEmpty()) Note(stringResource(R.string.calendar_none))
    calendars.forEachIndexed { i, c ->
        val now = c.colorIn(settings.calendarColors) ?: c.color
        Column(Modifier.padding(horizontal = Spacing.l, vertical = 1.dp).fillMaxWidth().clip(groupShape(i, calendars.size)).background(colors.surfaceContainerHigh)) {
            Row(Modifier.fillMaxWidth().clickable { opened = if (opened == c.key) null else c.key }.heightIn(min = 64.dp).padding(horizontal = Spacing.l, vertical = Spacing.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
                Box(Modifier.size(32.dp).background(Color(now), CircleShape))
                Column(Modifier.weight(1f)) {
                    Text(CalendarLabels.label(c.name), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (c.accountName != c.name) Text(c.accountName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            AnimatedVisibility(opened == c.key, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()), label = "calendarColor") {
                Column(Modifier.padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.m)) {
                    val pick = withToggleHaptics { }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Swatches.forEach { argb ->
                            val on = now == argb
                            Box(Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { pick(true); set(c, argb) }.semantics { contentDescription = colorHex(argb) }, contentAlignment = Alignment.Center) {
                                Box(Modifier.size(36.dp).background(Color(argb), if (on) RoundedCornerShape(12.dp) else CircleShape).then(if (on) Modifier.border(3.dp, colors.onSurface, RoundedCornerShape(12.dp)) else Modifier))
                            }
                        }
                    }
                    Row {
                        TextButton({ custom = c }) { Text(stringResource(R.string.calendar_color_custom)) }
                        if (c.colorIn(settings.calendarColors) != null) TextButton({ set(c, null) }) { Text(stringResource(R.string.calendar_color_reset)) }
                    }
                }
            }
        }
    }
}

/** 選べる色（Google カレンダーの予定とカレンダーの色）。 */
private val Swatches = listOf(
    0xFFD50000, 0xFFD81B60, 0xFFE67C73, 0xFFAD1457, 0xFFF4511E, 0xFFEF6C00, 0xFFF09300, 0xFFF6BF26,
    0xFFE4C441, 0xFFC0CA33, 0xFF7CB342, 0xFF33B679, 0xFF0B8043, 0xFF009688, 0xFF039BE5, 0xFF4285F4,
    0xFF3F51B5, 0xFF7986CB, 0xFFB39DDB, 0xFF9E69AF, 0xFF8E24AA, 0xFF795548, 0xFFA79B8E, 0xFF616161,
).map { it.toInt() }

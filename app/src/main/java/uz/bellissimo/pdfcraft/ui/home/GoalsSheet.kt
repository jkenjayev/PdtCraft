package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Sync
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.Goal
import uz.bellissimo.pdfcraft.domain.GoalDraft
import uz.bellissimo.pdfcraft.domain.GoalKind
import uz.bellissimo.pdfcraft.domain.GoalMeasure
import uz.bellissimo.pdfcraft.domain.GoalPeriod
import uz.bellissimo.pdfcraft.domain.GoalProgress
import uz.bellissimo.pdfcraft.domain.Minutes
import uz.bellissimo.pdfcraft.domain.ReadingLog
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors
import java.time.LocalDate
import java.time.format.TextStyle

private val Teal = Color(0xFF12A583)
private val Orange = Color(0xFFE67E22)
private val Pink = Color(0xFFD6408A)
private val Violet = Color(0xFF6A4FD6)
private val Panel = Color(0xFFF2F5FB)

private enum class ChartMode { PAGES, READING, APP }

private fun kindColor(kind: GoalKind): Color = when (kind) {
    GoalKind.APP_TIME -> Teal
    GoalKind.PAGES -> PdfCraftColors.Primary
    GoalKind.FILE -> Orange
}

private fun kindIcon(kind: GoalKind): ImageVector = when (kind) {
    GoalKind.APP_TIME -> Icons.Default.Schedule
    GoalKind.PAGES -> Icons.Default.Description
    GoalKind.FILE -> Icons.Default.Bookmark
}

@Composable
private fun kindName(kind: GoalKind): String = stringResource(
    when (kind) {
        GoalKind.APP_TIME -> R.string.goal_kind_app
        GoalKind.PAGES -> R.string.goal_kind_pages
        GoalKind.FILE -> R.string.goal_kind_file
    },
)

@Composable
private fun minutesText(minutes: Minutes): String =
    if (minutes.hours > 0) stringResource(R.string.goal_hours_minutes, minutes.hours, minutes.minutes) else stringResource(R.string.goal_minutes, minutes.minutes)

@Composable
private fun amountText(measure: GoalMeasure, value: Int, inSeconds: Boolean): String =
    if (measure == GoalMeasure.PAGES) stringResource(R.string.goal_pages_n, value)
    else minutesText(if (inSeconds) Minutes.ofSeconds(value) else Minutes.ofMinutes(value))

/** The "Reading goals" sheet: today, all time, the last seven days and the user's goals. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsSheet(log: ReadingLog, today: Long, recents: List<RecentFile>, onAdd: (GoalDraft) -> Unit, onDelete: (String) -> Unit, onNotion: (() -> Unit)? = null, onDismiss: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    if (adding) {
        NewGoalSheet(recents, onSave = { adding = false; onAdd(it) }, onDismiss = { adding = false })
        return
    }
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(onDismiss, stringResource(R.string.goals_title), icon = Icons.Default.Flag, fullHeight = true) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                TodayCard(log, today)
                Label(stringResource(R.string.goals_total))
                Totals(log)
                Spacer(Modifier.height(12.dp))
                WeekChart(log, today)
                Label(stringResource(R.string.goals_mine))
                if (log.goals.isEmpty()) {
                    Text(stringResource(R.string.goals_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    log.goals.forEach { goal ->
                        GoalRow(log.progress(goal, today), onDelete = { onDelete(goal.id) })
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Button(onClick = { adding = true }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null)
                Text(stringResource(R.string.goals_set), Modifier.padding(start = 8.dp))
            }
            if (onNotion != null) {
                androidx.compose.material3.OutlinedButton(onClick = onNotion, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Default.Sync, null)
                    Text(stringResource(R.string.notion_open), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(
    text, Modifier.padding(top = 16.dp, bottom = 8.dp),
    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** An open ring filled clockwise from the top by [share]. */
@Composable
private fun Ring(share: Float, color: Color, track: Color, size: Dp, stroke: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val inset = Offset(width / 2, width / 2)
            val area = Size(this.size.width - width, this.size.height - width)
            drawArc(track, 0f, 360f, false, inset, area, style = Stroke(width))
            if (share > 0f) drawArc(color, -90f, 360f * share.coerceIn(0f, 1f), false, inset, area, style = Stroke(width, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
private fun TodayCard(log: ReadingLog, today: Long) {
    val use = log.day(today)
    val goalsShare = log.goalsShare(today)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, Violet))).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Without goals the ring fills towards the default page goal.
        val share = goalsShare ?: (use.pages.toFloat() / GoalDraft.DEFAULT_PAGES)
        Ring(share, Color.White, Color.White.copy(alpha = 0.25f), 110.dp, 12.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (goalsShare != null) "${(goalsShare * 100).toInt()}%" else use.pages.toString(),
                    color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                )
                Text(stringResource(if (goalsShare != null) R.string.goals_today else R.string.goals_pages), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(Modifier.padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Stat(log.streak(today).toString(), stringResource(R.string.goals_streak), PdfCraftColors.Star)
            Stat(use.pages.toString(), stringResource(R.string.goals_pages), Color.White)
            Stat(minutesText(Minutes.ofSeconds(use.readingSec)), stringResource(R.string.goals_reading), Color.White)
            if (use.pages == 0) Text(stringResource(R.string.goals_no_reading), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, valueColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(value, color = valueColor, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, Modifier.padding(start = 6.dp), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Totals(log: ReadingLog) {
    val total = log.total
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Total(total.pages.toString(), stringResource(R.string.goals_pages), MaterialTheme.colorScheme.primary)
        Total(minutesText(Minutes.ofSeconds(total.readingSec)), stringResource(R.string.goals_reading), Orange)
        Total(minutesText(Minutes.ofSeconds(total.appSec)), stringResource(R.string.goals_app), Teal)
        Total(log.bestDay.toString(), stringResource(R.string.goals_best), Pink)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Total(value: String, label: String, color: Color) {
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.13f)).padding(horizontal = 4.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(value, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun WeekChart(log: ReadingLog, today: Long) {
    var mode by remember { mutableStateOf(ChartMode.PAGES) }
    val week = log.week(today)
    val values = week.map { (_, use) ->
        when (mode) {
            ChartMode.PAGES -> use.pages
            ChartMode.READING -> use.readingSec
            ChartMode.APP -> use.appSec
        }
    }
    val most = values.max().coerceAtLeast(1)
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Panel).padding(16.dp)) {
        Text(stringResource(R.string.goals_week), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoalChip(stringResource(R.string.goals_pages), mode == ChartMode.PAGES) { mode = ChartMode.PAGES }
            GoalChip(stringResource(R.string.goals_reading), mode == ChartMode.READING) { mode = ChartMode.READING }
            GoalChip(stringResource(R.string.goals_app), mode == ChartMode.APP) { mode = ChartMode.APP }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            amountText(if (mode == ChartMode.PAGES) GoalMeasure.PAGES else GoalMeasure.TIME, values.last(), inSeconds = true),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { index, value ->
                val isToday = index == values.lastIndex
                Box(
                    Modifier.weight(1f).height((120 * value.toFloat() / most).dp.coerceAtLeast(3.dp))
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isToday) 1f else 0.45f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            week.forEachIndexed { index, (day, _) ->
                val isToday = index == week.lastIndex
                Text(
                    LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                    Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GoalChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.height(32.dp).clip(shape)
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun GoalRow(progress: GoalProgress, onDelete: () -> Unit) {
    val goal = progress.goal
    val color = if (progress.met) Teal else kindColor(goal.kind)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (progress.met) Teal.copy(alpha = 0.13f) else Panel).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(progress.share, color, color.copy(alpha = 0.2f), 52.dp, 5.dp) {
            if (progress.met) Icon(Icons.Default.Check, stringResource(R.string.goals_met), tint = Teal)
            else Icon(kindIcon(goal.kind), null, Modifier.size(22.dp), tint = color)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                goal.title ?: if (goal.kind == GoalKind.FILE) goal.fileName ?: kindName(goal.kind) else kindName(goal.kind),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val amount = stringResource(R.string.goal_progress, amountText(goal.measure, progress.value, inSeconds = true), amountText(goal.measure, goal.target, inSeconds = false))
            val period = stringResource(if (goal.period == GoalPeriod.DAILY) R.string.goals_daily else R.string.goals_weekly)
            val source = if (goal.notionId != null) " · Notion" else ""
            Text("$amount · $period$source", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(color.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(progress.share).fillMaxHeight().clip(CircleShape).background(color))
            }
        }
        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.goal_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewGoalSheet(recents: List<RecentFile>, onSave: (GoalDraft) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(GoalDraft()) }
    val color = kindColor(draft.kind)
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(onDismiss, stringResource(R.string.goal_new), icon = Icons.Default.Add, fullHeight = true) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalKind.entries.forEach { kind -> KindTile(kind, draft.kind == kind, Modifier.weight(1f)) { draft = draft.copy(kind = kind) } }
                }
                if (draft.kind == GoalKind.FILE) {
                    Label(stringResource(R.string.goal_pick_file))
                    if (recents.isEmpty()) {
                        Text(stringResource(R.string.goal_no_files), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(Modifier.fillMaxWidth().heightIn(max = 170.dp).clip(RoundedCornerShape(20.dp)).background(Panel).verticalScroll(rememberScrollState())) {
                            recents.forEach { file ->
                                val chosen = draft.fileUri == file.uri
                                Text(
                                    file.name,
                                    Modifier.fillMaxWidth().background(if (chosen) Orange.copy(alpha = 0.18f) else Color.Transparent)
                                        .selectable(selected = chosen, role = Role.RadioButton) { draft = draft.copy(fileUri = file.uri, fileName = file.name) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoalChip(stringResource(R.string.goal_by_time), draft.fileMeasure == GoalMeasure.TIME) { draft = draft.copy(fileMeasure = GoalMeasure.TIME) }
                        GoalChip(stringResource(R.string.goal_by_pages), draft.fileMeasure == GoalMeasure.PAGES) { draft = draft.copy(fileMeasure = GoalMeasure.PAGES) }
                    }
                }
                Label(stringResource(R.string.goal_target))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    StepButton(Icons.Default.Remove, stringResource(R.string.goal_minus)) { draft = draft.stepped(up = false) }
                    Text(
                        amountText(draft.measure, draft.target, inSeconds = false), Modifier.width(160.dp), textAlign = TextAlign.Center,
                        color = color, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    )
                    StepButton(Icons.Default.Add, stringResource(R.string.goal_plus)) { draft = draft.stepped(up = true) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    draft.presets.forEach { preset -> GoalChip(preset.toString(), draft.target == preset) { draft = draft.withTarget(preset) } }
                }
                Row(Modifier.padding(top = 20.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalChip(stringResource(R.string.goals_daily), draft.period == GoalPeriod.DAILY) { draft = draft.copy(period = GoalPeriod.DAILY) }
                    GoalChip(stringResource(R.string.goals_weekly), draft.period == GoalPeriod.WEEKLY) { draft = draft.copy(period = GoalPeriod.WEEKLY) }
                }
            }
            Button(onClick = { onSave(draft) }, Modifier.fillMaxWidth(), enabled = draft.canSave) {
                Text(stringResource(R.string.goal_save))
            }
        }
    }
}

@Composable
private fun KindTile(kind: GoalKind, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = kindColor(kind)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.clip(shape).background(if (selected) color.copy(alpha = 0.15f) else Panel)
            .then(if (selected) Modifier.border(2.dp, color, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 16.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(kindIcon(kind), null, Modifier.size(30.dp), tint = color)
        Spacer(Modifier.height(8.dp))
        Text(kindName(kind), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = MaterialTheme.colorScheme.primary) }
}

package uz.bellissimo.pdfcraft.ui.home

import uz.bellissimo.pdfcraft.ui.components.solid
import uz.bellissimo.pdfcraft.ui.components.ink
import uz.bellissimo.pdfcraft.ui.components.band
import androidx.compose.material.icons.filled.Sync
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.data.notion.NotionMessage
import uz.bellissimo.pdfcraft.data.notion.NotionState
import uz.bellissimo.pdfcraft.data.notion.NotionSync
import uz.bellissimo.pdfcraft.domain.Notion
import uz.bellissimo.pdfcraft.domain.NotionRow
import uz.bellissimo.pdfcraft.domain.NotionPage
import uz.bellissimo.pdfcraft.domain.NotionSchedule
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.ui.components.SettingRow
import uz.bellissimo.pdfcraft.ui.components.SettingsCard
import uz.bellissimo.pdfcraft.ui.components.StatusChip
import uz.bellissimo.pdfcraft.ui.sheets.ConnectedInk
import uz.bellissimo.pdfcraft.ui.sheets.ConnectedSoft
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalContext

/**
 * The Notion link, laid out like the desktop "Notion & sync" card: setup (key and page) until
 * connected; then profile name, the page, last sync, sync options, and the goals table.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotionSheet(sync: NotionSync, settings: Settings, onSettings: ((Settings) -> Settings) -> Unit, onDismiss: () -> Unit) {
    val state by sync.notion.collectAsStateWithLifecycle()
    var changing by rememberSaveable { mutableStateOf(false) }
    val ready = state.connected && state.page != null
    LaunchedEffect(ready) { if (ready && state.rows == null) sync.refreshGoals() }
    // A successful connect closes the setup form.
    LaunchedEffect(state.page?.id) { if (state.page != null) changing = false }
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(
        onDismiss, stringResource(R.string.notion_card_title), icon = Icons.Default.Sync, fullHeight = true,
        trailing = { if (state.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = uz.bellissimo.pdfcraft.ui.components.Tone.PRIMARY.ink) },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            state.message?.let { Message(it) }
            if (!ready || changing) {
                SetupForm(state, hasKey = state.connected, onConnect = sync::connect, onCancel = if (ready) ({ changing = false }) else null)
            } else {
                SyncCard(state, sync, settings, onSettings, onChange = { changing = true })
                state.rows?.let { rows ->
                    SettingsCard(stringResource(R.string.notion_goals_card)) {
                        Spacer(Modifier.height(8.dp))
                        GoalRows(rows, state.busy, onRefresh = sync::refreshGoals, onImport = sync::importGoals)
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(message: NotionMessage) {
    val text = stringResource(
        when (message) {
            NotionMessage.BAD_KEY -> R.string.notion_bad_key
            NotionMessage.NO_ACCESS -> R.string.notion_no_access
            NotionMessage.BUSY -> R.string.notion_busy
            NotionMessage.OFFLINE -> R.string.notion_offline
            NotionMessage.FAILED -> R.string.notion_failed
            NotionMessage.SYNCED -> R.string.notion_synced
            NotionMessage.IMPORTED -> R.string.notion_imported
            NotionMessage.NO_NUMBER -> R.string.notion_no_number
            NotionMessage.BAD_PAGE -> R.string.notion_bad_page
        },
    )
    val good = message == NotionMessage.SYNCED || message == NotionMessage.IMPORTED
    Text(
        text,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (good) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer).padding(12.dp),
        color = if (good) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/**
 * Steps, then the key and the page link. With a key already saved, the key may stay empty to keep
 * it. The key is masked and never shown back.
 */
@Composable
private fun SetupForm(state: NotionState, hasKey: Boolean, onConnect: (String, String) -> Unit, onCancel: (() -> Unit)?) {
    var key by remember { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf(state.page?.url.orEmpty()) }
    var shown by remember { mutableStateOf(false) }
    SettingsCard(stringResource(R.string.notion_setup_title)) {
        Text(stringResource(R.string.notion_intro), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        listOf(R.string.notion_step_1, R.string.notion_step_2, R.string.notion_step_3).forEachIndexed { i, step ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${i + 1}.", Modifier.width(22.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(step), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            key, { key = it.trim() }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.notion_key)) },
            placeholder = if (hasKey) ({ Text(stringResource(R.string.notion_key_keep)) }) else null,
            singleLine = true,
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = {
                IconButton(onClick = { shown = !shown }) {
                    Icon(if (shown) Icons.Default.VisibilityOff else Icons.Default.Visibility, stringResource(if (shown) R.string.notion_key_hide else R.string.notion_key_show))
                }
            },
            shape = RoundedCornerShape(14.dp),
        )
        Text(stringResource(R.string.notion_key_safe), Modifier.padding(top = 4.dp, bottom = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            link, { link = it.trim() }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.notion_page_link)) },
            placeholder = { Text("https://www.notion.so/…") },
            singleLine = true,
            isError = link.isNotEmpty() && Notion.idFrom(link) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            shape = RoundedCornerShape(14.dp),
        )
        Text(stringResource(R.string.notion_page_link_hint), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onCancel != null) OutlinedButton(onClick = onCancel, Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
            Button(
                onClick = { onConnect(key, link) }, Modifier.weight(1f),
                enabled = !state.busy && (key.length >= MIN_KEY || (hasKey && key.isEmpty())) && Notion.idFrom(link) != null,
            ) { Text(stringResource(R.string.notion_connect)) }
        }
    }
}

/** The desktop "Notion & sync" card, rows stacked for a phone. */
@Composable
private fun SyncCard(state: NotionState, sync: NotionSync, settings: Settings, onSettings: ((Settings) -> Settings) -> Unit, onChange: () -> Unit) {
    val context = LocalContext.current
    SettingsCard(
        stringResource(R.string.notion_card_title),
        badge = {
            StatusChip(stringResource(R.string.notion_connected), ConnectedSoft, ConnectedInk) {
                Icon(Icons.Outlined.Cloud, null, Modifier.size(16.dp), tint = ConnectedInk)
            }
        },
    ) {
        SettingRow(stringResource(R.string.profile_name), stringResource(R.string.profile_name_hint), wide = true) {
            var name by rememberSaveable { mutableStateOf(settings.profileName) }
            OutlinedTextField(
                name, { name = it.take(Settings.MAX_NAME); onSettings { s -> s.copy(profileName = name) } }, Modifier.fillMaxWidth(),
                singleLine = true, placeholder = { Text(stringResource(R.string.profile_name_placeholder)) },
                keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
            )
        }
        val page = state.page
        SettingRow(stringResource(R.string.notion_page), page?.title?.let { stringResource(R.string.notion_page_hint_named, it) } ?: stringResource(R.string.notion_page_hint)) {
            OutlinedButton(onClick = { page?.let { openPage(context, it) } }, shape = RoundedCornerShape(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                Text(stringResource(R.string.notion_open_page), Modifier.padding(start = 6.dp))
            }
        }
        val failed = state.message != null && state.message !in setOf(NotionMessage.SYNCED, NotionMessage.IMPORTED, NotionMessage.NO_NUMBER)
        SettingRow(
            stringResource(R.string.notion_last_synced),
            stringResource(if (failed) R.string.notion_sync_problem else if (state.lastSync > 0) R.string.notion_up_to_date else R.string.notion_never_synced),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.lastSync > 0) {
                    Text(
                        android.text.format.DateUtils.getRelativeTimeSpanString(state.lastSync, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString(),
                        Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = sync::sync, enabled = !state.busy, shape = RoundedCornerShape(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                    Text(stringResource(R.string.notion_sync_now))
                }
            }
        }
        SettingRow(stringResource(R.string.notion_after_session), stringResource(R.string.notion_after_session_hint)) {
            Switch(checked = state.syncAfterSession, onCheckedChange = sync::setSyncAfterSession)
        }
        SettingRow(stringResource(R.string.notion_background), stringResource(R.string.notion_background_hint), wide = true) {
            ScheduleMenu(state.schedule, sync::setSchedule)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onChange, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.notion_change_setup), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick = sync::disconnect, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.notion_disconnect_short), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ScheduleMenu(current: NotionSchedule, onPick: (NotionSchedule) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .clickable { open = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(scheduleName(current), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            NotionSchedule.entries.forEach { schedule ->
                DropdownMenuItem(
                    text = { Text(scheduleName(schedule)) }, onClick = { open = false; onPick(schedule) },
                    trailingIcon = if (schedule == current) ({ Icon(Icons.Default.Check, null) }) else null,
                )
            }
        }
    }
}

@Composable
private fun scheduleName(schedule: NotionSchedule) = stringResource(
    when (schedule) {
        NotionSchedule.OFF -> R.string.schedule_off
        NotionSchedule.HOURLY -> R.string.schedule_hourly
        NotionSchedule.SIX_HOURS -> R.string.schedule_six_hours
        NotionSchedule.DAILY -> R.string.schedule_daily
    },
)

/**
 * Opens the page in the Notion app or the browser. Only notion.so / notion.site links are
 * opened; anything else falls back to the page's notion.so address built from its id.
 */
private fun openPage(context: android.content.Context, page: NotionPage) {
    val uri = android.net.Uri.parse(page.url)
    val host = uri.host.orEmpty().lowercase()
    val safe = uri.scheme == "https" && (host == "notion.so" || host.endsWith(".notion.so") || host == "notion.site" || host.endsWith(".notion.site"))
    val target = if (safe) uri else android.net.Uri.parse("https://www.notion.so/" + page.id.replace("-", ""))
    try {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, target))
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, R.string.notion_no_browser, android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** The goals table as a grid: a check box per row, then the row's columns. */
@Composable
private fun GoalRows(rows: List<NotionRow>, busy: Boolean, onRefresh: () -> Unit, onImport: (Set<String>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(setOf<String>()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.notion_rows, rows.size), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        IconButton(onClick = onRefresh, enabled = !busy) { Icon(Icons.Default.Refresh, stringResource(R.string.notion_refresh)) }
    }
    if (rows.isEmpty()) {
        Text(stringResource(R.string.notion_no_rows), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val columns = rows.flatMap { it.cells.keys }.distinct().take(MAX_COLUMNS)
    val line = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, line, RoundedCornerShape(16.dp)).heightIn(max = 420.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
            Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(CHECK_WIDTH))
                columns.forEach { Cell(it, bold = true) }
            }
            rows.forEach { row ->
                val on = row.id in chosen
                val usable = Notion.goalFrom(row) != null
                Row(
                    Modifier.background(if (on) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface)
                        .toggleable(on, enabled = usable, role = Role.Checkbox) { chosen = if (it) chosen + row.id else chosen - row.id },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(CHECK_WIDTH), contentAlignment = Alignment.Center) { Checkbox(on, null, enabled = usable) }
                    columns.forEach { Cell(row.cells[it]?.text.orEmpty(), faded = !usable) }
                }
            }
        }
    }
    Text(stringResource(R.string.notion_rows_hint), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Button(onClick = { onImport(chosen); chosen = emptySet() }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty() && !busy) {
        Icon(Icons.Default.Check, null)
        Text(stringResource(R.string.notion_add_goals, chosen.size), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Cell(text: String, bold: Boolean = false, faded: Boolean = false) {
    Text(
        text, Modifier.width(CELL_WIDTH).padding(horizontal = 10.dp, vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (faded) 0.45f else 1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
}

private const val MIN_KEY = 20
private const val MAX_COLUMNS = 8
private val CHECK_WIDTH = 52.dp
private val CELL_WIDTH = 140.dp

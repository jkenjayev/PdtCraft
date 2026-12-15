package uz.bellissimo.pdfcraft.ui.sheets

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.BuildConfig
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.ui.components.ThemeGrid
import uz.bellissimo.pdfcraft.ui.components.StatusChip
import uz.bellissimo.pdfcraft.ui.components.Segmented
import uz.bellissimo.pdfcraft.ui.components.SettingLink
import uz.bellissimo.pdfcraft.ui.components.SettingRow
import uz.bellissimo.pdfcraft.ui.components.SettingsCard
import uz.bellissimo.pdfcraft.domain.AppMode
import uz.bellissimo.pdfcraft.data.OpenFailure
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.DarkPages
import uz.bellissimo.pdfcraft.domain.Settings

@Composable
private fun Sheet(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(onDismiss, title, icon = icon) { content() }
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun SettingsSheet(
    settings: Settings,
    onSettings: ((Settings) -> Settings) -> Unit,
    /** Null in the reader, where About is not offered. */
    onAbout: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** Language changes restart the screen, so the reader leaves it out. */
    showLanguage: Boolean = true,
    /** Opens the Notion card; null where the app has no Notion link. */
    onNotion: (() -> Unit)? = null,
    notionConnected: Boolean = false,
) {
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(onDismiss, stringResource(R.string.settings_title), icon = Icons.Default.Settings, fullHeight = true) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
            SettingsCard(stringResource(R.string.appearance_title)) {
                SettingRow(stringResource(R.string.mode_title), stringResource(R.string.mode_hint), wide = true) {
                    val modes = AppMode.entries
                    Segmented(
                        listOf(stringResource(R.string.mode_system), stringResource(R.string.mode_light), stringResource(R.string.mode_dark)),
                        modes.indexOf(settings.appMode), onSelect = { i -> onSettings { it.copy(appMode = modes[i]) } },
                    )
                }
                if (showLanguage) SettingRow(stringResource(R.string.settings_language), stringResource(R.string.language_shared_hint), wide = true) {
                    val languages = AppLanguage.entries
                    Segmented(
                        languages.map { if (it == AppLanguage.SYSTEM) stringResource(R.string.mode_system) else languageName(it) }, languages.indexOf(settings.language),
                        onSelect = { i -> onSettings { it.copy(language = languages[i]) } },
                    )
                }
                SettingRow(stringResource(R.string.theme_title), stringResource(R.string.theme_hint), wide = true) {
                    ThemeGrid(settings.appTheme) { theme -> onSettings { it.copy(appTheme = theme) } }
                }
            }
            SettingsCard(stringResource(R.string.reading_title)) {
                SettingRow(stringResource(R.string.settings_keep_awake), stringResource(R.string.settings_keep_awake_hint)) {
                    Switch(checked = settings.keepScreenOn, onCheckedChange = { on -> onSettings { it.copy(keepScreenOn = on) } })
                }
                SettingRow(stringResource(R.string.settings_dark_pages), stringResource(R.string.dark_pages_hint)) {
                    Switch(
                        checked = settings.darkPages == DarkPages.ALWAYS,
                        onCheckedChange = { on -> onSettings { it.copy(darkPages = if (on) DarkPages.ALWAYS else DarkPages.NEVER) } },
                    )
                }
            }
            if (onNotion != null || onAbout != null) SettingsCard(stringResource(R.string.more_title)) {
                if (onNotion != null) {
                    SettingLink(stringResource(R.string.notion_card_title), stringResource(R.string.notion_settings_hint), onNotion) {
                        if (notionConnected) {
                            StatusChip(stringResource(R.string.notion_connected), ConnectedSoft, ConnectedInk)
                        } else {
                            Text(stringResource(R.string.notion_set_up), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (onAbout != null) SettingLink(stringResource(R.string.settings_about), onClick = onAbout)
            }
        }
    }
}

/** The green of "Connected", on its soft band; same in every theme. */
val ConnectedSoft = androidx.compose.ui.graphics.Color(0xFFE3F5E6)
val ConnectedInk = androidx.compose.ui.graphics.Color(0xFF2E8B45)

@Composable
fun languageName(language: AppLanguage): String = language.nativeName ?: stringResource(R.string.language_system)

@Composable
fun LanguageSheet(current: AppLanguage, onSelect: (AppLanguage) -> Unit, onDismiss: () -> Unit) {
    Sheet(stringResource(R.string.language_title), androidx.compose.material.icons.Icons.Default.Language, onDismiss) {
        Text(stringResource(R.string.language_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        AppLanguage.entries.forEach { language ->
            Choice(languageName(language), language == current) { onSelect(language) }
        }
    }
}

@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val licenses = remember {
        try {
            context.assets.open("licenses.txt").bufferedReader().use { it.readText() }
        } catch (_: java.io.IOException) {
            ""
        }
    }
    Sheet(stringResource(R.string.about_title), androidx.compose.material.icons.Icons.Default.Info, onDismiss) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.about_tagline), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.about_free), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.about_licenses_head), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            licenses,
            Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Tells the user why a file did not open, or asks for its password. */
@Composable
fun OpenFailureDialogs(failure: OpenFailure?, passwordFor: String?, onPassword: (String, String) -> Unit, onDismiss: () -> Unit) {
    if (passwordFor != null) {
        var password by rememberSaveable(passwordFor) { mutableStateOf("") }
        val name = failure?.name.orEmpty()
        val wrong = failure is OpenFailure.WrongPassword
        uz.bellissimo.pdfcraft.ui.components.TintedDialog(
            stringResource(R.string.pw_title), onDismiss,
            confirm = stringResource(R.string.open), onConfirm = { onPassword(passwordFor, password) },
            dismiss = stringResource(R.string.cancel), icon = Icons.Default.Lock, confirmEnabled = password.isNotEmpty(),
            tone = if (wrong) uz.bellissimo.pdfcraft.ui.components.Tone.DANGER else uz.bellissimo.pdfcraft.ui.components.Tone.PRIMARY,
        ) {
            Text(if (wrong) stringResource(R.string.err_wrong_password, name) else stringResource(R.string.pw_body, name).trim(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
        return
    }
}

/** Why a file did not open, as the home screen's red card says it. Password failures have their own dialog. */
@Composable
fun openFailureText(failure: OpenFailure): String {
    val message = when (failure) {
        is OpenFailure.Legacy -> stringResource(R.string.err_legacy)
        is OpenFailure.Unsupported -> stringResource(R.string.err_unsupported, failure.name)
        is OpenFailure.TooLarge -> stringResource(R.string.err_too_large)
        is OpenFailure.Damaged -> stringResource(R.string.err_corrupt, failure.name)
        is OpenFailure.NoAccess -> stringResource(R.string.reason_access)
        is OpenFailure.OutOfMemory -> stringResource(R.string.reason_memory)
        is OpenFailure.NeedsPassword, is OpenFailure.WrongPassword -> stringResource(R.string.err_wrong_password, failure.name)
    }
    return when (failure) {
        is OpenFailure.NoAccess, is OpenFailure.OutOfMemory -> stringResource(R.string.err_open_file, message)
        else -> message
    }
}

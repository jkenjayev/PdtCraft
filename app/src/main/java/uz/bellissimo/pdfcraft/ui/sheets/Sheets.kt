package uz.bellissimo.pdfcraft.ui.sheets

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
import uz.bellissimo.pdfcraft.data.OpenFailure
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.DarkPages
import uz.bellissimo.pdfcraft.domain.Settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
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
    onLanguage: (() -> Unit)?,
    onAbout: () -> Unit,
    onDismiss: () -> Unit,
) {
    Sheet(stringResource(R.string.settings_title), onDismiss) {
        if (onLanguage != null) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onLanguage).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_language), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(languageName(settings.language), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_keep_awake), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.settings_keep_awake_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = settings.keepScreenOn, onCheckedChange = { on -> onSettings { it.copy(keepScreenOn = on) } })
        }
        Text(stringResource(R.string.settings_dark_pages), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
        Choice(stringResource(R.string.dark_auto), settings.darkPages == DarkPages.FOLLOW_PHONE) { onSettings { it.copy(darkPages = DarkPages.FOLLOW_PHONE) } }
        Choice(stringResource(R.string.dark_off), settings.darkPages == DarkPages.NEVER) { onSettings { it.copy(darkPages = DarkPages.NEVER) } }
        Choice(stringResource(R.string.dark_on), settings.darkPages == DarkPages.ALWAYS) { onSettings { it.copy(darkPages = DarkPages.ALWAYS) } }
        Text(
            stringResource(R.string.settings_about),
            Modifier.fillMaxWidth().clickable(onClick = onAbout).padding(vertical = 14.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
fun languageName(language: AppLanguage): String = language.nativeName ?: stringResource(R.string.language_system)

@Composable
fun LanguageSheet(current: AppLanguage, onSelect: (AppLanguage) -> Unit, onDismiss: () -> Unit) {
    Sheet(stringResource(R.string.language_title), onDismiss) {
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
    Sheet(stringResource(R.string.about_title), onDismiss) {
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
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.pw_title)) },
            text = {
                Column {
                    Text(if (failure is OpenFailure.WrongPassword) stringResource(R.string.err_wrong_password, name) else stringResource(R.string.pw_body, name).trim())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = { TextButton(enabled = password.isNotEmpty(), onClick = { onPassword(passwordFor, password) }) { Text(stringResource(R.string.open)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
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

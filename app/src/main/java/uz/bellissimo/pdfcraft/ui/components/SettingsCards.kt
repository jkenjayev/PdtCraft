package uz.bellissimo.pdfcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.AppTheme
import uz.bellissimo.pdfcraft.ui.theme.swatch

/**
 * A settings card in the desktop style, sized for a phone: a title (with an optional [badge] at
 * the end), then rows separated by thin lines.
 */
@Composable
fun SettingsCard(title: String, modifier: Modifier = Modifier, badge: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            badge?.invoke(this)
        }
        content()
    }
}

/**
 * One row of a [SettingsCard]: a line above, the [title] and [subtitle], and the [control]. A
 * small control (switch, button) sits at the end; [wide] controls (segmented choices, fields)
 * go full width under the text, which suits a phone better than the desktop's side-by-side.
 */
@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    wide: Boolean = false,
    control: (@Composable () -> Unit)? = null,
) {
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    if (wide) {
        SettingText(title, subtitle, Modifier.fillMaxWidth())
        if (control != null) {
            Spacer(Modifier.height(10.dp))
            control()
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SettingText(title, subtitle, Modifier.weight(1f))
            if (control != null) {
                Spacer(Modifier.width(12.dp))
                control()
            }
        }
    }
}

@Composable
private fun SettingText(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Segmented choice: a grey track with the chosen option on a raised white pill. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val track = RoundedCornerShape(16.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
    // Narrow options (four languages on a phone) get smaller text so whole names fit.
    val each = (maxWidth - 8.dp - 4.dp * (options.size - 1)) / options.size
    val size = if (each < 76.dp) 12.sp else if (each < 92.dp) 13.sp else 14.sp
    Row(
        Modifier.fillMaxWidth().clip(track).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val on = index == selected
            val pill = RoundedCornerShape(12.dp)
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp)
                    .then(if (on) Modifier.shadow(2.dp, pill).clip(pill).background(MaterialTheme.colorScheme.surface) else Modifier.clip(pill))
                    .selectable(on, role = Role.RadioButton) { onSelect(index) }.padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, fontSize = size,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    }
}

/** A small rounded status chip, such as "Connected" or "Active". */
@Composable
fun StatusChip(text: String, background: Color, content: Color, icon: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.invoke()
        Text(text, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** The colour themes as cards, two to a row: swatches, name, a line about the mood, and "Active". */
@Composable
fun ThemeGrid(selected: AppTheme, onSelect: (AppTheme) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppTheme.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { theme -> ThemeCard(theme, theme == selected, Modifier.weight(1f)) { onSelect(theme) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeCard(theme: AppTheme, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val ring = if (active) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier.clip(shape).selectable(active, role = Role.RadioButton, onClick = onClick)
            .then(if (active) Modifier.border(4.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape) else Modifier),
        shape = shape, color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.border(if (active) 2.dp else 1.dp, ring, shape).padding(12.dp)) {
            Row(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp))) {
                theme.swatches.forEach { Box(Modifier.weight(1f).height(34.dp).background(swatch(it))) }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(themeName(theme), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                if (active) {
                    Text(
                        stringResource(R.string.theme_active),
                        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                themeMood(theme), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun themeName(theme: AppTheme): String = stringResource(
    when (theme) {
        AppTheme.CLASSIC -> R.string.theme_classic
        AppTheme.AURORA -> R.string.theme_aurora
        AppTheme.OCEAN -> R.string.theme_ocean
        AppTheme.FOREST -> R.string.theme_forest
        AppTheme.SUNSET -> R.string.theme_sunset
        AppTheme.ROSE -> R.string.theme_rose
        AppTheme.GRAPHITE -> R.string.theme_graphite
    },
)

@Composable
private fun themeMood(theme: AppTheme): String = stringResource(
    when (theme) {
        AppTheme.CLASSIC -> R.string.theme_classic_mood
        AppTheme.AURORA -> R.string.theme_aurora_mood
        AppTheme.OCEAN -> R.string.theme_ocean_mood
        AppTheme.FOREST -> R.string.theme_forest_mood
        AppTheme.SUNSET -> R.string.theme_sunset_mood
        AppTheme.ROSE -> R.string.theme_rose_mood
        AppTheme.GRAPHITE -> R.string.theme_graphite_mood
    },
)

/** A row that opens something else, with a value or chip at the end. */
@Composable
fun SettingLink(title: String, subtitle: String? = null, onClick: () -> Unit, end: (@Composable () -> Unit)? = null) {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SettingText(title, subtitle, Modifier.weight(1f))
        end?.invoke()
    }
}

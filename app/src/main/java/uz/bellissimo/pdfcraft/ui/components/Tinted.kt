package uz.bellissimo.pdfcraft.ui.components

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/** The colour of a tinted header ("style C"). Its colours follow the app's theme and mode. */
enum class Tone {
    /** The theme's main colour: most sheets. */
    PRIMARY,
    /** Removing or deleting something. */
    DANGER,
    /** Notes and comments. */
    NOTE,
}

private fun isDarkScheme(surface: Color) = surface.luminance() < 0.5f

/** The soft band behind a header. */
val Tone.band: Color
    @Composable get() {
        val scheme = MaterialTheme.colorScheme
        val dark = isDarkScheme(scheme.surface)
        return when (this) {
            Tone.PRIMARY -> scheme.primaryContainer
            Tone.DANGER -> if (dark) Color(0xFF4A2224) else Color(0xFFFDECEC)
            Tone.NOTE -> if (dark) Color(0xFF4A3C14) else Color(0xFFFFF1C9)
        }
    }

/** Text and icons on [band]. */
val Tone.ink: Color
    @Composable get() {
        val scheme = MaterialTheme.colorScheme
        val dark = isDarkScheme(scheme.surface)
        return when (this) {
            Tone.PRIMARY -> scheme.onPrimaryContainer
            Tone.DANGER -> if (dark) Color(0xFFFFB4AE) else Color(0xFF8E1F1F)
            Tone.NOTE -> if (dark) Color(0xFFFFE08A) else Color(0xFF6B4E00)
        }
    }

/** The solid colour of the main button. */
val Tone.solid: Color
    @Composable get() = when (this) {
        Tone.PRIMARY -> MaterialTheme.colorScheme.primary
        Tone.DANGER -> Color(0xFFC62828)
        Tone.NOTE -> Color(0xFFB07800)
    }

/** Outline colour of rows and secondary buttons inside tinted sheets. */
val TintedLine: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * The tinted header itself: a small grabber, then [icon] and [title] in the tone's ink, with an
 * optional [subtitle] under them. Used at the top of sheets and dialogs.
 */
@Composable
fun TintedHeader(title: String, tone: Tone = Tone.PRIMARY, icon: ImageVector? = null, subtitle: String? = null, grabber: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(tone.band).padding(horizontal = 20.dp).padding(top = if (grabber) 8.dp else 14.dp, bottom = 14.dp)) {
        if (grabber) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(CircleShape).background(tone.ink.copy(alpha = 0.25f)))
            Spacer(Modifier.height(10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(22.dp), tint = tone.ink)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, color = tone.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = tone.ink.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}

/**
 * A bottom sheet in the tinted-header style: white body, round top corners, the header band in
 * [tone]. Without a [title] the sheet shows only a grabber above its content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TintedSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    icon: ImageVector? = null,
    tone: Tone = Tone.PRIMARY,
    fullHeight: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // A tall sheet stops under the status bar instead of sliding beneath it.
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = fullHeight),
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = if (title == null) ({ Grabber() }) else null,
    ) {
        if (title != null) TintedHeader(title, tone, icon, subtitle, grabber = true, trailing = trailing)
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(top = if (title != null) 16.dp else 0.dp, bottom = 20.dp), content = content)
    }
}

@Composable
private fun Grabber() {
    Box(Modifier.padding(top = 10.dp, bottom = 12.dp).width(36.dp).height(4.dp).clip(CircleShape).background(TintedLine))
}

/**
 * A dialog in the tinted-header style: header band with [icon] and [title], [body], then the
 * outlined [dismiss] button and the solid [confirm] button side by side.
 */
@Composable
fun TintedDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: String,
    onConfirm: () -> Unit,
    dismiss: String,
    tone: Tone = Tone.PRIMARY,
    icon: ImageVector? = null,
    confirmEnabled: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column {
                TintedHeader(title, tone, icon)
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 18.dp)) {
                    body()
                    Spacer(Modifier.height(18.dp))
                    TintedButtons(dismiss, onDismiss, confirm, onConfirm, tone, confirmEnabled)
                }
            }
        }
    }
}

/** The tinted style's button pair: outlined secondary on the left, solid main on the right. */
@Composable
fun TintedButtons(dismiss: String, onDismiss: () -> Unit, confirm: String, onConfirm: () -> Unit, tone: Tone = Tone.PRIMARY, confirmEnabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onDismiss, Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, TintedLine)) {
            Text(dismiss, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
            onClick = onConfirm, Modifier.weight(1f).heightIn(min = 48.dp), enabled = confirmEnabled, shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = tone.solid, contentColor = if (tone == Tone.PRIMARY) MaterialTheme.colorScheme.onPrimary else Color.White),
        ) { Text(confirm, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/**
 * A small card with its own tinted header: notes, the signature pad, and other boxed sections
 * inside a sheet.
 */
@Composable
fun TintedCard(title: String, tone: Tone, modifier: Modifier = Modifier, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, TintedLine.copy(alpha = 0.7f), shape)) {
        Row(Modifier.fillMaxWidth().background(tone.band).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = tone.ink)
                Spacer(Modifier.width(8.dp))
            }
            Text(title, color = tone.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(14.dp), content = content)
    }
}

package uz.bellissimo.pdfcraft.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors

/** A button of the floating toolbar or a tile of the "More" grid. */
class ToolAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** The floating pill at the bottom of the reader. */
@Composable
fun ReaderToolbar(actions: List<ToolAction>, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().padding(horizontal = 24.dp), shape = RoundedCornerShape(50), shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            actions.forEach { action ->
                IconButton(onClick = action.onClick, Modifier.size(56.dp, 48.dp)) { Icon(action.icon, action.label, Modifier.size(28.dp)) }
            }
        }
    }
}

/** A bottom sheet with the app's padding; [title] and [subtitle] are optional. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolSheet(onDismiss: () -> Unit, title: String? = null, subtitle: String? = null, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (title != null) Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

/** The "More" grid: four tiles to a row, icon in a soft square with its label underneath. */
@Composable
fun ActionGrid(actions: List<ToolAction>, columns: Int = 4) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        actions.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { action ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = action.label, onClick = action.onClick).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFFDCE8FB), Color(0xFFEAF0FC)))),
                            contentAlignment = Alignment.Center,
                        ) { Icon(action.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary) }
                        Spacer(Modifier.height(6.dp))
                        Text(action.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** "Dim the screen" and "Warm tint": laid over the pages only, never written into a file. */
@Composable
fun PageShade(settings: Settings) {
    if (settings.warmPercent > 0) Box(Modifier.fillMaxSize().background(PdfCraftColors.Warm.copy(alpha = settings.warmPercent / 100f * 0.45f)))
    if (settings.dimPercent > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = settings.dimPercent / 100f)))
}

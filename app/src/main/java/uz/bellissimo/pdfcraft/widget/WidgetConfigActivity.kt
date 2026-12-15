package uz.bellissimo.pdfcraft.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.PdfCraftApp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.WidgetTarget
import uz.bellissimo.pdfcraft.ui.home.labelColor
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftTheme

/** Asks which folder or tag a Folder widget shows. Leaving without choosing changes nothing. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        val container = (application as PdfCraftApp).container
        setContent {
            PdfCraftTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ChooseTarget(container.library.library.value) { target ->
                        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            container.widgetTargets.set(widgetId, target)
                            WidgetRefresher.refreshAll(this)
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                        }
                        finish()
                    }
                }
            }
        }
    }
}

@Composable
private fun ChooseTarget(library: Library, onChoose: (WidgetTarget) -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.widget_config_title), Modifier.padding(top = 24.dp, bottom = 16.dp), style = MaterialTheme.typography.headlineSmall)
        if (library.folders.isEmpty() && library.tags.isEmpty()) {
            Text(stringResource(R.string.widget_config_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (library.folders.isNotEmpty()) {
            Section(stringResource(R.string.widget_config_folders))
            library.folders.forEach { TargetRow(it.name, it.color) { onChoose(WidgetTarget.OfFolder(it.id)) } }
        }
        if (library.tags.isNotEmpty()) {
            Section(stringResource(R.string.tags_title))
            library.tags.forEach { TargetRow(it.name, it.color) { onChoose(WidgetTarget.OfTag(it.id)) } }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(top = 16.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun TargetRow(name: String, color: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(labelColor(color)))
        Text(name, Modifier.padding(start = 16.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge, color = Color.Unspecified)
    }
}

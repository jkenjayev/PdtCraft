package uz.bellissimo.pdfcraft.ui.tools

import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.data.FileActions
import uz.bellissimo.pdfcraft.data.PdfCreator
import uz.bellissimo.pdfcraft.data.SourceFailedException
import uz.bellissimo.pdfcraft.domain.MergeItem
import uz.bellissimo.pdfcraft.domain.MergeList
import uz.bellissimo.pdfcraft.domain.OutputNames
import uz.bellissimo.pdfcraft.ui.home.DragController
import uz.bellissimo.pdfcraft.ui.home.dragSource
import uz.bellissimo.pdfcraft.ui.home.dropTarget
import java.io.IOException

/**
 * Create PDF: a list of PDFs, pictures and documents that become one PDF, in the order shown.
 * [onCreated] gets the new file, which the app then opens.
 */
@Composable
fun CreatePdfScreen(initial: List<MergeItem>, creator: PdfCreator, pickerTypes: Array<String>, onBack: () -> Unit, onCreated: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(MergeList().added(initial)) }
    var busy by remember { mutableStateOf<String?>(null) }
    // Rows are told apart by a number of their own: the same file may be added twice.
    var nextKey by remember { mutableIntStateOf(initial.size) }
    var keys by remember { mutableStateOf(List(initial.size) { it }) }
    val drag = remember { DragController<Int>() }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun move(from: Int, to: Int) {
        val moved = list.moved(from, to)
        if (moved === list) return
        list = moved
        keys = keys.toMutableList().also { it.add(to, it.removeAt(from)) }
    }

    val add = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val found = withContext(Dispatchers.IO) { picked.map { creator.candidate(it.toString()) } }
            val accepted = found.filter { it.accepted }.map { it.item }
            found.firstOrNull { !it.accepted }?.let { toast(context.getString(R.string.err_unsupported, it.item.name)) }
            val before = list.items.size
            list = list.added(accepted)
            val grown = list.items.size - before
            keys = keys + List(grown) { nextKey + it }
            nextKey += grown
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        val items = list.items
        scope.launch {
            busy = context.getString(R.string.progress_saving)
            val error = withContext(Dispatchers.Default) {
                try {
                    val bytes = creator.create(items) { n, name -> busy = context.getString(R.string.progress_merge, n, items.size, name) }
                    FileActions.write(context.contentResolver, target, bytes)
                    null
                } catch (e: SourceFailedException) {
                    context.getString(R.string.err_read_file, e.fileName)
                } catch (e: IOException) {
                    context.getString(R.string.err_save, e.message ?: "")
                }
            }
            busy = null
            if (error == null) onCreated(target.toString()) else {
                discard(context.contentResolver, target)
                toast(error)
            }
        }
    }

    BackHandler(enabled = busy == null, onBack = onBack)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ToolTopBar(stringResource(R.string.merge_pdfs), onBack, compact = true)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { add.launch(pickerTypes) }, enabled = busy == null) { Text(stringResource(R.string.add_files_pics), fontWeight = FontWeight.Bold) }
            Button(onClick = { save.launch(OutputNames.MERGED) }, enabled = list.items.isNotEmpty() && busy == null) { Text(stringResource(R.string.create_btn), fontWeight = FontWeight.Bold) }
        }
        Text(
            when (list.items.size) {
                0 -> stringResource(R.string.merge_hint_min)
                1 -> stringResource(R.string.merge_hint_one)
                else -> stringResource(R.string.merge_hint_n, list.items.size)
            },
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
        )
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(list.items, key = { index, _ -> keys[index] }) { index, item ->
                val key = keys[index]
                val shape = RoundedCornerShape(20.dp)
                val hovered = drag.item != null && drag.item != key && drag.hovered == key.toString()
                Row(
                    Modifier.fillMaxWidth().alpha(if (drag.item == key) 0.4f else 1f).dropTarget(drag, key.toString()).clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .then(if (hovered) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier).padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Menu, stringResource(R.string.drag_handle),
                        Modifier.dragSource(drag, key, onHeld = {}) { moving, target -> move(keys.indexOf(moving), keys.indexOf(target.toIntOrNull())) }.padding(vertical = 10.dp),
                    )
                    Text("${index + 1}.", Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Text(item.name, Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { move(index, index - 1) }, Modifier.size(36.dp), enabled = index > 0) { Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.move_up)) }
                    IconButton(onClick = { move(index, index + 1) }, Modifier.size(36.dp), enabled = index < list.items.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.move_down)) }
                    IconButton(modifier = Modifier.size(36.dp), onClick = {
                        list = list.removed(index)
                        keys = keys.filterIndexed { i, _ -> i != index }
                    }) { Icon(Icons.Default.Close, stringResource(R.string.remove)) }
                }
            }
        }
    }
    busy?.let { BusyDialog(it) }
}

/** Removes the empty file left behind when creating failed. Best effort. */
private fun discard(resolver: android.content.ContentResolver, target: Uri) {
    try {
        DocumentsContract.deleteDocument(resolver, target)
    } catch (_: Exception) {
        // The provider keeps the file; the message already told the user it did not work.
    }
}

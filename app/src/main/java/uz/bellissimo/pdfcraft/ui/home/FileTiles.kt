package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.Folder
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.Tag
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors

internal fun labelColor(rgb: Int): Color = Color(0xFF000000 or (rgb.toLong() and 0xFFFFFF))

/** Badge colours per file type: (background, text). */
internal fun badgeColors(kind: FileKind): Pair<Color, Color> = when (kind) {
    FileKind.PDF -> Color(0xFFF3DDE0) to Color(0xFFD93025)
    FileKind.DOCX -> Color(0xFFDCE8FB) to Color(0xFF0B63E5)
    FileKind.XLSX, FileKind.CSV -> Color(0xFFDDF1E4) to Color(0xFF1D873B)
    FileKind.PPTX -> Color(0xFFFBE6D6) to Color(0xFFD9622B)
    FileKind.TXT, FileKind.MD -> Color(0xFFE6E7EC) to Color(0xFF4A4D57)
}

/** A sheet of paper whose top-right corner is folded down: that corner is cut away. */
internal class PageShape(private val fold: Dp, private val corner: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val limit = minOf(size.width, size.height) / 2f
        val f = with(density) { fold.toPx() }.coerceAtMost(limit)
        val r = with(density) { corner.toPx() }.coerceAtMost(limit)
        return Outline.Generic(
            Path().apply {
                moveTo(r, 0f)
                lineTo(size.width - f, 0f)
                lineTo(size.width, f)
                lineTo(size.width, size.height - r)
                quadraticTo(size.width, size.height, size.width - r, size.height)
                lineTo(r, size.height)
                quadraticTo(0f, size.height, 0f, size.height - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            },
        )
    }
}

/**
 * The page a file is drawn as: tinted paper with a folded top-right corner and nothing behind it,
 * so the screen shows through where the corner is cut.
 */
@Composable
internal fun PageBox(tint: Color, fold: Dp, corner: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val flap = lerp(tint, Color.White, 0.65f)
    val crease = Color.Black.copy(alpha = 0.10f)
    Box(
        modifier.clip(PageShape(fold, corner)).background(tint).drawWithContent {
            drawContent()
            val f = fold.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
            val shadow = f * 0.12f
            fun flapPath(grow: Float) = Path().apply {
                moveTo(size.width - f - grow, 0f)
                lineTo(size.width, f + grow)
                lineTo(size.width - f - grow, f + grow)
                close()
            }
            drawPath(flapPath(shadow), crease)
            drawPath(flapPath(0f), flap)
        },
        content = content,
    )
}

/** A small page with the file type on it: the list icon and the picture carried while dragging. */
@Composable
internal fun MiniPage(kind: FileKind, modifier: Modifier = Modifier, text: TextUnit = 8.sp) {
    val (tint, ink) = badgeColors(kind)
    PageBox(tint, fold = 9.dp, corner = 4.dp, modifier) {
        Text(kind.badge, Modifier.align(Alignment.Center).padding(top = 6.dp), color = ink, fontWeight = FontWeight.Bold, fontSize = text, maxLines = 1)
    }
}

@Composable
private fun TagDots(tags: List<Tag>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        tags.take(6).forEach { Box(Modifier.size(9.dp).clip(CircleShape).background(labelColor(it.color))) }
    }
}

/** A file in the icons view: the page with its type in large letters, progress at its foot, name and tag dots underneath. */
@Composable
internal fun FileTile(file: RecentFile, tags: List<Tag>, modifier: Modifier = Modifier) {
    val (tint, ink) = badgeColors(file.kind)
    Column(modifier) {
        PageBox(tint, fold = 26.dp, corner = 14.dp, Modifier.fillMaxWidth().aspectRatio(0.78f)) {
            Text(file.kind.badge, Modifier.align(Alignment.Center), color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC303134), Color(0xFF303134)))).padding(start = 8.dp, end = 8.dp, top = 28.dp, bottom = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.percent_read, file.percentRead), Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    if (file.starred) Icon(Icons.Default.Star, null, Modifier.size(16.dp), tint = PdfCraftColors.Star)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { file.percentRead / 100f },
                    Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    trackColor = Color(0x40FFFFFF),
                    drawStopIndicator = {},
                )
            }
        }
        Text(file.name, Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp), maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        TagDots(tags, Modifier.padding(start = 2.dp, top = 4.dp, bottom = 6.dp).height(9.dp))
    }
}

/** The stack of pages inside a folder picture: the kinds of its first files. */
@Composable
private fun BoxScope.FolderPages(files: List<RecentFile>, text: TextUnit) {
    val front = files.firstOrNull() ?: return
    val behind = files.getOrNull(1)?.kind ?: front.kind
    val sheet = Modifier.align(Alignment.Center).fillMaxWidth(0.6f).fillMaxHeight(0.64f)
    Box(sheet.rotate(-7f).clip(RoundedCornerShape(6.dp)).background(badgeColors(behind).first).border(0.5.dp, Color(0x22000000), RoundedCornerShape(6.dp)))
    Box(sheet.rotate(4f).clip(RoundedCornerShape(6.dp)).background(badgeColors(behind).first).border(0.5.dp, Color(0x22000000), RoundedCornerShape(6.dp)))
    val (tint, ink) = badgeColors(front.kind)
    Box(sheet.clip(RoundedCornerShape(6.dp)).background(tint).border(0.5.dp, Color(0x22000000), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
        Text(front.kind.badge, color = ink, fontWeight = FontWeight.Bold, fontSize = text, maxLines = 1)
    }
}

/** The folder picture: its files stacked in a pocket of the folder's colour. [hovered] marks it as the place a dragged file will land. */
@Composable
internal fun FolderPicture(folder: Folder, files: List<RecentFile>, hovered: Boolean, corner: Dp, text: TextUnit, modifier: Modifier = Modifier) {
    val color = labelColor(folder.color)
    val shape = RoundedCornerShape(corner)
    Box(modifier.clip(shape).background(color.copy(alpha = if (hovered) 0.30f else 0.12f)).border(if (hovered) 3.dp else 1.dp, color, shape)) {
        FolderPages(files, text)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.4f).clip(RoundedCornerShape(topStart = corner * 0.6f, topEnd = corner * 0.6f)).background(color.copy(alpha = 0.6f)))
    }
}

@Composable
internal fun FolderTile(folder: Folder, files: List<RecentFile>, hovered: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        FolderPicture(folder, files, hovered, corner = 16.dp, text = 12.sp, Modifier.fillMaxWidth().aspectRatio(0.78f))
        Row(Modifier.padding(start = 2.dp, top = 6.dp), verticalAlignment = Alignment.Top) {
            Text(folder.name, Modifier.weight(1f), maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(
                files.size.toString(),
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 9.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
            )
        }
        Spacer(Modifier.height(19.dp))
    }
}

/** The background of every other list row, as in a file manager's list. */
@Composable
private fun Modifier.striped(odd: Boolean): Modifier =
    clip(RoundedCornerShape(8.dp)).background(if (odd) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f) else Color.Transparent)

/** A file in the list view: a small page icon, the whole name, tag dots, and how much was read. */
@Composable
internal fun FileRow(file: RecentFile, tags: List<Tag>, odd: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().striped(odd).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniPage(file.kind, Modifier.size(30.dp, 38.dp))
        Text(file.name, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
        TagDots(tags)
        if (file.starred) Icon(Icons.Default.Star, null, Modifier.padding(start = 6.dp).size(16.dp), tint = PdfCraftColors.Star)
        Text(
            stringResource(R.string.percent_read, file.percentRead), Modifier.padding(start = 8.dp).width(44.dp),
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

/** A folder in the list view. */
@Composable
internal fun FolderRow(folder: Folder, files: List<RecentFile>, hovered: Boolean, odd: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().striped(odd).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        FolderPicture(folder, files, hovered, corner = 7.dp, text = 5.sp, Modifier.size(30.dp, 38.dp))
        Text(folder.name, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.folder_count, files.size),
            Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
internal fun Dragged(kind: FileKind, modifier: Modifier = Modifier) {
    MiniPage(kind, modifier.size(64.dp, 82.dp), text = 13.sp)
}

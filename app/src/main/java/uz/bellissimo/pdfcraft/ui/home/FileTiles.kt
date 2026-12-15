package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Image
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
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

/** Width over height of the page of a home tile; first-page pictures are drawn in this shape. */
internal const val TILE_PAGE_ASPECT = uz.bellissimo.pdfcraft.data.AndroidThumbnailRenderer.TILE_ASPECT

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

/** The file's first page, filling the box from the top, when a picture of it exists. */
@Composable
private fun BoxScope.firstPage(uri: String): Boolean {
    val picture = rememberThumbnail(uri) ?: return false
    Image(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
    return true
}

/** The list icon: the first page in a small folded sheet, or the type badge while there is no picture. */
@Composable
internal fun FileIcon(file: RecentFile, modifier: Modifier = Modifier) {
    val (tint, ink) = badgeColors(file.kind)
    PageBox(tint, fold = 9.dp, corner = 4.dp, modifier) {
        if (!firstPage(file.uri)) {
            Text(file.kind.badge, Modifier.align(Alignment.Center).padding(top = 6.dp), color = ink, fontWeight = FontWeight.Bold, fontSize = 8.sp, maxLines = 1)
        }
    }
}

@Composable
private fun TagDots(tags: List<Tag>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        tags.take(6).forEach { Box(Modifier.size(9.dp).clip(CircleShape).background(labelColor(it.color))) }
    }
}

/** Height of the name row under every tile, so file and folder tiles line up row by row. */
private val TILE_TITLE_HEIGHT = 30.dp

/**
 * The name row under a file or folder tile: the name on one line, cut with "…", and [trailing]
 * (tag dots or the file count) at the end. Same height for files and folders.
 */
@Composable
private fun TileTitle(name: String, bold: Boolean, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 8.dp).height(TILE_TITLE_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Text(
            name, Modifier.weight(1f).padding(end = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge, fontWeight = if (bold) FontWeight.Bold else null,
        )
        trailing()
    }
}

/**
 * A file in the icons view: its first page (or its type in large letters while there is no
 * picture) with reading progress on a small chip at its foot, then the name with its tag dots at
 * the end. [hovered] marks it as the file a dragged file will be stacked with into a new folder.
 */
@Composable
internal fun FileTile(file: RecentFile, tags: List<Tag>, modifier: Modifier = Modifier, hovered: Boolean = false) {
    val (tint, ink) = badgeColors(file.kind)
    Column(modifier) {
        val page = Modifier.fillMaxWidth().aspectRatio(TILE_PAGE_ASPECT)
        PageBox(tint, fold = 26.dp, corner = 14.dp, if (hovered) page.border(3.dp, MaterialTheme.colorScheme.primary, PageShape(26.dp, 14.dp)) else page) {
            if (!firstPage(file.uri)) Text(file.kind.badge, Modifier.align(Alignment.Center), color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
            ProgressRing(file.percentRead, Modifier.align(Alignment.BottomEnd).padding(7.dp))
        }
        TileTitle(file.name, bold = false) {
            if (file.starred) Icon(Icons.Default.Star, null, Modifier.padding(end = 4.dp).size(14.dp), tint = PdfCraftColors.Star)
            TagDots(tags)
        }
    }
}

/**
 * Reading progress as a small white disc in the page's corner: a ring in the app's colour fills
 * clockwise from the top, with the percent number inside. Readable over light and dark pages.
 * Screen readers hear "N% read".
 */
@Composable
private fun ProgressRing(percent: Int, modifier: Modifier = Modifier) {
    val fraction = (percent / 100f).coerceIn(0f, 1f)
    val fill = MaterialTheme.colorScheme.primary
    val track = fill.copy(alpha = 0.18f)
    val spoken = stringResource(R.string.percent_read, percent)
    Box(
        modifier.size(RING_SIZE).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
            .semantics { contentDescription = spoken }
            .drawWithContent {
                val stroke = RING_STROKE.toPx()
                val inset = stroke / 2f + RING_GAP.toPx()
                val arc = Size(size.width - inset * 2f, size.height - inset * 2f)
                val at = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(track, 0f, 360f, false, at, arc, style = Stroke(stroke))
                if (fraction > 0f) drawArc(fill, -90f, 360f * fraction, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                drawContent()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(percent.toString(), color = fill, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
    }
}

private val RING_SIZE = 32.dp
private val RING_STROKE = 3.dp
private val RING_GAP = 2.dp

/** One file's sheet inside a folder picture: its first page, or its type while there is no picture. */
@Composable
private fun StackSheet(file: RecentFile, text: TextUnit, modifier: Modifier) {
    val (tint, ink) = badgeColors(file.kind)
    val shape = RoundedCornerShape(5.dp)
    Box(modifier.clip(shape).background(tint).border(0.5.dp, Color(0x33000000), shape), contentAlignment = Alignment.Center) {
        if (!firstPage(file.uri)) Text(file.kind.badge, color = ink, fontWeight = FontWeight.Bold, fontSize = text, maxLines = 1)
    }
}

/**
 * The stack of pages inside a folder picture: one sheet per file, up to three, each showing its
 * own first page. The back sheets are turned a little so only their edges show behind the front;
 * a folder with one file shows a single page.
 */
@Composable
private fun BoxScope.FolderPages(files: List<RecentFile>, text: TextUnit) {
    val front = files.firstOrNull() ?: return
    // Back sheets peek out only slightly, like a neat pile of papers.
    val sheet = Modifier.align(Alignment.Center).fillMaxWidth(0.6f).fillMaxHeight(0.66f)
    files.getOrNull(2)?.let {
        StackSheet(it, text, sheet.graphicsLayer { translationX = -size.width * 0.04f; translationY = size.height * 0.015f; rotationZ = -3f })
    }
    files.getOrNull(1)?.let {
        StackSheet(it, text, sheet.graphicsLayer { translationX = size.width * 0.03f; translationY = -size.height * 0.01f; rotationZ = 2.5f })
    }
    StackSheet(front, text, sheet)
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
        FolderPicture(folder, files, hovered, corner = 16.dp, text = 12.sp, Modifier.fillMaxWidth().aspectRatio(TILE_PAGE_ASPECT))
        TileTitle(folder.name, bold = true) {
            Text(
                files.size.toString(),
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 9.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** The background of every other list row, as in a file manager's list. */
@Composable
private fun Modifier.striped(odd: Boolean): Modifier =
    clip(RoundedCornerShape(8.dp)).background(if (odd) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f) else Color.Transparent)

/** A file in the list view: a small page icon, the whole name, tag dots, and how much was read. */
@Composable
internal fun FileRow(file: RecentFile, tags: List<Tag>, odd: Boolean, modifier: Modifier = Modifier, hovered: Boolean = false) {
    val row = modifier.fillMaxWidth().striped(odd)
    Row(
        (if (hovered) row.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else row).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(file, Modifier.size(30.dp, 38.dp))
        Text(file.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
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
        Text(folder.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.folder_count, files.size),
            Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** The file carried under the finger while dragging: its own first page, no type badge. */
@Composable
internal fun Dragged(file: RecentFile, modifier: Modifier = Modifier) {
    val (tint, _) = badgeColors(file.kind)
    PageBox(tint, fold = 14.dp, corner = 8.dp, modifier.size(72.dp, 92.dp)) { firstPage(file.uri) }
}

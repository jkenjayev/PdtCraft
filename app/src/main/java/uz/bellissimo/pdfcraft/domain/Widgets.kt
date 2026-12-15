package uz.bellissimo.pdfcraft.domain

/** What the Continue reading widget shows: the file read last. */
data class ContinueCard(val uri: String, val name: String, val kind: FileKind, val percent: Int)

/** One file in a Favourites or Folder widget. */
data class ShelfRow(val uri: String, val name: String, val kind: FileKind, val percent: Int)

/** A Favourites or Folder widget's content. [color] is the folder's or tag's colour, null for favourites. */
data class Shelf(val title: String, val color: Int?, val rows: List<ShelfRow>)

/** What a Folder widget was set up to show. */
sealed interface WidgetTarget {
    data class OfFolder(val id: String) : WidgetTarget
    data class OfTag(val id: String) : WidgetTarget

    fun encode(): String = when (this) {
        is OfFolder -> "f:$id"
        is OfTag -> "t:$id"
    }

    companion object {
        /** The target [text] stands for, or null when it is not one this app wrote. */
        fun decode(text: String?): WidgetTarget? {
            val id = text?.drop(2)?.takeIf { it.isNotEmpty() && it.length <= MAX_ID } ?: return null
            return when {
                text.startsWith("f:") -> OfFolder(id)
                text.startsWith("t:") -> OfTag(id)
                else -> null
            }
        }

        private const val MAX_ID = 200
    }
}

/** Pure rules for what the home-screen widgets show. */
object WidgetContent {
    /** Rows a widget has room for. */
    const val MAX_ROWS = 6

    fun continueReading(recents: List<RecentFile>): ContinueCard? =
        recents.maxByOrNull { it.openedAt }?.let { ContinueCard(it.uri, it.name, it.kind, it.percentRead) }

    /** Starred files, the one opened last first. */
    fun favourites(recents: List<RecentFile>): List<ShelfRow> = rows(recents.filter { it.starred })

    /** The folder's or tag's files, or null when it no longer exists. */
    fun shelf(target: WidgetTarget, library: Library, recents: List<RecentFile>): Shelf? = when (target) {
        is WidgetTarget.OfFolder -> library.folders.firstOrNull { it.id == target.id }?.let { folder ->
            Shelf(folder.name, folder.color, rows(recents.filter { library.folderOf[it.uri] == folder.id }))
        }
        is WidgetTarget.OfTag -> library.tags.firstOrNull { it.id == target.id }?.let { tag ->
            Shelf(tag.name, tag.color, rows(recents.filter { tag.id in library.tagsOf[it.uri].orEmpty() }))
        }
    }

    private fun rows(files: List<RecentFile>): List<ShelfRow> =
        files.sortedByDescending { it.openedAt }.take(MAX_ROWS).map { ShelfRow(it.uri, it.name, it.kind, it.percentRead) }
}

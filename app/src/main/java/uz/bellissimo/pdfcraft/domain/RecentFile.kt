package uz.bellissimo.pdfcraft.domain

/** One entry of the home list: a file the user opened, and how far they read. */
data class RecentFile(
    val uri: String,
    val name: String,
    val kind: FileKind,
    /** Pages for a PDF; reading positions (blocks or rows) for the other types. */
    val length: Int = 0,
    /** 0-based position last shown. */
    val position: Int = 0,
    val openedAt: Long = 0,
    val starred: Boolean = false,
) {
    val percentRead: Int get() = ReadingProgress.percent(position, length)
}

/** Reading progress arithmetic shared by the reader and the home list. */
object ReadingProgress {
    /**
     * Whole percent read, counting the position being looked at as read, as the original app does:
     * page 1 of 1 is 100, page 1 of 2 is 50, page 1 of 514 is 0.
     */
    fun percent(position: Int, length: Int): Int {
        if (length <= 0) return 0
        val clamped = position.coerceIn(0, length - 1)
        return ((clamped + 1L) * 100 / length).toInt()
    }
}

/**
 * Recognises one file reached through two uris. Android's Downloads provider names a file
 * `raw:/storage/…` when it is picked alone and `msf:NN` when it is picked with others; nothing in
 * the uris links the two. A list entry is taken to be the same file when it comes from the same
 * provider and has the same name and type; the caller then compares sizes before merging.
 */
object FileIdentity {
    /** The provider part of a content uri ("com.android.providers.downloads.documents"), or null. */
    fun authority(uri: String): String? =
        uri.takeIf { it.startsWith("content://") }?.removePrefix("content://")?.substringBefore('/')?.takeIf { it.isNotEmpty() }

    /** Entries of [list] that may be the file just opened as [uri]. */
    fun candidates(list: List<RecentFile>, uri: String, name: String, kind: FileKind): List<RecentFile> {
        val provider = authority(uri) ?: return emptyList()
        return list.filter { it.uri != uri && it.name == name && it.kind == kind && authority(it.uri) == provider }
    }
}

/** Pure operations on the recent list. Newest first; one entry per document. */
object RecentFiles {
    const val MAX_ENTRIES = 200

    fun opened(list: List<RecentFile>, file: RecentFile): List<RecentFile> {
        val previous = list.firstOrNull { it.uri == file.uri }
        val merged = if (previous == null) file else file.copy(
            starred = previous.starred,
            position = if (file.position > 0) file.position else previous.position.coerceAtMost((file.length - 1).coerceAtLeast(0)),
        )
        return (listOf(merged) + list.filterNot { it.uri == file.uri }).take(MAX_ENTRIES)
    }

    /** The entry of [from] now answers to [to] (the same file reached another way); a [to] already listed wins. */
    fun movedTo(list: List<RecentFile>, from: String, to: String): List<RecentFile> =
        if (from == to) list else if (list.any { it.uri == to }) list.filterNot { it.uri == from } else list.map { if (it.uri == from) it.copy(uri = to) else it }

    fun removed(list: List<RecentFile>, uri: String): List<RecentFile> = list.filterNot { it.uri == uri }

    fun withPosition(list: List<RecentFile>, uri: String, position: Int, length: Int): List<RecentFile> =
        list.map { if (it.uri == uri) it.copy(position = position.coerceAtLeast(0), length = length.coerceAtLeast(0)) else it }

    fun withStar(list: List<RecentFile>, uri: String, starred: Boolean): List<RecentFile> =
        list.map { if (it.uri == uri) it.copy(starred = starred) else it }

    fun visible(list: List<RecentFile>, starredOnly: Boolean): List<RecentFile> =
        if (starredOnly) list.filter { it.starred } else list
}

package uz.bellissimo.pdfcraft.domain

/** The twelve colours a folder or a tag can have, as 0xRRGGBB, in the order the picker shows them. */
object LabelColors {
    const val DEFAULT = 0x1A5FE0
    val all: List<Int> = listOf(
        0xE53935, 0xF57C00, 0xF9A825, 0x43A047, 0x00897B, 0x039BE5,
        DEFAULT, 0x5E35B1, 0xD81B60, 0x6D4C41, 0x546E7A, 0x8E24AA,
    )

    fun valid(color: Int): Int = if (color in all) color else DEFAULT
}

data class Folder(val id: String, val name: String, val color: Int)

data class Tag(val id: String, val name: String, val color: Int)

/**
 * How the user arranged their files: folders, tags, and which file has which.
 * A file is in at most one folder and can carry several tags. Every operation returns a new value;
 * one that makes no sense (unknown id, empty name, limit reached) returns this value unchanged.
 */
data class Library(
    val folders: List<Folder> = emptyList(),
    val tags: List<Tag> = emptyList(),
    /** File uri to folder id. */
    val folderOf: Map<String, String> = emptyMap(),
    /** File uri to tag ids. */
    val tagsOf: Map<String, Set<String>> = emptyMap(),
) {
    fun folder(uri: String): Folder? = folderOf[uri]?.let { id -> folders.firstOrNull { it.id == id } }

    /** The file's tags, in the order the tags were made. */
    fun tags(uri: String): List<Tag> = tagsOf[uri].orEmpty().let { ids -> tags.filter { it.id in ids } }

    fun withFolder(id: String, name: String, color: Int): Library {
        val clean = cleanName(name) ?: return this
        if (id.isEmpty() || folders.size >= MAX_FOLDERS || folders.any { it.id == id }) return this
        return copy(folders = folders + Folder(id, unique(clean, folders.map { it.name }), LabelColors.valid(color)))
    }

    fun folderEdited(id: String, name: String, color: Int): Library {
        val clean = cleanName(name) ?: return this
        if (folders.none { it.id == id }) return this
        val others = folders.filter { it.id != id }.map { it.name }
        return copy(folders = folders.map { if (it.id == id) it.copy(name = unique(clean, others), color = LabelColors.valid(color)) else it })
    }

    /** Deletes the folder; its files go back to the main list. */
    fun folderDeleted(id: String): Library =
        copy(folders = folders.filterNot { it.id == id }, folderOf = folderOf.filterValues { it != id })

    /** Puts the file into the folder, or back into the main list when [folderId] is null. */
    fun moved(uri: String, folderId: String?): Library = when {
        uri.isEmpty() -> this
        folderId == null -> copy(folderOf = folderOf - uri)
        folders.none { it.id == folderId } -> this
        else -> copy(folderOf = folderOf + (uri to folderId))
    }

    fun withTag(id: String, name: String, color: Int): Library {
        val clean = cleanName(name) ?: return this
        if (id.isEmpty() || tags.size >= MAX_TAGS || tags.any { it.id == id }) return this
        return copy(tags = tags + Tag(id, unique(clean, tags.map { it.name }), LabelColors.valid(color)))
    }

    fun tagEdited(id: String, name: String, color: Int): Library {
        val clean = cleanName(name) ?: return this
        if (tags.none { it.id == id }) return this
        val others = tags.filter { it.id != id }.map { it.name }
        return copy(tags = tags.map { if (it.id == id) it.copy(name = unique(clean, others), color = LabelColors.valid(color)) else it })
    }

    fun tagDeleted(id: String): Library = copy(
        tags = tags.filterNot { it.id == id },
        tagsOf = tagsOf.mapValues { it.value - id }.filterValues { it.isNotEmpty() },
    )

    fun tagToggled(uri: String, tagId: String): Library {
        if (uri.isEmpty() || tags.none { it.id == tagId }) return this
        val current = tagsOf[uri].orEmpty()
        val next = if (tagId in current) current - tagId else current + tagId
        return copy(tagsOf = if (next.isEmpty()) tagsOf - uri else tagsOf + (uri to next))
    }

    /** What was known under [from] is now known under [to] (the same file reached another way). */
    fun movedTo(from: String, to: String): Library {
        if (from == to) return this
        val folder = folderOf[from]
        val tags = tagsOf[from].orEmpty() + tagsOf[to].orEmpty()
        return copy(
            folderOf = (folderOf - from).let { if (folder != null && to !in it) it + (to to folder) else it },
            tagsOf = (tagsOf - from - to).let { if (tags.isNotEmpty()) it + (to to tags) else it },
        )
    }

    /** Drops everything known about a file that left the list. */
    fun forgot(uri: String): Library = copy(folderOf = folderOf - uri, tagsOf = tagsOf - uri)

    companion object {
        const val MAX_NAME = 40
        const val MAX_FOLDERS = 100
        const val MAX_TAGS = 50

        /** The name as it will be kept, or null when nothing usable was typed. */
        fun cleanName(name: String): String? =
            name.filterNot { it.isISOControl() }.trim().take(MAX_NAME).trim().ifEmpty { null }

        private fun unique(name: String, taken: List<String>): String {
            if (name !in taken) return name
            var n = 2
            while ("$name $n" in taken) n++
            return "$name $n"
        }
    }
}

/** One thing in the home list. */
sealed interface HomeEntry {
    val key: String

    data class OfFolder(val folder: Folder, val files: List<RecentFile>) : HomeEntry {
        override val key: String get() = "folder:${folder.id}"
    }

    data class OfFile(val file: RecentFile) : HomeEntry {
        override val key: String get() = "file:${file.uri}"
    }
}

/** What the home list shows for the chosen filters. */
object HomeList {
    /**
     * Without a filter: the folders, then the files that are in no folder.
     * With Starred or a tag chosen: every matching file wherever it is, and no folders.
     */
    fun entries(recents: List<RecentFile>, library: Library, starredOnly: Boolean, tagId: String?): List<HomeEntry> {
        val tag = library.tags.firstOrNull { it.id == tagId }
        if (!starredOnly && tag == null) {
            val known = library.folders.map { it.id }.toSet()
            val loose = recents.filter { library.folderOf[it.uri] !in known }
            return library.folders.map { folder -> HomeEntry.OfFolder(folder, filesIn(recents, library, folder.id)) } + loose.map { HomeEntry.OfFile(it) }
        }
        return recents
            .filter { !starredOnly || it.starred }
            .filter { tag == null || tag.id in library.tagsOf[it.uri].orEmpty() }
            .map { HomeEntry.OfFile(it) }
    }

    fun filesIn(recents: List<RecentFile>, library: Library, folderId: String): List<RecentFile> =
        recents.filter { library.folderOf[it.uri] == folderId }
}

package io.github.andreygladkov.inknotes.vault

import io.github.andreygladkov.ink.files.NaturalOrder

data class Listing(val vaultName: String, val folders: List<String>, val notes: List<Note>, val attachments: List<Attachment> = emptyList()) {
    fun subfolders(folder: String): List<String> {
        val order = NaturalOrder()
        return folders.filter { parentOf(it) == folder }.sortedWith { a, b -> order.compare(nameOf(a), nameOf(b)) }
    }

    fun notesIn(folder: String): List<Note> {
        val order = NaturalOrder()
        return notes.filter { it.folder == folder }.sortedWith { a, b -> order.compare(a.name, b.name) }
    }

    fun recent(): List<Note> = notes.sortedByDescending { it.modified }.take(RECENT_COUNT)

    fun hasFolder(folder: String) = folder.isEmpty() || folder in folders

    private val notesByPath by lazy { notes.groupBy { it.path.lowercase() } }
    private val notesByName by lazy { notes.groupBy { it.path.substringAfterLast('/').lowercase() } }
    private val attachmentsByPath by lazy { attachments.groupBy { it.path.lowercase() } }
    private val attachmentsByName by lazy { attachments.groupBy { it.name.lowercase() } }

    fun attachment(target: String, fromFolder: String): Attachment? = find(attachmentsByPath, attachmentsByName, target, fromFolder, { it.path }, { it.folder })

    /** Obsidian opens a note when one has the name, and otherwise a file named exactly so. */
    fun linked(target: String, fromFolder: String): VaultFile? = note(target, fromFolder) ?: attachment(target, fromFolder)

    fun note(target: String, fromFolder: String): Note? =
        find(notesByPath, notesByName, target.removeSuffix(Note.EXTENSION) + Note.EXTENSION, fromFolder, { it.path }, { it.folder })

    /** Obsidian finds a link's target by its path from the vault root, from the note's folder, or else by its name alone, nearest first. */
    private fun <T> find(byPath: Map<String, List<T>>, byName: Map<String, List<T>>, target: String, fromFolder: String, path: (T) -> String, folder: (T) -> String): T? {
        val clean = target.trim().removePrefix("/").removePrefix("./")
        byPath[clean.lowercase()]?.firstOrNull()?.let { return it }
        val relative = normalize(if (fromFolder.isEmpty()) clean else "$fromFolder/$clean")
        byPath[relative.lowercase()]?.firstOrNull()?.let { return it }
        return byName[clean.substringAfterLast('/').lowercase()]
            ?.minWithOrNull(compareBy<T>({ -sharedDepth(folder(it), fromFolder) }, { path(it).length }))
    }

    companion object {
        const val RECENT_COUNT = 30

        fun nameOf(folder: String) = folder.substringAfterLast('/')

        fun parentOf(path: String) = path.substringBeforeLast('/', "")

        private fun normalize(path: String): String {
            val parts = ArrayDeque<String>()
            for (part in path.split('/')) when (part) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts.addLast(part)
            }
            return parts.joinToString("/")
        }

        private fun sharedDepth(a: String, b: String): Int =
            a.split('/').zip(b.split('/')).takeWhile { (x, y) -> x == y && x.isNotEmpty() }.count()
    }
}

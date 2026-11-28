package io.github.andreygladkov.inknotes.vault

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

    /** Obsidian finds an attachment by its path from the vault root, from the note's folder, or else by its name alone, nearest first. */
    fun attachment(target: String, fromFolder: String): Attachment? {
        val clean = target.trim().removePrefix("/").removePrefix("./")
        attachments.firstOrNull { it.path.equals(clean, ignoreCase = true) }?.let { return it }
        val relative = normalize(if (fromFolder.isEmpty()) clean else "$fromFolder/$clean")
        attachments.firstOrNull { it.path.equals(relative, ignoreCase = true) }?.let { return it }
        val name = clean.substringAfterLast('/')
        return attachments.filter { it.name.equals(name, ignoreCase = true) }
            .minWithOrNull(compareBy<Attachment>({ -sharedDepth(it.folder, fromFolder) }, { it.path.length }))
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

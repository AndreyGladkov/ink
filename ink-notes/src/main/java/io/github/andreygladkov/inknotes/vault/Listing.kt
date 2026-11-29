package io.github.andreygladkov.inknotes.vault

data class Listing(val vaultName: String, val folders: List<String>, val notes: List<Note>) {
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

    companion object {
        const val RECENT_COUNT = 30

        fun nameOf(folder: String) = folder.substringAfterLast('/')

        fun parentOf(path: String) = path.substringBeforeLast('/', "")
    }
}

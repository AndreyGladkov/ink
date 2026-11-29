package io.github.andreygladkov.inknotes.vault

data class Note(val path: String, val documentId: String, val modified: Long) {
    val name: String get() = path.substringAfterLast('/').removeSuffix(EXTENSION)
    val folder: String get() = Listing.parentOf(path)

    companion object {
        const val EXTENSION = ".md"
    }
}

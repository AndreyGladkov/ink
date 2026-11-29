package io.github.andreygladkov.inknotes.vault

data class Note(override val path: String, override val documentId: String, val modified: Long) : VaultFile {
    val name: String get() = path.substringAfterLast('/').removeSuffix(EXTENSION)
    val folder: String get() = Listing.parentOf(path)

    companion object {
        const val EXTENSION = ".md"
    }
}

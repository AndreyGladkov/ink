package io.github.andreygladkov.inknotes.vault

data class Attachment(val path: String, val documentId: String) {
    val name: String get() = path.substringAfterLast('/')
    val folder: String get() = Listing.parentOf(path)

    companion object {
        private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")

        fun isImage(name: String) = name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS
    }
}

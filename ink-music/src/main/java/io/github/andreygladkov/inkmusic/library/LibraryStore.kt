package io.github.andreygladkov.inkmusic.library

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/**
 * The last walk of a folder, so the next start shows it at once instead of after walking the folder again. Its
 * directory keeps only the folder saved last: one given up is walked afresh if chosen again.
 */
class LibraryStore(private val file: File) {
    fun load(): Library? = runCatching {
        DataInputStream(file.inputStream().buffered()).use { input ->
            val version = input.readInt()
            if (version !in VERSION_WITHOUT_DATES..VERSION) return null
            Library(
                name = input.readUTF(),
                folders = input.readList { readUTF() },
                tracks = input.readList { Track(readUTF(), readUTF(), readLong(), readLong()) },
                playlists = input.readList { Playlist(readUTF(), readUTF()) },
                covers = input.readList { readUTF() to readUTF() }.toMap(),
                folderDates = if (version == VERSION_WITHOUT_DATES) emptyMap() else input.readList { readUTF() to readLong() }.toMap(),
            )
        }
    }.getOrNull()

    fun save(library: Library) {
        file.parentFile?.mkdirs()
        val temporary = File(file.path + ".tmp")
        DataOutputStream(temporary.outputStream().buffered()).use { output ->
            output.writeInt(VERSION)
            output.writeUTF(library.name)
            output.writeList(library.folders) { writeUTF(it) }
            output.writeList(library.tracks) {
                writeUTF(it.path)
                writeUTF(it.documentId)
                writeLong(it.modified)
                writeLong(it.size)
            }
            output.writeList(library.playlists) {
                writeUTF(it.path)
                writeUTF(it.documentId)
            }
            output.writeList(library.covers.entries.toList()) {
                writeUTF(it.key)
                writeUTF(it.value)
            }
            output.writeList(library.folderDates.entries.toList()) {
                writeUTF(it.key)
                writeLong(it.value)
            }
        }
        if (!temporary.renameTo(file)) {
            temporary.delete()
            throw IOException("Could not replace $file")
        }
        file.parentFile?.listFiles()?.filter { it != file }?.forEach { it.delete() }
    }

    private fun <T> DataInputStream.readList(item: DataInputStream.() -> T): List<T> = List(readInt()) { item() }

    private fun <T> DataOutputStream.writeList(items: List<T>, item: DataOutputStream.(T) -> Unit) {
        writeInt(items.size)
        items.forEach { item(it) }
    }

    private companion object {
        const val VERSION_WITHOUT_DATES = 1
        const val VERSION = 2
    }
}

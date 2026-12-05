package io.github.andreygladkov.inkmusic.library

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** The tags of every track as last read, with the file's date and size; [Tags] is null for a file that could not be read. */
class TagStore(private val file: File) {
    class Entry(val modified: Long, val size: Long, val tags: Tags?)

    fun load(): Map<String, Entry> = runCatching {
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != VERSION) return emptyMap()
            val count = input.readInt()
            buildMap(count) {
                repeat(count) {
                    val path = input.readUTF()
                    val modified = input.readLong()
                    val size = input.readLong()
                    val tags = if (input.readBoolean()) input.readTags() else null
                    put(path, Entry(modified, size, tags))
                }
            }
        }
    }.getOrDefault(emptyMap())

    fun save(entries: Map<String, Entry>) {
        file.parentFile?.mkdirs()
        val temporary = File(file.path + ".tmp")
        DataOutputStream(temporary.outputStream().buffered()).use { output ->
            output.writeInt(VERSION)
            output.writeInt(entries.size)
            for ((path, entry) in entries) {
                output.writeUTF(path)
                output.writeLong(entry.modified)
                output.writeLong(entry.size)
                output.writeBoolean(entry.tags != null)
                entry.tags?.let { output.writeTags(it) }
            }
        }
        temporary.renameTo(file)
    }

    private fun DataInputStream.readTags() = Tags(
        title = readText(),
        artist = readText(),
        albumArtist = readText(),
        album = readText(),
        trackNumber = readInt().takeIf { it >= 0 },
        discNumber = readInt().takeIf { it >= 0 },
        durationMs = readLong().takeIf { it >= 0 },
    )

    private fun DataOutputStream.writeTags(tags: Tags) {
        listOf(tags.title, tags.artist, tags.albumArtist, tags.album).forEach { writeText(it) }
        writeInt(tags.trackNumber ?: -1)
        writeInt(tags.discNumber ?: -1)
        writeLong(tags.durationMs ?: -1)
    }

    private fun DataInputStream.readText(): String? = if (readBoolean()) readUTF() else null

    private fun DataOutputStream.writeText(text: String?) {
        writeBoolean(text != null)
        text?.let(::writeUTF)
    }

    private companion object {
        const val VERSION = 3
    }
}

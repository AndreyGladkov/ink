package io.github.andreygladkov.inknotes.index

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

class IndexStore(private val file: File) {
    fun load(): Map<String, NoteFacts> = runCatching {
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != VERSION) return emptyMap()
            val count = input.readInt()
            buildMap(count) {
                repeat(count) {
                    val path = input.readUTF()
                    val modified = input.readLong()
                    val links = List(input.readInt()) { input.readUTF() }
                    val tags = List(input.readInt()) { input.readUTF() }
                    val text = String(ByteArray(input.readInt()).also(input::readFully), Charsets.UTF_8)
                    put(path, NoteFacts(path, modified, links, tags, text))
                }
            }
        }
    }.getOrDefault(emptyMap())

    fun save(notes: Collection<NoteFacts>) {
        file.parentFile?.mkdirs()
        val temporary = File(file.path + ".tmp")
        DataOutputStream(temporary.outputStream().buffered()).use { output ->
            output.writeInt(VERSION)
            output.writeInt(notes.size)
            for (note in notes) {
                output.writeUTF(note.path)
                output.writeLong(note.modified)
                output.writeInt(note.links.size)
                note.links.forEach(output::writeUTF)
                output.writeInt(note.tags.size)
                note.tags.forEach(output::writeUTF)
                val text = note.text.toByteArray(Charsets.UTF_8)
                output.writeInt(text.size)
                output.write(text)
            }
        }
        temporary.renameTo(file)
    }

    private companion object {
        const val VERSION = 1
    }
}

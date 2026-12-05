package io.github.andreygladkov.inkmusic.books

import io.github.andreygladkov.ink.files.NaturalOrder
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.Track

class Book(val path: String, val title: String, val chapters: List<Track>) {
    companion object {
        fun all(library: Library): List<Book> {
            val order = NaturalOrder()
            val folders = library.subfolders("").map { Book(it, Library.nameOf(it), library.tracksUnder(it)) }
            val files = library.tracksIn("").map { Book(it.path, it.name, listOf(it)) }
            return (folders + files).filter { it.chapters.isNotEmpty() }.sortedWith { a, b -> order.compare(a.title, b.title) }
        }

        /** A chapter is queued under its book's path too, so the place in the book can be kept as it plays. */
        fun chapterId(book: String, chapter: String) = "$PREFIX$book$SEPARATOR$chapter"

        fun bookOf(mediaId: String?): String? = mediaId?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.substringBefore(SEPARATOR)

        fun chapterOf(mediaId: String?): String? = mediaId?.takeIf { it.startsWith(PREFIX) }?.substringAfter(SEPARATOR)

        private const val PREFIX = "book:"
        private const val SEPARATOR = "//"
    }
}

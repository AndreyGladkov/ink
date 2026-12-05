package io.github.andreygladkov.inkmusic.books

import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookTest {
    @Test fun eachTopFolderIsABookOfEverythingUnderItInOrderAndALooseFileIsABookToo() {
        val library = Library("Books", listOf("Мастер и Маргарита", "Мастер и Маргарита/Часть 2", "Мастер и Маргарита/Часть 1", "Пусто", "10 книг"),
            listOf(
                Track("Мастер и Маргарита/Часть 2/01.mp3", "a"),
                Track("Мастер и Маргарита/Часть 1/10.mp3", "b"),
                Track("Мастер и Маргарита/Часть 1/2.mp3", "c"),
                Track("Дюна.m4b", "d"),
                Track("10 книг/1.mp3", "e"),
            ))
        val books = Book.all(library)
        assertEquals(listOf("10 книг", "Дюна", "Мастер и Маргарита"), books.map { it.title })
        assertEquals(listOf("Мастер и Маргарита/Часть 1/2.mp3", "Мастер и Маргарита/Часть 1/10.mp3", "Мастер и Маргарита/Часть 2/01.mp3"),
            books[2].chapters.map { it.path })
        assertEquals("Дюна.m4b", books[1].path)
        assertEquals(listOf("Дюна.m4b"), books[1].chapters.map { it.path })
    }

    @Test fun aChapterIsQueuedUnderItsBook() {
        val id = Book.chapterId("Дюна", "Дюна/Часть 1/01.mp3")
        assertEquals("Дюна", Book.bookOf(id))
        assertEquals("Дюна/Часть 1/01.mp3", Book.chapterOf(id))
        assertNull(Book.bookOf("Rock/01.mp3"))
        assertNull(Book.chapterOf("Rock/01.mp3"))
        assertNull(Book.bookOf(null))
    }
}

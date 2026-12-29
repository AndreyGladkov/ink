package io.github.andreygladkov.inkbrowser

import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkbrowser.prompts.AcceptedFiles
import io.github.andreygladkov.inkbrowser.prompts.MomentRequest
import io.github.andreygladkov.inkbrowser.prompts.MomentRequest.Kind
import io.github.andreygladkov.inkbrowser.prompts.Option
import io.github.andreygladkov.inkbrowser.prompts.PageColors
import io.github.andreygladkov.inkbrowser.prompts.Question
import io.github.andreygladkov.inkbrowser.prompts.matching
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PromptsTest {
    private val day = LocalDate.of(2027, 1, 1)
    private val time = LocalTime.of(9, 5)

    @Test
    fun `an answer is written as the field's own value and read back`() {
        val written = mapOf(Kind.DATE to "2027-01-01", Kind.MONTH to "2027-01", Kind.WEEK to "2026-W53", Kind.TIME to "09:05", Kind.DATE_TIME to "2027-01-01T09:05")
        written.forEach { (kind, value) -> assertEquals(value, MomentRequest(kind, "").answer(day, time)) }
        assertEquals(LocalDate.of(2026, 12, 28), MomentRequest(Kind.WEEK, "2026-W53").day)
        assertEquals(day to time, MomentRequest(Kind.DATE_TIME, "2027-01-01T09:05").let { it.day to it.time })
        assertEquals(time.withSecond(7), MomentRequest(Kind.TIME, "09:05:07").time)
        assertNull(MomentRequest(Kind.DATE, "yesterday").day)
    }

    @Test
    fun `a value out of the field's limits is refused`() {
        val dates = MomentRequest(Kind.DATE, "", "2027-01-01", "2027-01-31")
        assertTrue(dates.allows("2027-01-01") && dates.allows("2027-01-31"))
        assertFalse(dates.allows("2026-12-31") || dates.allows("2027-02-01"))
        val both = MomentRequest(Kind.DATE_TIME, "", "2027-01-01T10:00")
        assertTrue(both.allows("2027-01-01"))
        assertFalse(both.allowsTime("2027-01-01T09:59"))
        val night = MomentRequest(Kind.TIME, "", "22:00", "06:00")
        assertTrue(night.allowsTime("23:30") && night.allowsTime("05:00"))
        assertFalse(night.allowsTime("12:00"))
    }

    @Test
    fun `a limit written wrong is no limit`() {
        assertTrue(MomentRequest(Kind.TIME, "", "9:00").allowsTime("08:00"))
        assertTrue(MomentRequest(Kind.DATE, "", max = "12/31/2030").allows("2026-05-09"))
        assertFalse(MomentRequest(Kind.WEEK, "", "2026-W10").allows("2026-W09"))
    }

    @Test
    fun `what was picked stays picked when the page changes its list`() {
        fun list(vararg names: String) = Question.Choice("", names.mapIndexed { index, name -> Option("$index", name, isChosen = index == 0) }, true, onCancel = {}) {}
        val before = list("а", "б", "в")
        assertEquals(setOf("0"), list("я", "а").continuing(before).picked)
        before.picked += "2"
        before.isTouched = true
        before.query = "в"
        val now = list("я", "а", "б", "в").continuing(before)
        assertEquals(setOf("1", "3") to "в", now.picked to now.query)
    }

    @Test
    fun `an empty field opens on the nearest month that has days to choose`() {
        fun month(min: String, max: String, value: String = "") = MomentRequest(Kind.DATE, value, min, max).firstMonth(day).toString()
        assertEquals("2027-01", month("", ""))
        assertEquals("2008-12", month("", "2008-12-26"))
        assertEquals("2030-05", month("2030-05-01", ""))
        assertEquals("1985-05", month("", "2008-12-26", "1985-05-09"))
    }

    @Test
    fun `a search keeps the headings of what it finds only`() {
        val lines = listOf(Option("a", "Азия", isHeading = true), Option("1", "Казахстан"), Option("b", "Европа", isHeading = true), Option("2", "Испания"), Option("3", "Италия"))
        assertEquals(listOf("Европа", "Испания", "Италия"), lines.matching(" и").map { it.label }.filter { it != "Азия" })
        assertEquals(listOf("Азия", "Казахстан"), lines.matching("казах").map { it.label })
        assertEquals(lines, lines.matching(" "))
        assertTrue(lines.matching("азия").isEmpty())
    }

    @Test
    fun `colors are the page's own or the usual ones, with the current among them`() {
        fun options(current: String, vararg offered: String) = PageColors.options(ApplicationProvider.getApplicationContext(), current, offered.toList())
        assertEquals("#ff0000", options("#FF0000").single { it.isChosen }.id)
        assertEquals(listOf("#123456", "#ff0000"), options("#123456", "#ff0000", "nonsense").map { it.id })
        assertEquals("#abcdef", PageColors.typed(" ABCDEF ")?.id)
        assertNull(PageColors.typed("#abc"))
    }

    @Test
    fun `accepted extensions become types and an unknown one opens the choice to all`() {
        val known = mapOf("pdf" to "application/pdf", "jpg" to "image/jpeg")
        assertEquals(listOf("application/pdf", "image/*"), AcceptedFiles.types(listOf(".PDF", "image/*", ""), known::get))
        assertEquals(listOf("*/*"), AcceptedFiles.types(listOf(".pdf", ".xyz"), known::get))
        assertEquals(listOf("*/*"), AcceptedFiles.types(emptyList(), known::get))
    }

    @Test
    fun `a file's name from another app cannot lead out of its folder`() {
        assertEquals("passwd", AcceptedFiles.fileName("../../etc/passwd"))
        assertEquals("Счёт 5.pdf", AcceptedFiles.fileName("Счёт 5.pdf"))
        listOf(null, "", "..", "a/", "\n").forEach { assertEquals("file", AcceptedFiles.fileName(it)) }
    }
}

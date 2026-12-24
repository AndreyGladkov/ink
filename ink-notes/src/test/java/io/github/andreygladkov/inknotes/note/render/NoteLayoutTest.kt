package io.github.andreygladkov.inknotes.note.render

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inknotes.note.markdown.NoteParser
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteLayoutTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val typography = Typography(40f, 500, -16777216, -1, 1f, 2f)

    private fun layout(markdown: String, width: Int = 700, height: Int = 900) =
        NoteLayout(BlockBuilder(context, typography, { null }).build(NoteParser.parse(markdown)), typography, width, height)

    private val longNote = (1..30).joinToString("\n\n") { "Paragraph $it with enough words to wrap over more than one line on a narrow page." }

    @Test fun everyLineIsOnExactlyOnePageAndPagesFit() {
        val layout = layout(longNote)
        assertTrue(layout.pages.size > 2)
        for (piece in layout.pieces) {
            val lines = layout.pages.flatMap { it.slices }.filter { it.piece === piece }.flatMap { it.from until it.to }
            assertEquals((0 until piece.lineCount).toList(), lines)
        }
        layout.pages.forEach { page -> assertTrue(page.slices.last().bottom <= layout.height) }
    }

    @Test fun aParagraphTallerThanThePageContinuesOnTheNext() {
        val long = (1..80).joinToString(" ") { "word$it" }
        val layout = layout(long, height = 300)
        assertTrue(layout.pages.size > 1)
        assertTrue(layout.pages.all { page -> page.slices.single().piece === layout.pieces.single() })
    }

    @Test fun aHeadingIsNotLeftAloneAtThePageEnd() {
        val filler = (1..7).joinToString("\n\n") { "Line $it" }
        val layout = layout("$filler\n\n## Heading\n\n" + (1..20).joinToString(" ") { "body$it" }, height = 600)
        for (page in layout.pages) {
            val last = page.slices.last().piece.block
            assertTrue(!(last is TextBlock && last.isHeading) || page == layout.pages.last())
        }
    }

    @Test fun aTableHeaderIsNotLeftAloneAtThePageEnd() {
        val table = "| a | b |\n|---|---|\n" + (1..5).joinToString("\n") { "| $it | x |" }
        val filler = (1..4).joinToString("\n\n") { "Line $it" }
        for (height in 300..700 step 5) for (before in listOf(filler, "$filler\n\n## Heading")) {
            val pages = layout("$before\n\n$table", height = height).pages
            val header = pages.flatMap { it.slices }.single { it.piece is TablePiece && it.from == 0 }
            assertTrue(header.to > 1, "$height")
        }
    }

    @Test fun aTableWhoseFirstRowFillsAPageStaysUnderItsHeading() {
        val table = "| a | b |\n|---|---|\n| " + (1..10).joinToString("<br>") { "$it" } + " | x |"
        val rowHeight = layout(table, height = 5000).pieces.single().let { it.lineTop(2) - it.lineTop(1) }
        val pages = layout("Line\n\n## Heading\n\n$table", height = rowHeight + 10).pages
        assertEquals(2, pages.size)
        assertEquals(3, pages.first().slices.size)
    }

    @Test fun theReadingPlaceFindsItsPageAgainAtAnotherSize() {
        val wide = layout(longNote)
        val place = wide.pages[2].place
        val narrow = layout(longNote, width = 500)
        val page = narrow.pages[narrow.pageOf(place)]
        assertTrue(page.slices.any { slice -> slice.piece.blockIndex == place.block && slice.piece.lineOfOffset(place.offset) in slice.from until slice.to })
    }

    @Test fun aNarrowTableIsATableAndAWideOneBecomesRows() {
        assertIs<TablePiece>(layout("| a | b |\n|---|---|\n| 1 | 2 |").pieces.single())
        val wide = layout("| a long heading here | another long heading |\n|---|---|\n| one value | two value |\n| three | four |", width = 400)
        assertEquals(2, wide.pieces.size)
        assertTrue(wide.pieces.all { it is TextPiece })
    }

    @Test fun aPlaceInsideATableFindsItsPage() {
        val wide = "| a long heading here | another long heading |\n|---|---|\n" + (1..40).joinToString("\n") { "| row $it value | row $it other |" }
        val narrow = "| a | b |\n|---|---|\n" + (1..60).joinToString("\n") { "| $it | x |" }
        for ((markdown, width) in listOf(wide to 400, narrow to 700)) {
            val layout = layout(markdown, width = width)
            assertTrue(layout.pages.size > 2)
            assertEquals(2, layout.pageOf(layout.pages[2].place))
        }
    }

    @Test fun framesAddPaddingWhereTheyOpenAndClose() {
        val pieces = layout("Before\n\n```\none\ntwo\n```\n\nAfter").pieces
        assertEquals(0, pieces[0].padTop)
        assertEquals(typography.framePadding, pieces[1].padTop)
        assertEquals(typography.framePadding, pieces[1].padBottom)
        assertEquals(0, pieces[2].padTop)
    }

    @Test fun aSectionIsFoundByHeadingTextWithoutPunctuationOrByBlockId() {
        val layout = layout("Intro\n\n## Step 1: Setup\n\nText\n\n## C# tips\n\nMore ^tail\n\n## Что дальше?")
        assertEquals(listOf("Step 1: Setup"), layout.anchorsOf("Step 1 Setup"))
        assertEquals(listOf("Step 1: Setup"), layout.anchorsOf("step 1: setup"))
        assertEquals(listOf("C# tips"), layout.anchorsOf("C tips"))
        assertEquals(listOf("^tail"), layout.anchorsOf("^TAIL"))
        assertEquals(listOf("Что дальше?"), layout.anchorsOf("Intro#Что дальше"))
        assertNull(layout.placeOfSection("Missing"))
        assertNull(layout.placeOfSection("?"))
    }

    private fun NoteLayout.anchorsOf(section: String): List<String>? = placeOfSection(section)?.let { place -> pieces.first { it.blockIndex == place.block }.block.anchors }

    @Test fun anEmptyLayoutHasOnePage() {
        assertEquals(1, NoteLayout(emptyList(), typography, 700, 900).pages.size)
    }
}

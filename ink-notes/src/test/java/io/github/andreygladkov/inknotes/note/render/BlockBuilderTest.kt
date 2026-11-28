package io.github.andreygladkov.inknotes.note.render

import android.app.Application
import android.graphics.Bitmap
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.inknotes.note.markdown.NoteParser
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class BlockBuilderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val typography = Typography(40f, 500, -16777216, -1, 1f, 2f)
    private val loaded = mutableListOf<String>()
    private val picture: Bitmap = createBitmap(10, 10)

    private fun build(markdown: String) = BlockBuilder(context, typography) { target ->
        loaded += target
        if (target == "photo.png") LoadedImage(picture, "doc-photo") else null
    }.build(NoteParser.parse(markdown))

    private fun texts(blocks: List<Block>) = blocks.filterIsInstance<TextBlock>().map { it.text.toString() }

    private inline fun <reified T> spansIn(text: CharSequence, of: String): List<T> {
        val spanned = text as Spanned
        val start = text.indexOf(of)
        return spanned.getSpans(start, start + of.length, T::class.java).toList()
    }

    @Test fun headingsAreMarkedAndSetApart() {
        val blocks = build("Intro\n\n## Part\n\nBody")
        val heading = blocks[1] as TextBlock
        assertTrue(heading.isHeading)
        assertEquals(Gap.SECTION, heading.gap)
        assertEquals(Gap.PARAGRAPH, blocks[2].gap)
        assertEquals(Gap.NONE, blocks[0].gap)
    }

    @Test fun inlineStylesBecomeSpans() {
        val text = (build("a ~~gone~~ ==marked== [[Plan#Steps|steps]] [site](https://x.org)").single() as TextBlock).text
        assertEquals("a gone marked steps site ↗", text.toString())
        assertTrue(spansIn<Strike>(text, "gone").isNotEmpty())
        assertTrue(spansIn<BackgroundColorSpan>(text, "marked").isNotEmpty())
        assertEquals(LinkTarget.Note("Plan#Steps"), spansIn<LinkSpan>(text, "steps").single().target)
        assertEquals(LinkTarget.Web("https://x.org"), spansIn<LinkSpan>(text, "site").single().target)
    }

    @Test fun aWikiLinkWithoutAliasShowsItsSection() {
        assertEquals(listOf("Plan > Steps"), texts(build("[[Plan#Steps]]")))
    }

    @Test fun listItemsCarryMarkersAndIndent() {
        val blocks = build("- one\n- two\n  - inner\n\n1. first\n2. second\n\n- [x] done").filterIsInstance<TextBlock>()
        assertEquals(listOf("•", "•", "◦", "1.", "2."), blocks.take(5).map { it.marker.toString() })
        assertEquals(1, blocks[0].containers.size)
        assertEquals(2, blocks[2].containers.size)
        assertEquals(Gap.ITEM, blocks[1].gap)
        assertEquals("done", blocks[5].text.toString())
        assertTrue((blocks[5].marker as Spanned).getSpans(0, 1, IconSpan::class.java).isNotEmpty())
    }

    @Test fun calloutsAndCodeAreFramed() {
        val blocks = build("> [!tip] Look\n> inside\n\n```\ncode\n```").filterIsInstance<TextBlock>()
        assertEquals(listOf("Tip · Look", "inside", "code"), blocks.map { it.text.toString() })
        assertEquals(Container.Kind.FRAME, blocks[0].containers.single().kind)
        assertEquals(blocks[0].containers.single().id, blocks[1].containers.single().id)
        assertEquals(Container.Kind.FRAME, blocks[2].containers.single().kind)
    }

    @Test fun quotesAreContainers() {
        val block = build("> quoted").single()
        assertEquals(Container.Kind.QUOTE, block.containers.single().kind)
    }

    @Test fun imagesAreLoadedOrNamed() {
        val blocks = build("Before ![[photo.png]] after\n\n![[gone.png]]\n\n![remote](https://x.org/a.png)")
        assertEquals("Before", (blocks[0] as TextBlock).text.toString())
        assertEquals("doc-photo", assertIs<ImageBlock>(blocks[1]).documentId)
        assertEquals("after", (blocks[2] as TextBlock).text.toString())
        assertEquals("[gone.png]", (blocks[3] as TextBlock).text.toString())
        assertEquals("remote ↗", (blocks[4] as TextBlock).text.toString())
        assertEquals(listOf("photo.png", "gone.png"), loaded)
    }

    @Test fun imagesThatOnlyTheirSourceAppCouldOpenAreNamed() {
        assertEquals(listOf("[a.webp]", "[b.jpg]"), texts(build("![a.webp](blob:null/1)\n\n![b.jpg](cid:b@x)")))
        assertTrue(loaded.isEmpty())
    }

    @Test fun codeIsMarkedSoItIsNotHyphenated() {
        assertTrue((build("```\nconfiguration\n```").single() as TextBlock).isCode)
        assertTrue(!(build("configuration").single() as TextBlock).isCode)
    }

    @Test fun anEmbeddedNoteIsALinkLine() {
        val text = (build("![[Other note]]").single() as TextBlock).text
        assertEquals("↳ Other note", text.toString())
        assertEquals(LinkTarget.Note("Other note"), spansIn<LinkSpan>(text, "Other note").single().target)
    }

    @Test fun embedsInCellsAndHeadingsStayInPlace() {
        val blocks = build("| Photo ![[photo.png]] | ![[Other]] |\n|---|---|\n| 1 | 2 |\n\n# Title ![[photo.png]]")
        val table = assertIs<TableBlock>(blocks[0])
        assertEquals(listOf("Photo [photo.png]", "↳ Other"), table.rows[0].map { it.toString() })
        assertEquals("Title [photo.png]", (blocks[1] as TextBlock).text.toString())
        assertEquals(2, blocks.size)
    }

    @Test fun aLinkedImageIsOneLink() {
        val text = (build("[![build](https://img.shields.io/x.svg)](https://ci.example)").single() as TextBlock).text
        assertEquals("build ↗", text.toString())
        assertEquals(LinkTarget.Web("https://ci.example"), spansIn<LinkSpan>(text, "build").single().target)
    }

    @Test fun anItemHoldingOnlyANestedListKeepsItsMarker() {
        val blocks = build("1.\n   - a\n   - b").filterIsInstance<TextBlock>()
        assertEquals(listOf("1.", "◦", "◦"), blocks.map { it.marker.toString() })
        assertEquals(listOf("", "a", "b"), blocks.map { it.text.toString() })
    }

    @Test fun tablesKeepTheirCells() {
        val table = assertIs<TableBlock>(build("| a | b |\n|---|---|\n| 1 | [[x]] |").single())
        assertEquals(listOf(listOf("a", "b"), listOf("1", "x")), table.rows.map { row -> row.map { it.toString() } })
    }

    @Test fun frontmatterTagsComeFirst() {
        assertEquals("#ink #work", texts(build("---\ntags: [ink, work]\n---\nText")).first())
    }

    @Test fun htmlKeepsOnlyItsText() {
        assertEquals(listOf("Hello\nworld"), texts(build("<div>Hello<br>world</div><!-- note -->")))
    }

    @Test fun anEmptyNoteHasNoBlocks() {
        assertTrue(build("   \n\n").isEmpty())
        assertNull(build("x").firstOrNull()?.let { (it as TextBlock).marker })
        assertNotNull(build("- ").single().let { (it as TextBlock).marker })
    }
}

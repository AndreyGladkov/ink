package io.github.andreygladkov.inknotes.note.markdown

import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.node.BlockQuote
import org.commonmark.node.Emphasis
import org.commonmark.node.Heading
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.Text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteParserTest {
    private fun all(node: Node): List<Node> = listOf(node) + generateSequence(node.firstChild) { it.next }.flatMap { all(it) }

    private inline fun <reified T : Node> nodes(markdown: String): List<T> = all(NoteParser.parse(markdown).document).filterIsInstance<T>()

    @Test fun frontmatterIsHiddenAndItsTagsRead() {
        val note = NoteParser.parse("---\ntitle: Plan\ntags:\n  - work\n  - \"#ink\"\n---\n# Plan\n")
        assertEquals(listOf("work", "ink"), note.tags)
        assertEquals(1, all(note.document).filterIsInstance<Heading>().size)
        assertTrue(all(note.document).filterIsInstance<Text>().none { "title" in it.literal })
    }

    @Test fun aByteOrderMarkDoesNotHideFrontmatter() {
        assertEquals(listOf("a"), NoteParser.parse("\uFEFF---\ntags: a\n---\n").tags)
    }

    @Test fun inlineFrontmatterTagsAreRead() {
        assertEquals(listOf("a", "b"), NoteParser.parse("---\ntags: [a, b]\n---\ntext").tags)
        assertEquals(listOf("solo"), NoteParser.parse("---\ntag: solo\n---\n").tags)
    }

    @Test fun aThematicBreakAtTheStartIsNotFrontmatterWithoutAnEnd() {
        assertEquals(emptyList(), NoteParser.parse("---\ntext").tags)
    }

    @Test fun wikiLinksKeepTargetSectionAndAlias() {
        val links = nodes<WikiLink>("See [[Plan#Steps|the steps]] and [[Inbox]] and ![[photo.png]].")
        assertEquals(listOf("Plan#Steps", "Inbox", "photo.png"), links.map { it.target })
        assertEquals("Plan", links[0].note)
        assertEquals("Steps", links[0].section)
        assertEquals("the steps", links[0].alias)
        assertEquals(listOf(false, false, true), links.map { it.isEmbed })
    }

    @Test fun tagsNeedALetterAndAStart() {
        assertEquals(listOf("work", "ink/notes"), nodes<Tag>("#work then (#ink/notes) but not C# or #123 or a#b").map { it.name })
    }

    @Test fun bareAddressesBecomeLinksWithoutTrailingPunctuation() {
        val links = nodes<Link>("See https://ru.trip.com/hotels?id=1. And (https://en.wikipedia.org/wiki/Foo_(bar)), [named](https://x.org) https://y.org/#top")
        assertEquals(listOf("https://ru.trip.com/hotels?id=1", "https://en.wikipedia.org/wiki/Foo_(bar)", "https://x.org", "https://y.org/#top"), links.map { it.destination })
        assertEquals("https://ru.trip.com/hotels?id=1", (links[0].firstChild as Text).literal)
        assertTrue(nodes<Tag>("https://y.org/#top").isEmpty())
    }

    @Test fun anAddressAlreadyInsideALinkStaysOneLink() {
        assertEquals(1, nodes<Link>("[https://x.org](https://x.org)").size)
    }

    @Test fun highlightWrapsItsText() {
        val highlight = nodes<Highlight>("a ==marked *word*== b").single()
        assertEquals("marked ", (highlight.firstChild as Text).literal)
        assertIs<Emphasis>(highlight.lastChild)
    }

    @Test fun aQuoteStartingWithTheMarkerIsACallout() {
        val callout = nodes<Callout>("> [!WARNING]- Mind the gap\n> Body text\n> more").single()
        assertEquals("warning", callout.type)
        assertEquals("Mind the gap", callout.title)
        val body = callout.firstChild as Paragraph
        assertEquals("Body text\nmore", ObsidianSyntax.plainText(body))
        assertTrue(nodes<BlockQuote>("> [!note]\n> x").isEmpty())
    }

    @Test fun aCalloutWithoutTitleOrBodyIsKept() {
        val callout = nodes<Callout>("> [!tip]").single()
        assertNull(callout.title)
        assertNull(callout.firstChild)
    }

    @Test fun aPlainQuoteStaysAQuote() {
        assertEquals(1, nodes<BlockQuote>("> just a quote").size)
    }

    @Test fun mathParagraphsBecomeMath() {
        assertEquals("E = mc^2", nodes<MathBlock>("$$\nE = mc^2\n$$").single().literal)
    }

    @Test fun blockIdsBecomeAnchors() {
        val note = NoteParser.parse("Text ^abc\n\n- item\n\n^list-id")
        assertEquals(listOf("abc"), all(note.document).filterIsInstance<BlockId>().map { it.id })
        assertEquals(listOf("list-id"), all(note.document).filterIsInstance<BlockAnchor>().map { it.id })
    }

    @Test fun theBodyKnowsItsFirstLineInTheFile() {
        assertEquals(3, NoteParser.parse("---\na: 1\n---\n- [ ] x").bodyLine)
        assertEquals(0, NoteParser.parse("- [ ] x").bodyLine)
    }

    @Test fun aMultiLineCommentKeepsTheLinesBelowItInPlace() {
        val item = nodes<org.commonmark.node.ListItem>("%%a\nb%%\n\n- x").single()
        assertEquals(3, item.sourceSpans.first().lineIndex)
    }

    @Test fun blockIdsAreHidden() {
        val texts = nodes<Text>("A paragraph ^abc-1\n\n^lone\n\nNext").map { it.literal }
        assertEquals(listOf("A paragraph", "Next"), texts)
    }

    @Test fun percentSignsInCodeAreNotComments() {
        val code = nodes<org.commonmark.node.FencedCodeBlock>("```c\nprintf(\"%%d\", x);\n```\n\nKept `a %% b` text\n\nLIKE '%%foo' end").single()
        assertEquals("printf(\"%%d\", x);\n", code.literal)
        assertEquals("a %% b", nodes<org.commonmark.node.Code>("Kept `a %% b` text").single().literal)
        assertTrue(nodes<Text>("```\n%%\n```\n\nafter %%gone%% end").any { it.literal == "after  end" })
    }

    @Test fun mathKeepsItsSourceAsWritten() {
        assertEquals("\\{a \\\\ b\\} \\cdot x*y*z", nodes<MathBlock>("$$\\{a \\\\ b\\} \\cdot x*y*z$$").single().literal)
    }

    @Test fun unindentedYamlListsGiveTags() {
        assertEquals(listOf("project", "todo"), NoteParser.parse("---\ntags:\n- project\n- todo\n---\n").tags)
    }

    @Test fun commentsAreRemoved() {
        assertEquals(listOf("Seen  too"), nodes<Text>("Seen %%hidden%% too").map { it.literal })
    }

    @Test fun tablesAndTasksUseTheExtensions() {
        assertEquals(1, nodes<TableBlock>("| a | b |\n|---|---|\n| 1 | 2 |").size)
        assertEquals(listOf(false, true), nodes<TaskListItemMarker>("- [ ] open\n- [x] done").map { it.isChecked })
    }

    @Test fun codeKeepsItsTextAsIs() {
        assertTrue(nodes<WikiLink>("`[[not a link]]` and\n\n```\n#notag [[nope]]\n```").isEmpty())
    }
}

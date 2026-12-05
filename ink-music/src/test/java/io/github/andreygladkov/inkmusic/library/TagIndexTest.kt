package io.github.andreygladkov.inkmusic.library

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.inkmusic.TestMusic
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class TagIndexTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun tagsAreReadOnceAndAgainOnlyForChangedFiles() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.write("b.mp3")
        music.tag(context, "a.mp3", Tags(title = "Утро", artist = "Шишкин", trackNumber = 3))
        music.tag(context, "b.mp3", Tags(title = "Вечер"))
        music.choose(context)
        val tree = music.treeOf(context)
        index(tree)
        assertEquals(Tags(title = "Утро", artist = "Шишкин", trackNumber = 3), TagIndex.music.tags["a.mp3"])
        assertEquals("Вечер", TagIndex.music.tags["b.mp3"]?.title)
        assertNull(TagIndex.music.progress)

        music.tag(context, "a.mp3", Tags(title = "Ночь"))
        music.tag(context, "b.mp3", Tags(title = "Полдень"))
        music.write("b.mp3", "longer audio")
        index(tree)
        assertEquals("Утро", TagIndex.music.tags["a.mp3"]?.title)
        assertEquals("Полдень", TagIndex.music.tags["b.mp3"]?.title)
    }

    @Test fun anotherFolderStartsAfresh() {
        val first = TestMusic(temp.root, "First")
        first.write("a.mp3")
        first.tag(context, "a.mp3", Tags(title = "One"))
        first.choose(context)
        index(first.treeOf(context))
        val second = TestMusic(temp.root, "Second")
        second.write("z.mp3")
        second.choose(context)
        index(second.treeOf(context))
        assertEquals(setOf("z.mp3"), TagIndex.music.tags.keys)
    }

    private fun index(tree: DocumentTree) {
        var found: Library? = null
        Libraries.music.refresh(tree) { found = it }
        idleUntil { found != null && !TagIndex.music.isUpdating }
    }
}

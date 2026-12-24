package io.github.andreygladkov.inktasks.lists

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inktasks.Fixtures
import io.github.andreygladkov.inktasks.store.TaskLists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class ListEditActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val lists = TaskLists.of(context)

    @Test fun aNewListGetsAFileAndOpens() {
        val activity = create()
        field(activity).setText("Работа")
        save(activity)
        assertTrue(Fixtures.file(context, "Работа").exists())
        assertEquals("Работа", lists.current)
        assertTrue(activity.isFinishing)
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun charactersObsidianRefusesCannotBeTyped() {
        val activity = create()
        field(activity).setText("Дом/дача: #1")
        assertEquals("Домдача 1", field(activity).text.toString())
    }

    @Test fun aTakenNameIsRefusedWhateverItsCase() {
        Fixtures.write(context, "Дом", "")
        val activity = create()
        field(activity).setText("дом")
        save(activity)
        assertEquals(View.VISIBLE, contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Такой список уже есть" }.visibility)
        assertFalse(activity.isFinishing)
        save(activity)
        assertTrue(activity.isFinishing)
        assertEquals(listOf("Дом"), lists.names())
    }

    @Test fun oneEnterOnATakenNameKeepsTheScreen() {
        Fixtures.write(context, "Дом", "")
        val activity = create()
        field(activity).setText("дом")
        val enter = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)
        field(activity).dispatchKeyEvent(enter)
        field(activity).dispatchKeyEvent(KeyEvent.changeAction(enter, KeyEvent.ACTION_UP))
        assertFalse(activity.isFinishing)
        assertEquals("дом", field(activity).text.toString())
    }

    @Test fun aNewListWithoutANameIsNotMade() {
        val activity = create()
        save(activity)
        assertTrue(activity.isFinishing)
        assertEquals(emptyList<String>(), lists.names())
    }

    @Test fun theKeyboardDoneKeySavesToo() {
        val activity = create()
        field(activity).setText("Работа")
        field(activity).onEditorAction(EditorInfo.IME_ACTION_DONE)
        assertTrue(Fixtures.file(context, "Работа").exists())
        assertTrue(activity.isFinishing)
    }

    @Test fun aListIsRenamedWithItsSort() {
        Fixtures.write(context, "Дом", "- [ ] a\n")
        val activity = edit("Дом")
        button(activity, "По сроку").performClick()
        field(activity).setText("Дача")
        save(activity)
        assertEquals("- [ ] a\n", Fixtures.read(context, "Дача"))
        assertEquals(TaskLists.Sort.DUE, lists.sort("Дача"))
        assertTrue(activity.isFinishing)
    }

    @Test fun cancelLeavesTheListAsItWasAndSitsAtTheEndOfThePageRowWithSaveAtItsStart() {
        Fixtures.write(context, "Дом", "- [ ] a\n")
        val activity = edit("Дом")
        field(activity).setText("Дача")
        val root = contentRoot(activity)
        val cancel = root.find<InkButton>().single { it.contentDescription == "Отмена" }
        val save = root.find<InkButton>().single { it.contentDescription == "Сохранить" }
        render(root)
        assertTrue(IntArray(2).also(save::getLocationInWindow)[0] < IntArray(2).also(cancel::getLocationInWindow)[0])
        cancel.performClick()
        assertTrue(activity.isFinishing)
        assertEquals(listOf("Дом"), lists.names())
    }

    @Test fun theDefaultListWithoutAFileIsCreatedUnderTheNewName() {
        val activity = edit("Мои задачи")
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Удалить список" })
        field(activity).setText("Входящие")
        save(activity)
        assertEquals(listOf("Входящие"), lists.names())
        assertEquals("Входящие", lists.current)
    }

    @Test fun onlyANewListOpensReadyForTyping() {
        Fixtures.write(context, "Дом", "- [ ] a\n")
        assertTrue(field(create()).isFocused)
        assertFalse(field(edit("Дом")).isFocused)
    }

    @Test fun deletingAsksForASecondTap() {
        Fixtures.write(context, "Дом", "- [ ] a\n")
        val activity = edit("Дом")
        val root = contentRoot(activity)
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == "Отмена" })
        val delete = root.menuItem("Удалить список?", "Удалить список")
        assertTrue(Fixtures.file(context, "Дом").exists())
        delete.performClick()
        assertFalse(Fixtures.file(context, "Дом").exists())
        assertTrue(activity.isFinishing)
    }

    @Test fun aListNamedElsewhereWithCharactersTheFieldRefusesKeepsItsNameAndCanBeDeleted() {
        Fixtures.write(context, "C# ideas", "- [ ] a\n")
        save(edit("C# ideas"))
        assertEquals(listOf("C# ideas"), lists.names())
        contentRoot(edit("C# ideas")).menuItem("Удалить список?", "Удалить список").performClick()
        assertFalse(Fixtures.file(context, "C# ideas").exists())
    }

    @Test fun cancelTakesThePlaceOfDeleteAfterTheFirstEdit() {
        Fixtures.write(context, "Дом", "- [ ] a\n")
        val activity = edit("Дом")
        fun shown() = contentRoot(activity).find<InkButton>().filter { it.isShown }.mapNotNull { it.contentDescription?.toString() }.filter { it in setOf("Удалить список", "Отмена") }
        assertEquals(listOf("Удалить список"), shown())
        field(activity).setText("Дача")
        assertEquals(listOf("Отмена"), shown())
        field(activity).setText("Дом")
        assertEquals(listOf("Удалить список"), shown())
    }

    private fun create() = Robolectric.buildActivity(ListEditActivity::class.java, ListEditActivity.create(context)).setup().get()

    private fun edit(name: String) = Robolectric.buildActivity(ListEditActivity::class.java, ListEditActivity.edit(context, name)).setup().get()

    private fun field(activity: ListEditActivity) = contentRoot(activity).find<InkEditText>().single()

    private fun save(activity: ListEditActivity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Сохранить" }.performClick()

    private fun button(activity: ListEditActivity, label: String) = contentRoot(activity).find<InkButton>().single { it.text.toString() == label }
}

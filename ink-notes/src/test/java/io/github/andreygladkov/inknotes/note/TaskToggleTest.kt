package io.github.andreygladkov.inknotes.note

import io.github.andreygladkov.inknotes.note.render.Task
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TaskToggleTest {
    @Test fun onlyTheBoxChangesAndLineEndingsStay() {
        val text = "# List\r\n- [ ] one\r\n  1. [x] two\r\n> - [ ] quoted\r\n"
        assertEquals("# List\r\n- [x] one\r\n  1. [x] two\r\n> - [ ] quoted\r\n", TaskToggle.toggle(text, Task(1, "- [ ] one\r", isDone = false)))
        assertEquals("# List\r\n- [ ] one\r\n  1. [ ] two\r\n> - [ ] quoted\r\n", TaskToggle.toggle(text, Task(2, "  1. [x] two\r", isDone = false)))
        assertEquals("# List\r\n- [ ] one\r\n  1. [x] two\r\n> - [x] quoted\r\n", TaskToggle.toggle(text, Task(3, "> - [ ] quoted\r", isDone = false)))
    }

    @Test fun aByteOrderMarkBeforeTheFirstLineIsKept() {
        assertEquals("\uFEFF- [x] one\n", TaskToggle.toggle("\uFEFF- [ ] one\n", Task(0, "- [ ] one", isDone = false)))
    }

    @Test fun aLineThatChangedIsLeftAlone() {
        assertNull(TaskToggle.toggle("- [x] one", Task(0, "- [ ] one", isDone = false)))
        assertNull(TaskToggle.toggle("plain line", Task(0, "plain line", isDone = false)))
        assertNull(TaskToggle.toggle("- [ ] one", Task(3, "- [ ] one", isDone = false)))
    }

    @Test fun anotherTaskThatMovedOntoTheLineIsLeftAlone() {
        assertNull(TaskToggle.toggle("- [ ] call bank\n- [ ] buy milk\n", Task(0, "- [ ] buy milk", isDone = false)))
    }
}

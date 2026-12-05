package io.github.andreygladkov.inktasks.tasks

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskFileTest {
    private val today = LocalDate.of(2026, 11, 24)

    private val sample = """
        ---
        tags: [home]
        - [ ] not a task in frontmatter
        ---
        # Дом

        Просто абзац.

        - [ ] Купить молоко 📅 2026-11-25
        	2,5%, не ультрапастеризованное
        	- [ ] Заодно хлеб
        		без семечек
        - [x] Позвонить маме ✅ 2026-11-24
        - Обычный пункт

        ```
        - [ ] в коде
        ```
        - [ ] Починить кран #дом ⏫
    """.trimIndent() + "\n"

    private val file = TaskFile.parse(sample)

    @Test fun anUntouchedFileIsWrittenBackByteForByte() {
        listOf(sample, sample.replace("\n", "\r\n"), "\uFEFF" + sample, sample.trimEnd('\n'), "", "\n\n", "- [ ] one").forEach {
            assertEquals(it, TaskFile.parse(it).toText())
        }
    }

    @Test fun tasksAreTheBoxesWithoutIndentOutsideFrontmatterAndCode() {
        assertEquals(listOf("Купить молоко", "Позвонить маме", "Починить кран #дом ⏫"), file.tasks.map { it.title })
    }

    @Test fun aTaskHasItsDatesNotesAndSubtasks() {
        val milk = file.tasks[0]
        assertEquals(LocalDate.of(2026, 11, 25), milk.due)
        assertEquals(false, milk.isDone)
        assertEquals("2,5%, не ультрапастеризованное", milk.notes)
        assertEquals(listOf("Заодно хлеб"), milk.subtasks.map { it.title })
        assertEquals("без семечек", milk.subtasks[0].notes)
        val mum = file.tasks[1]
        assertTrue(mum.isDone)
        assertEquals(today, mum.doneOn)
        assertNull(mum.due)
    }

    @Test fun anyMarkButASpaceIsDone() {
        val tasks = TaskFile.parse("- [/] in progress\n- [-] cancelled\n* [X] star\n+ [ ] plus\n").tasks
        assertEquals(listOf(true, true, true, false), tasks.map { it.isDone })
    }

    @Test fun deeperSubtasksAreShownUnderTheTopTask() {
        val tasks = TaskFile.parse("- [ ] a\n\t- [ ] b\n\t\t- [ ] c\n\tnote of a\n- [ ] d\n").tasks
        assertEquals(listOf("b", "c"), tasks[0].subtasks.map { it.title })
        assertEquals("note of a", tasks[0].notes)
        assertEquals("d", tasks[1].title)
    }

    @Test fun anEmptyLineEndsATasksBlock() {
        val tasks = TaskFile.parse("- [ ] a\n\n\tcode block\n").tasks
        assertEquals("", tasks.single().notes)
    }

    @Test fun completingChangesOnlyThatLine() {
        val changed = file.setDone(file.tasks[0].ref, true, today)!!
        assertEquals(sample.replace("- [ ] Купить молоко 📅 2026-11-25", "- [x] Купить молоко 📅 2026-11-25 ✅ 2026-11-24"), changed.file.toText())
        val reopened = changed.file.setDone(changed.ref!!, false, today)!!
        assertEquals(sample, reopened.file.toText())
    }

    @Test fun aSubtaskIsCompletedInPlace() {
        val bread = file.tasks[0].subtasks[0]
        val changed = file.setDone(bread.ref, true, today)!!
        assertTrue(changed.file.tasks[0].subtasks[0].isDone)
        assertEquals(sample.replace("\t- [ ] Заодно хлеб", "\t- [x] Заодно хлеб ✅ 2026-11-24"), changed.file.toText())
    }

    @Test fun theRepeatRuleIsNotPartOfTheTitle() {
        val task = TaskFile.parse("- [ ] Вынести мусор 🔁 every week on Sunday 📅 2026-12-06 ⏫\n").tasks.single()
        assertEquals("Вынести мусор ⏫", task.title)
        assertEquals("every week on Sunday", task.repeat)
        assertNull(TaskFile.parse("- [ ] Просто задача\n").tasks.single().repeat)
    }

    @Test fun completingARepeatingTaskPutsTheNextOneAboveWithItsNotesAndOpenSubtasks() {
        val text = """
            - [ ] Уборка ⏰ 2026-12-06 10:00 🔁 every week 📅 2026-12-06
            	пылесос
            	- [x] Ванная 📅 2026-12-06 ✅ 2026-12-05
            	- [ ] Кухня
            - [ ] Другое
        """.trimIndent() + "\n"
        val parsed = TaskFile.parse(text)
        val changed = parsed.setDone(parsed.tasks[0].ref, true, LocalDate.of(2026, 12, 5))!!
        val expected = """
            - [ ] Уборка ⏰ 2026-12-13 10:00 🔁 every week 📅 2026-12-13
            	пылесос
            	- [ ] Ванная 📅 2026-12-13
            	- [ ] Кухня
            - [x] Уборка ⏰ 2026-12-06 10:00 🔁 every week 📅 2026-12-06 ✅ 2026-12-05
            	пылесос
            	- [x] Ванная 📅 2026-12-06 ✅ 2026-12-05
            	- [ ] Кухня
            - [ ] Другое
        """.trimIndent() + "\n"
        assertEquals(expected, changed.file.toText())
        assertTrue(changed.file.find(changed.ref!!)!!.isDone)
    }

    @Test fun theNextDateFollowsTheDueDateOrTheDayItWasDone() {
        fun next(line: String) = TaskFile.parse("$line\n").let { it.setDone(it.tasks[0].ref, true, LocalDate.of(2026, 12, 5))!!.file.tasks[0] }
        assertEquals(LocalDate.of(2026, 12, 2), next("- [ ] a 🔁 every week 📅 2026-11-25").due)
        assertEquals(LocalDate.of(2026, 12, 15), next("- [ ] a 🔁 every 10 days when done 📅 2026-11-25").due)
    }

    @Test fun theOtherPluginDatesMoveWithTheDueDateAndItsLinksAreDropped() {
        val parsed = TaskFile.parse("- [ ] a 🔁 every 2 weeks ➕ 2026-10-01 🛫 2026-10-26 ⏳ 2026-10-28 📅 2026-10-30 🆔 abc ⛔ xyz\n")
        val text = parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText()
        assertEquals("- [ ] a 🔁 every 2 weeks ➕ 2026-11-24 🛫 2026-11-09 ⏳ 2026-11-11 📅 2026-11-13", text.lines()[0])
    }

    @Test fun theScheduledDateLeadsWhenThereIsNoDueDate() {
        val parsed = TaskFile.parse("- [ ] a 🔁 every week ⏳ 2026-11-20\n")
        assertEquals("- [ ] a 🔁 every week ⏳ 2026-11-27", parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText().lines()[0])
    }

    @Test fun aRepeatingTaskWithoutDatesComesBackAsItWas() {
        val parsed = TaskFile.parse("- [ ] a 🔁 every day\n")
        assertEquals("- [ ] a 🔁 every day\n- [x] a 🔁 every day ✅ 2026-11-24\n", parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText())
    }

    @Test fun aRuleItCannotFollowOnlyMarksTheTaskDone() {
        val text = "- [ ] a 🔁 every month on the last Friday 📅 2026-11-27\n"
        val parsed = TaskFile.parse(text)
        assertEquals(text.replace("- [ ]", "- [x]").trimEnd() + " ✅ 2026-11-24\n", parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText())
    }

    @Test fun reopeningARepeatedTaskLeavesANextOneThatWasChanged() {
        val parsed = TaskFile.parse("- [ ] a 🔁 every day 📅 2026-11-24\n")
        val done = parsed.setDone(parsed.tasks[0].ref, true, today)!!
        val changed = done.file.setTitle(done.file.tasks[0].ref, "a!")!!
        val reopened = changed.file.setDone(changed.file.tasks[1].ref, false, today)!!
        assertEquals("- [ ] a! 🔁 every day 📅 2026-11-25\n- [ ] a 🔁 every day 📅 2026-11-24\n", reopened.file.toText())
    }

    @Test fun aRepeatGoesBeforeThePluginDatesAndAfterTheReminder() {
        val parsed = TaskFile.parse("- [ ] a ⏰ 2026-11-25 09:00 ⏫ 📅 2026-11-25 ✅ 2026-11-24\n")
        val set = parsed.setRepeat(parsed.tasks[0].ref, "every week")!!
        assertEquals("- [ ] a ⏰ 2026-11-25 09:00 ⏫ 🔁 every week 📅 2026-11-25 ✅ 2026-11-24\n", set.file.toText())
        val changed = set.file.setRepeat(set.ref!!, "every day")!!
        assertEquals("- [ ] a ⏰ 2026-11-25 09:00 ⏫ 🔁 every day 📅 2026-11-25 ✅ 2026-11-24\n", changed.file.toText())
        assertEquals("- [ ] a ⏰ 2026-11-25 09:00 ⏫ 📅 2026-11-25 ✅ 2026-11-24\n", changed.file.setRepeat(changed.ref!!, null)!!.file.toText())
        assertEquals("- [ ] b 🔁 every year\n", TaskFile.parse("- [ ] b\n").let { it.setRepeat(it.tasks[0].ref, "every year")!!.file.toText() })
    }

    @Test fun aNewTitleKeepsTheRepeat() {
        val parsed = TaskFile.parse("- [ ] a 🔁 every day 📅 2026-11-25\n")
        assertEquals("- [ ] b 🔁 every day 📅 2026-11-25\n", parsed.setTitle(parsed.tasks[0].ref, "b")!!.file.toText())
    }

    @Test fun aNewTaskCanRepeat() {
        assertEquals("- [ ] a 🔁 every day 📅 2026-11-25\n", TaskFile.parse("").add("a", LocalDate.of(2026, 11, 25), repeat = "every day").file.toText())
    }

    @Test fun aTagAfterTheRuleStaysInTheTitleAndTheTaskStillRepeats() {
        val parsed = TaskFile.parse("- [ ] Water plants 🔁 every day #home\n")
        assertEquals("Water plants #home", parsed.tasks[0].title)
        assertEquals("every day", parsed.tasks[0].repeat)
        assertEquals("- [ ] Water plants 🔁 every day #home", parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText().lines()[0])
    }

    @Test fun aRepeatingTaskWithOnlyAReminderMovesTheReminder() {
        val parsed = TaskFile.parse("- [ ] Stretch ⏰ 2026-11-24 09:00 🔁 every day\n")
        assertEquals("- [ ] Stretch ⏰ 2026-11-25 09:00 🔁 every day", parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText().lines()[0])
    }

    @Test fun aRuleWithNoNextDateOnlyMarksTheTaskDone() {
        val parsed = TaskFile.parse("- [ ] Rent 🔁 every 12 months on the 31st 📅 2026-04-30\n")
        val text = parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText()
        assertEquals("- [x] Rent 🔁 every 12 months on the 31st 📅 2026-04-30 ✅ 2026-11-24\n", text)
    }

    @Test fun theNextOccurrenceLeavesTheDoneRunsOfARepeatingSubtaskBehind() {
        val parsed = TaskFile.parse("- [ ] Week 🔁 every week 📅 2026-11-24\n\t- [ ] Pills 🔁 every day 📅 2026-11-24\n\t- [x] Pills 🔁 every day 📅 2026-11-23 ✅ 2026-11-23\n\t\ttaken late\n\t- [x] Shop ✅ 2026-11-22\n")
        val lines = parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText().lines()
        assertEquals(listOf("- [ ] Week 🔁 every week 📅 2026-12-01", "\t- [ ] Pills 🔁 every day 📅 2026-12-01", "\t- [ ] Shop", "- [x] Week 🔁 every week 📅 2026-11-24 ✅ 2026-11-24"), lines.take(4))
    }

    @Test fun aCopyNamesItsTasksSoTheirPastRemindersStayQuiet() {
        val parsed = TaskFile.parse("- [ ] Pills ⏰ 2026-11-20 09:00 🔁 every day 📅 2026-11-20\n\t- [ ] Water ⏰ 2026-11-20 09:05\n")
        val change = parsed.setDone(parsed.tasks[0].ref, true, today)!!
        val copy = change.file.tasks[0]
        assertEquals(setOf(copy.ref, copy.subtasks[0].ref), change.silent)
        assertEquals(emptySet(), parsed.setTitle(parsed.tasks[0].ref, "Vitamins")!!.silent)
    }

    @Test fun newFieldsGoBeforeABlockIdAndTheTitleLeavesItOut() {
        val parsed = TaskFile.parse("- [ ] Pay rent ^rent\n")
        assertEquals("Pay rent", parsed.tasks[0].title)
        val due = parsed.setDue(parsed.tasks[0].ref, today)!!
        val repeat = due.file.setRepeat(due.ref!!, "every month")!!
        val reminder = repeat.file.setReminder(repeat.ref!!, today.atTime(10, 0))!!
        assertEquals("- [ ] Pay rent ⏰ 2026-11-24 10:00 🔁 every month 📅 2026-11-24 ^rent\n", reminder.file.toText())
        val titled = reminder.file.setTitle(reminder.ref!!, "Pay the rent")!!
        assertEquals("- [ ] Pay the rent ⏰ 2026-11-24 10:00 🔁 every month 📅 2026-11-24 ^rent\n", titled.file.toText())
    }

    @Test fun theNextOccurrenceDropsBlockIds() {
        val parsed = TaskFile.parse("- [ ] Review 🔁 every week 📅 2026-11-24 ^weekly\n\tnote ^n1\n\t- [ ] sub ^s1\n")
        val lines = parsed.setDone(parsed.tasks[0].ref, true, today)!!.file.toText().lines()
        assertEquals(listOf("- [ ] Review 🔁 every week 📅 2026-12-01", "\tnote", "\t- [ ] sub", "- [x] Review 🔁 every week 📅 2026-11-24 ✅ 2026-11-24 ^weekly"), lines.take(4))
    }

    @Test fun reopeningARepeatedTaskTakesBackItsUntouchedNextOne() {
        val text = "- [ ] a 🔁 every day 📅 2026-11-24\n\tnote\n\t- [x] sub ✅ 2026-11-24\n- [ ] b\n"
        val parsed = TaskFile.parse(text)
        val done = parsed.setDone(parsed.tasks[0].ref, true, today)!!
        val later = LocalDate.of(2026, 11, 26)
        val reopened = done.file.setDone(done.ref!!, false, later)!!
        assertEquals(text, reopened.file.toText())
        assertEquals("a", reopened.file.find(reopened.ref!!)!!.title)
    }

    @Test fun aRuleItCanFollowIsTold() {
        assertTrue(TaskFile.parse("- [ ] a 🔁 every week\n").tasks[0].repeats)
        assertTrue(!TaskFile.parse("- [ ] a 🔁 every month on the last Friday\n").tasks[0].repeats)
        assertTrue(!TaskFile.parse("- [ ] a\n").tasks[0].repeats)
    }

    @Test fun aNewTaskGoesBeforeTheFirstTask() {
        val changed = file.add("Вынести мусор", LocalDate.of(2026, 11, 26))
        assertEquals(sample.replace("- [ ] Купить молоко", "- [ ] Вынести мусор 📅 2026-11-26\n- [ ] Купить молоко"), changed.file.toText())
        assertEquals("Вынести мусор", changed.file.find(changed.ref!!)!!.title)
    }

    @Test fun aNewTaskInAFileWithoutTasksGoesToTheEnd() {
        assertEquals("# Notes\n- [ ] one\n", TaskFile.parse("# Notes\n").add("one", null).file.toText())
        assertEquals("# Notes\n- [ ] one", TaskFile.parse("# Notes").add("one", null).file.toText())
        assertEquals("- [ ] one\n", TaskFile.parse("").add("one", null).file.toText())
    }

    @Test fun aNewTaskKeepsTheFilesLineEndings() {
        val text = "# Notes\r\n\r\n- [ ] old\r\n"
        val added = TaskFile.parse(text).add("new", null, notes = "line 1\nline 2").file.toText()
        assertEquals("# Notes\r\n\r\n- [ ] new\r\n\tline 1\r\n\tline 2\r\n- [ ] old\r\n", added)
    }

    @Test fun aSubtaskGoesToTheEndOfItsTasksBlock() {
        val changed = file.addSubtask(file.tasks[0].ref, "Сыр", null)!!
        assertEquals(sample.replace("\t\tбез семечек\n", "\t\tбез семечек\n\t- [ ] Сыр\n"), changed.file.toText())
        assertEquals(listOf("Заодно хлеб", "Сыр"), changed.file.tasks[0].subtasks.map { it.title })
    }

    @Test fun newLinesTakeTheFilesSpaceIndent() {
        val text = "- [ ] a\n    - [ ] b\n"
        val changed = TaskFile.parse(text).addSubtask(TaskFile.parse(text).tasks[0].ref, "c", null, notes = "n")!!
        assertEquals("- [ ] a\n    - [ ] b\n    - [ ] c\n        n\n", changed.file.toText())
        assertEquals("n", changed.file.tasks[0].subtasks[1].notes)
    }

    @Test fun theTitleChangesAndTheDatesStay() {
        val changed = file.setTitle(file.tasks[1].ref, "  Позвонить папе ")!!
        assertEquals(sample.replace("Позвонить маме ✅", "Позвонить папе ✅"), changed.file.toText())
        val tagged = file.setTitle(file.tasks[2].ref, "Починить кран")!!
        assertEquals(sample.replace("Починить кран #дом ⏫", "Починить кран"), tagged.file.toText())
    }

    @Test fun theDueDateIsReplacedAddedBeforeTheDoneDateOrRemoved() {
        val moved = file.setDue(file.tasks[0].ref, LocalDate.of(2026, 12, 1))!!
        assertEquals(sample.replace("📅 2026-11-25", "📅 2026-12-01"), moved.file.toText())
        val added = file.setDue(file.tasks[1].ref, LocalDate.of(2026, 11, 20))!!
        assertEquals(sample.replace("Позвонить маме ✅", "Позвонить маме 📅 2026-11-20 ✅"), added.file.toText())
        val removed = file.setDue(file.tasks[0].ref, null)!!
        assertEquals(sample.replace("Купить молоко 📅 2026-11-25", "Купить молоко"), removed.file.toText())
    }

    @Test fun notesAreRewrittenRightUnderTheirTask() {
        val changed = file.setNotes(file.tasks[0].ref, "первая\n\nтретья\n\n")!!
        assertEquals(sample.replace("\t2,5%, не ультрапастеризованное\n", "\tпервая\n\t\n\tтретья\n"), changed.file.toText())
        assertEquals("первая\n\nтретья", changed.file.tasks[0].notes)
        assertEquals(listOf("Заодно хлеб"), changed.file.tasks[0].subtasks.map { it.title })
        val cleared = file.setNotes(file.tasks[0].ref, "")!!
        assertEquals(sample.replace("\t2,5%, не ультрапастеризованное\n", ""), cleared.file.toText())
    }

    @Test fun deletingATaskTakesItsNotesAndSubtasks() {
        val changed = file.delete(file.tasks[0].ref)!!
        assertEquals(sample.replace("- [ ] Купить молоко 📅 2026-11-25\n\t2,5%, не ультрапастеризованное\n\t- [ ] Заодно хлеб\n\t\tбез семечек\n", ""), changed.file.toText())
        val sub = file.delete(file.tasks[0].subtasks[0].ref)!!
        assertEquals(sample.replace("\t- [ ] Заодно хлеб\n\t\tбез семечек\n", ""), sub.file.toText())
    }

    @Test fun aTaskMovesWithItsBlock() {
        val text = "- [ ] a\n\tnote\n- [ ] b\n- [ ] c\n"
        val tasks = TaskFile.parse(text).tasks
        assertEquals("- [ ] b\n- [ ] a\n\tnote\n- [ ] c\n", TaskFile.parse(text).move(tasks[0].ref, tasks[2].ref)!!.file.toText())
        assertEquals("- [ ] b\n- [ ] c\n- [ ] a\n\tnote\n", TaskFile.parse(text).move(tasks[0].ref, null)!!.file.toText())
        val up = TaskFile.parse(text).move(tasks[2].ref, tasks[0].ref)!!
        assertEquals("- [ ] c\n- [ ] a\n\tnote\n- [ ] b\n", up.file.toText())
        assertEquals("c", up.file.find(up.ref!!)!!.title)
    }

    @Test fun deletingDoneTasksKeepsTheRest() {
        assertEquals(sample.replace("- [x] Позвонить маме ✅ 2026-11-24\n", ""), file.deleteDone().file.toText())
    }

    @Test fun aTaskIsFoundByTheTextOfItsLineAndItsOccurrence() {
        val text = "- [ ] same\n- [ ] other\n- [ ] same\n"
        val second = TaskFile.parse(text).tasks[2].ref
        assertEquals(TaskRef("- [ ] same", 1), second)
        val changed = TaskFile.parse(text).setDone(second, true, today)!!
        assertEquals("- [ ] same\n- [ ] other\n- [x] same ✅ 2026-11-24\n", changed.file.toText())
    }

    @Test fun aChangeToAGoneTaskDoesNothing() {
        val gone = TaskRef("- [ ] gone", 0)
        assertNull(file.setDone(gone, true, today))
        assertNull(file.delete(gone))
        assertNull(file.setNotes(gone, "x"))
        assertNull(file.move(gone, null))
        assertNull(file.addSubtask(gone, "x", null))
    }

    @Test fun aReminderIsReadInObsidianRemindersFormatAndKeptOutOfTheTitle() {
        val task = TaskFile.parse("- [ ] Позвонить ⏰ 2026-11-25 18:30 📅 2026-11-25\n").tasks.single()
        assertEquals("Позвонить", task.title)
        assertEquals(LocalDateTime.of(2026, 11, 25, 18, 30), task.reminder)
        assertEquals(LocalDate.of(2026, 11, 25), task.due)
        assertEquals(LocalDateTime.of(2026, 11, 25, 9, 0), TaskFile.parse("- [ ] a ⏰ 2026-11-25\n").tasks.single().reminder)
        assertEquals(LocalDateTime.of(2026, 11, 25, 9, 5), TaskFile.parse("- [ ] a ⏰️ 2026-11-25 9:05\n").tasks.single().reminder)
        assertNull(TaskFile.parse("- [ ] a ⏰ 2026-11-25 25:00\n").tasks.single().reminder)
    }

    @Test fun aReminderIsWrittenRightAfterTheDescriptionBeforeTheTasksFields() {
        val tap = TaskRef("- [ ] Починить кран #дом ⏫", 0)
        val at = LocalDateTime.of(2026, 11, 25, 9, 0)
        assertEquals("- [ ] Починить кран #дом ⏰ 2026-11-25 09:00 ⏫", file.setReminder(tap, at)!!.ref!!.line)
        val milk = TaskRef("- [ ] Купить молоко 📅 2026-11-25", 0)
        val reminded = file.setReminder(milk, at.withHour(10))!!
        assertEquals("- [ ] Купить молоко ⏰ 2026-11-25 10:00 📅 2026-11-25", reminded.ref!!.line)
        val moved = reminded.file.setReminder(reminded.ref!!, at.withHour(11))!!
        assertEquals("- [ ] Купить молоко ⏰ 2026-11-25 11:00 📅 2026-11-25", moved.ref!!.line)
        assertEquals(sample, moved.file.setReminder(moved.ref!!, null)!!.file.toText())
        assertEquals("- [ ] Позвонить ⏰ 2026-11-25 09:00", TaskFile.parse("- [ ] Позвонить").setReminder(TaskRef("- [ ] Позвонить", 0), at)!!.ref!!.line)
    }

    @Test fun aReminderOnTheDueDateMovesWithItAndGoesWithIt() {
        val ref = TaskRef("- [ ] a ⏰ 2026-11-25 10:00 📅 2026-11-25", 0)
        val parsed = TaskFile.parse(ref.line + "\n")
        assertEquals("- [ ] a ⏰ 2026-11-27 10:00 📅 2026-11-27", parsed.setDue(ref, LocalDate.of(2026, 11, 27))!!.ref!!.line)
        assertEquals("- [ ] a", parsed.setDue(ref, null)!!.ref!!.line)
        val earlier = TaskRef("- [ ] a ⏰ 2026-11-24 20:00 📅 2026-11-25", 0)
        assertEquals("- [ ] a ⏰ 2026-11-24 20:00 📅 2026-11-27", TaskFile.parse(earlier.line).setDue(earlier, LocalDate.of(2026, 11, 27))!!.ref!!.line)
    }

    @Test fun aNewTaskTakesItsReminderAndARenamedOneKeepsIt() {
        val added = TaskFile.parse("").add("Вынести мусор", LocalDate.of(2026, 11, 25), reminder = LocalDateTime.of(2026, 11, 25, 8, 15))
        assertEquals("- [ ] Вынести мусор ⏰ 2026-11-25 08:15 📅 2026-11-25\n", added.file.toText())
        assertEquals("- [ ] Вынести всё ⏰ 2026-11-25 08:15 📅 2026-11-25", added.file.setTitle(added.ref!!, "Вынести всё")!!.ref!!.line)
    }
}

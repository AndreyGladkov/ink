package io.github.andreygladkov.inknotes.browse

import android.app.Activity
import android.text.SpannableStringBuilder
import android.text.Spanned
import io.github.andreygladkov.ink.ui.IconSpan
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inknotes.note.NoteActivity
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Note
import java.time.ZonedDateTime
import io.github.andreygladkov.ink.R as InkR

object Entries {
    private const val NO_BREAK_SPACE = '\u00A0'

    fun folder(activity: Activity, listing: Listing, folder: String): List<EntryList.Entry> =
        listing.subfolders(folder).map { path ->
            EntryList.Entry("folder:$path", folderLabel(activity, Listing.nameOf(path))) { activity.startActivity(FolderActivity.intent(activity, path)) }
        } + listing.notesIn(folder).map { note -> EntryList.Entry("note:${note.path}", note.name) { open(activity, note) } }

    fun recent(activity: Activity, listing: Listing, now: ZonedDateTime = ZonedDateTime.now()): List<EntryList.Entry> =
        listing.recent().map { note ->
            val modified = note.modified.takeIf { it > 0 }?.let { ModifiedLabel.of(activity, it, now) }
            val detail = listOfNotNull(note.folder, modified).filter { it.isNotEmpty() }.joinToString(" · ")
            EntryList.Entry("note:${note.path}", twoLines(note.name, detail)) { open(activity, note) }
        }

    private fun folderLabel(activity: Activity, name: String): CharSequence {
        val label = SpannableStringBuilder(name).append(NO_BREAK_SPACE)
        val start = label.length
        label.append('›')
        label.setSpan(IconSpan(activity, InkR.drawable.ic_chevron_right), start, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return label
    }

    private fun open(activity: Activity, note: Note) = activity.startActivity(NoteActivity.intent(activity, note))
}

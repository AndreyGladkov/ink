package io.github.andreygladkov.inknotes.index

import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Note
import io.github.andreygladkov.inknotes.vault.VaultTree
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/** State is read and written on the main thread only; files are read on the worker. */
object NoteIndex {
    class Progress(val done: Int, val total: Int)

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<() -> Unit>()
    private var directory: File? = null
    private var tree: String? = null
    private var unreadable: Map<String, Long> = emptyMap()
    private var running: Any? = null
    private var queued: Pair<VaultTree, Listing>? = null

    var notes: Map<String, NoteFacts> = emptyMap()
        private set
    var progress: Progress? = null
        private set
    var isComplete = false
        private set
    val isUpdating: Boolean get() = running != null

    /** Grows each time a finished update changed what is known, so a screen can tell its backlinks are out of date. */
    var generation = 0
        private set
    private var backlinks: Map<String, List<String>> = emptyMap()

    fun attach(context: Context) {
        directory = File(context.filesDir, "index")
    }

    fun observe(listener: () -> Unit) {
        listeners += listener
    }

    fun forget(listener: () -> Unit) {
        listeners -= listener
    }

    fun update(tree: VaultTree, listing: Listing) {
        val key = tree.uri.toString()
        if (key != this.tree) {
            this.tree = key
            notes = emptyMap()
            unreadable = emptyMap()
            running = null
            queued = null
            backlinks = emptyMap()
            isComplete = false
            progress = null
            listeners.toList().forEach { it() }
        }
        if (isUpdating) {
            queued = tree to listing
            return
        }
        val run = Any()
        running = run
        val known = notes
        val skipped = unreadable
        val store = directory?.let { IndexStore(File(it, digest(key))) }
        worker.execute {
            val outcome = runCatching { refresh(tree, listing, key, known.ifEmpty { store?.load().orEmpty() }, skipped, store) }
            main.post {
                if (running !== run) return@post
                running = null
                outcome.getOrNull()?.let(::finish)
                queued?.let { (nextTree, nextListing) ->
                    queued = null
                    update(nextTree, nextListing)
                }
            }
        }
    }

    private class Outcome(val notes: Map<String, NoteFacts>, val unreadable: Map<String, Long>, val backlinks: Map<String, List<String>>, val isChanged: Boolean)

    /**
     * Progress starts from what was known before, so a note being read again stays searchable by its old text.
     * A note that could not be read is not tried again until it is modified, or every update would rewrite the index.
     */
    private fun refresh(tree: VaultTree, listing: Listing, key: String, cached: Map<String, NoteFacts>, skipped: Map<String, Long>, store: IndexStore?): Outcome {
        val unreadable = listing.notes.filter { skipped[it.path] == it.modified }.associateTo(HashMap()) { it.path to it.modified }
        val changed = listing.notes.filter { cached[it.path]?.modified != it.modified && it.path !in unreadable }
        val result = HashMap<String, NoteFacts>(listing.notes.size)
        listing.notes.forEach { note -> cached[note.path]?.let { result[note.path] = it } }
        if (changed.isNotEmpty()) {
            val initial = result.toMap()
            post(key) { report(initial, Progress(0, changed.size)) }
        }
        changed.forEachIndexed { index, note ->
            val facts = read(tree, note)
            if (facts != null) {
                result[note.path] = facts
            } else {
                result.remove(note.path)
                unreadable[note.path] = note.modified
            }
            if ((index + 1) % REPORT_EVERY == 0) {
                val snapshot = result.toMap()
                post(key) { report(snapshot, Progress(index + 1, changed.size)) }
            }
        }
        val isChanged = result != cached
        if (isChanged) runCatching { store?.save(result.values) }
        return Outcome(result, unreadable, linksTo(result.values, listing), isChanged)
    }

    private fun finish(outcome: Outcome) {
        if (outcome.isChanged || !isComplete) generation++
        isComplete = true
        unreadable = outcome.unreadable
        backlinks = outcome.backlinks
        report(outcome.notes, null)
    }

    fun backlinks(note: Note, listing: Listing): List<Note> {
        val byPath = listing.notes.associateBy { it.path }
        return backlinks[note.path].orEmpty().mapNotNull { byPath[it] }.sortedBy { it.name.lowercase() }
    }

    /** Each link is resolved from its own note's folder, as Obsidian does. */
    private fun linksTo(notes: Collection<NoteFacts>, listing: Listing): Map<String, List<String>> {
        val sources = HashMap<String, MutableSet<String>>()
        for (facts in notes) {
            val folder = Listing.parentOf(facts.path)
            for (link in facts.links) {
                val target = listing.note(link, folder)?.path ?: continue
                if (target != facts.path) sources.getOrPut(target) { LinkedHashSet() } += facts.path
            }
        }
        return sources.mapValues { it.value.toList() }
    }

    private fun post(key: String, action: () -> Unit) = main.post { if (tree == key) action() }

    private fun report(snapshot: Map<String, NoteFacts>, progress: Progress?) {
        notes = snapshot
        this.progress = progress
        listeners.toList().forEach { it() }
    }

    private fun read(tree: VaultTree, note: Note): NoteFacts? =
        tree.read(note.documentId)?.let { source -> runCatching { NoteFacts.of(note.path, note.modified, source) }.getOrNull() }

    private fun digest(key: String) = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    private const val REPORT_EVERY = 25
}

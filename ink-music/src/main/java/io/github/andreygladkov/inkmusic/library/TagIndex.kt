package io.github.andreygladkov.inkmusic.library

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.andreygladkov.ink.files.DocumentTree
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** The tags of one folder's tracks. State is read and written on the main thread only; files are read on the worker. */
@SuppressLint("StaticFieldLeak")
class TagIndex private constructor(private val directory: String) {
    class Progress(val done: Int, val total: Int)

    private val listeners = mutableListOf<() -> Unit>()
    private var tree: String? = null
    private var entries: Map<String, TagStore.Entry> = emptyMap()
    private var running: Any? = null
    private var queued: Pair<DocumentTree, Library>? = null

    var tags: Map<String, Tags> = emptyMap()
        private set
    var progress: Progress? = null
        private set
    var isComplete = false
        private set
    val isUpdating: Boolean get() = running != null

    fun observe(listener: () -> Unit) {
        listeners += listener
    }

    fun forget(listener: () -> Unit) {
        listeners -= listener
    }

    fun update(tree: DocumentTree, library: Library) {
        val context = context ?: return
        val key = tree.uri.toString()
        if (key != this.tree) {
            this.tree = key
            entries = emptyMap()
            running = null
            queued = null
            isComplete = false
            report(emptyMap(), null)
        }
        if (running != null) {
            queued = tree to library
            return
        }
        val run = Any()
        running = run
        val known = entries
        val store = TagStore(File(File(context.filesDir, directory), digest(key)))
        worker.execute {
            val result = runCatching { refresh(context, tree, library, key, known.ifEmpty { store.load() }, store) }
            main.post {
                if (running !== run) return@post
                running = null
                result.getOrNull()?.let {
                    isComplete = true
                    report(it, null)
                }
                queued?.let { (nextTree, nextLibrary) ->
                    queued = null
                    update(nextTree, nextLibrary)
                }
            }
        }
    }

    /**
     * A file is read again only when its date or size changed, so one that cannot be read is not retried each time.
     * Files are read a few at a time, since each read mostly waits on the documents provider. Progress is reported
     * every few seconds: each report rebuilds the albums on the main thread and redraws the e-ink panel.
     */
    private fun refresh(context: Context, tree: DocumentTree, library: Library, key: String, cached: Map<String, TagStore.Entry>, store: TagStore): Map<String, TagStore.Entry> {
        val result = HashMap<String, TagStore.Entry>(library.tracks.size)
        val changed = library.tracks.filter { track ->
            val entry = cached[track.path]
            val isSame = entry != null && entry.modified == track.modified && entry.size == track.size
            if (isSame) result[track.path] = entry
            !isSame
        }
        if (changed.isNotEmpty()) {
            val initial = result.toMap()
            post(key) { report(initial, Progress(0, changed.size)) }
        }
        val done = AtomicInteger()
        var reported = SystemClock.elapsedRealtime()
        val reads = changed.map { track ->
            readers.submit {
                val entry = TagStore.Entry(track.modified, track.size, Tags.read(context, tree.documentUri(track.documentId)))
                synchronized(result) { result[track.path] = entry }
                done.incrementAndGet()
            }
        }
        for (read in reads) {
            read.get()
            val now = SystemClock.elapsedRealtime()
            if (now - reported >= REPORT_EVERY_MS) {
                reported = now
                val snapshot = synchronized(result) { result.toMap() }
                val progress = Progress(done.get(), changed.size)
                post(key) { report(snapshot, progress) }
            }
        }
        if (result.keys != cached.keys || changed.isNotEmpty()) runCatching { store.save(result) }
        return result
    }

    private fun post(key: String, action: () -> Unit) = main.post { if (tree == key) action() }

    private fun report(snapshot: Map<String, TagStore.Entry>, progress: Progress?) {
        entries = snapshot
        tags = buildMap { snapshot.forEach { (path, entry) -> entry.tags?.let { put(path, it) } } }
        this.progress = progress
        listeners.toList().forEach { it() }
    }

    private fun digest(key: String) = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private const val REPORT_EVERY_MS = 5_000L
        private const val READERS = 4
        private val worker = Executors.newSingleThreadExecutor()
        private val readers = Executors.newFixedThreadPool(READERS)
        private val main = Handler(Looper.getMainLooper())
        private var context: Context? = null

        val music = TagIndex("tags")
        val books = TagIndex("book_tags")

        fun attach(context: Context) {
            this.context = context.applicationContext
        }
    }
}

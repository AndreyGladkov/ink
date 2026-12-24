package io.github.andreygladkov.inkmusic.library

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.VisibleForTesting
import io.github.andreygladkov.ink.files.DocumentTree
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/** The last walk of one folder, and its tags. Read and written on the main thread only. */
@SuppressLint("StaticFieldLeak")
class Libraries private constructor(private val directory: String, val tags: TagIndex) {
    private class Pending(val isForced: Boolean) {
        val callbacks = mutableListOf<(Library?) -> Unit>()
        val reindexAfter = mutableListOf<(Library?) -> Unit>()
    }

    private var last: Pair<Uri, Library>? = null
    private val pending = HashMap<Uri, Pending>()
    private val listeners = mutableListOf<(Uri, Library) -> Unit>()

    val isWalking: Boolean get() = pending.isNotEmpty()

    val isReindexing: Boolean get() = pending.values.any { it.isForced || it.reindexAfter.isNotEmpty() }

    /** Whether [checkForChanges] found the folder changed since it was last walked. */
    var isOutdated = false
        private set

    fun cached(tree: DocumentTree): Library? = last?.takeIf { it.first == tree.uri }?.second

    /** Told of every library handed over from now on, such as one a reindex found while a screen was open. */
    fun observe(listener: (Uri, Library) -> Unit) {
        listeners += listener
    }

    fun forget(listener: (Uri, Library) -> Unit) {
        listeners -= listener
    }

    /**
     * The library from memory, or else as saved last time; the folder is walked only when neither has it, since
     * walking a large one takes minutes. [checkForChanges] tells whether the folder has changed, [reindex] finds how.
     */
    fun refresh(tree: DocumentTree, onDone: (Library?) -> Unit) = load(tree, onDone, isForced = false)

    fun reindex(tree: DocumentTree, onDone: (Library?) -> Unit) = load(tree, onDone, isForced = true)

    /** Sets [isOutdated]; [onDone] is not called when another library has taken the place of the one checked. */
    fun checkForChanges(tree: DocumentTree, onDone: () -> Unit) {
        val library = cached(tree) ?: return
        checker.execute {
            val hasChanged = LibraryScan.hasChanged(tree, library)
            main.post {
                if (cached(tree) !== library) return@post
                isOutdated = hasChanged
                onDone()
            }
        }
    }

    private fun load(tree: DocumentTree, onDone: (Library?) -> Unit, isForced: Boolean) {
        pending[tree.uri]?.let { running ->
            if (isForced && !running.isForced) running.reindexAfter += onDone else running.callbacks += onDone
            return
        }
        val known = cached(tree)
        if (known != null && !isForced) {
            main.post { onDone(known) }
            return
        }
        if (last?.first != tree.uri) isOutdated = false
        val running = Pending(isForced).apply { callbacks += onDone }
        pending[tree.uri] = running
        val store = context?.let { LibraryStore(File(File(it.filesDir, directory), digest(tree.uri.toString()))) }
        walker.execute {
            val found = if (tree.isGranted) find(tree, known, isForced, store) else null
            main.post {
                pending.remove(tree.uri)
                when {
                    found == null -> {
                        isOutdated = false
                        running.callbacks.forEach { it(null) }
                    }
                    found === cached(tree) -> {
                        isOutdated = false
                        running.callbacks.forEach { it(found) }
                    }
                    else -> publish(tree, found, running.callbacks)
                }
                running.reindexAfter.forEachIndexed { index, callback ->
                    if (index == 0) load(tree, callback, isForced = true) else pending[tree.uri]?.callbacks?.add(callback)
                }
            }
        }
    }

    /**
     * A saved library is handed over only while its folder can still be listed: a persisted grant outlives a removed
     * memory card or a deleted folder, and their tracks would show without playing.
     */
    private fun find(tree: DocumentTree, known: Library?, isForced: Boolean, store: LibraryStore?): Library? {
        val previous = known ?: store?.load()
        if (previous != null && !isForced) return previous.takeIf { runCatching { tree.children(tree.rootId) }.isSuccess }
        val walked = runCatching { LibraryScan.scan(tree) }.getOrNull() ?: return null
        if (walked == previous) return previous
        runCatching { store?.save(walked) }
        return walked
    }

    /** As after a restart: what is in memory is gone, what was saved stays. */
    @VisibleForTesting
    fun dropMemory() {
        last = null
    }

    private fun publish(tree: DocumentTree, library: Library, callbacks: List<(Library?) -> Unit>) {
        last = tree.uri to library
        isOutdated = false
        tags.update(tree, library)
        callbacks.toList().forEach { it(library) }
        listeners.toList().forEach { it(tree.uri, library) }
    }

    private fun digest(key: String) = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private val walker = Executors.newSingleThreadExecutor()
        private val checker = Executors.newSingleThreadExecutor()
        private val main = Handler(Looper.getMainLooper())
        private var context: Context? = null

        val music = Libraries("library", TagIndex.music)
        val books = Libraries("book_library", TagIndex.books)

        fun attach(context: Context) {
            this.context = context.applicationContext
        }
    }
}

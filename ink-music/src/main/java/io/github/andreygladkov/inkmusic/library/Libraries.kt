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
    private var last: Pair<Uri, Library>? = null
    private val waiting = HashMap<Uri, MutableList<(Library?) -> Unit>>()

    val isWalking: Boolean get() = waiting.isNotEmpty()

    fun cached(tree: DocumentTree): Library? = last?.takeIf { it.first == tree.uri }?.second

    /**
     * The library from memory, or else as saved last time; the folder is walked only when neither has it, since
     * walking a large one takes minutes. Changes in the folder are found by [reindex].
     */
    fun refresh(tree: DocumentTree, onDone: (Library?) -> Unit) = load(tree, onDone, isForced = false)

    /** Walks the folder again; a walk that finds what is already shown hands over the same [Library]. */
    fun reindex(tree: DocumentTree, onDone: (Library?) -> Unit) = load(tree, onDone, isForced = true)

    private fun load(tree: DocumentTree, onDone: (Library?) -> Unit, isForced: Boolean) {
        waiting[tree.uri]?.let { callbacks ->
            callbacks += onDone
            return
        }
        val known = cached(tree)
        if (known != null && !isForced) {
            main.post { onDone(known) }
            return
        }
        val callbacks = mutableListOf(onDone)
        waiting[tree.uri] = callbacks
        val store = context?.let { LibraryStore(File(File(it.filesDir, directory), digest(tree.uri.toString()))) }
        walker.execute {
            val found = if (tree.isGranted) find(tree, known, isForced, store) else null
            main.post {
                waiting.remove(tree.uri)
                when {
                    found == null -> callbacks.forEach { it(null) }
                    found === cached(tree) -> callbacks.forEach { it(found) }
                    else -> publish(tree, found, callbacks)
                }
            }
        }
    }

    /** Null when the folder cannot be walked; what is already known when a walk finds the same. */
    private fun find(tree: DocumentTree, known: Library?, isForced: Boolean, store: LibraryStore?): Library? {
        val previous = known ?: store?.load()
        if (previous != null && !isForced) return previous
        val walked = runCatching { LibraryScan.scan(tree) }.getOrNull() ?: return null
        if (walked == previous) return previous
        runCatching { store?.save(walked) }
        return walked
    }

    /** As after a restart: what is in memory is gone, what was saved stays. */
    @VisibleForTesting
    fun forget() {
        last = null
    }

    private fun publish(tree: DocumentTree, library: Library, callbacks: List<(Library?) -> Unit>) {
        last = tree.uri to library
        tags.update(tree, library)
        callbacks.toList().forEach { it(library) }
    }

    private fun digest(key: String) = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private val walker = Executors.newSingleThreadExecutor()
        private val main = Handler(Looper.getMainLooper())
        private var context: Context? = null

        val music = Libraries("library", TagIndex.music)
        val books = Libraries("book_library", TagIndex.books)

        fun attach(context: Context) {
            this.context = context.applicationContext
        }
    }
}

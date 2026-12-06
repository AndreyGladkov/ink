package io.github.andreygladkov.inkmusic.library

import android.net.Uri
import android.os.Handler
import android.os.Looper
import io.github.andreygladkov.ink.files.DocumentTree
import java.util.concurrent.Executors

/** The last walk of one folder, and its tags. Read and written on the main thread only. */
class Libraries private constructor(val tags: TagIndex) {
    private var last: Pair<Uri, Library>? = null
    private val waiting = HashMap<Uri, MutableList<(Library?) -> Unit>>()

    fun cached(tree: DocumentTree): Library? = last?.takeIf { it.first == tree.uri }?.second

    fun refresh(tree: DocumentTree, onDone: (Library?) -> Unit) {
        waiting[tree.uri]?.let { callbacks ->
            callbacks += onDone
            return
        }
        waiting[tree.uri] = mutableListOf(onDone)
        walker.execute {
            val library = if (tree.isGranted) runCatching { LibraryScan.scan(tree) }.getOrNull() else null
            main.post {
                if (library != null) {
                    last = tree.uri to library
                    tags.update(tree, library)
                }
                waiting.remove(tree.uri).orEmpty().forEach { it(library) }
            }
        }
    }

    companion object {
        private val walker = Executors.newSingleThreadExecutor()
        private val main = Handler(Looper.getMainLooper())

        val music = Libraries(TagIndex.music)
        val books = Libraries(TagIndex.books)
    }
}

package io.github.andreygladkov.inknotes.vault

import android.net.Uri
import android.os.Handler
import android.os.Looper
import io.github.andreygladkov.inknotes.index.NoteIndex
import java.util.concurrent.Executors

/** Read and written on the main thread only. */
object Listings {
    private val walker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var last: Pair<Uri, Listing>? = null
    private val waiting = HashMap<Uri, MutableList<(Listing?) -> Unit>>()

    fun cached(tree: VaultTree): Listing? = last?.takeIf { it.first == tree.uri }?.second

    fun refresh(tree: VaultTree, onDone: (Listing?) -> Unit) {
        waiting[tree.uri]?.let { callbacks ->
            callbacks += onDone
            return
        }
        waiting[tree.uri] = mutableListOf(onDone)
        walker.execute {
            val listing = if (tree.isGranted) runCatching { tree.listing() }.getOrNull() else null
            main.post {
                if (listing != null) {
                    last = tree.uri to listing
                    NoteIndex.update(tree, listing)
                }
                waiting.remove(tree.uri).orEmpty().forEach { it(listing) }
            }
        }
    }
}

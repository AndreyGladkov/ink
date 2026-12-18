package io.github.andreygladkov.ink.ui

class Picking<K> {
    private val picked = LinkedHashSet<K>()

    var isActive = false
        private set

    val size: Int get() = picked.size

    fun start(key: K) {
        isActive = true
        picked += key
    }

    fun stop() {
        isActive = false
        picked.clear()
    }

    operator fun contains(key: K) = key in picked

    fun toggle(key: K) {
        if (!picked.remove(key)) picked += key
    }

    fun allPicked(shown: Collection<K>) = shown.isNotEmpty() && picked.containsAll(shown)

    fun pickAll(shown: Collection<K>) {
        picked += shown
    }

    fun clear() = picked.clear()

    fun keepOnly(shown: Collection<K>) {
        picked.retainAll(shown.toSet())
    }
}

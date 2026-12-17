package io.github.andreygladkov.inkphone.calllog

class CallLogSelection {
    private val picked = LinkedHashSet<Long>()

    var isActive = false
        private set

    val size: Int get() = picked.size

    fun start(group: CallLogGroup? = null) {
        isActive = true
        group?.let { picked += it.latest.id }
    }

    fun stop() {
        isActive = false
        picked.clear()
    }

    operator fun contains(group: CallLogGroup) = group.latest.id in picked

    fun toggle(group: CallLogGroup) {
        if (!picked.remove(group.latest.id)) picked += group.latest.id
    }

    fun allPicked(shown: List<CallLogGroup>) = shown.isNotEmpty() && shown.all { it in this }

    fun pickAll(shown: List<CallLogGroup>) {
        picked += shown.map { it.latest.id }
    }

    fun clear() = picked.clear()

    fun keepOnly(shown: List<CallLogGroup>) {
        picked.retainAll(shown.mapTo(HashSet()) { it.latest.id })
    }

    fun callIds(shown: List<CallLogGroup>): List<Long> = shown.filter { it in this }.flatMap { group -> group.entries.map { it.id } }
}

package io.github.andreygladkov.inkphone.call

class CallerNames(
    private val resolve: (String) -> String?,
    private val inBackground: (() -> Unit) -> Unit,
    private val onMain: (() -> Unit) -> Unit,
    private val found: () -> Unit,
) {
    private val names = HashMap<String, String?>()

    operator fun get(number: String): String? = names[number]

    fun lookUp(number: String) {
        if (number in names) return
        names[number] = null
        inBackground {
            val name = runCatching { resolve(number) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@inBackground
            onMain {
                if (number !in names) return@onMain
                names[number] = name
                found()
            }
        }
    }

    fun clear() = names.clear()
}

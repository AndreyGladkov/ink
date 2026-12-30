package io.github.andreygladkov.inkbrowser.prompts

object AcceptedFiles {
    private const val ANY = "*/*"

    /** A page lists types and extensions alike; one unknown to the phone opens the choice to every file, lest the wanted one be hidden. */
    fun types(accepted: List<String>, typeOfExtension: (String) -> String?): List<String> {
        val types = accepted.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.map { if (it.startsWith(".")) typeOfExtension(it.drop(1)) ?: ANY else it }
        return if (types.isEmpty() || ANY in types) listOf(ANY) else types.distinct()
    }

    /** A name from another app, made safe to be a file's own. */
    fun fileName(given: String?): String = given.orEmpty().substringAfterLast('/').filterNot { it.isISOControl() }.takeLast(MAX_NAME).trim().trimStart('.').ifEmpty { "file" }

    private const val MAX_NAME = 100
}

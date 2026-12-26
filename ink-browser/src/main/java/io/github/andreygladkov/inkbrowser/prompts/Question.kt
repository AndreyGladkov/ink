package io.github.andreygladkov.inkbrowser.prompts

import androidx.annotation.StringRes
import java.io.File

/** What a page wants to know from the person reading it, answered once or cancelled. */
sealed class Question(val onCancel: () -> Unit) {
    class Choice(
        val title: String,
        val options: List<Option>,
        val isMultiple: Boolean = false,
        val typed: ((String) -> Option?)? = null,
        onCancel: () -> Unit,
        val onChosen: (List<String>) -> Unit,
    ) : Question(onCancel) {
        val picked = options.filter { it.isChosen }.map { it.id }.toMutableSet()
        var isTouched = false
        var query = ""

        /** The page changed its list while it is open: what was picked is found in the new one by name, as the ids are only places in the list. */
        fun continuing(before: Choice): Choice {
            query = before.query
            if (!before.isTouched) return this
            val names = before.options.filter { it.id in before.picked }.map { it.label }.toSet()
            picked.clear()
            picked += options.filter { !it.isHeading && it.label in names }.map { it.id }
            isTouched = true
            return this
        }
    }

    class Message(
        val heading: String,
        val text: String,
        @StringRes val confirm: Int,
        @StringRes val cancel: Int?,
        val fields: List<Field> = emptyList(),
        val onSilence: (() -> Unit)? = null,
        onCancel: () -> Unit,
        val onConfirm: (List<String>) -> Unit,
    ) : Question(onCancel)

    class Moment(val request: MomentRequest, onCancel: () -> Unit, val onChosen: (String) -> Unit) : Question(onCancel)

    class Files(val types: List<String>, val isMultiple: Boolean, val camera: Camera, onCancel: () -> Unit, val onChosen: (List<File>) -> Unit) : Question(onCancel) {
        var isAskedElsewhere = false
    }

    enum class Camera { NONE, OFFERED, WANTED }

    class Field(@StringRes val hint: Int?, val value: String, val isSecret: Boolean = false)
}

/** A line of a list; a heading names the options after it and cannot be chosen itself. */
data class Option(val id: String, val label: String, val isChosen: Boolean = false, val isEnabled: Boolean = true, val isHeading: Boolean = false)

/** The lines whose label holds [query], each under its heading. */
fun List<Option>.matching(query: String): List<Option> {
    val wanted = query.trim()
    if (wanted.isEmpty()) return this
    val found = mutableListOf<Option>()
    var heading: Option? = null
    forEach { option ->
        if (option.isHeading) heading = option
        else if (option.label.contains(wanted, ignoreCase = true)) {
            heading?.let(found::add)
            heading = null
            found += option
        }
    }
    return found
}

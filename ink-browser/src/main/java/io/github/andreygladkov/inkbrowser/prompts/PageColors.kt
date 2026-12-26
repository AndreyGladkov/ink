package io.github.andreygladkov.inkbrowser.prompts

import android.content.Context
import io.github.andreygladkov.inkbrowser.R

/** Colors by name, as a palette would be all black and white here; any other is typed as its code. */
object PageColors {
    private val CODE = Regex("#?([0-9a-fA-F]{6})")

    private val NAMED = listOf(
        "#000000" to R.string.color_black, "#ffffff" to R.string.color_white, "#808080" to R.string.color_gray, "#ff0000" to R.string.color_red,
        "#ffa500" to R.string.color_orange, "#ffff00" to R.string.color_yellow, "#008000" to R.string.color_green, "#00bfff" to R.string.color_light_blue,
        "#0000ff" to R.string.color_blue, "#800080" to R.string.color_purple, "#ffc0cb" to R.string.color_pink, "#a52a2a" to R.string.color_brown,
    )

    /** The page's own [offered] colors, or the usual ones; [current] is always among them. */
    fun options(context: Context, current: String, offered: List<String>): List<Option> {
        val names = NAMED.toMap()
        val codes = offered.mapNotNull { typed(it)?.id }.ifEmpty { NAMED.map { it.first } }
        val chosen = typed(current)?.id
        return (listOfNotNull(chosen.takeIf { it !in codes }) + codes).distinct().map { code ->
            Option(code, names[code]?.let { "${context.getString(it)}, $code" } ?: code, isChosen = code == chosen)
        }
    }

    fun typed(text: String): Option? = CODE.matchEntire(text.trim())?.let { "#${it.groupValues[1].lowercase()}" }?.let { Option(it, it) }
}

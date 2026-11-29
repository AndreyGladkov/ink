package io.github.andreygladkov.inknotes.note.markdown

class Frontmatter(val yaml: String?, val body: String, val bodyLine: Int = 0) {
    val tags: List<String> by lazy { yaml?.let(::tagsOf).orEmpty() }

    companion object {
        private const val BYTE_ORDER_MARK = "\uFEFF"
        private val FENCE = Regex("^---[ \\t]*$")
        private val END = Regex("^(---|\\.\\.\\.)[ \\t]*$")
        private val TAG_KEY = Regex("^(tags?)[ \\t]*:(.*)$", RegexOption.IGNORE_CASE)
        private val ITEM = Regex("^[ \\t]*-[ \\t]*(.*)$")
        private val SEPARATOR = Regex("[,\\s]+")

        fun split(source: String): Frontmatter {
            val text = source.removePrefix(BYTE_ORDER_MARK)
            val lines = text.lines()
            if (lines.isEmpty() || !FENCE.matches(lines[0])) return Frontmatter(null, text)
            val end = (1 until lines.size).firstOrNull { END.matches(lines[it]) } ?: return Frontmatter(null, text)
            return Frontmatter(lines.subList(1, end).joinToString("\n"), lines.drop(end + 1).joinToString("\n"), end + 1)
        }

        private fun tagsOf(yaml: String): List<String> {
            val lines = yaml.lines()
            val keyLine = lines.indexOfFirst { TAG_KEY.matches(it) }
            if (keyLine < 0) return emptyList()
            val inline = TAG_KEY.find(lines[keyLine])!!.groupValues[2].trim()
            val values = if (inline.isNotEmpty()) {
                inline.removePrefix("[").removeSuffix("]").split(SEPARATOR)
            } else {
                lines.drop(keyLine + 1).takeWhile { ITEM.matches(it) }.map { ITEM.find(it)!!.groupValues[1] }
            }
            return values.map { it.trim().trim('"', '\'').removePrefix("#") }.filter { it.isNotEmpty() }
        }
    }
}

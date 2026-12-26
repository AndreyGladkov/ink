package io.github.andreygladkov.inknotes.note.render

import android.graphics.Bitmap

enum class Gap { NONE, ITEM, PARAGRAPH, SECTION }

class Container(val kind: Kind, val id: Int) {
    enum class Kind { QUOTE, LIST, FRAME }
}

sealed class Block(val containers: List<Container>, val gap: Gap) {
    val anchors = mutableListOf<String>()
}

data class Task(val line: Int, val source: String, val isDone: Boolean)

class TextBlock(
    containers: List<Container>,
    gap: Gap,
    val text: CharSequence,
    val marker: CharSequence? = null,
    val isHeading: Boolean = false,
    val isCode: Boolean = false,
    val task: Task? = null,
) : Block(containers, gap)

class ImageBlock(containers: List<Container>, gap: Gap, val bitmap: Bitmap, val documentId: String) : Block(containers, gap)

class TableBlock(containers: List<Container>, gap: Gap, val rows: List<List<CharSequence>>) : Block(containers, gap)

class RuleBlock(containers: List<Container>, gap: Gap) : Block(containers, gap)

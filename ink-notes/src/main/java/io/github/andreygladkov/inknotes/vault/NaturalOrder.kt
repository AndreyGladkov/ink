package io.github.andreygladkov.inknotes.vault

import java.text.Collator

class NaturalOrder : Comparator<String> {
    private val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }

    override fun compare(a: String, b: String): Int {
        val left = chunks(a)
        val right = chunks(b)
        for (index in 0 until minOf(left.size, right.size)) {
            val x = left[index]
            val y = right[index]
            val order = if (x.isNumber() && y.isNumber()) compareNumbers(x, y) else collator.compare(x, y)
            if (order != 0) return order
        }
        return left.size.compareTo(right.size).takeIf { it != 0 } ?: a.compareTo(b)
    }

    private fun compareNumbers(x: String, y: String): Int {
        val a = digits(x)
        val b = digits(y)
        if (a.size != b.size) return a.size.compareTo(b.size)
        return a.zip(b).firstOrNull { (p, q) -> p != q }?.let { (p, q) -> p.compareTo(q) } ?: 0
    }

    private fun digits(number: String) = number.map { Character.digit(it, 10) }.dropWhile { it == 0 }

    private fun String.isNumber() = Character.isDigit(first())

    private fun chunks(text: String) = CHUNK.findAll(text).map { it.value }.toList()

    private companion object {
        val CHUNK = Regex("\\p{Nd}+|\\P{Nd}+")
    }
}

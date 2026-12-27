package io.github.andreygladkov.inkchats.chat

import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.view.View
import io.github.andreygladkov.inkchats.Link
import io.github.andreygladkov.inkchats.MessageBody

fun MessageBody.spanned(onLink: (Link) -> Unit): CharSequence {
    if (links.isEmpty()) return text
    return SpannableString(text).apply {
        links.forEach { setSpan(CaughtLink(it, onLink), it.start, it.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }
}

private class CaughtLink(private val link: Link, private val onClick: (Link) -> Unit) : ClickableSpan() {
    override fun onClick(widget: View) = onClick(link)

    override fun updateDrawState(paint: TextPaint) = Unit
}

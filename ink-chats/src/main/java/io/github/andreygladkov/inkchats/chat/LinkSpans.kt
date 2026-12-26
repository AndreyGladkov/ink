package io.github.andreygladkov.inkchats.chat

import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.style.URLSpan
import android.view.View
import io.github.andreygladkov.inkchats.MessageBody

/** Links whose words hide where they lead go to [onDisguisedLink]; the others open by themselves. */
fun MessageBody.spanned(onDisguisedLink: (String) -> Unit): CharSequence {
    if (links.isEmpty()) return text
    return SpannableString(text).apply {
        links.forEach { setSpan(if (it.isDisguised) CaughtLink(it.url, onDisguisedLink) else URLSpan(it.url), it.start, it.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }
}

private class CaughtLink(private val url: String, private val onClick: (String) -> Unit) : ClickableSpan() {
    override fun onClick(widget: View) = onClick(url)

    override fun updateDrawState(paint: TextPaint) = Unit
}

package io.github.andreygladkov.inkbrowser

import android.content.Context
import android.content.Intent

object Sharing {
    /** Android hands over about a megabyte between apps and crashes the one that sends more, and a site may share any length. */
    private const val MAX_TEXT = 100_000
    private const val MAX_TITLE = 1_000

    fun send(context: Context, text: String, title: String?) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.take(MAX_TEXT))
        if (!title.isNullOrBlank()) send.putExtra(Intent.EXTRA_SUBJECT, title.take(MAX_TITLE))
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

package io.github.andreygladkov.inkmessages.sms

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import io.github.andreygladkov.inkmessages.data.Loader
import io.github.andreygladkov.inkmessages.notify.MessageNotifications

object ThreadState {
    @Volatile
    var visibleThreadId: Long? = null

    fun markRead(context: Context, threadId: Long) {
        val app = context.applicationContext
        MessageNotifications.cancel(app, threadId)
        Loader.executor.execute { updateRead(app, threadId) }
    }

    /** The messages stay unread, but the next notification of their thread does not repeat them. */
    fun updateSeen(context: Context, smsIds: List<Long>, mmsIds: List<Long>) {
        val seen = ContentValues().apply { put(Sms.SEEN, 1) }
        if (smsIds.isNotEmpty()) runCatching { context.contentResolver.update(Sms.CONTENT_URI, seen, "${Sms._ID} IN (${smsIds.joinToString(",")})", null) }
        if (mmsIds.isNotEmpty()) runCatching { context.contentResolver.update(Mms.CONTENT_URI, seen, "${Mms._ID} IN (${mmsIds.joinToString(",")})", null) }
    }

    fun updateRead(context: Context, threadId: Long) {
        val read = ContentValues().apply {
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
        }
        runCatching { context.contentResolver.update(Sms.CONTENT_URI, read, "${Sms.THREAD_ID} = $threadId AND ${Sms.READ} = 0", null) }
        runCatching { context.contentResolver.update(Mms.CONTENT_URI, read, "${Mms.THREAD_ID} = $threadId AND ${Mms.READ} = 0", null) }
    }
}

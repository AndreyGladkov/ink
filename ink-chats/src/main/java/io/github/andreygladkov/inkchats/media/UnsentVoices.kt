package io.github.andreygladkov.inkchats.media

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Voice messages recorded and not sent, oldest first in each chat. They are kept on the phone, as Android may end the app at any time. */
class UnsentVoices(private val context: Context) {
    private val waiting: MutableList<Pair<Long, Recording>> by lazy { read().filter { File(it.second.path).exists() }.toMutableList() }

    fun next(chatId: Long): Recording? = waiting.find { it.first == chatId }?.second

    fun add(chatId: Long, recording: Recording) {
        waiting += chatId to recording
        save()
    }

    fun take(chatId: Long): Recording? {
        val taken = waiting.find { it.first == chatId } ?: return null
        waiting -= taken
        save()
        return taken.second
    }

    fun clear() {
        waiting.clear()
        save()
    }

    private fun save() {
        val saved = JSONArray()
        waiting.forEach { (chatId, recording) ->
            saved.put(JSONObject().put(CHAT, chatId).put(PATH, recording.path).put(SECONDS, recording.seconds)
                .put(WAVEFORM, Base64.encodeToString(recording.waveform, Base64.NO_WRAP)))
        }
        context.inkPrefs().edit { putString(PREF_UNSENT, saved.toString()) }
    }

    private fun read(): List<Pair<Long, Recording>> {
        val saved = JSONArray(context.inkPrefs().getString(PREF_UNSENT, null) ?: return emptyList())
        return List(saved.length()) { index ->
            val each = saved.getJSONObject(index)
            each.getLong(CHAT) to Recording(each.getString(PATH), each.getInt(SECONDS), Base64.decode(each.getString(WAVEFORM), Base64.NO_WRAP))
        }
    }

    private companion object {
        const val PREF_UNSENT = "unsent_voices"
        const val CHAT = "chat"
        const val PATH = "path"
        const val SECONDS = "seconds"
        const val WAVEFORM = "waveform"
    }
}

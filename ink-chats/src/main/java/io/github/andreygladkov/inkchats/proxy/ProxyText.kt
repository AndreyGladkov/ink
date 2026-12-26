package io.github.andreygladkov.inkchats.proxy

import java.util.Base64

object ProxyText {
    private const val KEY_BYTES = 16
    private const val PADDED = 0xdd.toByte()
    private const val DISGUISED = 0xee.toByte()
    private val LINK = Regex("""(?:tg://|(?:https?://)?(?:t|telegram)\.me/)(?:proxy|socks|http)\?\S*port=\S+""", RegexOption.IGNORE_CASE)

    /** The proxy link in [text], which may come with the words of the message it was copied from. */
    fun link(text: String): String? = LINK.find(text)?.value

    fun secret(text: String): String = text.filterNot(Char::isWhitespace)

    /** A secret is a 16-byte key, alone or after dd, or after ee and before the name of the site it is disguised as. */
    fun isWholeSecret(secret: String): Boolean {
        val bytes = decode(secret) ?: return false
        return when (bytes.size) {
            KEY_BYTES -> true
            KEY_BYTES + 1 -> bytes[0] == PADDED
            else -> bytes.size > KEY_BYTES + 1 && bytes[0] == DISGUISED
        }
    }

    private fun decode(secret: String): ByteArray? {
        if (secret.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            return if (secret.length % 2 == 0) secret.chunked(2).map { it.toInt(16).toByte() }.toByteArray() else null
        }
        return runCatching { Base64.getUrlDecoder().decode(secret.replace('+', '-').replace('/', '_')) }.getOrNull()
    }
}

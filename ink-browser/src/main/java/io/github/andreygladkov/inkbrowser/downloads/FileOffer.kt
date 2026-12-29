package io.github.andreygladkov.inkbrowser.downloads

import android.webkit.MimeTypeMap
import io.github.andreygladkov.inkbrowser.prompts.AcceptedFiles
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.charset.IllegalCharsetNameException
import java.nio.charset.UnsupportedCharsetException

/** A file a site gives to save, as its answer describes it; [size] is null when it is not told, or told of the packed form. */
class FileOffer(val name: String, val type: String, val size: Long?) {
    companion object {
        private const val UNKNOWN = "application/octet-stream"
        private val ENCODED = Regex("""filename\*\s*=\s*([\w-]+)'[^']*'([^;]+)""", RegexOption.IGNORE_CASE)
        private val QUOTED = Regex("""filename\s*=\s*"((?:\\.|[^"\\])*)"""", RegexOption.IGNORE_CASE)
        private val PLAIN = Regex("""filename\s*=\s*([^";]+)""", RegexOption.IGNORE_CASE)

        fun of(url: String, headers: Map<String, String>): FileOffer {
            fun header(name: String) = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
            val told = header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val name = AcceptedFiles.fileName(header("Content-Disposition")?.let(::nameIn) ?: lastPartOf(url))
            val types = MimeTypeMap.getSingleton()
            val ofName = types.getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            val extension = types.getExtensionFromMimeType(told)
            val size = header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 && header("Content-Encoding") == null }
            return FileOffer(if (ofName == null && extension != null && '.' !in name) "$name.$extension" else name, ofName ?: told.ifEmpty { UNKNOWN }, size)
        }

        private fun nameIn(disposition: String): String? {
            ENCODED.find(disposition)?.let { found -> decoded(found.groupValues[2].trim(), found.groupValues[1])?.let { return it } }
            val quoted = QUOTED.find(disposition)?.groupValues?.get(1)?.replace(Regex("""\\(.)"""), "$1")
            return (quoted ?: PLAIN.find(disposition)?.groupValues?.get(1)?.trim())?.ifEmpty { null }
        }

        /** Cut by hand, as java.net.URI refuses the brackets and bars that browsers leave in an address. */
        private fun lastPartOf(url: String): String? =
            url.substringBefore('#').substringBefore('?').substringAfter("://", "").substringAfter('/', "").trimEnd('/').substringAfterLast('/')
                .ifEmpty { null }?.let { decoded(it, "UTF-8") }

        private fun decoded(text: String, charset: String): String? = try {
            val bytes = ByteArrayOutputStream()
            var at = 0
            while (at < text.length) {
                val code = if (text[at] == '%' && at + 2 < text.length) text.substring(at + 1, at + 3).toIntOrNull(16) else null
                if (code != null) bytes.write(code) else bytes.write(text[at].toString().toByteArray())
                at += if (code != null) 3 else 1
            }
            String(bytes.toByteArray(), Charset.forName(charset))
        } catch (_: IllegalCharsetNameException) {
            null
        } catch (_: UnsupportedCharsetException) {
            null
        }
    }
}

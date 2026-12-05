package io.github.andreygladkov.inkmusic.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri

data class Tags(
    val title: String? = null,
    val artist: String? = null,
    val albumArtist: String? = null,
    val album: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val durationMs: Long? = null,
) {
    companion object {
        fun read(context: Context, uri: Uri): Tags? = runCatching {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                fun text(key: Int) = retriever.extractMetadata(key)?.let(::clean)
                Tags(
                    title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
                    artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                    albumArtist = text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                    album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                    trackNumber = text(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.let(::leadingNumber),
                    discNumber = text(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.let(::leadingNumber),
                    durationMs = text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                )
            }
        }.getOrNull()

        /**
         * Sites that hand out mp3s often sign every tag, as in `Кино [muzmo.ru]`, or put their address in place of an
         * album, which would split one artist in two and make an album of the site.
         */
        internal fun clean(text: String): String? = text.replace(SITE, "").trim().takeIf { it.isNotEmpty() && !BARE_SITE.matches(it) }

        private val BARE_SITE = Regex("""(?i)(www\.)?[\w-]+(\.[\w-]+)*\.(ru|su|me|net|com|org|info|biz|fm|cc|io|ws|tv|ua|kz|by|club|pro)""")

        private val SITE = Regex("""(?i)^\s*[\[(]\s*(www\.)?[\w-]+(\.[\w-]+)*\.[a-z]{2,6}\s*[\])]|[\[(]\s*(www\.)?[\w-]+(\.[\w-]+)*\.[a-z]{2,6}\s*[\])]\s*$""")

        /** Track and disc numbers are often written as `3/12`. */
        internal fun leadingNumber(text: String): Int? = Regex("""^\s*(\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull()
    }
}

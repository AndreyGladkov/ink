package io.github.andreygladkov.inkchats.media

import org.drinkless.tdlib.TdApi

enum class FileState {
    ABSENT, LOADING, READY;

    companion object {
        fun of(file: TdApi.File) = when {
            file.local.isDownloadingCompleted -> READY
            file.local.isDownloadingActive -> LOADING
            else -> ABSENT
        }
    }
}

data class FileRef(val id: Int, val state: FileState, val path: String, val size: Long) {
    companion object {
        /** The copy of a file inside a message stays as it was when the message came, so [latest] is asked first. */
        fun of(file: TdApi.File, latest: (Int) -> TdApi.File?): FileRef = (latest(file.id) ?: file).let {
            val state = FileState.of(it)
            FileRef(it.id, state, if (state == FileState.READY) it.local.path else "", if (it.size > 0) it.size else it.expectedSize)
        }
    }
}

enum class DocumentKind { FILE, VIDEO, VIDEO_NOTE, ANIMATION, AUDIO, VOICE }

/** Drawn in the chat itself, at a size known before the file has come. */
interface Picture {
    val preview: FileRef
    val width: Int
    val height: Int
}

sealed interface Media {
    data class Photo(override val preview: FileRef, val fullId: Int, override val width: Int, override val height: Int, val isSecret: Boolean = false, val isHidden: Boolean = false, val fullRemoteId: String = "") : Media, Picture

    data class Sticker(override val preview: FileRef, override val width: Int, override val height: Int, val emoji: String) : Media, Picture

    data class Document(val file: FileRef, val kind: DocumentKind, val name: String, val mimeType: String, val seconds: Int) : Media

    companion object {
        private const val PREVIEW_SIDE_PX = 600

        fun of(content: TdApi.MessageContent, latest: (Int) -> TdApi.File?): Media? {
            fun document(file: TdApi.File, kind: DocumentKind, name: String = "", mimeType: String = "", seconds: Int = 0) =
                Document(FileRef.of(file, latest), kind, name, mimeType, seconds)
            return when (content) {
                is TdApi.MessagePhoto -> photo(content.photo, latest)?.copy(isSecret = content.isSecret, isHidden = content.isSecret || content.hasSpoiler)
                is TdApi.MessageDocument -> content.document.run { document(document, DocumentKind.FILE, fileName, mimeType) }
                is TdApi.MessageVideo -> content.video.run { document(video, DocumentKind.VIDEO, fileName, mimeType, duration) }
                is TdApi.MessageVideoNote -> content.videoNote.run { document(video, DocumentKind.VIDEO_NOTE, mimeType = "video/mp4", seconds = duration) }
                is TdApi.MessageAnimation -> content.animation.run { document(animation, DocumentKind.ANIMATION, fileName, mimeType, duration) }
                is TdApi.MessageAudio -> content.audio.run { document(audio, DocumentKind.AUDIO, listOf(performer, title).filter(String::isNotEmpty).joinToString(" — ").ifEmpty { fileName }, mimeType, duration) }
                is TdApi.MessageVoiceNote -> content.voiceNote.run { document(voice, DocumentKind.VOICE, mimeType = mimeType, seconds = duration) }
                is TdApi.MessageSticker -> sticker(content.sticker, latest)
                else -> null
            }
        }

        /** An animated sticker is shown by its still thumbnail; one without a thumbnail that can be drawn is only named. */
        private fun sticker(sticker: TdApi.Sticker, latest: (Int) -> TdApi.File?): Sticker? {
            val picture = if (sticker.format is TdApi.StickerFormatWebp) sticker.sticker else sticker.thumbnail?.takeIf { isPicture(it.format) }?.file
            return picture?.let { Sticker(FileRef.of(it, latest), sticker.width, sticker.height, sticker.emoji) }
        }

        private fun isPicture(format: TdApi.ThumbnailFormat) =
            format is TdApi.ThumbnailFormatWebp || format is TdApi.ThumbnailFormatPng || format is TdApi.ThumbnailFormatJpeg

        /** A still picture of what the message shows, for where nothing is played. */
        fun still(content: TdApi.MessageContent, latest: (Int) -> TdApi.File?): Photo? = when (content) {
            is TdApi.MessagePhoto -> photo(content.photo, latest)
            is TdApi.MessageVideo -> content.cover?.let { photo(it, latest) } ?: thumbnail(content.video.thumbnail, latest)
            is TdApi.MessageAnimation -> thumbnail(content.animation.thumbnail, latest)
            else -> null
        }

        private fun thumbnail(thumbnail: TdApi.Thumbnail?, latest: (Int) -> TdApi.File?): Photo? =
            thumbnail?.takeIf { it.format is TdApi.ThumbnailFormatJpeg }?.let { Photo(FileRef.of(it.file, latest), it.file.id, it.width, it.height, fullRemoteId = it.file.remote?.id.orEmpty()) }

        private fun photo(photo: TdApi.Photo, latest: (Int) -> TdApi.File?): Photo? {
            val sizes = photo.sizes.sortedBy { maxOf(it.width, it.height) }
            val full = sizes.lastOrNull() ?: return null
            val preview = sizes.firstOrNull { maxOf(it.width, it.height) >= PREVIEW_SIDE_PX } ?: full
            return Photo(FileRef.of(preview.photo, latest), full.photo.id, full.width, full.height, fullRemoteId = full.photo.remote?.id.orEmpty())
        }
    }
}

package io.github.andreygladkov.inkchats.media

/** What a message shows besides its words. */
interface BubbleMedia {
    var maxWidthPx: Int
    var isHighlighted: Boolean
}

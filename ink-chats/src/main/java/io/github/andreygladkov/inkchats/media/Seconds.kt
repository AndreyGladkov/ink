package io.github.andreygladkov.inkchats.media

private const val SECONDS_IN_MINUTE = 60

fun lengthLabel(seconds: Int): String = "%d:%02d".format(seconds / SECONDS_IN_MINUTE, seconds % SECONDS_IN_MINUTE)

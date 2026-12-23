package io.github.andreygladkov.inkclock.alarm

import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.ink.R as InkR

fun InkButton.showEnabled(isEnabled: Boolean) {
    icon = if (isEnabled) R.drawable.ic_alarm_on else R.drawable.ic_alarm_off
    stateDescription = context.getString(if (isEnabled) InkR.string.on else InkR.string.off)
}

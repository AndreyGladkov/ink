package io.github.andreygladkov.inknotes.settings

import io.github.andreygladkov.ink.ui.InkAboutActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.inknotes.R

class AboutActivity : InkAboutActivity() {
    override fun notes() = listOf(getString(R.string.about_license), getString(R.string.about_privacy))

    override fun InkPagedItems.addOwnComponents() {
        license(getString(R.string.about_commonmark), COMMONMARK)
    }

    private companion object {
        const val COMMONMARK = "BSD-2-Clause-commonmark.txt"
    }
}

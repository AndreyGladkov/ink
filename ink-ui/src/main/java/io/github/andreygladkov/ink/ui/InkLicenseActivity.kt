package io.github.andreygladkov.ink.ui

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.R

class InkLicenseActivity : InkPagedActivity() {
    override fun headerTitle(): String = getString(R.string.about)

    override fun InkPagedItems.build() = preformatted(licenseText())

    private fun licenseText() =
        runCatching { assets.open("licenses/${intent.getStringExtra(EXTRA_ASSET)}").bufferedReader().use { it.readText() } }.getOrDefault("")

    companion object {
        private const val EXTRA_ASSET = "asset"

        fun intent(context: Context, asset: String): Intent = Intent(context, InkLicenseActivity::class.java).putExtra(EXTRA_ASSET, asset)
    }
}

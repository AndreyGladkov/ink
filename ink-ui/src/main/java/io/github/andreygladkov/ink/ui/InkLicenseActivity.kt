package io.github.andreygladkov.ink.ui

import android.content.Context
import android.content.Intent
import android.view.View

class InkLicenseActivity : InkPagedActivity() {

    override fun InkPagedItems.build() = preformatted(licenseText())

    override fun startAction(): View = InkHeader.back(this, ::finish)

    private fun licenseText() =
        runCatching { assets.open("licenses/${intent.getStringExtra(EXTRA_ASSET)}").bufferedReader().use { it.readText() } }.getOrDefault("")

    companion object {
        private const val EXTRA_ASSET = "asset"

        fun intent(context: Context, asset: String): Intent = Intent(context, InkLicenseActivity::class.java).putExtra(EXTRA_ASSET, asset)
    }
}

package io.github.andreygladkov.inknotes.browse

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Listings
import io.github.andreygladkov.inknotes.vault.Vault

class FolderActivity : Activity() {
    private val folder by lazy { requireNotNull(intent.getStringExtra(EXTRA_FOLDER)) }
    private lateinit var entries: EntryList

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entries = EntryList(this, R.string.folder_empty)
        entries.list.addFooterView(InkHeader.back(this, ::finish), atStart = true)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@FolderActivity, Listing.nameOf(folder), null))
            addView(entries.view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    override fun onStart() {
        super.onStart()
        val tree = Vault(this).tree ?: return finish()
        Listings.cached(tree)?.let(::show)
        Listings.refresh(tree) { listing -> if (!isDestroyed) if (listing == null) finish() else show(listing) }
    }

    private fun show(listing: Listing) {
        if (!listing.hasFolder(folder)) return finish()
        entries.show(Entries.folder(this, listing, folder))
    }

    companion object {
        private const val EXTRA_FOLDER = "folder"

        fun intent(context: Context, folder: String): Intent = Intent(context, FolderActivity::class.java).putExtra(EXTRA_FOLDER, folder)
    }
}

package io.github.andreygladkov.inkmusic

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkmusic.browse.NowPlayingBar
import io.github.andreygladkov.inkmusic.browse.Shelf
import io.github.andreygladkov.inkmusic.browse.ShelfView
import io.github.andreygladkov.inkmusic.library.Libraries
import io.github.andreygladkov.inkmusic.library.Library
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.inkmusic.play.PlayerLink
import io.github.andreygladkov.inkmusic.settings.FolderPicker
import io.github.andreygladkov.inkmusic.settings.SettingsActivity
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val link = PlayerLink(this) { bar.show(it) }
    private lateinit var header: View
    private lateinit var shelf: ShelfView
    private lateinit var bar: NowPlayingBar
    private lateinit var message: LinearLayout
    private lateinit var messageText: InkTextView
    private lateinit var chooseFolder: InkButton
    private var appearance: List<Any>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shelf = ShelfView(this, link, R.string.folder_empty)
        bar = NowPlayingBar(this, link)
        header = InkHeader.of(this, InkHeader.title(this, getString(R.string.app_name)), null, InkHeader.settings(this) { startActivity(SettingsActivity.intent(this)) })
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(FrameLayout(this@MainActivity).apply {
                addView(shelf.view)
                addView(message(), FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar.view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        appearance = currentAppearance()
    }

    override fun onStart() {
        super.onStart()
        link.start()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (currentAppearance() != appearance) recreate()
    }

    override fun onStop() {
        link.stop()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (FolderPicker.choseFolder(this, requestCode, resultCode, data)) refresh()
    }

    private fun refresh() {
        val tree = MusicFolder(this).tree ?: return showMessage(R.string.folder_needed, canChoose = true)
        val cached = Libraries.cached(tree)
        if (cached != null) show(tree, cached) else showMessage(R.string.reading_library, canChoose = false)
        Libraries.refresh(tree) { found ->
            if (isDestroyed || MusicFolder(this).tree?.uri != tree.uri) return@refresh
            if (found == null) showMessage(R.string.folder_unavailable, canChoose = true) else show(tree, found)
        }
    }

    private fun show(tree: DocumentTree, library: Library) {
        val content = Shelf.folder(this, link, tree, library, "")
        message.visibility = View.GONE
        shelf.view.visibility = View.VISIBLE
        shelf.show(content, tree)
        InkHeader.setTitle(header, content.title.ifEmpty { getString(R.string.app_name) })
    }

    private fun showMessage(@StringRes text: Int, canChoose: Boolean) {
        messageText.setText(text)
        chooseFolder.visibility = if (canChoose) View.VISIBLE else View.GONE
        message.visibility = View.VISIBLE
        shelf.view.visibility = View.INVISIBLE
        InkHeader.setTitle(header, getString(R.string.app_name))
    }

    private fun message() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (PADDING_DP * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding, padding, padding)
        messageText = InkTextView(this@MainActivity).apply { gravity = Gravity.CENTER }
        addView(messageText)
        chooseFolder = InkButton(this@MainActivity).apply {
            setText(R.string.choose_folder)
            setOnClickListener { if (!FolderPicker.open(this@MainActivity)) messageText.setText(R.string.no_picker) }
        }
        addView(chooseFolder, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = padding })
        visibility = View.GONE
        message = this
    }

    private fun currentAppearance(): List<Any> = listOf(InkStyle.of(this), inkPrefs().getBoolean(InkPagedList.PREF_SCROLL, false))

    private companion object {
        const val PADDING_DP = 16f
    }
}

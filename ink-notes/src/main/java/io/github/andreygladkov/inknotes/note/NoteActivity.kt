package io.github.andreygladkov.inknotes.note

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.window.OnBackInvokedDispatcher
import androidx.core.net.toUri
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.note.markdown.NoteParser
import io.github.andreygladkov.inknotes.note.render.Block
import io.github.andreygladkov.inknotes.note.render.BlockBuilder
import io.github.andreygladkov.inknotes.note.render.Hit
import io.github.andreygladkov.inknotes.note.render.LinkTarget
import io.github.andreygladkov.inknotes.note.render.NoteLayout
import io.github.andreygladkov.inknotes.note.render.NotePageView
import io.github.andreygladkov.inknotes.note.render.ReadingPlace
import io.github.andreygladkov.inknotes.note.render.ReadingStyle
import io.github.andreygladkov.inknotes.note.render.Typography
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Listings
import io.github.andreygladkov.inknotes.vault.Note
import io.github.andreygladkov.inknotes.vault.Vault
import io.github.andreygladkov.inknotes.vault.VaultTree
import java.util.concurrent.Executors
import io.github.andreygladkov.ink.R as InkR

class NoteActivity : Activity() {
    private val path by lazy { requireNotNull(intent.getStringExtra(EXTRA_PATH)) }
    private val documentId by lazy { requireNotNull(intent.getStringExtra(EXTRA_DOCUMENT)) }
    private lateinit var typography: Typography
    private lateinit var pageView: NotePageView
    private lateinit var pageLabel: InkTextView
    private lateinit var previous: InkButton
    private lateinit var next: InkButton
    private lateinit var message: InkTextView
    private var appearance: Any? = null
    private var blocks: List<Block>? = null
    private var layout: NoteLayout? = null
    private var page = 0
    private var place = ReadingPlace.START

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        typography = Typography.of(this)
        appearance = currentAppearance()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { close() }
        }
        place = ReadingPlace.parse(savedInstanceState?.getString(STATE_PLACE)) ?: ReadingMemory.place(this, path)
        pageView = NotePageView(this).apply {
            onSized = { width, height -> relayout(width, height) }
            onFlip = ::flip
            onHit = ::open
        }
        message = InkTextView(this).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        pageLabel = InkTextView(this).apply {
            gravity = Gravity.CENTER
            textScale = InkStyle.SECONDARY_SCALE
        }
        previous = pageButton(InkR.drawable.ic_page_up, InkR.string.page_prev) { flip(-1) }
        next = pageButton(InkR.drawable.ic_page_down, InkR.string.page_next) { flip(1) }
        val title = InkHeader.title(this, Note(path, documentId, 0).name).apply { ellipsize = TextUtils.TruncateAt.MIDDLE }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@NoteActivity, title, InkHeader.back(this@NoteActivity, ::close)))
            addView(FrameLayout(this@NoteActivity).apply {
                addView(pageView)
                addView(message, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(LinearLayout(this@NoteActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(previous)
                addView(pageLabel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(next)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        load()
    }

    override fun onResume() {
        super.onResume()
        if (currentAppearance() != appearance) return recreate()
        if (layout != null) ReadingMemory.setLastNote(this, path, documentId)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PLACE, place.toString())
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = close()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> flip(1)
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_PAGE_UP -> flip(-1)
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    private fun close() {
        ReadingMemory.clearLastNote(this)
        finish()
    }

    private fun load() {
        val tree = Vault(this).tree ?: return showMessage(R.string.note_unreadable)
        val cached = Listings.cached(tree)
        if (cached != null) build(tree, cached) else Listings.refresh(tree) { listing -> if (!isDestroyed) build(tree, listing) }
    }

    private fun build(tree: VaultTree, listing: Listing?) {
        val context = applicationContext
        val typography = typography
        val folder = Listing.parentOf(path)
        val metrics = resources.displayMetrics
        worker.execute {
            val built = try {
                tree.read(documentId)?.let { text ->
                    BlockBuilder(context, typography, VaultImages(tree, listing, folder, metrics.widthPixels, metrics.heightPixels)).build(NoteParser.parse(text))
                }
            } catch (_: OutOfMemoryError) {
                null
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                when {
                    built == null -> showMessage(R.string.note_unreadable)
                    built.isEmpty() -> showMessage(R.string.note_empty)
                    else -> {
                        blocks = built
                        if (pageView.contentWidth > 0 && pageView.contentHeight > 0) relayout(pageView.contentWidth, pageView.contentHeight)
                    }
                }
            }
        }
    }

    private fun relayout(width: Int, height: Int) {
        val blocks = blocks ?: return
        val typography = typography
        worker.execute {
            val laidOut = NoteLayout(blocks, typography, width, height)
            runOnUiThread {
                if (isDestroyed || this.blocks !== blocks) return@runOnUiThread
                layout = laidOut
                showPage(laidOut.pageOf(place))
                ReadingMemory.setLastNote(this, path, documentId)
            }
        }
    }

    private fun flip(delta: Int) {
        val layout = layout ?: return
        val target = (page + delta).coerceIn(0, layout.pages.lastIndex)
        if (target == page) return
        showPage(target)
        place = layout.pages[target].place
        ReadingMemory.savePlace(this, path, place)
        A9Panel.onPageFlipped(this)
    }

    private fun showPage(index: Int) {
        val layout = layout ?: return
        page = index
        pageView.show(layout, index)
        pageLabel.text = getString(InkR.string.page_of, index + 1, layout.pages.size)
        previous.visibility = if (index > 0) View.VISIBLE else View.INVISIBLE
        next.visibility = if (index < layout.pages.lastIndex) View.VISIBLE else View.INVISIBLE
    }

    private fun open(hit: Hit) {
        when (hit) {
            is Hit.Image -> startActivity(ImageActivity.intent(this, hit.documentId, Note(path, documentId, 0).name))
            is Hit.Link -> when (val target = hit.target) {
                is LinkTarget.Web -> try {
                    startActivity(Intent(Intent.ACTION_VIEW, target.url.toUri()))
                } catch (_: ActivityNotFoundException) {
                }
                is LinkTarget.Note -> Unit
            }
        }
    }

    private fun showMessage(text: Int) {
        message.setText(text)
        message.visibility = View.VISIBLE
        pageView.visibility = View.INVISIBLE
        pageLabel.text = ""
        previous.visibility = View.INVISIBLE
        next.visibility = View.INVISIBLE
    }

    private fun pageButton(icon: Int, description: Int, onClick: () -> Unit) = InkButton(this).apply {
        this.icon = icon
        contentDescription = getString(description)
        isBordered = false
        visibility = View.INVISIBLE
        setOnClickListener { onClick() }
    }

    private fun currentAppearance(): Any = InkStyle.of(this) to ReadingStyle.of(this)

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_DOCUMENT = "document"
        private const val STATE_PLACE = "place"
        private val worker = Executors.newSingleThreadExecutor()

        fun intent(context: Context, note: Note): Intent = intent(context, note.path, note.documentId)

        fun intent(context: Context, path: String, documentId: String): Intent =
            Intent(context, NoteActivity::class.java).putExtra(EXTRA_PATH, path).putExtra(EXTRA_DOCUMENT, documentId)
    }
}

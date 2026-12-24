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
import android.widget.Space
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import androidx.core.net.toUri
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.index.NoteIndex
import io.github.andreygladkov.inknotes.note.markdown.NoteParser
import io.github.andreygladkov.inknotes.note.render.Block
import io.github.andreygladkov.inknotes.note.render.BlockBuilder
import io.github.andreygladkov.inknotes.note.render.Hit
import io.github.andreygladkov.inknotes.note.render.LinkTarget
import io.github.andreygladkov.inknotes.note.render.NoteLayout
import io.github.andreygladkov.inknotes.note.render.NoteLinks
import io.github.andreygladkov.inknotes.note.render.NotePageView
import io.github.andreygladkov.inknotes.note.render.ReadingPlace
import io.github.andreygladkov.inknotes.note.render.ReadingStyle
import io.github.andreygladkov.inknotes.note.render.Task
import io.github.andreygladkov.inknotes.note.render.Typography
import io.github.andreygladkov.inknotes.search.SearchActivity
import io.github.andreygladkov.inknotes.vault.Attachment
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Listings
import io.github.andreygladkov.inknotes.vault.Note
import io.github.andreygladkov.inknotes.vault.Vault
import io.github.andreygladkov.inknotes.vault.VaultTree
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import io.github.andreygladkov.ink.R as InkR

class NoteActivity : Activity() {
    private val path by lazy { requireNotNull(intent.getStringExtra(EXTRA_PATH)) }
    private val documentId by lazy { requireNotNull(intent.getStringExtra(EXTRA_DOCUMENT)) }
    private val note by lazy { Note(path, documentId, 0) }
    private var section: String? = null
    private var listing: Listing? = null
    private var shownGeneration = NO_BACKLINKS
    private val onIndexChanged: () -> Unit = { if (listing != null && blocks != null && hasStaleBacklinks()) load() }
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
        if (savedInstanceState == null) section = intent.getStringExtra(EXTRA_SECTION)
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
        val title = InkHeader.title(this, note.name).apply { ellipsize = TextUtils.TruncateAt.MIDDLE }
        val search = iconButton(this, R.drawable.ic_search, getString(R.string.search)).apply {
            setOnClickListener { startActivity(SearchActivity.intent(this@NoteActivity)) }
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@NoteActivity, title, null))
            addView(FrameLayout(this@NoteActivity).apply {
                addView(pageView)
                addView(message, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(LinearLayout(this@NoteActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Space(this@NoteActivity), LinearLayout.LayoutParams((InkButton.MIN_HEIGHT_DP * resources.displayMetrics.density).roundToInt(), 0))
                addView(previous)
                addView(pageLabel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(next)
                addView(search)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        NoteIndex.observe(onIndexChanged)
        message.postDelayed({ if (layout == null && !message.isVisible) showMessage(R.string.note_loading) }, LOADING_SHOWN_AFTER_MS)
        load()
    }

    override fun onDestroy() {
        super.onDestroy()
        NoteIndex.forget(onIndexChanged)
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
        this.listing = listing
        val context = applicationContext
        val typography = typography
        val folder = note.folder
        val metrics = resources.displayMetrics
        val backlinks = if (listing != null && NoteIndex.isComplete) NoteIndex.backlinks(note, listing) else null
        shownGeneration = if (backlinks != null) NoteIndex.generation else NO_BACKLINKS
        val links = NoteLinks { target -> listing == null || target.startsWith("#") || listing.linked(target.substringBefore('#'), folder) != null }
        worker.execute {
            val built = try {
                tree.read(documentId)?.let { text ->
                    val images = VaultImages(tree, listing, folder, metrics.widthPixels, metrics.heightPixels)
                    BlockBuilder(context, typography, images, links).build(NoteParser.parse(text), backlinks.orEmpty())
                }
            } catch (_: OutOfMemoryError) {
                null
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                when {
                    built == null -> showNothing(R.string.note_unreadable)
                    built.isEmpty() -> showNothing(R.string.note_empty)
                    else -> {
                        blocks = built
                        if (pageView.contentWidth > 0 && pageView.contentHeight > 0) relayout(pageView.contentWidth, pageView.contentHeight)
                        if (listing != null && hasStaleBacklinks()) load()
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
                section?.let(laidOut::placeOfSection)?.let(::remember)
                section = null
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
        remember(layout.pages[target].place)
        A9Panel.onPageFlipped(this)
    }

    private fun remember(place: ReadingPlace) {
        this.place = place
        ReadingMemory.savePlace(this, path, place)
    }

    private fun showPage(index: Int) {
        val layout = layout ?: return
        page = index
        message.visibility = View.GONE
        pageView.visibility = View.VISIBLE
        pageView.show(layout, index)
        pageLabel.text = getString(InkR.string.page_of, index + 1, layout.pages.size)
        previous.visibility = if (index > 0) View.VISIBLE else View.INVISIBLE
        next.visibility = if (index < layout.pages.lastIndex) View.VISIBLE else View.INVISIBLE
    }

    private fun open(hit: Hit) {
        when (hit) {
            is Hit.Image -> startActivity(ImageActivity.intent(this, hit.documentId, note.name))
            is Hit.Tag -> startActivity(SearchActivity.intent(this, "#" + hit.name))
            is Hit.Check -> toggle(hit.task)
            is Hit.Link -> when (val target = hit.target) {
                is LinkTarget.Web -> try {
                    startActivity(Intent(Intent.ACTION_VIEW, target.url.toUri()))
                } catch (_: ActivityNotFoundException) {
                }
                is LinkTarget.Note -> follow(target.target)
            }
        }
    }

    private fun follow(target: String) {
        val name = target.substringBefore('#')
        val section = target.substringAfter('#', "").takeIf { it.isNotEmpty() }
        if (name.isEmpty()) return jumpTo(section)
        val listing = listing ?: return say(getString(R.string.vault_unavailable))
        when (val linked = listing.linked(name, note.folder)) {
            null -> say(getString(R.string.note_missing, name))
            is Note -> if (linked.path == path) jumpTo(section) else startActivity(intent(this, linked, section))
            is Attachment -> open(linked)
        }
    }

    private fun jumpTo(section: String?) {
        val layout = layout ?: return
        remember(section?.let(layout::placeOfSection) ?: return)
        showPage(layout.pageOf(place))
    }

    private fun open(attachment: Attachment) {
        if (Attachment.isImage(attachment.name)) return startActivity(ImageActivity.intent(this, attachment.documentId, attachment.name))
        val tree = Vault(this).tree ?: return say(getString(R.string.vault_unavailable))
        val uri = tree.documentUri(attachment.documentId)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, contentResolver.getType(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(view)
        } catch (_: ActivityNotFoundException) {
            say(getString(R.string.attachment_no_app, attachment.name))
        }
    }

    private fun toggle(task: Task) {
        val tree = Vault(this).tree ?: return
        worker.execute {
            val result = runCatching {
                val bytes = tree.readBytes(documentId) ?: return@runCatching R.string.note_save_failed
                val text = bytes.toString(Charsets.UTF_8)
                if (!text.toByteArray(Charsets.UTF_8).contentEquals(bytes)) return@runCatching R.string.note_not_utf8
                val toggled = TaskToggle.toggle(text, task) ?: return@runCatching R.string.note_changed
                tree.replace(documentId, bytes, toggled)
                null
            }.getOrElse { R.string.note_save_failed }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result?.let { say(getString(it)) }
                Listings.refresh(tree) { }
                load()
            }
        }
    }

    private fun hasStaleBacklinks() = NoteIndex.isComplete && NoteIndex.generation != shownGeneration

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    /** The pages laid out before go too, so a page key does not bring them back in place of the message. */
    private fun showNothing(text: Int) {
        blocks = null
        layout = null
        showMessage(text)
    }

    private fun showMessage(text: Int) {
        message.setText(text)
        message.visibility = View.VISIBLE
        pageView.visibility = View.INVISIBLE
        pageLabel.text = ""
        previous.visibility = View.INVISIBLE
        next.visibility = View.INVISIBLE
    }

    private fun pageButton(icon: Int, description: Int, onClick: () -> Unit) = iconButton(this, icon, getString(description)).apply {
        iconSizeDp = InkPagedList.PAGE_ICON_DP
        minWidth = minHeight
        visibility = View.INVISIBLE
        setOnClickListener { onClick() }
    }

    private fun currentAppearance(): Any = InkStyle.of(this) to ReadingStyle.of(this)

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_DOCUMENT = "document"
        private const val EXTRA_SECTION = "section"
        private const val STATE_PLACE = "place"
        private const val NO_BACKLINKS = -1
        private const val LOADING_SHOWN_AFTER_MS = 700L
        private val worker = Executors.newSingleThreadExecutor()

        fun intent(context: Context, note: Note, section: String? = null): Intent = intent(context, note.path, note.documentId).putExtra(EXTRA_SECTION, section)

        fun intent(context: Context, path: String, documentId: String): Intent =
            Intent(context, NoteActivity::class.java).putExtra(EXTRA_PATH, path).putExtra(EXTRA_DOCUMENT, documentId)
    }
}

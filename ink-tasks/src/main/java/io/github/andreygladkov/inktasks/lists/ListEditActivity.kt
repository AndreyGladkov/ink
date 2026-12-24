package io.github.andreygladkov.inktasks.lists

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.widget.doAfterTextChanged
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.AutosaveActivity
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkScrollPager
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inktasks.R
import io.github.andreygladkov.inktasks.store.ListName
import io.github.andreygladkov.inktasks.store.TaskLists
import kotlin.math.roundToInt

class ListEditActivity : AutosaveActivity() {
    private val lists get() = TaskLists.of(this)
    private var original: String? = null
    /** The name as the field shows it: a file made elsewhere can have characters in its name that the field does not take. */
    private var opened = ""
    private lateinit var nameField: InkEditText
    private lateinit var error: InkTextView
    private val cancelButton by lazy { InkHeader.cancel(this, ::finish) }
    private val deleteAction by lazy {
        InkActionMenu(this).apply {
            actions = listOf(InkAction(R.drawable.ic_delete, getString(R.string.delete_list), getString(R.string.delete_list_confirm)) {
                original?.let(lists::delete)
                finish()
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        original = intent.getStringExtra(EXTRA_NAME)
        val title = original?.let { getString(R.string.list) } ?: getString(R.string.new_list)
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body())
        }
        showPageActions()
        val pager = InkScrollPager(this, scroll).apply {
            addStart(InkHeader.save(this@ListEditActivity, ::leave))
            addEnd(deleteAction)
            addEnd(cancelButton)
        }
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(InkHeader.of(this@ListEditActivity, title, null))
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, underKeyboard = pager)
        if (original == null) nameField.requestFocus()
    }

    private fun body() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = dp(PADDING_DP)
        setPadding(padding, padding, padding, padding)
        nameField = InkEditText(this@ListEditActivity).apply {
            isBordered = true
            hint = getString(R.string.list_name_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            filters = arrayOf(InputFilter { source, start, end, _, _, _ ->
                val typed = source.subSequence(start, end)
                ListName.strip(typed).takeIf { it.length != typed.length }
            })
            setText(original.orEmpty())
            opened = text.toString()
            setSelection(text.length)
            doAfterTextChanged { showPageActions() }
            setOnEditorActionListener { _, _, event ->
                if (event == null || event.action == KeyEvent.ACTION_UP) leave()
                true
            }
        }
        addView(nameField, wide())
        error = InkTextView(this@ListEditActivity).apply {
            setText(R.string.list_exists)
            textScale = InkStyle.SECONDARY_SCALE
            setPadding(0, dp(GAP_DP), 0, 0)
            visibility = View.INVISIBLE
        }
        addView(error, wide())
        val name = original ?: return@apply
        addView(InkChoiceRow(this@ListEditActivity, getString(R.string.sort),
            listOf(TaskLists.Sort.MANUAL to getString(R.string.sort_manual), TaskLists.Sort.DUE to getString(R.string.sort_due)),
            lists.sort(name)) { lists.setSort(name, it) }, wide())
    }

    /** A list only looked at can be deleted at once; the first edit puts Cancel in the same place. */
    private fun showPageActions() {
        val name = original
        val canDelete = name != null && nameField.text.toString() == opened && lists.exists(name)
        deleteAction.visibility = if (canDelete) View.VISIBLE else View.GONE
        cancelButton.visibility = if (canDelete) View.GONE else View.VISIBLE
    }

    /** The default list has no file until its first task, so renaming it creates the file under the new name. */
    override fun save(): Boolean {
        val original = original
        if (original != null && nameField.text.toString() == opened && lists.exists(original)) return true
        val name = ListName.clean(nameField.text) ?: return true
        val saved = when {
            original == name -> true
            original != null && lists.names().contains(original) -> lists.rename(original, name)
            else -> lists.create(name).also { if (it) lists.open(name) }
        }
        if (!saved) error.visibility = View.VISIBLE
        return saved
    }

    override fun shown() = nameField.text.toString()

    private fun wide() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val EXTRA_NAME = "name"
        private const val PADDING_DP = 16f
        private const val GAP_DP = 8f

        fun create(context: Context) = Intent(context, ListEditActivity::class.java)

        fun edit(context: Context, name: String): Intent = create(context).putExtra(EXTRA_NAME, name)
    }
}

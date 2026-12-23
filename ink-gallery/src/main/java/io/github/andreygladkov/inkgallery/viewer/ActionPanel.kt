package io.github.andreygladkov.inkgallery.viewer

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isInvisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkButtonRow
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkgallery.R
import io.github.andreygladkov.inkgallery.media.MediaAccess
import kotlin.math.roundToInt

/**
 * The row of labelled actions at the bottom of a photo, a video or the picked items of a grid. The system asks before
 * a deletion in its own dialog; only with the "manage media" right, which takes that dialog away, Delete asks on the
 * spot: the row gives way to the question with Delete and Cancel. It keeps its room, so the panel does not change height.
 */
class ActionPanel(context: Context) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val actions = InkButtonRow(context, 0, InkStyle.SECONDARY_SCALE)
    private val questionText = InkTextView(context).apply {
        setText(R.string.delete_confirm)
        isBold = true
        maxLines = 1
        fittedScale = 1f
        gravity = Gravity.CENTER_VERTICAL
        val padding = (QUESTION_PADDING_DP * density).roundToInt()
        setPadding(padding, 0, padding, 0)
    }
    private var onConfirm: (() -> Unit)? = null
    private val question = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isInvisible = true
        addView(questionText, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        addView(InkButtonRow(context, (ANSWER_GAP_DP * density).roundToInt(), InkStyle.SECONDARY_SCALE, isDivided = true).apply {
            addButton(Overlay.action(context, R.drawable.ic_delete, R.string.delete) {
                val confirmed = onConfirm
                cancelQuestion()
                confirmed?.invoke()
            })
            addButton(Overlay.action(context, R.drawable.ic_close, R.string.cancel, ::cancelQuestion))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, ANSWERS_WEIGHT))
    }

    init {
        setBackgroundColor(InkStyle.of(context).background)
        isClickable = true
        addView(actions, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(question, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    fun add(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit): InkButton =
        Overlay.action(context, icon, label, onClick).also(actions::addButton)

    fun addDelete(onDelete: () -> Unit): InkButton = add(R.drawable.ic_delete, R.string.delete) {
        if (MediaAccess.canManage(context)) ask(onDelete) else onDelete()
    }

    fun cancelQuestion() {
        onConfirm = null
        question.isInvisible = true
        actions.isInvisible = false
    }

    private fun ask(onYes: () -> Unit) {
        onConfirm = onYes
        actions.isInvisible = true
        question.isInvisible = false
    }

    private companion object {
        const val QUESTION_PADDING_DP = 16f
        const val ANSWER_GAP_DP = 8f
        const val ANSWERS_WEIGHT = 2f
    }
}

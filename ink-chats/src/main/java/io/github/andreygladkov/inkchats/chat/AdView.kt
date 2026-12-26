package io.github.andreygladkov.inkchats.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.BubbleView
import io.github.andreygladkov.ink.ui.DottedDrawable
import io.github.andreygladkov.ink.ui.InkAction
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.media.PhotoPreview
import kotlin.math.roundToInt

interface AdActions {
    /** The whole text of the advertisement is on the screen. */
    fun onAdRead(ad: Ad)
    fun onAdOpened(ad: Ad, url: String, isPicture: Boolean)
    fun onAdPictureEnlarged(ad: Ad)
    fun onAdAbout(ad: Ad)
    fun onAdReported(ad: Ad, optionId: ByteArray)
    fun onAdQuestionClosed()
}

@SuppressLint("ViewConstructor")
class AdView(context: Context, private val ad: Ad, private val actions: AdActions) : LinearLayout(context), ViewTreeObserver.OnPreDrawListener {
    private val words = BubbleView(context, BORDER_DP).apply {
        text = ad.body.copy(links = ad.body.links.map { it.copy(isDisguised = true) }).spanned { actions.onAdOpened(ad, it, isPicture = false) }
        isVisible = ad.body.text.isNotEmpty()
    }
    private val title = InkTextView(context).apply {
        text = ad.title
        isBold = true
        isVisible = ad.title.isNotEmpty()
        setPadding(0, 0, 0, dp(GAP_DP))
    }

    init {
        orientation = VERTICAL
        setPadding(dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP), dp(PADDING_DP))
        addView(top())
        val question = ad.question
        if (question == null) addAd() else addQuestion(question)
    }

    private fun top() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(InkTextView(context).apply {
            setText(if (ad.isRecommended) R.string.ad_recommended else R.string.ad_sponsored)
            textScale = InkStyle.SECONDARY_SCALE
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(InkActionMenu(context).apply {
            actions = listOfNotNull(
                InkAction(R.drawable.ic_fullscreen, context.getString(R.string.ad_fullscreen)) { this@AdView.actions.onAdPictureEnlarged(ad) }.takeIf { ad.picture != null },
                InkAction(R.drawable.ic_info, context.getString(R.string.ad_about)) { this@AdView.actions.onAdAbout(ad) }.takeIf { ad.about.isNotEmpty() },
                InkAction(R.drawable.ic_flag, context.getString(R.string.ad_report)) { this@AdView.actions.onAdReported(ad, ByteArray(0)) }.takeIf { ad.canReport },
            )
            isVisible = actions.isNotEmpty() && ad.question == null
        })
    }

    private fun addAd() {
        addView(title)
        ad.picture?.let { picture ->
            addView(PhotoPreview(context, picture).apply {
                contentDescription = context.getString(R.string.photo)
                setOnClickListener { actions.onAdOpened(ad, ad.url, isPicture = true) }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(GAP_DP) })
        }
        addView(words, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(InkButton(context).apply {
            text = ad.button
            borderDp = BORDER_DP
            setOnClickListener { actions.onAdOpened(ad, ad.url, isPicture = false) }
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(GAP_DP) })
    }

    private fun addQuestion(question: AdQuestion) {
        addView(InkTextView(context).apply { text = question.text })
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            dividerDrawable = DottedDrawable(context)
            showDividers = SHOW_DIVIDER_BEGINNING or SHOW_DIVIDER_MIDDLE
            question.options.forEach { option -> addView(row(option.text) { actions.onAdReported(ad, option.id) }) }
            addView(row(context.getString(R.string.ad_close)) { actions.onAdQuestionClosed() })
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(GAP_DP) })
    }

    private fun row(label: String, onClick: () -> Unit) = InkButton(context).apply {
        text = label
        isBordered = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        setOnClickListener { onClick() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(this)
        super.onDetachedFromWindow()
    }

    override fun onPreDraw(): Boolean {
        val text = if (words.isVisible) words else title
        val seen = Rect()
        if (ad.question == null && text.height > 0 && text.isShown && text.getGlobalVisibleRect(seen) && seen.height() == text.height) actions.onAdRead(ad)
        return true
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val BORDER_DP = 1f
        const val PADDING_DP = 8f
        const val GAP_DP = 6f
    }
}

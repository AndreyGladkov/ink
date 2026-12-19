package io.github.andreygladkov.inkphone.dialer

import android.Manifest
import android.app.Activity
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Resources
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Space
import androidx.core.content.edit
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.inkphone.TabScreen
import io.github.andreygladkov.inkphone.call.CallLauncher
import io.github.andreygladkov.inkphone.contacts.ContactEntry
import io.github.andreygladkov.inkphone.contacts.ContactList
import io.github.andreygladkov.inkphone.contacts.ContactListOptions
import io.github.andreygladkov.inkphone.contacts.ContactsRepository
import io.github.andreygladkov.inkphone.favorites.SpeedDial
import io.github.andreygladkov.inkphone.settings.opensSettings
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

class DialerScreen(private val activity: Activity) : LinearLayout(activity), TabScreen {
    private val main = Handler(Looper.getMainLooper())
    private val density = resources.displayMetrics.density
    private val number = StringBuilder()
    private var contacts: List<ContactEntry> = emptyList()
    private var tones: ToneGenerator? = null

    private val numberView = InkTextView(activity).apply {
        textScale = numberScale(activity.inkPrefs())
        isBold = true
        gravity = Gravity.CENTER
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.START
    }
    private val backspace = InkButton(activity).apply {
        icon = R.drawable.ic_backspace
        contentDescription = context.getString(R.string.delete)
        isBordered = false
        setOnClickListener { edit { if (it.isNotEmpty()) it.deleteCharAt(it.lastIndex) } }
        setOnLongClickListener {
            edit { it.clear() }
            true
        }
    }
    private val matches = InkPagedList(activity).apply { opensSettings(activity) }
    override val pageRow = checkNotNull(matches.detachFooter())
    private val notice = InkTextView(activity).apply {
        textScale = InkStyle.SECONDARY_SCALE
        gravity = Gravity.CENTER
        visibility = GONE
    }
    private val suggestions = FrameLayout(activity).apply {
        addView(matches)
        addView(notice, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    private val dialPad = DialPad(activity, keypadListener())
    private val banner = LinearLayout(activity).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        val padding = dp(GAP_DP * 2)
        setPadding(padding, padding, padding, padding)
        addView(InkTextView(activity).apply {
            setText(R.string.default_dialer_rationale)
            textScale = InkStyle.SECONDARY_SCALE
            gravity = Gravity.CENTER
        })
        addView(InkButton(activity).apply {
            setText(R.string.make_default)
            setOnClickListener { CallLauncher.requestDefaultDialer(activity) }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(GAP_DP)
        })
    }

    init {
        orientation = VERTICAL
        val gap = dp(GAP_DP)
        setPadding(gap, gap, gap, gap * 2)
        addView(banner, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(suggestions, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(View(activity).apply { setBackgroundColor(InkStyle.of(activity).foreground) },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(InkStyle.LINE_DP).coerceAtLeast(1)))
        addView(LinearLayout(activity).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Space(activity), LayoutParams(backspace.minWidth, 0))
            addView(numberView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(backspace)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(GAP_DP) })
        addView(dialPad, LayoutParams(LayoutParams.MATCH_PARENT, dp(KEYPAD_HEIGHT_DP)))
        addView(InkButton(activity).apply {
            setText(R.string.call)
            icon = R.drawable.ic_call
            iconPosition = InkButton.IconPosition.START
            iconSizeDp = CALL_ICON_DP
            setOnClickListener { if (number.isNotEmpty()) CallLauncher.call(activity, number.toString()) }
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = gap })
        updateKeypadLetters()
        render()
    }

    /** On a short screen the keypad gives up the height the call button would otherwise lose below the bottom edge. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val full = dp(KEYPAD_HEIGHT_DP)
        dialPad.layoutParams.height = full
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) return
        val used = paddingTop + paddingBottom + (0 until childCount).map(::getChildAt).sumOf { child ->
            val params = child.layoutParams as LayoutParams
            child.measuredHeight + params.topMargin + params.bottomMargin
        }
        val overflow = used - MeasureSpec.getSize(heightMeasureSpec)
        if (overflow <= 0) return
        dialPad.layoutParams.height = (full - overflow).coerceAtLeast(dp(MIN_KEYPAD_HEIGHT_DP))
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        tones?.release()
        tones = null
    }

    override fun onResume() = refresh()

    override fun onPermissionsResult() = refresh()

    fun setNumber(value: String) = edit {
        it.clear()
        it.append(value)
    }

    private fun refresh() {
        val isDefault = CallLauncher.isDefaultDialer(activity)
        banner.visibility = if (isDefault) GONE else VISIBLE
        suggestions.visibility = if (isDefault) VISIBLE else GONE
        updateKeypadLetters()
        if (activity.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        val options = ContactListOptions.from(activity.inkPrefs()).copy(onlyWithPhone = true)
        val repository = ContactsRepository(activity.contentResolver)
        loader.execute {
            val loaded = ContactList.build(repository.loadSummaries(), options, activity.resources.configuration.locales[0])
            main.post {
                contacts = loaded
                updateKeypadLetters()
                renderSuggestions()
            }
        }
    }

    private fun updateKeypadLetters() {
        val systemLocales = Resources.getSystem().configuration.locales.let { list -> (0 until list.size()).map(list::get) }
        dialPad.showsCyrillic = KeypadLetters.from(activity.inkPrefs()).showsCyrillic(systemLocales, contacts.map { it.displayName })
    }

    private fun keypadListener() = object : DialPad.Listener {
        override fun onKeyDown(key: Char) {
            playTone(key)
            edit { it.append(key) }
        }

        override fun onKeyUp(key: Char) {
            tones?.stopTone()
        }

        override fun onKeyLongPress(key: Char): Boolean = when (key) {
            '0' -> {
                edit { it.setCharAt(it.lastIndex, '+') }
                true
            }
            '1' -> {
                if (number.toString() == "1") {
                    edit { it.clear() }
                    CallLauncher.callVoicemail(activity)
                }
                true
            }
            in SpeedDial.KEYS -> {
                if (number.toString() == key.toString()) speedDial(key)
                true
            }
            else -> false
        }
    }

    private fun speedDial(key: Char) {
        val assigned = SpeedDial(activity.inkPrefs()).numberFor(key)
        edit { it.clear() }
        if (assigned != null) {
            CallLauncher.call(activity, assigned)
        } else {
            notice.text = context.getString(R.string.speed_dial_not_set, key.toString())
            notice.visibility = VISIBLE
        }
    }

    private fun edit(change: (StringBuilder) -> Unit) {
        change(number)
        render()
    }

    private fun render() {
        numberView.text = number.ifEmpty { "" }
        backspace.visibility = if (number.isEmpty()) INVISIBLE else VISIBLE
        renderSuggestions()
    }

    private fun renderSuggestions() {
        notice.visibility = GONE
        val found = if (number.isEmpty() || suggestions.visibility != VISIBLE) emptyList()
        else T9.suggest(number.toString(), contacts).take(MAX_SUGGESTIONS)
        matches.setAdapter(object : InkPagedList.Adapter {
            override val count = found.size
            override fun itemId(position: Int) = position.toLong()
            override fun createView(position: Int): View = suggestionRow(found[position])
        })
    }

    private fun suggestionRow(suggestion: Suggestion) = InkButton(activity).apply {
        text = twoLines(suggestion.entry.displayName, suggestion.number)
        isBordered = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        minHeight = 0
        val vertical = dp(SUGGESTION_PADDING_DP)
        setPadding(paddingLeft, vertical, paddingRight, vertical)
        setOnClickListener { setNumber(suggestion.number) }
    }

    private fun playTone(key: Char) {
        if (Settings.System.getInt(activity.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 0) return
        val tone = TONES[key] ?: return
        val generator = tones ?: runCatching { ToneGenerator(AudioManager.STREAM_DTMF, TONE_VOLUME) }.getOrNull()?.also { tones = it }
        generator?.startTone(tone, TONE_MS)
    }

    private fun dp(value: Float) = (value * density).roundToInt()

    companion object {
        const val PREF_NUMBER_SCALE = "dialer_number_scale"
        const val DEFAULT_NUMBER_SCALE = InkStyle.DISPLAY_SCALE
        val NUMBER_SCALES = listOf(DEFAULT_NUMBER_SCALE, 1.75f, 2f)
        private const val LEGACY_PREF_NUMBER_SIZE_SP = "dialer_number_size_sp"

        fun numberScale(prefs: SharedPreferences): Float {
            if (prefs.contains(PREF_NUMBER_SCALE)) return prefs.getFloat(PREF_NUMBER_SCALE, DEFAULT_NUMBER_SCALE)
            if (!prefs.contains(LEGACY_PREF_NUMBER_SIZE_SP)) return DEFAULT_NUMBER_SCALE
            val legacy = prefs.getFloat(LEGACY_PREF_NUMBER_SIZE_SP, 0f) / InkStyle.from(prefs).textSizeSp
            return NUMBER_SCALES.minBy { abs(it - legacy) }
        }

        fun saveNumberScale(prefs: SharedPreferences, scale: Float) = prefs.edit {
            putFloat(PREF_NUMBER_SCALE, scale)
            remove(LEGACY_PREF_NUMBER_SIZE_SP)
        }

        private const val GAP_DP = 8f
        private const val KEYPAD_HEIGHT_DP = 240f
        private const val MIN_KEYPAD_HEIGHT_DP = 160f
        private const val CALL_ICON_DP = 24f
        private const val SUGGESTION_PADDING_DP = 8f
        private const val MAX_SUGGESTIONS = 100
        private const val TONE_VOLUME = 80
        private const val TONE_MS = 150
        private val TONES = mapOf(
            '0' to ToneGenerator.TONE_DTMF_0, '1' to ToneGenerator.TONE_DTMF_1, '2' to ToneGenerator.TONE_DTMF_2,
            '3' to ToneGenerator.TONE_DTMF_3, '4' to ToneGenerator.TONE_DTMF_4, '5' to ToneGenerator.TONE_DTMF_5,
            '6' to ToneGenerator.TONE_DTMF_6, '7' to ToneGenerator.TONE_DTMF_7, '8' to ToneGenerator.TONE_DTMF_8,
            '9' to ToneGenerator.TONE_DTMF_9, '*' to ToneGenerator.TONE_DTMF_S, '#' to ToneGenerator.TONE_DTMF_P,
        )
        private val loader = Executors.newSingleThreadExecutor()
    }
}

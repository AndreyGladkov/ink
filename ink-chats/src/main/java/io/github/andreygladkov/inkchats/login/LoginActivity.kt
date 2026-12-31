package io.github.andreygladkov.inkchats.login

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkchats.LookActivity
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.chats.MainActivity
import io.github.andreygladkov.inkchats.connectionLabel
import io.github.andreygladkov.inkchats.proxy.ProxiesActivity
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi
import kotlin.math.roundToInt

class LoginActivity : LookActivity() {
    private lateinit var title: InkTextView
    private lateinit var hint: InkTextView
    private lateinit var field: InkEditText
    private lateinit var error: InkTextView
    private lateinit var next: InkButton
    private lateinit var resend: InkButton
    private lateinit var otherNumber: InkButton
    private lateinit var startAgain: InkButton
    private lateinit var connection: InkTextView
    private var step: LoginStep? = null
    private var changedFrom: TdApi.AuthorizationState? = null
    private val isChangingNumber get() = changedFrom != null && changedFrom === session.authorization
    private val observer: (TdApi.Object) -> Unit = { update ->
        when (update) {
            is TdApi.UpdateAuthorizationState, is TdApi.Error -> show()
            is TdApi.UpdateConnectionState -> showConnection()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = InkTextView(this).apply { isBold = true }
        hint = InkSettings.hint(this, "")
        error = InkSettings.hint(this, "").apply { isBold = true }
        connection = InkSettings.hint(this, "")
        field = InkEditText(this).apply {
            isBordered = true
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnEditorActionListener { _, _, _ ->
                submit()
                true
            }
        }
        next = InkSettings.rowButton(this, getString(R.string.login_next), ::submit)
        resend = InkSettings.rowButton(this, getString(R.string.login_resend)) { send(TdApi.ResendAuthenticationCode(TdApi.ResendCodeReasonUserRequest())) }
        otherNumber = InkSettings.rowButton(this, getString(R.string.login_other_number)) {
            changedFrom = session.authorization
            show()
        }
        startAgain = InkSettings.rowButton(this, getString(R.string.start_again)) {
            session.startAgain()
            show()
        }
        val proxies = InkSettings.rowButton(this, getString(R.string.proxies)) { startActivity(Intent(this, ProxiesActivity::class.java)) }
        proxies.isVisible = session.hasKey
        val steps = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = dp(PADDING_DP)
            setPadding(padding, padding, padding, padding)
            addView(title)
            addView(hint)
            addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(GAP_DP) })
            addView(error)
            listOf(next, resend, otherNumber, startAgain).forEach(::addView)
            addView(View(this@LoginActivity), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(connection)
            addView(proxies)
        }
        InkWindow.setContent(this, ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(steps)
        })
    }

    override fun onResume() {
        super.onResume()
        session.observe(observer)
        show()
        showConnection()
    }

    override fun onPause() {
        super.onPause()
        session.stopObserving(observer)
    }

    private fun show() {
        val state = session.authorization
        if (state is TdApi.AuthorizationStateReady) {
            startActivity(Intent(this, MainActivity::class.java))
            return finish()
        }
        val current = if (isChangingNumber) LoginStep.PHONE else LoginStep.of(state)
        val failure = session.failure.takeIf { state is TdApi.AuthorizationStateWaitTdlibParameters }
        if (current != step) {
            field.setText("")
            error.text = ""
        }
        step = current
        title.text = when {
            !session.hasKey -> getString(R.string.login_no_key)
            current != null -> getString(current.title)
            state is TdApi.AuthorizationStateWaitRegistration -> getString(R.string.login_register)
            state is TdApi.AuthorizationStateWaitPremiumPurchase -> getString(R.string.login_official_only)
            failure != null -> getString(R.string.start_failed, failure)
            else -> getString(R.string.chats_loading)
        }
        hint.text = if (isChangingNumber) getString(R.string.login_phone_hint) else hintFor(state)
        hint.isVisible = hint.text.isNotEmpty()
        error.isVisible = error.text.isNotEmpty()
        startAgain.isVisible = failure != null
        field.isVisible = current != null
        next.isVisible = current != null
        resend.isVisible = current == LoginStep.CODE && (state as? TdApi.AuthorizationStateWaitCode)?.codeInfo?.nextType != null
        otherNumber.isVisible = !isChangingNumber && acceptsOtherNumber(state)
        if (current == null) return
        val inputType = if (current == LoginStep.CODE && isInWords(state)) InputType.TYPE_CLASS_TEXT else current.inputType
        if (field.inputType != inputType) field.inputType = inputType
        field.contentDescription = title.text
        field.requestFocus()
    }

    private fun isInWords(state: TdApi.AuthorizationState?) = (state as? TdApi.AuthorizationStateWaitCode)?.codeInfo?.type.let {
        it is TdApi.AuthenticationCodeTypeSmsWord || it is TdApi.AuthenticationCodeTypeSmsPhrase
    }

    private fun acceptsOtherNumber(state: TdApi.AuthorizationState?) = state is TdApi.AuthorizationStateWaitCode ||
        state is TdApi.AuthorizationStateWaitRegistration || state is TdApi.AuthorizationStateWaitPremiumPurchase ||
        state is TdApi.AuthorizationStateWaitPassword || state is TdApi.AuthorizationStateWaitEmailAddress || state is TdApi.AuthorizationStateWaitEmailCode

    private fun hintFor(state: TdApi.AuthorizationState?): String = when (state) {
        is TdApi.AuthorizationStateWaitPhoneNumber -> getString(R.string.login_phone_hint)
        is TdApi.AuthorizationStateWaitCode -> codeHint(state.codeInfo)
        is TdApi.AuthorizationStateWaitPassword -> state.passwordHint.takeIf(String::isNotEmpty)?.let { getString(R.string.login_password_hint, it) }.orEmpty()
        is TdApi.AuthorizationStateWaitEmailCode -> getString(R.string.login_code_sent_to, state.codeInfo.emailAddressPattern)
        else -> ""
    }

    private fun codeHint(info: TdApi.AuthenticationCodeInfo) = when (info.type) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> getString(R.string.login_code_in_app)
        is TdApi.AuthenticationCodeTypeCall -> getString(R.string.login_code_call)
        else -> getString(R.string.login_code_sent_to, "+${info.phoneNumber.removePrefix("+")}")
    }

    private fun showConnection() {
        connection.text = if (session.hasKey) connectionLabel(session.connection)?.let(::getString).orEmpty() else ""
    }

    private fun submit() {
        val step = step ?: return
        val text = field.text.toString()
        if (text.isNotBlank()) send(step.query(text))
    }

    private fun send(query: TdApi.Function<*>) {
        next.isEnabled = false
        error.text = ""
        error.isVisible = false
        session.send(query) { result ->
            next.isEnabled = true
            if (result is TdApi.Error && !isDestroyed) {
                error.text = explain(result)
                error.isVisible = true
            }
        }
    }

    private fun explain(error: TdApi.Error): String = when (error.message) {
        "PHONE_NUMBER_INVALID" -> getString(R.string.error_phone)
        "PHONE_CODE_INVALID", "PHONE_CODE_EMPTY", "EMAIL_CODE_INVALID" -> getString(R.string.error_code)
        "PASSWORD_HASH_INVALID" -> getString(R.string.error_password)
        else -> error.message
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val PADDING_DP = 16f
        const val GAP_DP = 12f
    }
}

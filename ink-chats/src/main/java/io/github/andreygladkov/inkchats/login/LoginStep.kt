package io.github.andreygladkov.inkchats.login

import android.text.InputType
import androidx.annotation.StringRes
import io.github.andreygladkov.inkchats.R
import org.drinkless.tdlib.TdApi

enum class LoginStep(@StringRes val title: Int, val inputType: Int, private val answer: (String) -> TdApi.Function<*>) {
    PHONE(R.string.login_phone, InputType.TYPE_CLASS_PHONE, { TdApi.SetAuthenticationPhoneNumber(it, null) }),
    CODE(R.string.login_code, InputType.TYPE_CLASS_NUMBER, { TdApi.CheckAuthenticationCode(it) }),
    PASSWORD(R.string.login_password, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, { TdApi.CheckAuthenticationPassword(it) }),
    EMAIL(R.string.login_email, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, { TdApi.SetAuthenticationEmailAddress(it) }),
    EMAIL_CODE(R.string.login_email_code, InputType.TYPE_CLASS_NUMBER, { TdApi.CheckAuthenticationEmailCode(TdApi.EmailAddressAuthenticationCode(it)) });

    fun query(text: String): TdApi.Function<*> = answer(if (this == PASSWORD) text else text.trim())

    companion object {
        /** Null while there is nothing to ask, or when only the official app can go on. */
        fun of(state: TdApi.AuthorizationState?): LoginStep? = when (state) {
            is TdApi.AuthorizationStateWaitPhoneNumber -> PHONE
            is TdApi.AuthorizationStateWaitCode -> CODE
            is TdApi.AuthorizationStateWaitPassword -> PASSWORD
            is TdApi.AuthorizationStateWaitEmailAddress -> EMAIL
            is TdApi.AuthorizationStateWaitEmailCode -> EMAIL_CODE
            else -> null
        }
    }
}

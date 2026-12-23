package io.github.andreygladkov.ink.ui

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

/** Spaces out the digits of a phone number for reading; one already written with separators stays as it is. */
class PhoneNumbers(context: Context) {
    private val countryIso = context.getSystemService(TelephonyManager::class.java)?.networkCountryIso?.takeIf(String::isNotEmpty)?.uppercase()
        ?: Locale.getDefault().country

    fun display(number: String): String =
        if (PLAIN_NUMBER.matches(number)) PhoneNumberUtils.formatNumber(number, countryIso) ?: number else number

    private companion object {
        val PLAIN_NUMBER = Regex("""\+?\d{5,}""")
    }
}

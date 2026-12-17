package io.github.andreygladkov.inkphone.call

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.PhoneLookup
import io.github.andreygladkov.inkphone.calllog.CallLogGrouping

object ContactLookup {
    data class Match(val contactId: Long, val name: String)

    fun find(context: Context, number: String): Match? {
        if (number.isBlank() || context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val resolver = context.contentResolver
        return phoneLookup(resolver, number) ?: sameLastDigits(resolver, number)
    }

    private fun phoneLookup(resolver: ContentResolver, number: String): Match? {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return resolver.query(uri, arrayOf(PhoneLookup._ID, PhoneLookup.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) Match(cursor.getLong(0), cursor.getString(1).orEmpty()) else null
        }
    }

    // Firmwares that set config_use_strict_phone_number_comparation make PhoneLookup miss a number dialed with the
    // national trunk prefix (8 701…) when the contact keeps it in international form (+7 701…), and the other way round.
    private fun sameLastDigits(resolver: ContentResolver, number: String): Match? {
        val contactId = resolver.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), null, null, null)?.use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getLong(0) to cursor.getString(1).orEmpty() else null }
                .firstOrNull { (_, stored) -> CallLogGrouping.sameNumber(stored, number) }?.first
        } ?: return null
        return resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts.DISPLAY_NAME_PRIMARY), "${Contacts._ID}=?", arrayOf(contactId.toString()), null)?.use { cursor ->
            if (cursor.moveToFirst()) Match(contactId, cursor.getString(0).orEmpty()) else null
        }
    }
}

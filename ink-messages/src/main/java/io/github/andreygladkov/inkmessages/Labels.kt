package io.github.andreygladkov.inkmessages

import android.content.Context
import io.github.andreygladkov.ink.ui.PhoneNumbers
import io.github.andreygladkov.inkmessages.contacts.ContactDirectory
import io.github.andreygladkov.inkmessages.contacts.Participant
import io.github.andreygladkov.inkmessages.data.Attachment
import io.github.andreygladkov.inkmessages.data.Message

class Labels(private val context: Context) {
    private val numbers = PhoneNumbers(context)

    fun title(participants: List<Participant>): String = participants.joinToString(", ") { name(it) }

    /**
     * First names alone for a group, so that a row shows it is one instead of only its first member's long name.
     * Members who share a first name are named in full.
     */
    fun shortTitle(participants: List<Participant>): String {
        if (participants.size < 2) return title(participants)
        val sharing = participants.groupingBy(::firstName).eachCount()
        return participants.joinToString(", ") { person ->
            firstName(person)?.takeIf { sharing.getValue(it) == 1 } ?: name(person)
        }
    }

    private fun firstName(participant: Participant): String? = participant.name?.trim()?.substringBefore(' ')

    fun name(participant: Participant): String = participant.name ?: address(participant.address)

    fun address(address: String): String =
        if (ContactDirectory.isPhoneNumber(address)) numbers.display(address) else address

    fun attachments(message: Message): List<String> {
        if (message.pending != null) return listOf(context.getString(R.string.attachment_mms))
        return message.attachments.map { context.getString(attachmentLabel(it.kind)) }
    }

    private fun attachmentLabel(kind: Attachment.Kind) = when (kind) {
        Attachment.Kind.IMAGE -> R.string.attachment_image
        Attachment.Kind.CONTACT -> R.string.attachment_contact
        Attachment.Kind.AUDIO -> R.string.attachment_audio
        Attachment.Kind.VIDEO -> R.string.attachment_video
        Attachment.Kind.OTHER -> R.string.attachment_other
    }

    fun preview(message: Message): String {
        val body = (attachments(message) + listOf(message.text).filter(String::isNotBlank)).joinToString(" ")
        return if (message.isOutgoing) context.getString(R.string.you_prefix, body) else body
    }
}

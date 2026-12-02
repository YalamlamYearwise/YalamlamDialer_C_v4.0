package com.example.securedialer.contacts

import android.net.Uri
import android.provider.ContactsContract

data class ContactPhone(
    /** As stored (may contain spaces/dashes) - for display only. */
    val raw: String,
    /** Strictly validated number safe to dial, or null if it can't be dialed. */
    val dialable: String?,
    val label: String,
)

data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val starred: Boolean,
    val photoUri: String?,
    val phones: List<ContactPhone>,
) {
    /** First dialable number (primary numbers are sorted first by the repository). */
    val primary: ContactPhone? get() = phones.firstOrNull { it.dialable != null }

    val lookupUri: Uri get() = ContactsContract.Contacts.getLookupUri(id, lookupKey)
}

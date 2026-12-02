package com.example.securedialer.contacts

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import com.example.securedialer.permissions.PermissionHandler

class ContactsRepository(context: Context) {

    private val appContext = context.applicationContext

    /** Alphabetical contacts. Blocking: call off the main thread. Null if READ_CONTACTS is missing. */
    fun load(): List<Contact>? {
        if (!PermissionHandler.isGranted(appContext, Manifest.permission.READ_CONTACTS)) return null
        return try {
            loadInternal()
        } catch (e: SecurityException) {
            null
        }
    }

    private fun loadInternal(): List<Contact> {
        val resolver = appContext.contentResolver

        val phonesByContact = HashMap<Long, MutableList<ContactPhone>>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL),
            null,
            null,
            "${Phone.IS_PRIMARY} DESC", // primary numbers first
        )?.use { c ->
            val idI = c.getColumnIndexOrThrow(Phone.CONTACT_ID)
            val numI = c.getColumnIndexOrThrow(Phone.NUMBER)
            val typeI = c.getColumnIndexOrThrow(Phone.TYPE)
            val labelI = c.getColumnIndexOrThrow(Phone.LABEL)
            while (c.moveToNext()) {
                val raw = c.getString(numI) ?: continue
                val label = Phone.getTypeLabel(appContext.resources, c.getInt(typeI), c.getString(labelI)).toString()
                phonesByContact
                    .getOrPut(c.getLong(idI)) { ArrayList() }
                    .add(ContactPhone(raw = raw, dialable = ContactNumber.dialable(raw), label = label))
            }
        }

        val out = ArrayList<Contact>()
        resolver.query(
            Contacts.CONTENT_URI,
            arrayOf(
                Contacts._ID,
                Contacts.LOOKUP_KEY,
                Contacts.DISPLAY_NAME_PRIMARY,
                Contacts.STARRED,
                Contacts.PHOTO_THUMBNAIL_URI,
            ),
            null,
            null,
            "${Contacts.SORT_KEY_PRIMARY} ASC",
        )?.use { c ->
            val idI = c.getColumnIndexOrThrow(Contacts._ID)
            val keyI = c.getColumnIndexOrThrow(Contacts.LOOKUP_KEY)
            val nameI = c.getColumnIndexOrThrow(Contacts.DISPLAY_NAME_PRIMARY)
            val starI = c.getColumnIndexOrThrow(Contacts.STARRED)
            val photoI = c.getColumnIndexOrThrow(Contacts.PHOTO_THUMBNAIL_URI)
            while (c.moveToNext()) {
                val id = c.getLong(idI)
                val key = c.getString(keyI) ?: continue
                val phones = phonesByContact[id].orEmpty().distinctBy { it.dialable ?: it.raw }
                out.add(
                    Contact(
                        id = id,
                        lookupKey = key,
                        name = c.getString(nameI).orEmpty().ifBlank { phones.firstOrNull()?.raw ?: "Unknown" },
                        starred = c.getInt(starI) == 1,
                        photoUri = c.getString(photoI),
                        phones = phones,
                    )
                )
            }
        }
        return out
    }

    /** Needs WRITE_CONTACTS. Blocking. */
    fun setStarred(contactId: Long, starred: Boolean): Boolean = try {
        val values = ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
        appContext.contentResolver.update(
            ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId), values, null, null,
        ) > 0
    } catch (e: SecurityException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    /** Needs WRITE_CONTACTS. Blocking. */
    fun delete(contact: Contact): Boolean = try {
        appContext.contentResolver.delete(contact.lookupUri, null, null) > 0
    } catch (e: SecurityException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }
}

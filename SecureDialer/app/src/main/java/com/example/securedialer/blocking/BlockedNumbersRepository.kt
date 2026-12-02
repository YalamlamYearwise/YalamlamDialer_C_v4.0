package com.example.securedialer.blocking

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.securedialer.calllog.callKey
import com.example.securedialer.contacts.ContactNumber
import com.example.securedialer.data.appDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Local-only blocklist. Numbers are matched by their last 9 digits (+8801712... == 01712...). */
class BlockedNumbersRepository(context: Context) {

    private val store = context.applicationContext.appDataStore

    /** Blocked numbers as stored (validated, <= 20 chars). */
    val blocked: Flow<Set<String>> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[KEY].orEmpty() }

    /** Returns false if [raw] is not a valid, non-private number. */
    suspend fun block(raw: String): Boolean {
        val number = ContactNumber.dialable(raw) ?: return false
        val key = callKey(number)
        if (key.isEmpty()) return false
        store.edit { p ->
            val current = p[KEY].orEmpty()
            if (current.none { callKey(it) == key }) p[KEY] = current + number
        }
        return true
    }

    suspend fun unblock(raw: String) {
        val key = callKey(raw)
        if (key.isEmpty()) return
        store.edit { p -> p[KEY] = p[KEY].orEmpty().filterNot { callKey(it) == key }.toSet() }
    }

    suspend fun isBlocked(raw: String?): Boolean {
        val key = callKey(raw.orEmpty())
        if (key.isEmpty()) return false // private / unknown callers are never matched
        return blocked.first().any { callKey(it) == key }
    }

    private companion object {
        val KEY = stringSetPreferencesKey("blocked_numbers")
    }
}

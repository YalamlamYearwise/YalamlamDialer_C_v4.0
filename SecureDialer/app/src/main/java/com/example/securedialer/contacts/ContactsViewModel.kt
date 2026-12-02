package com.example.securedialer.contacts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContactsUiState(
    val loading: Boolean = true,
    val permissionMissing: Boolean = false,
    val all: List<Contact> = emptyList(),
    val query: String = "",
)

class ContactsViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = ContactsRepository(app)

    private val _state = MutableStateFlow(ContactsUiState())
    val state: StateFlow<ContactsUiState> = _state.asStateFlow()

    /** One-shot user messages (snackbar). */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun refresh() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.load() }
            _state.update {
                if (result == null) it.copy(loading = false, permissionMissing = true, all = emptyList())
                else it.copy(loading = false, permissionMissing = false, all = result)
            }
        }
    }

    fun onQueryChange(query: String) = _state.update { it.copy(query = query.take(MAX_QUERY)) }

    fun toggleStar(contact: Contact) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repository.setStarred(contact.id, !contact.starred) }
            if (ok) refresh() else _messages.trySend("Couldn't update favourite. Allow Contacts permission.")
        }
    }

    fun delete(contact: Contact) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repository.delete(contact) }
            if (ok) {
                _messages.trySend("Deleted ${contact.name}")
                refresh()
            } else {
                _messages.trySend("Couldn't delete contact. Allow Contacts permission.")
            }
        }
    }

    private companion object {
        const val MAX_QUERY = 60
    }
}

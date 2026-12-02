package com.example.securedialer.calllog

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.securedialer.blocking.BlockedNumbersRepository
import com.example.securedialer.sim.SimRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecentsUiState(
    val filter: CallFilter = CallFilter.ALL,
    val groups: List<CallGroup> = emptyList(),
    val loading: Boolean = true,
    val permissionMissing: Boolean = false,
    val detail: CallDetail? = null,
    /** callKey()s of blocked numbers. */
    val blockedKeys: Set<String> = emptySet(),
)

class RecentsViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = CallLogRepository(app, SimRepository(app))

    private val blocklist = BlockedNumbersRepository(app)

    private var all: List<CallLogEntry> = emptyList()

    private val _state = MutableStateFlow(RecentsUiState())
    val state: StateFlow<RecentsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            blocklist.blocked.collect { numbers ->
                _state.update { it.copy(blockedKeys = numbers.map(::callKey).toSet()) }
            }
        }
    }

    fun toggleBlock(number: String) {
        val key = callKey(number)
        if (key.isEmpty()) return
        viewModelScope.launch {
            if (key in _state.value.blockedKeys) blocklist.unblock(number) else blocklist.block(number)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.load() }
            if (result == null) {
                all = emptyList()
                _state.update { it.copy(groups = emptyList(), loading = false, permissionMissing = true) }
            } else {
                all = result
                publish(permissionMissing = false)
            }
        }
    }

    fun setFilter(filter: CallFilter) {
        _state.update { it.copy(filter = filter) }
        publish(permissionMissing = _state.value.permissionMissing)
    }

    fun showDetails(group: CallGroup) {
        val history = if (group.key.isEmpty()) group.entries else all.filter { callKey(it.number) == group.key }
        _state.update { it.copy(detail = CallDetail(group, history)) }
    }

    fun dismissDetails() = _state.update { it.copy(detail = null) }

    private fun publish(permissionMissing: Boolean) {
        val filter = _state.value.filter
        val visible = if (filter == CallFilter.MISSED) all.filter { it.kind == CallKind.MISSED } else all
        _state.update {
            it.copy(groups = group(visible), loading = false, permissionMissing = permissionMissing)
        }
    }

    private fun group(entries: List<CallLogEntry>): List<CallGroup> {
        val buckets = ArrayList<MutableList<CallLogEntry>>()
        var lastKey: String? = null
        for (entry in entries) {
            val key = callKey(entry.number)
            if (key.isNotEmpty() && key == lastKey) buckets.last().add(entry) else buckets.add(mutableListOf(entry))
            lastKey = key
        }
        return buckets.map { b ->
            CallGroup(
                key = callKey(b[0].number),
                number = b[0].number,
                name = b.firstNotNullOfOrNull { it.name },
                entries = b,
            )
        }
    }
}

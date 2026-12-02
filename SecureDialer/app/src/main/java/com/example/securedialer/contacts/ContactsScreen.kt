package com.example.securedialer.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.securedialer.permissions.DialerPermissionState
import com.example.securedialer.ui.common.Avatar
import com.example.securedialer.ui.common.EmptyState
import com.example.securedialer.ui.common.GlassSearchField
import com.example.securedialer.ui.common.PermissionPrompt
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface
import kotlinx.coroutines.launch
import java.text.Normalizer

private sealed interface ContactRow {
    val key: String

    data class Header(val letter: Char) : ContactRow {
        override val key get() = "h_$letter"
    }

    data class Item(val contact: Contact) : ContactRow {
        override val key get() = "c_${contact.id}"
    }
}

private class Sections(val rows: List<ContactRow>, val letterIndex: Map<Char, Int>)

private fun letterOf(name: String): Char {
    val base = Normalizer.normalize(name.trim().take(1), Normalizer.Form.NFD)
        .firstOrNull()?.uppercaseChar() ?: return '#'
    return if (base in 'A'..'Z') base else '#'
}

private fun buildSections(all: List<Contact>, query: String): Sections {
    val q = query.trim()
    val qDigits = q.filter { it in '0'..'9' }
    val filtered = if (q.isEmpty()) all else all.filter { c ->
        c.name.contains(q, ignoreCase = true) ||
            (qDigits.isNotEmpty() && c.phones.any { p -> p.raw.filter { it in '0'..'9' }.contains(qDigits) })
    }
    val grouped = filtered.groupBy { letterOf(it.name) } // keeps the provider's sort order per letter
    val rows = ArrayList<ContactRow>()
    val index = HashMap<Char, Int>()
    for (letter in ALPHABET) {
        val list = grouped[letter] ?: continue
        index[letter] = rows.size
        rows.add(ContactRow.Header(letter))
        list.forEach { rows.add(ContactRow.Item(it)) }
    }
    return Sections(rows, index)
}

@Composable
fun ContactsScreen(
    viewModel: ContactsViewModel,
    permissions: DialerPermissionState,
    onOpenContact: (Contact) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sections = remember(state.all, state.query) { buildSections(state.all, state.query) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            "Contacts",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        GlassSearchField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = "Search name or number",
        )
        Spacer(Modifier.height(12.dp))

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .glassSurface(RoundedCornerShape(28.dp), elevation = 10.dp),
        ) {
            when {
                state.permissionMissing -> PermissionPrompt(
                    icon = Icons.Default.Person,
                    title = "Contacts are off",
                    message = "Allow contacts access to browse and call your contacts.",
                    permissions = permissions,
                    modifier = Modifier.align(Alignment.Center),
                )
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                sections.rows.isEmpty() -> EmptyState(
                    icon = Icons.Default.Person,
                    title = if (state.query.isBlank()) "No contacts yet" else "No matches",
                    subtitle = if (state.query.isBlank()) "Tap + to add your first contact." else "Try a different name or number.",
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 4.dp, end = 28.dp, bottom = 96.dp),
                    ) {
                        items(sections.rows, key = { it.key }) { row ->
                            when (row) {
                                is ContactRow.Header -> LetterHeader(row.letter)
                                is ContactRow.Item -> ContactListItem(row.contact) { onOpenContact(row.contact) }
                            }
                        }
                    }
                    AlphabetScroller(
                        available = sections.letterIndex.keys,
                        onLetter = { letter ->
                            // Jump to the first section at or after the touched letter.
                            val from = ALPHABET.indexOf(letter)
                            val target = ALPHABET.drop(from).firstNotNullOfOrNull { sections.letterIndex[it] }
                                ?: sections.letterIndex.values.maxOrNull()
                            if (target != null) scope.launch { listState.scrollToItem(target) }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 4.dp, top = 8.dp, bottom = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LetterHeader(letter: Char) {
    Text(
        letter.toString(),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun ContactListItem(contact: Contact, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(contact.name, contact.photoUri, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                contact.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            contact.primary?.let {
                Text(
                    "${it.label} · ${it.raw}",
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (contact.starred) {
            Icon(
                Icons.Default.Star,
                contentDescription = "Favourite",
                tint = MaterialTheme.glass.star,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

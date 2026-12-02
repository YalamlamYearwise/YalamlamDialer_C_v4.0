package com.example.securedialer.ui

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.securedialer.calllog.RecentsScreen
import com.example.securedialer.calllog.RecentsViewModel
import com.example.securedialer.contacts.ContactDetailScreen
import com.example.securedialer.contacts.ContactsScreen
import com.example.securedialer.contacts.ContactsViewModel
import com.example.securedialer.contacts.FavouritesScreen
import com.example.securedialer.dialer.DialerViewModel
import com.example.securedialer.dialer.ui.DialerHost
import com.example.securedialer.dialer.ui.DialerScreen
import com.example.securedialer.permissions.rememberDialerPermissionState
import com.example.securedialer.recording.RecordingsScreen
import com.example.securedialer.settings.SettingsScreen
import com.example.securedialer.ui.common.DialpadGlyph
import com.example.securedialer.ui.common.RefreshOnResume
import com.example.securedialer.ui.common.tryStartActivity
import com.example.securedialer.ui.theme.GlassBackground
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    PHONE("Phone", Icons.Default.Phone),
    CONTACTS("Contacts", Icons.Default.Person),
    FAVOURITES("Favourites", Icons.Default.Star),
}

@Composable
fun DialerApp() {
    val context = LocalContext.current
    val dialerVm: DialerViewModel = viewModel()
    val recentsVm: RecentsViewModel = viewModel()
    val contactsVm: ContactsViewModel = viewModel()
    val contactsState by contactsVm.state.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage = remember(scope, snackbar) {
        fun(message: String) {
            scope.launch { snackbar.showSnackbar(message) }
        }
    }

    var tab by rememberSaveable { mutableStateOf(Tab.PHONE) }
    var dialpadOpen by rememberSaveable { mutableStateOf(false) }
    var selectedContactId by rememberSaveable { mutableStateOf<Long?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var recordingsOpen by rememberSaveable { mutableStateOf(false) }
    var askedOnLaunch by rememberSaveable { mutableStateOf(false) }

    val permissions = rememberDialerPermissionState(onResult = { dialerVm.onPermissionsResult() })

    // Ask once on first launch; per-tab prompts handle later retries / "open settings".
    LaunchedEffect(Unit) {
        if (!askedOnLaunch && permissions.missing.isNotEmpty()) {
            askedOnLaunch = true
            permissions.request()
        }
    }

    // Reload after returning from a call, the contact editor, or the permission dialog.
    RefreshOnResume {
        recentsVm.refresh()
        contactsVm.refresh()
    }

    LaunchedEffect(contactsVm) { contactsVm.messages.collect { showMessage(it) } }

    val selectedContact = remember(contactsState.all, selectedContactId) {
        contactsState.all.firstOrNull { it.id == selectedContactId }
    }

    BackHandler(enabled = dialpadOpen) { dialpadOpen = false }
    BackHandler(enabled = selectedContact != null) { selectedContactId = null }

    Box(Modifier.fillMaxSize()) {
        GlassBackground(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = { GlassNavigationBar(selected = tab, onSelect = { tab = it }) },
                floatingActionButton = {
                    when (tab) {
                        Tab.PHONE -> FloatingActionButton(
                            onClick = { dialpadOpen = true },
                            shape = CircleShape,
                            containerColor = MaterialTheme.glass.call,
                            contentColor = MaterialTheme.glass.onCall,
                        ) {
                            DialpadGlyph(
                                Modifier.size(26.dp),
                                color = MaterialTheme.glass.onCall,
                                description = "Open dialpad",
                            )
                        }
                        Tab.CONTACTS -> FloatingActionButton(
                            onClick = {
                                val insert = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                                if (!context.tryStartActivity(insert)) showMessage("No app available to add contacts")
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add new contact")
                        }
                        Tab.FAVOURITES -> Unit
                    }
                },
            ) { innerPadding ->
                Box(Modifier.padding(innerPadding)) {
                    when (tab) {
                        Tab.PHONE -> RecentsScreen(
                            viewModel = recentsVm,
                            permissions = permissions,
                            onSimCall = dialerVm::callWithSim,
                            onIpCall = dialerVm::placeIpCall,
                            onOpenSettings = { settingsOpen = true },
                        )
                        Tab.CONTACTS -> ContactsScreen(
                            viewModel = contactsVm,
                            permissions = permissions,
                            onOpenContact = { selectedContactId = it.id },
                        )
                        Tab.FAVOURITES -> FavouritesScreen(
                            viewModel = contactsVm,
                            permissions = permissions,
                            onCall = dialerVm::callNumber,
                            onOpenContact = { selectedContactId = it.id },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = dialpadOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            GlassBackground(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                DialerScreen(
                    viewModel = dialerVm,
                    onClose = { dialpadOpen = false },
                    modifier = Modifier.systemBarsPadding(),
                )
            }
        }

        AnimatedVisibility(
            visible = settingsOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            GlassBackground(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                SettingsScreen(
                    onBack = { settingsOpen = false },
                    onOpenRecordings = { recordingsOpen = true },
                    onMessage = showMessage,
                )
            }
        }

        AnimatedVisibility(
            visible = recordingsOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            GlassBackground(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                RecordingsScreen(onBack = { recordingsOpen = false }, onMessage = showMessage)
            }
        }

        if (selectedContact != null) {
            ContactDetailScreen(
                contact = selectedContact,
                onBack = { selectedContactId = null },
                onCall = dialerVm::callNumber,
                onToggleStar = { contactsVm.toggleStar(selectedContact) },
                onDelete = {
                    selectedContactId = null
                    contactsVm.delete(selectedContact)
                },
                onMessage = showMessage,
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 88.dp),
        )
    }

    DialerHost(viewModel = dialerVm, permissions = permissions, snackbar = snackbar)
}

@Composable
private fun GlassNavigationBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .glassSurface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                elevation = 16.dp,
            ),
    ) {
        NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
            Tab.entries.forEach { item ->
                NavigationBarItem(
                    selected = item == selected,
                    onClick = { onSelect(item) },
                    icon = { Icon(item.icon, contentDescription = null) },
                    label = { Text(item.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = cs.onPrimaryContainer,
                        selectedTextColor = cs.primary,
                        indicatorColor = cs.primaryContainer,
                        unselectedIconColor = cs.onSurfaceVariant,
                        unselectedTextColor = cs.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

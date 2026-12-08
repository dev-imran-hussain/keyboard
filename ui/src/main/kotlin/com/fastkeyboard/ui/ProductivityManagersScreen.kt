package com.fastkeyboard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fastkeyboard.core.model.ClipboardItem
import com.fastkeyboard.core.model.CustomShortcutItem
import com.fastkeyboard.core.model.DateFormatPreset
import com.fastkeyboard.core.model.QuickContactItem
import com.fastkeyboard.core.model.QuickContactType
import com.fastkeyboard.core.model.SnippetItem
import com.fastkeyboard.data.clipboard.ClipboardRepository
import com.fastkeyboard.data.preferences.SettingsRepository
import com.fastkeyboard.data.productivity.LocalGifRepository
import com.fastkeyboard.data.productivity.QuickContactRepository
import com.fastkeyboard.data.productivity.ShortcutRepository
import com.fastkeyboard.data.productivity.SnippetRepository
import kotlinx.coroutines.launch

private enum class ProductivityTab(val label: String) {
    CLIPBOARD("Clipboard"),
    SNIPPETS("Snippets & Shortcuts"),
    CONTACTS_DATES("Contacts & Dates"),
    GIFS("Local GIFs")
}

@Composable
fun ProductivityManagersScreen(
    settingsRepository: SettingsRepository,
    clipboardRepository: ClipboardRepository,
    snippetRepository: SnippetRepository,
    shortcutRepository: ShortcutRepository,
    quickContactRepository: QuickContactRepository,
    localGifRepository: LocalGifRepository,
    onShowMessage: (String) -> Unit
) {
    var subTab by remember { mutableStateOf(ProductivityTab.CLIPBOARD) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProductivityTab.entries.forEach { tab ->
                FilterChip(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (subTab) {
            ProductivityTab.CLIPBOARD -> ClipboardManagerSection(
                settingsRepository = settingsRepository,
                clipboardRepository = clipboardRepository,
                onShowMessage = onShowMessage
            )
            ProductivityTab.SNIPPETS -> SnippetsAndShortcutsSection(
                snippetRepository = snippetRepository,
                shortcutRepository = shortcutRepository,
                onShowMessage = onShowMessage
            )
            ProductivityTab.CONTACTS_DATES -> ContactsAndDateSection(
                settingsRepository = settingsRepository,
                quickContactRepository = quickContactRepository,
                onShowMessage = onShowMessage
            )
            ProductivityTab.GIFS -> LocalGifManagerSection(
                localGifRepository = localGifRepository,
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun ClipboardManagerSection(
    settingsRepository: SettingsRepository,
    clipboardRepository: ClipboardRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val clipPrefs = settings.clipboard
    val changeToken by clipboardRepository.changesSignal.collectAsState(initial = 0L)
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var pageLimit by remember { mutableIntStateOf(20) }
    var entries by remember { mutableStateOf<List<ClipboardItem>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var confirmClearAll by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, pageLimit, changeToken) {
        isLoading = true
        val loaded = clipboardRepository.loadPage(searchQuery, pageLimit + 1, offset = 0)
        hasMore = loaded.size > pageLimit
        entries = if (hasMore) loaded.take(pageLimit) else loaded
        isLoading = false
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Clipboard Settings & Retention", style = MaterialTheme.typography.titleMedium)
            SettingSwitchRow(
                title = "Enable Clipboard History",
                subtitle = "Stores non-sensitive clips copied while FastKeyboard is active",
                checked = clipPrefs.enabled,
                onCheckedChange = { enabled ->
                    settingsRepository.update { it.copy(clipboard = it.clipboard.copy(enabled = enabled)) }
                }
            )
            SettingSliderRow(
                title = "Max Unpinned Entries",
                valueLabel = "${clipPrefs.maxUnpinnedEntries}",
                value = clipPrefs.maxUnpinnedEntries.toFloat(),
                range = 10f..200f,
                onValueChange = { count ->
                    settingsRepository.update {
                        it.copy(clipboard = it.clipboard.copy(maxUnpinnedEntries = count.toInt()))
                    }
                }
            )
            SettingSliderRow(
                title = "Retention Window",
                valueLabel = if (clipPrefs.retentionDays == 0) "No age limit" else "${clipPrefs.retentionDays} days",
                value = clipPrefs.retentionDays.toFloat(),
                range = 0f..90f,
                onValueChange = { days ->
                    settingsRepository.update {
                        it.copy(clipboard = it.clipboard.copy(retentionDays = days.toInt()))
                    }
                }
            )
            Text(
                text = "Privacy note: Android restricts background clipboard access. FastKeyboard never uses Accessibility Service and ignores clips flagged sensitive (passwords/OTPs).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            clipboardRepository.clearUnpinned()
                            onShowMessage("Cleared unpinned clipboard entries")
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Unpinned")
                }
                OutlinedButton(
                    onClick = { confirmClearAll = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear All")
                }
            }
        }
    }

    OutlinedTextField(
        value = searchQuery,
        onValueChange = {
            searchQuery = it
            pageLimit = 20
        },
        label = { Text("Search clipboard history") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    if (isLoading && entries.isEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator()
        }
    } else if (entries.isEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (searchQuery.isBlank()) {
                    "No clipboard entries saved yet."
                } else {
                    "No clipboard entries match \"$searchQuery\"."
                },
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    } else {
        entries.forEach { item ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.content,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${(item.sizeBytes / 1024L).coerceAtLeast(1L)} KB${if (item.isPinned) " • Pinned" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        scope.launch {
                            clipboardRepository.setPinned(item.id, !item.isPinned)
                        }
                    }) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = if (item.isPinned) "Unpin" else "Pin",
                            tint = if (item.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        scope.launch {
                            clipboardRepository.deleteEntry(item.id)
                        }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete entry")
                    }
                }
            }
        }
        if (hasMore) {
            OutlinedButton(
                onClick = { pageLimit += 20 },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load More Entries")
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear Entire Clipboard?") },
            text = { Text("This removes both pinned and unpinned clipboard entries.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        clipboardRepository.clearAll()
                        confirmClearAll = false
                        onShowMessage("Cleared all clipboard history")
                    }
                }) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SnippetsAndShortcutsSection(
    snippetRepository: SnippetRepository,
    shortcutRepository: ShortcutRepository,
    onShowMessage: (String) -> Unit
) {
    val snippets by snippetRepository.snippets.collectAsState()
    val shortcuts by shortcutRepository.shortcuts.collectAsState()
    val scope = rememberCoroutineScope()

    var showSnippetDialog by remember { mutableStateOf(false) }
    var editSnippetId by remember { mutableStateOf(0L) }
    var snippetTitle by remember { mutableStateOf("") }
    var snippetCategory by remember { mutableStateOf("General") }
    var snippetContent by remember { mutableStateOf("") }

    var showShortcutDialog by remember { mutableStateOf(false) }
    var editShortcutId by remember { mutableStateOf(0L) }
    var shortcutTrigger by remember { mutableStateOf("") }
    var shortcutExpansion by remember { mutableStateOf("") }
    var shortcutConfirm by remember { mutableStateOf(true) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Text Snippets", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = {
                    editSnippetId = 0L
                    snippetTitle = ""
                    snippetCategory = "General"
                    snippetContent = ""
                    showSnippetDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Add")
                }
            }
            if (snippets.isEmpty()) {
                Text(
                    "Save frequently used messages or templates for 1-tap insertion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                snippets.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("${item.title} (${item.category})", style = MaterialTheme.typography.titleSmall)
                            Text(
                                item.content,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = {
                            editSnippetId = item.id
                            snippetTitle = item.title
                            snippetCategory = item.category
                            snippetContent = item.content
                            showSnippetDialog = true
                        }) { Text("Edit") }
                        IconButton(onClick = {
                            scope.launch { snippetRepository.delete(item.id) }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete snippet")
                        }
                    }
                }
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom Shortcuts", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = {
                    editShortcutId = 0L
                    shortcutTrigger = ""
                    shortcutExpansion = ""
                    shortcutConfirm = true
                    showShortcutDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Add")
                }
            }
            Text(
                "Example: trigger \"mymail\" -> your email address. Confirmation chip avoids accidental expansion.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (shortcuts.isEmpty()) {
                Text(
                    "No custom shortcuts added yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                shortcuts.forEach { sc ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${sc.trigger} → ${sc.expansion}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (sc.requireConfirm) "Tap chip to expand" else "Auto-expand on Space",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            editShortcutId = sc.id
                            shortcutTrigger = sc.trigger
                            shortcutExpansion = sc.expansion
                            shortcutConfirm = sc.requireConfirm
                            showShortcutDialog = true
                        }) { Text("Edit") }
                        IconButton(onClick = {
                            scope.launch { shortcutRepository.delete(sc.id) }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete shortcut")
                        }
                    }
                }
            }
        }
    }

    if (showSnippetDialog) {
        AlertDialog(
            onDismissRequest = { showSnippetDialog = false },
            title = { Text(if (editSnippetId == 0L) "New Snippet" else "Edit Snippet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = snippetTitle,
                        onValueChange = { snippetTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = snippetCategory,
                        onValueChange = { snippetCategory = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = snippetContent,
                        onValueChange = { snippetContent = it },
                        label = { Text("Snippet Text") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        snippetRepository.upsert(
                            SnippetItem(
                                id = editSnippetId,
                                title = snippetTitle,
                                content = snippetContent,
                                category = snippetCategory
                            )
                        ).onSuccess {
                            showSnippetDialog = false
                            onShowMessage("Saved snippet")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Failed to save snippet")
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSnippetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showShortcutDialog) {
        AlertDialog(
            onDismissRequest = { showShortcutDialog = false },
            title = { Text(if (editShortcutId == 0L) "New Custom Shortcut" else "Edit Shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shortcutTrigger,
                        onValueChange = { shortcutTrigger = it },
                        label = { Text("Trigger word (e.g., mymail)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = shortcutExpansion,
                        onValueChange = { shortcutExpansion = it },
                        label = { Text("Expansion text") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Require confirmation chip")
                        Switch(checked = shortcutConfirm, onCheckedChange = { shortcutConfirm = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        shortcutRepository.upsert(
                            CustomShortcutItem(
                                id = editShortcutId,
                                trigger = shortcutTrigger,
                                expansion = shortcutExpansion,
                                requireConfirm = shortcutConfirm
                            )
                        ).onSuccess {
                            showShortcutDialog = false
                            onShowMessage("Saved shortcut")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Invalid shortcut")
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showShortcutDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ContactsAndDateSection(
    settingsRepository: SettingsRepository,
    quickContactRepository: QuickContactRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val contacts by quickContactRepository.contacts.collectAsState()
    val scope = rememberCoroutineScope()

    var showDialog by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(QuickContactType.EMAIL) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Date & Time Formats", style = MaterialTheme.typography.titleMedium)
            Text("Date Format", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DateFormatPreset.ISO, DateFormatPreset.SLASH_DMY, DateFormatPreset.MEDIUM_DATE).forEach { p ->
                    FilterChip(
                        selected = settings.dateFormatPreset == p,
                        onClick = { settingsRepository.update { it.copy(dateFormatPreset = p) } },
                        label = { Text(p.label) }
                    )
                }
            }
            Text("Time Format", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DateFormatPreset.TIME_24, DateFormatPreset.TIME_12).forEach { p ->
                    FilterChip(
                        selected = settings.timeFormatPreset == p,
                        onClick = { settingsRepository.update { it.copy(timeFormatPreset = p) } },
                        label = { Text(p.label) }
                    )
                }
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quick Email & Phone", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = {
                    label = ""
                    value = ""
                    type = QuickContactType.EMAIL
                    showDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Add")
                }
            }
            Text(
                "User-entered entries only. FastKeyboard never accesses your system Contacts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (contacts.isEmpty()) {
                Text(
                    "No quick email or phone entries configured yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                contacts.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.label} (${item.entryType.name})", style = MaterialTheme.typography.titleSmall)
                            Text(item.value, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = {
                            scope.launch { quickContactRepository.delete(item.id) }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete entry")
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Add Quick Email / Phone") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickContactType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label (e.g., Work Email, Personal)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(if (type == QuickContactType.EMAIL) "Email address" else "Phone number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        quickContactRepository.upsert(
                            QuickContactItem(label = label, value = value, entryType = type)
                        ).onSuccess {
                            showDialog = false
                            onShowMessage("Saved quick entry")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Unable to save entry")
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LocalGifManagerSection(
    localGifRepository: LocalGifRepository,
    onShowMessage: (String) -> Unit
) {
    val gifs by localGifRepository.gifs.collectAsState()
    val scope = rememberCoroutineScope()
    var isImporting by remember { mutableStateOf(false) }

    val gifPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImporting = true
            scope.launch {
                val res = localGifRepository.importGif(uri)
                isImporting = false
                res.onSuccess {
                    onShowMessage("Imported ${it.displayName}")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Failed to import GIF")
                }
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Offline Local GIFs", style = MaterialTheme.typography.titleMedium)
            Text(
                "No online GIF service is used. Import local .gif files (max 8 MB each) to send in apps that support rich keyboard media (commitContent).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { gifPicker.launch(arrayOf("image/gif")) },
                enabled = !isImporting,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                }
                Text("Import Local GIF")
            }
        }
    }

    if (gifs.isEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                "No local GIFs imported yet.",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    } else {
        gifs.forEach { gif ->
            val kb = (gif.sizeBytes / 1024L).coerceAtLeast(1L)
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gif.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$kb KB • ${gif.mimeType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        scope.launch { localGifRepository.deleteGif(gif.id) }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete GIF")
                    }
                }
            }
        }
    }
}

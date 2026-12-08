package com.fastkeyboard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContactMail
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.fastkeyboard.ui.design.AdaptiveCenteredColumn
import com.fastkeyboard.ui.design.AdaptiveTwoPaneContent
import com.fastkeyboard.ui.design.ExpressiveSectionCard
import com.fastkeyboard.ui.design.ExpressiveSliderRow
import com.fastkeyboard.ui.design.ExpressiveSwitchRow
import com.fastkeyboard.ui.design.SectionHeader
import com.fastkeyboard.ui.design.StatePlaceholderCard
import com.fastkeyboard.ui.design.StatusPillBadge
import kotlinx.coroutines.launch

private enum class ProductivityTab(val label: String) {
    CLIPBOARD("Clipboard"),
    SNIPPETS("Snippets"),
    CONTACTS_DATES("Quick Info"),
    GIFS("GIFs")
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

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                ProductivityTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = subTab == tab,
                        onClick = { subTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, ProductivityTab.entries.size),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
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

    AdaptiveTwoPaneContent(
        primaryWeight = 0.44f,
        secondaryWeight = 0.56f,
        primaryContent = {
            ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                SectionHeader(
                    title = "Clipboard Policy & Retention",
                    subtitle = "Automatically ignores password fields, Incognito sessions, and Android 13+ sensitive clips."
                )
                ExpressiveSwitchRow(
                    title = "Enable Clipboard History",
                    subtitle = "Capture non-sensitive clips while FastKeyboard is active",
                    checked = clipPrefs.enabled,
                    onCheckedChange = { enabled ->
                        settingsRepository.update { it.copy(clipboard = it.clipboard.copy(enabled = enabled)) }
                    }
                )
                ExpressiveSliderRow(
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
                ExpressiveSliderRow(
                    title = "Retention Window",
                    valueLabel = if (clipPrefs.retentionDays == 0) "No limit" else "${clipPrefs.retentionDays}d",
                    value = clipPrefs.retentionDays.toFloat(),
                    range = 0f..90f,
                    onValueChange = { days ->
                        settingsRepository.update {
                            it.copy(clipboard = it.clipboard.copy(retentionDays = days.toInt()))
                        }
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                clipboardRepository.clearUnpinned()
                                onShowMessage("Cleared unpinned clipboard entries")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Clear Unpinned", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { confirmClearAll = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Clear All", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        secondaryContent = {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    pageLimit = 20
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                label = { Text("Search clipboard history") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            when {
                isLoading && entries.isEmpty() -> {
                    StatePlaceholderCard(
                        icon = Icons.Rounded.ContentPaste,
                        title = "Loading clipboard history",
                        description = "Reading encrypted local storage...",
                        isLoading = true
                    )
                }
                entries.isEmpty() -> {
                    StatePlaceholderCard(
                        icon = Icons.Rounded.ContentPaste,
                        title = if (searchQuery.isBlank()) "Clipboard vault is empty" else "No matching clips",
                        description = if (searchQuery.isBlank()) {
                            "Text you copy while FastKeyboard is active will appear here for fast pinning and pasting."
                        } else {
                            "No saved clips match \"$searchQuery\"."
                        },
                        actionLabel = if (searchQuery.isNotBlank()) "Clear Search" else null,
                        onActionClick = if (searchQuery.isNotBlank()) {
                            { searchQuery = "" }
                        } else null
                    )
                }
                else -> {
                    entries.forEach { item ->
                        ExpressiveSectionCard(
                            containerColor = if (item.isPinned) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            cornerRadius = 18.dp,
                            contentPadding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.content,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${(item.sizeBytes / 1024L).coerceAtLeast(1L)} KB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (item.isPinned) {
                                            StatusPillBadge(label = "Pinned", active = true)
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            clipboardRepository.setPinned(item.id, !item.isPinned)
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = if (item.isPinned) "Unpin clip" else "Pin clip",
                                        tint = if (item.isPinned) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { clipboardRepository.deleteEntry(item.id) }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete clip")
                                }
                            }
                        }
                    }

                    if (hasMore) {
                        OutlinedButton(
                            onClick = { pageLimit += 20 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Load More Entries")
                        }
                    }
                }
            }
        }
    )

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear Entire Clipboard?") },
            text = { Text("This permanently removes both pinned and unpinned clipboard entries.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        clipboardRepository.clearAll()
                        confirmClearAll = false
                        onShowMessage("Cleared all clipboard history")
                    }
                }) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnippetsAndShortcutsSection(
    snippetRepository: SnippetRepository,
    shortcutRepository: ShortcutRepository,
    onShowMessage: (String) -> Unit
) {
    val snippets by snippetRepository.snippets.collectAsState()
    val shortcuts by shortcutRepository.shortcuts.collectAsState()
    val scope = rememberCoroutineScope()

    var showSnippetSheet by remember { mutableStateOf(false) }
    var editSnippetId by remember { mutableStateOf(0L) }
    var snippetTitle by remember { mutableStateOf("") }
    var snippetCategory by remember { mutableStateOf("General") }
    var snippetContent by remember { mutableStateOf("") }

    var showShortcutSheet by remember { mutableStateOf(false) }
    var editShortcutId by remember { mutableStateOf(0L) }
    var shortcutTrigger by remember { mutableStateOf("") }
    var shortcutExpansion by remember { mutableStateOf("") }
    var shortcutConfirm by remember { mutableStateOf(true) }

    val openNewSnippet = {
        editSnippetId = 0L
        snippetTitle = ""
        snippetCategory = "General"
        snippetContent = ""
        showSnippetSheet = true
    }

    val openNewShortcut = {
        editShortcutId = 0L
        shortcutTrigger = ""
        shortcutExpansion = ""
        shortcutConfirm = true
        showShortcutSheet = true
    }

    AdaptiveTwoPaneContent(
        primaryContent = {
            ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                SectionHeader(
                    title = "Text Snippets",
                    subtitle = "Reusable templates for 1-tap insertion from the keyboard",
                    trailing = {
                        OutlinedButton(
                            onClick = openNewSnippet,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                )
                if (snippets.isEmpty()) {
                    StatePlaceholderCard(
                        icon = Icons.Rounded.Bolt,
                        title = "No snippets saved",
                        description = "Create reusable replies, addresses, or greetings for instant insertion.",
                        actionLabel = "Create Snippet",
                        onActionClick = openNewSnippet
                    )
                } else {
                    snippets.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${item.title} • ${item.category}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = item.content,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editSnippetId = item.id
                                        snippetTitle = item.title
                                        snippetCategory = item.category
                                        snippetContent = item.content
                                        showSnippetSheet = true
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit snippet")
                                }
                                IconButton(
                                    onClick = { scope.launch { snippetRepository.delete(item.id) } },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete snippet")
                                }
                            }
                        }
                    }
                }
            }
        },
        secondaryContent = {
            ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                SectionHeader(
                    title = "Custom Shortcuts",
                    subtitle = "Type a trigger like \"mymail\" to expand into a full phrase or email",
                    trailing = {
                        OutlinedButton(
                            onClick = openNewShortcut,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                )
                if (shortcuts.isEmpty()) {
                    StatePlaceholderCard(
                        icon = Icons.Rounded.Bolt,
                        title = "No custom shortcuts",
                        description = "Add triggers with optional confirmation chips to prevent accidental expansions.",
                        actionLabel = "Add Shortcut",
                        onActionClick = openNewShortcut
                    )
                } else {
                    shortcuts.forEach { sc ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${sc.trigger} → ${sc.expansion}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (sc.requireConfirm) "Tap suggestion chip to expand" else "Auto-expand on Space",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editShortcutId = sc.id
                                        shortcutTrigger = sc.trigger
                                        shortcutExpansion = sc.expansion
                                        shortcutConfirm = sc.requireConfirm
                                        showShortcutSheet = true
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit shortcut")
                                }
                                IconButton(
                                    onClick = { scope.launch { shortcutRepository.delete(sc.id) } },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete shortcut")
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    if (showSnippetSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSnippetSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(title = if (editSnippetId == 0L) "New Snippet" else "Edit Snippet")
                OutlinedTextField(
                    value = snippetTitle,
                    onValueChange = { snippetTitle = it },
                    label = { Text("Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = snippetCategory,
                    onValueChange = { snippetCategory = it },
                    label = { Text("Category") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = snippetContent,
                    onValueChange = { snippetContent = it },
                    label = { Text("Snippet Text") },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showSnippetSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            scope.launch {
                                snippetRepository.upsert(
                                    SnippetItem(
                                        id = editSnippetId,
                                        title = snippetTitle,
                                        content = snippetContent,
                                        category = snippetCategory
                                    )
                                ).onSuccess {
                                    showSnippetSheet = false
                                    onShowMessage("Saved snippet")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Failed to save snippet")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Save") }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showShortcutSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showShortcutSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(title = if (editShortcutId == 0L) "New Custom Shortcut" else "Edit Shortcut")
                OutlinedTextField(
                    value = shortcutTrigger,
                    onValueChange = { shortcutTrigger = it },
                    label = { Text("Trigger word (e.g., mymail)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortcutExpansion,
                    onValueChange = { shortcutExpansion = it },
                    label = { Text("Expansion text") },
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                ExpressiveSwitchRow(
                    title = "Require confirmation chip",
                    subtitle = "Tap suggestion chip to expand instead of auto-expanding on Space",
                    checked = shortcutConfirm,
                    onCheckedChange = { shortcutConfirm = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showShortcutSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            scope.launch {
                                shortcutRepository.upsert(
                                    CustomShortcutItem(
                                        id = editShortcutId,
                                        trigger = shortcutTrigger,
                                        expansion = shortcutExpansion,
                                        requireConfirm = shortcutConfirm
                                    )
                                ).onSuccess {
                                    showShortcutSheet = false
                                    onShowMessage("Saved shortcut")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Invalid shortcut")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Save") }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ContactsAndDateSection(
    settingsRepository: SettingsRepository,
    quickContactRepository: QuickContactRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
    val contacts by quickContactRepository.contacts.collectAsState()
    val scope = rememberCoroutineScope()

    var showContactSheet by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(QuickContactType.EMAIL) }

    val openAddContact = {
        label = ""
        value = ""
        type = QuickContactType.EMAIL
        showContactSheet = true
    }

    AdaptiveTwoPaneContent(
        primaryContent = {
            ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                SectionHeader(
                    title = "Date & Time Presets",
                    subtitle = "Used for 1-tap timestamp insertion inside the Snippets panel"
                )
                Text("Date Format", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(DateFormatPreset.ISO, DateFormatPreset.SLASH_DMY, DateFormatPreset.MEDIUM_DATE).forEach { p ->
                        FilterChip(
                            selected = settings.dateFormatPreset == p,
                            onClick = { settingsRepository.update { it.copy(dateFormatPreset = p) } },
                            label = { Text(p.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Text("Time Format", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(DateFormatPreset.TIME_24, DateFormatPreset.TIME_12).forEach { p ->
                        FilterChip(
                            selected = settings.timeFormatPreset == p,
                            onClick = { settingsRepository.update { it.copy(timeFormatPreset = p) } },
                            label = { Text(p.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        secondaryContent = {
            ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                SectionHeader(
                    title = "Quick Email & Phone",
                    subtitle = "User-entered values only; FastKeyboard never accesses your system Contacts.",
                    trailing = {
                        OutlinedButton(
                            onClick = openAddContact,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                )
                if (contacts.isEmpty()) {
                    StatePlaceholderCard(
                        icon = Icons.Rounded.ContactMail,
                        title = "No quick contacts configured",
                        description = "Store your work email or phone number locally for 1-tap pasting without granting Contacts permission.",
                        actionLabel = "Add Email or Phone",
                        onActionClick = openAddContact
                    )
                } else {
                    contacts.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.label} • ${item.entryType.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = item.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { scope.launch { quickContactRepository.delete(item.id) } },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete contact entry")
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    if (showContactSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showContactSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(title = "Add Quick Email or Phone")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    QuickContactType.entries.forEachIndexed { idx, t ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = { type = t },
                            shape = SegmentedButtonDefaults.itemShape(idx, QuickContactType.entries.size),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(t.name)
                        }
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (e.g., Work Email, Personal)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(if (type == QuickContactType.EMAIL) "Email address" else "Phone number") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showContactSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            scope.launch {
                                quickContactRepository.upsert(
                                    QuickContactItem(label = label, value = value, entryType = type)
                                ).onSuccess {
                                    showContactSheet = false
                                    onShowMessage("Saved quick entry")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Unable to save entry")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Save") }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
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

    AdaptiveCenteredColumn {
        ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            SectionHeader(
                title = "Offline Local GIF Vault",
                subtitle = "No online GIF API is queried. Import local .gif files (max 8 MB each) to send in apps supporting rich keyboard media."
            )
            Button(
                onClick = { gifPicker.launch(arrayOf("image/gif")) },
                enabled = !isImporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Import Local GIF")
            }
        }

        if (gifs.isEmpty()) {
            StatePlaceholderCard(
                icon = Icons.Rounded.GifBox,
                title = "No local GIFs imported yet",
                description = "Tap below to choose a .gif file from your device storage.",
                actionLabel = "Import from Device",
                onActionClick = { gifPicker.launch(arrayOf("image/gif")) }
            )
        } else {
            gifs.forEach { gif ->
                val kb = (gif.sizeBytes / 1024L).coerceAtLeast(1L)
                ExpressiveSectionCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    cornerRadius = 18.dp,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                        IconButton(
                            onClick = { scope.launch { localGifRepository.deleteGif(gif.id) } },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete GIF")
                        }
                    }
                }
            }
        }
    }
}

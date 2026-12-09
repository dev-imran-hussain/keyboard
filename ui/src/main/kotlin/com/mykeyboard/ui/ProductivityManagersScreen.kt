package com.mykeyboard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import com.mykeyboard.ui.design.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mykeyboard.core.model.ClipboardItem
import com.mykeyboard.core.model.CustomShortcutItem
import com.mykeyboard.core.model.DateFormatPreset
import com.mykeyboard.core.model.QuickContactItem
import com.mykeyboard.core.model.QuickContactType
import com.mykeyboard.core.model.SnippetItem
import com.mykeyboard.data.clipboard.ClipboardRepository
import com.mykeyboard.data.preferences.SettingsRepository
import com.mykeyboard.data.productivity.AnimatedGifView
import com.mykeyboard.data.productivity.LocalGifRepository
import com.mykeyboard.data.productivity.QuickContactRepository
import com.mykeyboard.data.productivity.ShortcutRepository
import com.mykeyboard.data.productivity.SnippetRepository
import com.mykeyboard.ui.design.AdaptiveCenteredColumn
import com.mykeyboard.ui.design.AdaptiveTwoPaneContent
import com.mykeyboard.ui.design.ExpressiveSectionCard
import com.mykeyboard.ui.design.ExpressiveSliderRow
import com.mykeyboard.ui.design.ExpressiveSwitchRow
import com.mykeyboard.ui.design.SectionHeader
import com.mykeyboard.ui.design.StatePlaceholderCard
import com.mykeyboard.ui.design.StatusPillBadge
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
                settingsRepository = settingsRepository,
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
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingDeleteItem by remember { mutableStateOf<ClipboardItem?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var confirmClearUnpinned by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, pageLimit, changeToken) {
        isLoading = true
        val loaded = clipboardRepository.loadPage(searchQuery, pageLimit + 1, offset = 0)
        hasMore = loaded.size > pageLimit
        entries = if (hasMore) loaded.take(pageLimit) else loaded
        val validIds = entries.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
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
                    subtitle = "Capture non-sensitive clips while Mykeyboard is active",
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
                        onClick = { confirmClearUnpinned = true },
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
                        icon = AppIcons.ContentPaste,
                        title = "Loading clipboard history",
                        description = "Reading encrypted local storage...",
                        isLoading = true
                    )
                }
                entries.isEmpty() -> {
                    StatePlaceholderCard(
                        icon = AppIcons.ContentPaste,
                        title = if (searchQuery.isBlank()) "Clipboard vault is empty" else "No matching clips",
                        description = if (searchQuery.isBlank()) {
                            "Text you copy while Mykeyboard is active will appear here for fast pinning and pasting."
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
                    if (entries.isNotEmpty()) {
                        val allSelected = entries.isNotEmpty() && selectedIds.size == entries.size
                        ExpressiveSectionCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                            cornerRadius = 16.dp,
                            contentPadding = 10.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Checkbox(
                                        checked = allSelected,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) entries.map { it.id }.toSet() else emptySet()
                                        }
                                    )
                                    Text(
                                        text = if (selectedIds.isEmpty()) {
                                            "Select clips (${entries.size})"
                                        } else {
                                            "${selectedIds.size} selected"
                                        },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                if (selectedIds.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { selectedIds = emptySet() },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Clear", maxLines = 1)
                                    }
                                    Button(
                                        onClick = { confirmDeleteSelected = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Delete (${selectedIds.size})", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    entries.forEach { item ->
                        val isSelected = item.id in selectedIds
                        ExpressiveSectionCard(
                            containerColor = when {
                                isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                item.isPinned -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            cornerRadius = 18.dp,
                            contentPadding = 12.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + item.id
                                        } else {
                                            selectedIds - item.id
                                        }
                                    }
                                )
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
                                Surface(
                                    shape = CircleShape,
                                    color = if (item.isPinned) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                clipboardRepository.setPinned(item.id, !item.isPinned)
                                            }
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.PushPin,
                                            contentDescription = if (item.isPinned) "Unpin clip" else "Pin clip",
                                            tint = if (item.isPinned) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { pendingDeleteItem = item },
                                    modifier = Modifier.size(44.dp)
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

    if (confirmDeleteSelected) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("Delete $count Selected Clip${if (count == 1) "" else "s"}?") },
            text = {
                Text("Warning: This will permanently delete the $count selected clipboard entr${if (count == 1) "y" else "ies"}, including any pinned clips in your selection.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedIds.toList()
                        scope.launch {
                            toDelete.forEach { id -> clipboardRepository.deleteEntry(id) }
                            selectedIds = emptySet()
                            confirmDeleteSelected = false
                            onShowMessage("Deleted $count selected clip${if (count == 1) "" else "s"}")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearUnpinned) {
        AlertDialog(
            onDismissRequest = { confirmClearUnpinned = false },
            title = { Text("Warning: Clear Unpinned Clips?") },
            text = {
                Text("This permanently deletes all unpinned clipboard entries. Your pinned clips will remain safe.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            clipboardRepository.clearUnpinned()
                            selectedIds = emptySet()
                            confirmClearUnpinned = false
                            onShowMessage("Cleared unpinned clipboard entries")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Clear Unpinned") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearUnpinned = false }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteItem?.let { targetItem ->
        val previewSnippet = targetItem.content.trim().let { raw ->
            if (raw.length > 80) "${raw.take(80)}…" else raw
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Warning: Delete Clipboard Entry?") },
            text = {
                Text(
                    buildString {
                        append("This will permanently delete ")
                        if (targetItem.isPinned) append("this pinned clip:\n\n") else append("this saved clip:\n\n")
                        append("\"$previewSnippet\"")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            clipboardRepository.deleteEntry(targetItem.id)
                            selectedIds = selectedIds - targetItem.id
                            pendingDeleteItem = null
                            onShowMessage("Deleted clipboard entry")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Warning: Delete All Clipboard History?") },
            text = {
                Text("This action cannot be undone. Every saved clip, including all pinned clips, will be permanently deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            clipboardRepository.clearAll()
                            selectedIds = emptySet()
                            confirmClearAll = false
                            onShowMessage("Cleared all clipboard history")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SnippetsAndShortcutsSection(
    settingsRepository: SettingsRepository,
    snippetRepository: SnippetRepository,
    shortcutRepository: ShortcutRepository,
    onShowMessage: (String) -> Unit
) {
    val settings by settingsRepository.settings.collectAsState()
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
    var shortcutConfirm by remember { mutableStateOf(false) }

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
        shortcutConfirm = false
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
                        icon = AppIcons.Bolt,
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
                    subtitle = "Type a trigger like \"mymail\" or \"@home\" to expand into a full phrase or email",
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
                Text(
                    text = "Shortcut Suggestion Highlight Color",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val highlightOptions = listOf(
                    "Amber Gold" to 0xFFFFB300.toInt(),
                    "Electric Cyan" to 0xFF00E5FF.toInt(),
                    "Emerald Mint" to 0xFF00E676.toInt(),
                    "Coral Rose" to 0xFFFF5277.toInt(),
                    "Royal Violet" to 0xFFB388FF.toInt()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    highlightOptions.forEach { (label, argb) ->
                        FilterChip(
                            selected = settings.toolbar.shortcutHighlightColor == argb,
                            onClick = {
                                settingsRepository.update { cur ->
                                    cur.copy(toolbar = cur.toolbar.copy(shortcutHighlightColor = argb))
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .background(Color(argb), CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 42.dp)
                        )
                    }
                }
                val activeShortcutColor = Color(settings.toolbar.shortcutHighlightColor)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = activeShortcutColor.copy(alpha = 0.20f),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, activeShortcutColor.copy(alpha = 0.85f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Top Bar Preview: mymail → example@mykeyboard.app",
                        color = activeShortcutColor,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                if (shortcuts.isEmpty()) {
                    StatePlaceholderCard(
                        icon = AppIcons.Bolt,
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
                    subtitle = "User-entered values only; Mykeyboard never accesses your system Contacts.",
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
                        icon = AppIcons.ContactMail,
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
    var confirmClearAllGifs by remember { mutableStateOf(false) }

    val gifPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isImporting = true
            scope.launch {
                var importedCount = 0
                var lastError: String? = null
                for (uri in uris) {
                    localGifRepository.importGif(uri).onSuccess {
                        importedCount++
                    }.onFailure { err ->
                        lastError = err.message ?: "Failed to import GIF"
                    }
                }
                isImporting = false
                if (importedCount > 0) {
                    onShowMessage("Imported $importedCount GIF${if (importedCount == 1) "" else "s"}")
                } else if (lastError != null) {
                    onShowMessage(lastError!!)
                }
            }
        }
    }

    AdaptiveCenteredColumn {
        ExpressiveSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            SectionHeader(
                title = "Offline Local GIF Vault",
                subtitle = "No online GIF API is queried. Select one or multiple local .gif files (max 8 MB each) to play and send offline."
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { gifPicker.launch(arrayOf("image/gif")) },
                    enabled = !isImporting,
                    modifier = Modifier
                        .weight(1f)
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
                    Text("Import Multiple GIFs", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (gifs.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { confirmClearAllGifs = true },
                        enabled = !isImporting,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear All", maxLines = 1)
                    }
                }
            }
        }

        if (gifs.isEmpty()) {
            StatePlaceholderCard(
                icon = AppIcons.GifBox,
                title = "No local GIFs imported yet",
                description = "Use the Import Multiple GIFs button above to choose .gif files from your device storage."
            )
        } else {
            val cols = 2
            val chunkedGifs = gifs.chunked(cols)
            chunkedGifs.forEach { rowGifs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (c in 0 until cols) {
                        val gif = rowGifs.getOrNull(c)
                        if (gif != null) {
                            val kb = (gif.sizeBytes / 1024L).coerceAtLeast(1L)
                            val gifFile = remember(gif.filePath) {
                                localGifRepository.resolveGifFile(gif.filePath)
                            }
                            ExpressiveSectionCard(
                                modifier = Modifier.weight(1f),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                cornerRadius = 18.dp,
                                contentPadding = 10.dp
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        AnimatedGifView(ctx, cornerRadiusDp = 12f)
                                    },
                                    update = { view ->
                                        view.setGifFile(gifFile)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(126.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = gif.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$kb KB • GIF",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { scope.launch { localGifRepository.deleteGif(gif.id) } },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete GIF")
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAllGifs) {
        val total = gifs.size
        AlertDialog(
            onDismissRequest = { confirmClearAllGifs = false },
            title = { Text("Warning: Clear All GIFs?") },
            text = {
                Text("This permanently deletes all $total imported GIF file${if (total == 1) "" else "s"} from your local Mykeyboard vault.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            localGifRepository.clearAll()
                            confirmClearAllGifs = false
                            onShowMessage("Cleared all local GIFs")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAllGifs = false }) { Text("Cancel") }
            }
        )
    }
}

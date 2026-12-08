package com.fastkeyboard.data.productivity

import com.fastkeyboard.core.model.ClipboardPreferences
import com.fastkeyboard.core.model.CustomShortcutItem
import com.fastkeyboard.core.model.SnippetItem
import com.fastkeyboard.data.clipboard.InMemoryClipboardRepository
import com.fastkeyboard.data.preferences.InMemorySettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductivityRepositoriesTest {

    @Test
    fun `clipboard deduplicates by hash, paginates, and prunes only unpinned entries`() = runTest {
        val settings = InMemorySettingsRepository()
        settings.update {
            it.copy(clipboard = ClipboardPreferences(enabled = true, maxUnpinnedEntries = 10))
        }
        val repo = InMemoryClipboardRepository(settings)

        // Insert 12 unique entries -> keeps 10 unpinned
        for (i in 1..12) {
            repo.saveEntry("clip_$i")
        }
        val firstPage = repo.loadPage("", limit = 5, offset = 0)
        assertEquals(5, firstPage.size)

        // Pin oldest remaining entry and add duplicate of clip_12
        val pageAll = repo.loadPage("", limit = 20, offset = 0)
        assertEquals(10, pageAll.size)
        val pinnedTarget = pageAll.last()
        repo.setPinned(pinnedTarget.id, true)
        repo.saveEntry("clip_12") // duplicate should not increase count

        val afterDup = repo.loadPage("", limit = 20, offset = 0)
        assertEquals(10, afterDup.size)
        assertTrue(afterDup.first().isPinned) // pinned items sort first

        // Search filter
        val filtered = repo.loadPage("clip_11", limit = 10, offset = 0)
        assertEquals(1, filtered.size)
        assertEquals("clip_11", filtered.first().content)

        // Clear unpinned retains pinned entry
        repo.clearUnpinned()
        val afterClearUnpinned = repo.loadPage("", limit = 10, offset = 0)
        assertEquals(1, afterClearUnpinned.size)
        assertEquals(pinnedTarget.id, afterClearUnpinned.first().id)
    }

    @Test
    fun `custom shortcuts validate single-word trigger and match case-insensitively`() = runTest {
        val shortcutRepo = InMemoryShortcutRepository()
        val snippetRepo = InMemorySnippetRepository()

        val invalid = shortcutRepo.upsert(CustomShortcutItem(trigger = "my mail", expansion = "a@b.com"))
        assertTrue(invalid.isFailure)

        val valid = shortcutRepo.upsert(CustomShortcutItem(trigger = "MyMail", expansion = "user@example.com"))
        assertTrue(valid.isSuccess)
        assertEquals("user@example.com", shortcutRepo.findMatchingTrigger("mymail")?.expansion)
        assertNull(shortcutRepo.findMatchingTrigger("mymail2"))

        val snippetId = snippetRepo.upsert(SnippetItem(title = "Address", content = "221B Baker St", category = "Personal")).getOrThrow()
        assertEquals(1, snippetRepo.snippets.value.size)

        // Deleting a snippet with id 1 must not delete shortcut with id 1
        snippetRepo.delete(snippetId)
        assertEquals(0, snippetRepo.snippets.value.size)
        assertEquals(1, shortcutRepo.shortcuts.value.size)
    }

    @Test
    fun `emoji search, kaomoji catalog, and usage tracking work offline`() = runTest {
        val namasteMatches = EmojiCatalog.search("namaste")
        assertTrue(namasteMatches.any { it.glyph == "🙏" })
        assertTrue(KaomojiAndSymbolsCatalog.itemsByGroup[SymbolGroup.CURRENCY].orEmpty().contains("₹"))

        val emojiRepo = InMemoryEmojiUsageRepository()
        emojiRepo.recordUsage("🙏")
        emojiRepo.recordUsage("🔥")
        emojiRepo.recordUsage("🙏")

        val frequent = emojiRepo.observeFrequentEmojis().first()
        assertEquals("🙏", frequent.first())

        emojiRepo.clearHistory()
        assertFalse(emojiRepo.observeRecentEmojis().first().contains("🙏"))
    }
}

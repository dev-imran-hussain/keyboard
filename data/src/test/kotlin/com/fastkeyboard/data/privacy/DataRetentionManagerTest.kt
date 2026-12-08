package com.fastkeyboard.data.privacy

import com.fastkeyboard.core.coroutines.DispatcherProvider
import com.fastkeyboard.core.model.ClipboardPreferences
import com.fastkeyboard.data.clipboard.InMemoryClipboardRepository
import com.fastkeyboard.data.preferences.InMemorySettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataRetentionManagerTest {

    private val testDispatchers = object : DispatcherProvider {
        override val mainImmediate: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun `retention manager prunes, clears unpinned preserving pins, and wipes all`() = runTest {
        val settings = InMemorySettingsRepository()
        val clipboard = InMemoryClipboardRepository(settings)
        val retention = DataRetentionManager(clipboard, testDispatchers)

        clipboard.saveEntry("Pinned Secret Note")
        val firstId = clipboard.loadPage("", 20, 0).first().id
        clipboard.setPinned(firstId, true)
        repeat(12) { idx ->
            clipboard.saveEntry("Temporary Item $idx")
        }

        settings.update {
            it.copy(clipboard = ClipboardPreferences(enabled = true, maxUnpinnedEntries = 10, retentionDays = 30))
        }
        retention.enforceRetentionPolicies()

        val afterPrune = clipboard.loadPage("", 20, 0)
        assertEquals(11, afterPrune.size)
        assertTrue(afterPrune.any { it.isPinned && it.content == "Pinned Secret Note" })

        retention.clearUnpinnedClipboardHistory()
        val afterClearUnpinned = clipboard.loadPage("", 20, 0)
        assertEquals(1, afterClearUnpinned.size)
        assertEquals("Pinned Secret Note", afterClearUnpinned.first().content)

        retention.wipeAllClipboardHistory()
        assertTrue(clipboard.loadPage("", 10, 0).isEmpty())
    }
}

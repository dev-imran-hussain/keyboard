package com.mykeyboard.data.privacy

import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.data.clipboard.ClipboardRepository
import kotlinx.coroutines.withContext

/**
 * Enforces user-configured local data retention limits and explicit privacy wipe operations.
 * Runs exclusively on I/O dispatchers and never touches the IME typing Fast Path.
 */
class DataRetentionManager(
    private val clipboardRepository: ClipboardRepository,
    private val dispatchers: DispatcherProvider
) {
    suspend fun enforceRetentionPolicies() = withContext(dispatchers.io) {
        clipboardRepository.pruneBySettings()
    }

    suspend fun clearUnpinnedClipboardHistory() = withContext(dispatchers.io) {
        clipboardRepository.clearUnpinned()
    }

    suspend fun wipeAllClipboardHistory() = withContext(dispatchers.io) {
        clipboardRepository.clearAll()
    }
}

package com.mykeyboard.ime.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.UserManager
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.data.clipboard.ClipboardRepository
import com.mykeyboard.privacy.PrivacyController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Listens for clipboard changes strictly while the IME service is active and unlocked,
 * respecting Incognito mode, password fields, and Android 13+ EXTRA_IS_SENSITIVE flags.
 */
class ClipboardMonitor(
    context: Context,
    private val clipboardRepository: ClipboardRepository,
    private val privacyController: PrivacyController,
    dispatchers: DispatcherProvider,
    /**
     * Invoked (on a background thread) when a new clip cannot be stored without
     * evicting an older one — i.e. the user's clipboard limit is already reached.
     * The receiver decides what to tell the user and how to persist the text.
     */
    private val onClipboardAtLimit: ((String) -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val clipboardManager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private var registered = false

    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrentClip()
    }

    fun start() {
        if (registered) return
        val cm = clipboardManager ?: return
        runCatching {
            cm.addPrimaryClipChangedListener(listener)
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        clipboardManager?.let { cm ->
            runCatching { cm.removePrimaryClipChangedListener(listener) }
        }
        registered = false
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    private fun captureCurrentClip() {
        if (!isUserUnlocked()) return
        if (!privacyController.activePolicy.value.allowClipboardCapture) return

        val cm = clipboardManager ?: return
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return
        if (clip.itemCount <= 0) return

        val desc = clip.description
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && desc != null) {
            val isSensitive = desc.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
            if (isSensitive) return
        }

        val item = clip.getItemAt(0) ?: return
        val text = runCatching { item.coerceToText(appContext)?.toString() }.getOrNull() ?: return
        if (text.isBlank()) return

        val contentType = if (!item.htmlText.isNullOrBlank()) "HTML_TEXT" else "TEXT"
        scope.launch {
            if (clipboardRepository.canAcceptWithoutEvicting(text)) {
                clipboardRepository.saveEntry(content = text, contentType = contentType)
            } else {
                // Clipboard is full at the user's limit — let the service notify the
                // user (increase limit / clear old clips) and hold the text.
                onClipboardAtLimit?.invoke(text)
            }
        }
    }

    private fun isUserUnlocked(): Boolean {
        val um = appContext.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }
}

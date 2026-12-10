package com.mykeyboard.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import com.mykeyboard.data.coroutines.DefaultDispatcherProvider
import com.mykeyboard.data.preferences.DataStoreSettingsRepository

/**
 * First-run onboarding popup. Launched by KeyboardService the very first time the
 * keyboard becomes active for typing after install. Shows an attractive
 * "Customize your keyboard" dialog with two actions:
 *  - Customize → opens the app (settings) and dismisses
 *  - Later → simply dismisses
 *
 * The "shown once" flag is persisted only after the dialog is actually visible,
 * so a failed launch retries on the next keyboard session.
 */
class CustomizePromptActivity : Activity() {

    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val promptDialog = AlertDialog.Builder(this)
            .setTitle("✨ Customize your keyboard")
            .setMessage(
                "Make it yours! Pick themes, stylish fonts, top bar colors, " +
                    "key sizes, Feature Hub sizing and smart AI suggestions in the app.\n\n" +
                    "Tap Customize to open settings, or Later to start typing right away."
            )
            .setPositiveButton("Customize") { _, _ ->
                openSettingsTab("themes")
                finish()
            }
            .setNegativeButton("Later") { _, _ ->
                finish()
            }
            .setCancelable(true)
            .setOnCancelListener { finish() }
            .create()
        dialog = promptDialog
        promptDialog.show()
        // Persist only now — if show() failed nothing is written and we retry later.
        markPromptShown()
    }

    override fun onDestroy() {
        val current = dialog
        dialog = null
        runCatching {
            if (current?.isShowing == true) current.dismiss()
        }
        super.onDestroy()
    }

    private fun markPromptShown() {
        val repository = (applicationContext as? SettingsDependenciesProvider)
            ?.provideSettingsDependencies()?.settingsRepository
            ?: DataStoreSettingsRepository(this, DefaultDispatcherProvider())
        runCatching {
            repository.update { it.copy(customizePromptShown = true) }
        }
    }

    private fun openSettingsTab(tab: String) {
        runCatching {
            startActivity(
                Intent().apply {
                    setClassName(packageName, "com.mykeyboard.ui.SettingsActivity")
                    putExtra("extra_start_tab", tab)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
            )
        }
    }
}

package com.mykeyboard.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mykeyboard.data.coroutines.DefaultDispatcherProvider
import com.mykeyboard.data.preferences.DataStoreSettingsRepository
import com.mykeyboard.ui.design.MykeyboardTheme

/**
 * First-run onboarding popup. Launched by KeyboardService the very first time the
 * keyboard becomes active for typing after install. Uses the app's own design
 * system (MykeyboardTheme shapes/colors, M3 card + pill actions):
 *  - Customize → opens the app (settings) and dismisses
 *  - Later → simply dismisses
 *
 * The "shown once" flag is persisted only after the activity starts, so a failed
 * launch retries on the next keyboard session.
 */
class CustomizePromptActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        markPromptShown()
        setContent {
            MykeyboardTheme {
                CustomizePromptUi(
                    onCustomize = {
                        openSettingsTab("themes")
                        finish()
                    },
                    onLater = { finish() }
                )
            }
        }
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

@Composable
private fun CustomizePromptUi(
    onCustomize: () -> Unit,
    onLater: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onLater),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .padding(horizontal = 24.dp)
                .clickable { /* consume taps — dismiss only via scrim or buttons */ }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "✨",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Customize your keyboard",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pick themes, stylish fonts, top bar colors, key sizes, " +
                        "Feature Hub sizing and smart AI suggestions — all in one place.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(onClick = onLater) {
                        Text("Later")
                    }
                    Button(onClick = onCustomize) {
                        Text("Customize")
                    }
                }
            }
        }
    }
}

package com.fastkeyboard.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Lightweight translucent Activity invoked only when the user taps Voice Typing
 * inside InputMethodService and RECORD_AUDIO has not yet been granted.
 */
class PermissionProxyActivity : ComponentActivity() {

    private val requestMicLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(this, "Microphone granted — tap Mic again to dictate.", Toast.LENGTH_SHORT).show()
        } else {
            val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
            if (!canAskAgain) {
                Toast.makeText(
                    this,
                    "Microphone permission denied. Enable Microphone in App Settings for voice typing.",
                    Toast.LENGTH_LONG
                ).show()
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                        }
                    )
                }
            } else {
                Toast.makeText(
                    this,
                    "Microphone permission is required only when you tap Voice Typing.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            finish()
        } else {
            requestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

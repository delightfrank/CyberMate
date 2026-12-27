package com.cybermate.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.ThemeMode
import com.cybermate.app.ui.MainScreen
import com.cybermate.app.ui.theme.CyberMateTheme

class MainActivity : ComponentActivity() {
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled in permission center */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val app = application as CyberMateApp
        if (savedInstanceState == null) {
            handleIncomingIntent(intent, app)
        }
        setContent {
            val config by app.settingsRepository.configFlow.collectAsState(initial = ApiConfig())
            val systemDark = isSystemInDarkTheme()
            val isDark = when (config.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            CyberMateTheme(themeMode = config.themeMode, themeSkin = config.themeSkin) {
                MainScreen(app = app)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val app = application as? CyberMateApp ?: return
        handleIncomingIntent(intent, app)
    }

    private fun handleIncomingIntent(intent: Intent?, app: CyberMateApp) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_PERMISSIONS, false)) {
            app.emitIncomingShare(IncomingSharePayload(openPermissionsTab = true))
            return
        }
        val action = intent.action
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
        val extraText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
        val combinedText = listOf(subject, extraText).filter { it.isNotBlank() }.distinct().joinToString("\n")

        when (action) {
            Intent.ACTION_SEND -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val imageUris = if (uri != null && (intent.type?.startsWith("image/") == true || intent.type.isNullOrBlank())) {
                    listOf(uri)
                } else {
                    emptyList()
                }
                if (combinedText.isNotBlank() || imageUris.isNotEmpty()) {
                    app.emitIncomingShare(IncomingSharePayload(text = combinedText, imageUris = imageUris))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris: List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
                if (combinedText.isNotBlank() || uris.isNotEmpty()) {
                    app.emitIncomingShare(IncomingSharePayload(text = combinedText, imageUris = uris.take(4)))
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null && (intent.type?.startsWith("image/") == true || intent.type.isNullOrBlank())) {
                    app.emitIncomingShare(IncomingSharePayload(text = combinedText, imageUris = listOf(uri)))
                }
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_PERMISSIONS = "extra_open_permissions"
    }
}

package com.example.podsdroid

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.example.podsdroid.ui.PodsApp
import com.example.podsdroid.ui.PodsDroidTheme

class MainActivity : ComponentActivity() {
    private val viewModel: PodsViewModel by viewModels()

    private val requiredPermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val allGranted = requiredPermissions.all { perm ->
            results[perm] == true || hasPermission(perm)
        }
        viewModel.onPermissionsResult(allGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val initiallyGranted = arePermissionsGranted()
        viewModel.onPermissionsResult(initiallyGranted)
        if (!initiallyGranted) {
            val toRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requiredPermissions + Manifest.permission.POST_NOTIFICATIONS
            } else {
                requiredPermissions
            }
            permissionLauncher.launch(toRequest)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            // Optional notification permission for the silent foreground monitoring notification.
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            PodsDroidTheme(themeMode = state.settings.themeMode) {
                PodsApp(
                    state = state,
                    viewModel = viewModel,
                    onRequestPermissions = { permissionLauncher.launch(requiredPermissions) },
                    onOpenAppSettings = ::openAppSettings,
                    onOpenBluetoothSettings = ::openBluetoothSettings,
                    onOpenSoundSettings = ::openSoundSettings,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onPermissionsResult(arePermissionsGranted())
        viewModel.onForegroundChanged(true)
    }

    override fun onStop() {
        viewModel.onForegroundChanged(false)
        super.onStop()
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun arePermissionsGranted(): Boolean = requiredPermissions.all(::hasPermission)

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        runCatching { startActivity(intent) }
    }

    private fun openBluetoothSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
    }

    private fun openSoundSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
    }
}

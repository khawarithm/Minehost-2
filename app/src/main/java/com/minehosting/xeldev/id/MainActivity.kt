package com.minehosting.xeldev.id

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.minehosting.xeldev.id.core.common.SettingsStore
import com.minehosting.xeldev.id.core.database.AppSettingsEntity
import com.minehosting.xeldev.id.core.navigation.MinehostApp
import com.minehosting.xeldev.id.ui.theme.MinehostTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MinehostApplication
        setContent {
            val settings by app.settings.settings.collectAsState(initial = AppSettingsEntity())
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= 33 && !app.settings.notificationPermissionAsked()) {
                    app.settings.markNotificationAsked()
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            MinehostTheme(settings.theme) { MinehostApp() }
        }
    }
}

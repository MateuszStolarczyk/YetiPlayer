package com.yetiplayer.tv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.yetiplayer.tv.ui.YetiPlayerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = android.graphics.Color.rgb(8, 11, 20)
        window.navigationBarColor = android.graphics.Color.rgb(8, 11, 20)

        setContent {
            YetiTheme {
                YetiPlayerApp(
                    hasStoragePermission = ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }
        }
    }
}

@Composable
private fun YetiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(
            primary = Color(0xFF9B8CFF),
            onPrimary = Color(0xFF101020),
            secondary = Color(0xFF54D6C8),
            background = Color(0xFF080B14),
            surface = Color(0xFF111827),
            surfaceVariant = Color(0xFF1B2435),
            onBackground = Color(0xFFF4F5FA),
            onSurface = Color(0xFFF4F5FA),
            onSurfaceVariant = Color(0xFF9CA8BD)
        ),
        content = content
    )
}

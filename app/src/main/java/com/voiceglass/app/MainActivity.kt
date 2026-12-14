package com.voiceglass.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voiceglass.app.core.model.AppSettings
import com.voiceglass.app.core.service.VoiceGlassAccessibilityService
import com.voiceglass.app.ui.glass.GlassHistoryIcon
import com.voiceglass.app.ui.glass.GlassHomeIcon
import com.voiceglass.app.ui.glass.GlassSlidersIcon
import com.voiceglass.app.ui.glass.LiquidGlassBackdrop
import com.voiceglass.app.ui.glass.LiquidGlassSurface
import com.voiceglass.app.ui.history.HistoryScreen
import com.voiceglass.app.ui.history.HistoryViewModel
import com.voiceglass.app.ui.home.HomeScreen
import com.voiceglass.app.ui.home.HomeViewModel
import com.voiceglass.app.ui.onboarding.OnboardingScreen
import com.voiceglass.app.ui.settings.SettingsScreen
import com.voiceglass.app.ui.settings.SettingsViewModel
import com.voiceglass.app.ui.theme.VoiceGlassTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as VoiceGlassApp

        setContent {
            val settings by app.settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val coroutineScope = rememberCoroutineScope()

            var hasMicPermission by remember { mutableStateOf(checkMicPermission()) }
            var hasNotifPermission by remember { mutableStateOf(checkNotifPermission()) }
            var isA11yEnabled by remember {
                mutableStateOf(VoiceGlassAccessibilityService.isServiceEnabled(this))
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasMicPermission = checkMicPermission()
                        hasNotifPermission = checkNotifPermission()
                        isA11yEnabled = VoiceGlassAccessibilityService.isServiceEnabled(this@MainActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val micLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> hasMicPermission = granted }

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> hasNotifPermission = granted }

            var selectedTab by remember { mutableIntStateOf(0) }
            var showOnboardingOverride by remember { mutableStateOf(false) }

            val homeVm: HomeViewModel = viewModel()
            val settingsVm: SettingsViewModel = viewModel()
            val historyVm: HistoryViewModel = viewModel()

            val showOnboarding = !settings.onboardingCompleted || showOnboardingOverride

            VoiceGlassTheme(
                themePreference = settings.themePreference,
                glassTransparency = settings.glassTransparency,
                reducedMotion = settings.reducedMotion,
                reducedTransparency = settings.reducedTransparency
            ) {
                if (showOnboarding) {
                    OnboardingScreen(
                        hasMicPermission = hasMicPermission,
                        hasNotificationPermission = hasNotifPermission,
                        isAccessibilityEnabled = isA11yEnabled,
                        onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenAppInfoForRestrictedSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)
                            )
                            startActivity(intent)
                        },
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onFinishOnboarding = {
                            showOnboardingOverride = false
                            coroutineScope.launch {
                                app.settingsRepository.setOnboardingCompleted(true)
                            }
                        }
                    )
                } else {
                    LiquidGlassBackdrop {
                        Scaffold(
                            containerColor = Color.Transparent,
                            bottomBar = {
                                LiquidGlassSurface(
                                    shape = RoundedCornerShape(28.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        val itemColors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        )
                                        NavigationBarItem(
                                            selected = selectedTab == 0,
                                            onClick = { selectedTab = 0 },
                                            icon = { GlassHomeIcon(tint = LocalContentColor.current) },
                                            label = { Text("হোম") },
                                            colors = itemColors
                                        )
                                        NavigationBarItem(
                                            selected = selectedTab == 1,
                                            onClick = { selectedTab = 1 },
                                            icon = { GlassSlidersIcon(tint = LocalContentColor.current) },
                                            label = { Text("সেটিংস") },
                                            colors = itemColors
                                        )
                                        NavigationBarItem(
                                            selected = selectedTab == 2,
                                            onClick = { selectedTab = 2 },
                                            icon = { GlassHistoryIcon(tint = LocalContentColor.current) },
                                            label = { Text("ইতিহাস") },
                                            colors = itemColors
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            when (selectedTab) {
                                0 -> HomeScreen(
                                    viewModel = homeVm,
                                    hasMicPermission = hasMicPermission,
                                    isAccessibilityEnabled = isA11yEnabled,
                                    onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    onOpenAccessibilitySettings = {
                                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    },
                                    onNavigateToSettings = { selectedTab = 1 },
                                    onReopenOnboarding = { showOnboardingOverride = true },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(innerPadding)
                                )
                                1 -> SettingsScreen(
                                    viewModel = settingsVm,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(innerPadding)
                                )
                                2 -> HistoryScreen(
                                    viewModel = historyVm,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(innerPadding)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun checkNotifPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
}

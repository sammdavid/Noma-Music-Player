package com.example.noma

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.data.AppUpdateChecker
import com.example.noma.data.UpdateCheckResult
import com.example.noma.player.PlayerViewModel
import com.example.noma.ui.components.AppUpdateDialog
import com.example.noma.ui.onboarding.OnboardingScreen
import com.example.noma.ui.theme.NomaTheme
import com.example.noma.ui.theme.ThemeTransitionHost

class MainActivity : ComponentActivity() {

    /** App-scoped player ViewModel — survives navigation and configuration changes. */
    val playerViewModel: PlayerViewModel by viewModels()

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[audioPermission] == true) {
            playerViewModel.loadSongs()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (hasPermission(audioPermission)) {
            playerViewModel.loadSongs()
        }
        if (playerViewModel.hasCompletedOnboarding.value) {
            requestMissingPermissions()
        }
        setContent {
            val themeMode by playerViewModel.themeMode.collectAsStateWithLifecycle()
            val hasCompletedOnboarding by playerViewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
            var availableUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

            LaunchedEffect(Unit) {
                val result = AppUpdateChecker.checkForUpdate(this@MainActivity, respectCooldown = true)
                if (result is UpdateCheckResult.UpdateAvailable &&
                    !AppUpdateChecker.isVersionSkipped(this@MainActivity, result.release.tagName)
                ) {
                    availableUpdate = result
                }
            }

            ThemeTransitionHost(
                currentThemeMode = themeMode,
                onApplyThemeMode = { playerViewModel.setThemeMode(it) }
            ) {
                NomaTheme(themeMode = themeMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AnimatedContent(
                            targetState = hasCompletedOnboarding,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(durationMillis = 260)) togetherWith
                                    fadeOut(animationSpec = tween(durationMillis = 200))
                            },
                            label = "RootOnboardingTransition"
                        ) { completed ->
                            if (completed) {
                                MainNavigation(playerViewModel = playerViewModel)
                            } else {
                                OnboardingScreen(
                                    onAudioPermissionGranted = { playerViewModel.loadSongs() },
                                    onFinish = { playerViewModel.completeOnboarding() }
                                )
                            }
                        }

                        if (hasCompletedOnboarding) {
                            availableUpdate?.let { update ->
                                AppUpdateDialog(
                                    currentVersion = update.currentVersion,
                                    release = update.release,
                                    onDownload = {
                                        AppUpdateChecker.openDownloadOrRelease(this@MainActivity, update.release)
                                        availableUpdate = null
                                    },
                                    onSkipVersion = {
                                        AppUpdateChecker.skipVersion(this@MainActivity, update.release.tagName)
                                        availableUpdate = null
                                    },
                                    onDismiss = { availableUpdate = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun requestMissingPermissions() {
        val missing = buildList {
            if (!hasPermission(audioPermission)) {
                add(audioPermission)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
}

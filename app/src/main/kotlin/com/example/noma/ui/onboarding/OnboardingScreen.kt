package com.example.noma.ui.onboarding

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.noma.ui.components.SurfaceCardStyle
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaEqInk
import com.example.noma.ui.theme.NomaEqOnInk
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer

private val OnboardingEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
private val OnboardingHorizontalMargin = 24.dp
private val PrimaryButtonShape = RoundedCornerShape(14.dp)
private val PermissionCardShape = RoundedCornerShape(16.dp)

internal object OnboardingFlow {
    const val PAGE_WELCOME = 0
    const val PAGE_PERMISSIONS = 1
    const val PAGE_GET_STARTED = 2

    fun nextPage(currentPage: Int): Int =
        (currentPage + 1).coerceAtMost(PAGE_GET_STARTED)

    fun previousPage(currentPage: Int): Int =
        (currentPage - 1).coerceAtLeast(PAGE_WELCOME)

    fun shouldWarnBeforeContinuing(audioGranted: Boolean): Boolean = !audioGranted
}

@Composable
fun OnboardingScreen(
    onAudioPermissionGranted: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val cardStyle = rememberHomeCardStyle()

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
    val showNotificationRow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    var currentPage by rememberSaveable { mutableIntStateOf(OnboardingFlow.PAGE_WELCOME) }
    var isAudioGranted by remember { mutableStateOf(context.isPermissionGranted(audioPermission)) }
    var isNotificationGranted by remember {
        mutableStateOf(
            if (showNotificationRow) {
                context.isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                true
            }
        )
    }
    var hasRequestedAudio by rememberSaveable { mutableStateOf(false) }
    var hasRequestedNotifications by rememberSaveable { mutableStateOf(false) }
    var showMissingAccessDialog by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val wasGranted = isAudioGranted
        isAudioGranted = granted || context.isPermissionGranted(audioPermission)
        if (!wasGranted && isAudioGranted) {
            onAudioPermissionGranted()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotificationGranted = if (showNotificationRow) {
            granted || context.isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    // Keep toggles synced when returning from Android App Settings
    DisposableEffect(lifecycleOwner, audioPermission, showNotificationRow) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowAudioGranted = context.isPermissionGranted(audioPermission)
                if (!isAudioGranted && nowAudioGranted) {
                    onAudioPermissionGranted()
                }
                isAudioGranted = nowAudioGranted
                if (showNotificationRow) {
                    isNotificationGranted =
                        context.isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentPage > OnboardingFlow.PAGE_WELCOME) {
        if (showMissingAccessDialog) {
            showMissingAccessDialog = false
        } else {
            currentPage = OnboardingFlow.previousPage(currentPage)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NomaBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                val forward = targetState > initialState
                val enterOffset: (Int) -> Int = { w -> if (forward) w / 4 else -w / 4 }
                val exitOffset: (Int) -> Int = { w -> if (forward) -w / 5 else w / 5 }
                (slideInHorizontally(
                    animationSpec = tween(durationMillis = 280, easing = OnboardingEasing),
                    initialOffsetX = enterOffset
                ) + fadeIn(animationSpec = tween(durationMillis = 240))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(durationMillis = 240, easing = OnboardingEasing),
                        targetOffsetX = exitOffset
                    ) + fadeOut(animationSpec = tween(durationMillis = 180)))
            },
            label = "OnboardingStepTransition",
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                OnboardingFlow.PAGE_WELCOME -> {
                    WelcomePage(
                        onContinue = { currentPage = OnboardingFlow.nextPage(currentPage) }
                    )
                }

                OnboardingFlow.PAGE_PERMISSIONS -> {
                    PermissionsPage(
                        cardStyle = cardStyle,
                        isAudioGranted = isAudioGranted,
                        showNotificationRow = showNotificationRow,
                        isNotificationGranted = isNotificationGranted,
                        onToggleAudio = { enabled ->
                            if (enabled && !isAudioGranted) {
                                val permanentlyDenied = hasRequestedAudio &&
                                    activity != null &&
                                    !ActivityCompat.shouldShowRequestPermissionRationale(
                                        activity,
                                        audioPermission
                                    )
                                if (permanentlyDenied) {
                                    context.openAppSettings()
                                } else {
                                    hasRequestedAudio = true
                                    audioPermissionLauncher.launch(audioPermission)
                                }
                            } else if (!enabled && isAudioGranted) {
                                context.openAppSettings()
                            }
                        },
                        onToggleNotifications = { enabled ->
                            if (!showNotificationRow) return@PermissionsPage
                            if (enabled && !isNotificationGranted) {
                                val permanentlyDenied = hasRequestedNotifications &&
                                    activity != null &&
                                    !ActivityCompat.shouldShowRequestPermissionRationale(
                                        activity,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                if (permanentlyDenied) {
                                    context.openAppSettings()
                                } else {
                                    hasRequestedNotifications = true
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                }
                            } else if (!enabled && isNotificationGranted) {
                                context.openAppSettings()
                            }
                        },
                        onBack = { currentPage = OnboardingFlow.previousPage(currentPage) },
                        onContinue = {
                            if (OnboardingFlow.shouldWarnBeforeContinuing(isAudioGranted)) {
                                showMissingAccessDialog = true
                            } else {
                                currentPage = OnboardingFlow.nextPage(currentPage)
                            }
                        }
                    )
                }

                else -> {
                    GetStartedPage(
                        onBack = { currentPage = OnboardingFlow.previousPage(currentPage) },
                        onGetStarted = onFinish
                    )
                }
            }
        }

        if (showMissingAccessDialog) {
            MissingAccessDialog(
                onGoBack = { showMissingAccessDialog = false },
                onContinueAnyway = {
                    showMissingAccessDialog = false
                    currentPage = OnboardingFlow.nextPage(currentPage)
                }
            )
        }
    }
}

@Composable
private fun WelcomePage(
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = OnboardingHorizontalMargin, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "Welcome to NOMA",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            color = NomaOnSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Let's get started",
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            color = NomaOnSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.weight(1.15f))

        OnboardingPrimaryButton(
            label = "Continue",
            onClick = onContinue
        )
    }
}

@Composable
private fun PermissionsPage(
    cardStyle: SurfaceCardStyle,
    isAudioGranted: Boolean,
    showNotificationRow: Boolean,
    isNotificationGranted: Boolean,
    onToggleAudio: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = OnboardingHorizontalMargin, vertical = 20.dp)
    ) {
        OnboardingBackButton(onClick = onBack)

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "App access",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            color = NomaOnSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (showNotificationRow) {
                "Allow NOMA to read your library and show playback controls."
            } else {
                "Allow NOMA to read your local music library."
            },
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = NomaOnSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PermissionToggleCard(
                cardStyle = cardStyle,
                icon = Icons.Rounded.MusicNote,
                title = "Music & Audio",
                subtitle = "Read audio files on this device",
                checked = isAudioGranted,
                onCheckedChange = onToggleAudio
            )

            if (showNotificationRow) {
                PermissionToggleCard(
                    cardStyle = cardStyle,
                    icon = Icons.Rounded.Notifications,
                    title = "Notifications",
                    subtitle = "Show playback controls",
                    checked = isNotificationGranted,
                    onCheckedChange = onToggleNotifications
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        OnboardingPrimaryButton(
            label = "Continue",
            onClick = onContinue
        )
    }
}

@Composable
private fun PermissionToggleCard(
    cardStyle: SurfaceCardStyle,
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PermissionCardShape)
            .background(cardStyle.fillBrush)
            .border(1.dp, cardStyle.borderBrush, PermissionCardShape)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(NomaSurfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NomaOnSurface,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = "Toggle $title" },
            colors = SwitchDefaults.colors(
                checkedThumbColor = NomaOnPrimary,
                checkedTrackColor = NomaOnSurface,
                uncheckedThumbColor = NomaOnSurfaceVariant,
                uncheckedTrackColor = NomaSurfaceContainer,
                uncheckedBorderColor = NomaOutlineVariant.copy(alpha = 0.4f)
            )
        )
    }
}

@Composable
private fun GetStartedPage(
    onBack: () -> Unit,
    onGetStarted: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = OnboardingHorizontalMargin, vertical = 20.dp)
    ) {
        OnboardingBackButton(onClick = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(1f))

            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = NomaOnSurface,
                modifier = Modifier.size(44.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "You're all set",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                color = NomaOnSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Ready when you are.",
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = NomaOnSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.weight(1.2f))
        }

        OnboardingPrimaryButton(
            label = "Get Started",
            onClick = onGetStarted
        )
    }
}

@Composable
private fun OnboardingBackButton(
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(40.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = NomaOnSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun OnboardingPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(PrimaryButtonShape)
            .background(NomaEqInk)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaEqOnInk
        )
    }
}

@Composable
private fun MissingAccessDialog(
    onGoBack: () -> Unit,
    onContinueAnyway: () -> Unit
) {
    Dialog(onDismissRequest = onGoBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(NomaBackground)
                .border(1.dp, NomaOutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Continue without access?",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface
            )

            Text(
                text = "Without Music & Audio access, NOMA can't read your local library. You can enable it anytime in Settings.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = NomaOnSurfaceVariant
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaCardSurface)
                        .border(1.dp, NomaOutlineVariant.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClick = onGoBack)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Go back",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(NomaEqInk)
                        .clickable(onClick = onContinueAnyway)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Continue",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaEqOnInk
                    )
                }
            }
        }
    }
}

private fun Context.isPermissionGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}

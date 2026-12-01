package ai.ritav.agiagent.ui.screens

import android.Manifest
import android.os.Build
import ai.ritav.agiagent.accessibility.AndroidAccessibilityBridge
import ai.ritav.agiagent.accessibility.AndroidAccessibilityPolicy
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.provider.Settings
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MotionPhotosOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.AppThemeMode
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.i18n.WorldLanguages
import ai.ritav.agiagent.notifications.RitavNotificationManager
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import ai.ritav.agiagent.ui.components.LiveStatusBeacon
import ai.ritav.agiagent.ui.components.ProMaxSectionHeader
import ai.ritav.agiagent.ui.components.SpatialGlassCard
import ai.ritav.agiagent.ui.ecosystem.EcosystemMarketplaceDialog
import ai.ritav.agiagent.ui.models.ModelRegistryAndBudgetsDialog
import ai.ritav.agiagent.ui.settings.AddByokKeyProDialog
import ai.ritav.agiagent.ui.settings.ApiKeysManagerScreen
import ai.ritav.agiagent.ui.settings.ByokGatewayProSection
import ai.ritav.agiagent.ui.settings.EncryptedWorkspaceBackupDialog
import ai.ritav.agiagent.ui.team.TeamAndSelfHostedStudioDialog
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

@Composable
fun SettingsScreen(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val glass = LocalRitavGlass.current
    val isSystemDark = isSystemInDarkTheme()
    val activeLang = WorldLanguages.byCode(uiState.settings.languageCode)
    val account = uiState.workspace.accountProfile
    val motionState = LocalDeviceMotionState.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accessibilityRuntime by AndroidAccessibilityBridge.status.collectAsState()
    var accessibilityEnabledBySystem by remember {
        mutableStateOf(AndroidAccessibilityBridge.isEnabledBySystem(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityEnabledBySystem = AndroidAccessibilityBridge.isEnabledBySystem(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showAccessibilityConsent by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showAddKeyDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showAvatarStudio by remember { mutableStateOf(false) }
    var showDedicatedApiKeysScreen by remember { mutableStateOf(false) }
    var showModelRegistryDialog by remember { mutableStateOf(false) }
    var showTeamSelfHostedDialog by remember { mutableStateOf(false) }
    var showMarketplaceDialog by remember { mutableStateOf(false) }

    var hasOsNotificationPerm by remember {
        mutableStateOf(RitavNotificationManager.hasSystemNotificationPermission(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasOsNotificationPerm = granted || RitavNotificationManager.hasSystemNotificationPermission(context)
        if (hasOsNotificationPerm) {
            viewModel.sendTestOsNotification()
        } else {
            viewModel.showBanner("Mobile notification permission declined. You can enable it anytime in Android Settings.")
        }
    }

    if (showAccessibilityConsent) {
        AlertDialog(
            onDismissRequest = { showAccessibilityConsent = false },
            title = { Text("Ritav Android Screen Access") },
            text = {
                Text(
                    "You are allowing Ritav to inspect visible UI labels and perform taps, text entry in ordinary fields, and scrolling in the apps you explicitly select. " +
                        "Password, OTP, PIN, payment, secret, and file fields are blocked. No screenshots or audio are captured. " +
                        "This optional capability is intended for direct APK/sideload builds; Google Play distribution approval is not guaranteed. " +
                        "Screen text is only passed to on-device agents in LOCAL-ONLY projects. Only one explicit action typed by you in a direct chat is accepted; AI-generated plans or replies are never executed. " +
                        "You manually trigger each action with Android's Accessibility button. Optional low-risk auto-approval applies only to that single user command; high-impact actions always require a second confirmation. " +
                        "You can revoke this consent here and disable the service any time in Android Settings."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAccessibilityConsent = false
                        viewModel.setAndroidAccessibilityOptIn(true)
                    },
                    modifier = Modifier.testTag("confirm_android_accessibility_consent")
                ) { Text("I Understand & Consent") }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityConsent = false }) { Text("Cancel") }
            }
        )
    }

    if (showDedicatedApiKeysScreen) {
        ApiKeysManagerScreen(
            uiState = uiState,
            viewModel = viewModel,
            onBack = { showDedicatedApiKeysScreen = false }
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ProMaxSectionHeader(
                icon = Icons.Default.Security,
                title = strings.settingsTitle,
                subtitle = "Zero-trust local preferences, theme sync, mobile notifications & multi-AI Keystore vault.",
                tint = glass.neonCyan
            )
        }

        // 1. Lightweight Account & Zero Cloud Cost Ownership Card
        item {
            SpatialGlassCard(accentColor = glass.neonMint, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountCircle, null, tint = glass.neonMint, modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(account.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = if (account.isSignedIn) account.email.ifBlank { account.tier } else account.tier,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.neonCyan
                        )
                    }
                    OutlinedButton(
                        onClick = { showAccountDialog = true },
                        modifier = Modifier.testTag("account_auth_button")
                    ) {
                        Text(if (account.isSignedIn) "Manage" else "Sign In")
                    }
                }
                LiveStatusBeacon(
                    label = "${strings.localComputeBadge} • ₹0/$0 Cloud",
                    tint = glass.neonMint,
                    reducedMotion = uiState.settings.reducedMotion
                )
            }
        }

        // 2. 138 World Languages Selector (Default English + Automatic RTL Mirroring)
        item {
            SpatialGlassCard(
                accentColor = glass.neonCyan,
                onClick = { showLanguagePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("language_selector_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Language, null, tint = glass.neonCyan, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(strings.languageSetting, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = "${activeLang.nativeName} (${activeLang.englishName}) • ${activeLang.code.uppercase()}${if (activeLang.isRtl) " • RTL" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.neonCyan
                            )
                        }
                    }
                    Text("Change", style = MaterialTheme.typography.labelLarge, color = glass.neonAmber)
                }
            }
        }

        // 3. Appearance (Auto System Sync Toggle + Manual Dark/Light Override) & Accessibility
        item {
            val followingSystem = uiState.settings.themeMode == AppThemeMode.SYSTEM
            SpatialGlassCard(accentColor = glass.neonIndigo, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = when (uiState.settings.themeMode) {
                                    AppThemeMode.SYSTEM -> Icons.Default.PhoneAndroid
                                    AppThemeMode.DARK -> Icons.Default.DarkMode
                                    AppThemeMode.LIGHT -> Icons.Default.LightMode
                                },
                                contentDescription = null,
                                tint = glass.neonAmber,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Sync with System Day/Night", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = if (followingSystem) {
                                        "Auto-synced with phone (${if (isSystemDark) "Dark" else "Light"} right now). Toggle off to override."
                                    } else {
                                        "Manual override active: ${uiState.settings.themeMode.label} Mode"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = followingSystem,
                            onCheckedChange = { sync ->
                                if (sync) {
                                    viewModel.setThemeMode(AppThemeMode.SYSTEM)
                                } else {
                                    viewModel.setThemeMode(if (isSystemDark) AppThemeMode.DARK else AppThemeMode.LIGHT)
                                }
                            },
                            modifier = Modifier.testTag("theme_system_sync_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (mode) {
                                            AppThemeMode.SYSTEM -> Icons.Default.PhoneAndroid
                                            AppThemeMode.DARK -> Icons.Default.DarkMode
                                            AppThemeMode.LIGHT -> Icons.Default.LightMode
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_mode_${mode.name}")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MotionPhotosOff, null, tint = glass.neonCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(strings.reducedMotionLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Switch(
                        checked = uiState.settings.reducedMotion,
                        onCheckedChange = { viewModel.setReducedMotion(it) },
                        modifier = Modifier.testTag("reduced_motion_switch")
                    )
                }
                uiState.activeProject?.let { proj ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LOCAL-ONLY (${proj.name})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("Blocks all outside BYOK network traffic for this project.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = proj.isLocalOnly,
                            onCheckedChange = { viewModel.toggleProjectLocalOnly(proj.id) }
                        )
                    }
                }
            }
        }

        // 4. Mobile System Notifications (Android 13+ POST_NOTIFICATIONS Permission + All 4 Channels)
        item {
            SpatialGlassCard(
                accentColor = if (hasOsNotificationPerm) glass.neonMint else glass.neonAmber,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mobile_notifications_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = if (hasOsNotificationPerm) glass.neonMint else glass.neonAmber,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Mobile System Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Alerts in your phone's notification tray for Agent Replies, Code/Preview/ZIP Exports, Security/Approvals & API Failover.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LiveStatusBeacon(
                        label = if (hasOsNotificationPerm) "ENABLED" else "ASK",
                        tint = if (hasOsNotificationPerm) glass.neonMint else glass.neonAmber,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasOsNotificationPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("request_os_notifications_btn")
                        ) {
                            Text("Allow Notifications")
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            if (!hasOsNotificationPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.sendTestOsNotification()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("send_test_os_notification_btn")
                    ) {
                        Text("Send Test Alert")
                    }
                }
            }
        }

        // 5. User-consented Android screen control (AccessibilityService).
        item {
            SpatialGlassCard(
                accentColor = if (uiState.settings.androidAccessibilityOptIn) glass.neonMint else glass.neonIndigo,
                modifier = Modifier.fillMaxWidth().testTag("android_accessibility_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Android Screen Control", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "Ritav can inspect visible screen labels and operate selected apps using Android's Accessibility service.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.settings.androidAccessibilityOptIn,
                        onCheckedChange = { enabled ->
                            if (enabled) showAccessibilityConsent = true
                            else viewModel.setAndroidAccessibilityOptIn(false)
                        },
                        modifier = Modifier.testTag("android_accessibility_opt_in_switch")
                    )
                }

                Text(
                    text = when {
                        !uiState.settings.androidAccessibilityOptIn -> "App consent: OFF • No screen content is available to Ritav."
                        accessibilityEnabledBySystem && accessibilityRuntime.serviceConnected -> "App consent: ON • Android service connected."
                        accessibilityEnabledBySystem -> "App consent: ON • Android setting is enabled; waiting for service connection."
                        else -> "App consent: ON • Finish enabling Ritav in Android Accessibility Settings."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (accessibilityEnabledBySystem && accessibilityRuntime.serviceConnected) glass.neonMint else glass.neonAmber
                )
                Text(
                    if (accessibilityRuntime.accessibilityButtonAvailable) {
                        "Android Accessibility button: available. Queue a command in Ritav, open an allowed app, then press the navigation-bar Accessibility button."
                    } else {
                        "Android Accessibility button: unavailable right now. The device must support a software Accessibility button in its navigation area; enable that shortcut in Android Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (accessibilityRuntime.accessibilityButtonAvailable) MaterialTheme.colorScheme.onSurfaceVariant else glass.neonAmber
                )
                Text(
                    "Queue a command in Ritav chat (inspect current screen, tap Save, type text into a named field, or scroll). Then switch to an allowed app and press Android's Accessibility button. Press it again to approve a pending action. Screen observations are transient and LOCAL-ONLY; they are never sent to BYOK/remote AI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("open_android_accessibility_settings")
                ) {
                    Text(if (accessibilityEnabledBySystem) "Manage Android Accessibility Permission" else "Open Android Accessibility Settings")
                }

                Text(
                    "Allowed apps (" + uiState.settings.androidAccessibilityAllowedPackages.size + " selected)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (uiState.discoveredApps.isEmpty()) {
                    Text(
                        "No eligible user apps discovered yet. System Settings, permission controllers, and package installer apps are excluded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        uiState.discoveredApps
                            .filter { AndroidAccessibilityPolicy.isValidAllowedPackage(it.packageName) }
                            .take(60)
                            .forEach { app ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = app.packageName in uiState.settings.androidAccessibilityAllowedPackages,
                                    onCheckedChange = { checked ->
                                        val current = uiState.settings.androidAccessibilityAllowedPackages
                                        viewModel.setAndroidAccessibilityAllowedPackages(
                                            if (checked) current + app.packageName else current - app.packageName
                                        )
                                    },
                                    enabled = uiState.settings.androidAccessibilityOptIn,
                                    modifier = Modifier.testTag("android_access_package_" + app.packageName)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow low-risk actions without asking", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "When enabled, Ritav may tap, type into ordinary fields, or scroll in selected apps. Sensitive fields stay blocked; high-impact actions always ask again.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.settings.androidAccessibilityAutoApproveSafeActions,
                        onCheckedChange = { viewModel.setAndroidAccessibilityAutoApproveSafeActions(it) },
                        enabled = uiState.settings.androidAccessibilityOptIn &&
                            uiState.settings.androidAccessibilityAllowedPackages.isNotEmpty(),
                        modifier = Modifier.testTag("android_accessibility_safe_actions_switch")
                    )
                }
                OutlinedButton(
                    onClick = {
                        // DataStore opt-out atomically clears safe-auto mode and the package allow-list.
                        viewModel.setAndroidAccessibilityOptIn(false)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("revoke_android_accessibility_scope")
                ) {
                    Text("Revoke Ritav App Consent & Clear Allowed Apps")
                }
            }
        }

        // 6. Accelerometer & Gyroscope Sensor Gestures + Ritavino Avatar Studio
        item {
            SpatialGlassCard(
                accentColor = glass.neonCyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sensor_gestures_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Explore, null, tint = glass.neonCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(strings.motionSensorsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                text = "Real-time tilt parallax, gravity-tracking kawaii eyes, swipe & shake reactions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LiveStatusBeacon(
                        label = if (motionState.isActive) "LIVE" else "PAUSED",
                        tint = if (motionState.isActive) glass.neonMint else glass.neonAmber,
                        reducedMotion = uiState.settings.reducedMotion
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Accelerometer & Gyroscope", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = if (motionState.hasAccelerometer || motionState.hasGyroscope) {
                                "Hardware sensors active • Tilt phone to steer eyes & 3D depth"
                            } else {
                                "Touch swipes & Avatar Studio tilt sliders ready"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.settings.sensorGesturesEnabled,
                        onCheckedChange = { viewModel.setSensorGesturesEnabled(it) },
                        modifier = Modifier.testTag("sensor_gestures_switch")
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Tilt & Shake Sensitivity", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "${(uiState.settings.sensorSensitivity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.neonCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = uiState.settings.sensorSensitivity,
                        onValueChange = { viewModel.setSensorSensitivity(it) },
                        valueRange = 0.4f..1.8f,
                        enabled = uiState.settings.sensorGesturesEnabled && !uiState.settings.reducedMotion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sensor_sensitivity_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Vibration, null, tint = glass.neonAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Shake to Auto-Layout Graph", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("Firm shake tidies all nodes cleanly", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = uiState.settings.shakeToAutoLayout,
                        onCheckedChange = { viewModel.setShakeToAutoLayout(it) },
                        modifier = Modifier.testTag("shake_autolayout_switch")
                    )
                }

                Button(
                    onClick = { showAvatarStudio = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_avatar_studio_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.avatarStudioTitle)
                }
            }
        }

        // 6. Phase 4: AI Model Registry, Local Ollama / LM Studio Server & Budgets / Data Minimization
        item {
            val pol = uiState.workspace.aiBudgetPolicy
            SpatialGlassCard(
                accentColor = glass.neonAmber,
                onClick = { showModelRegistryDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_model_registry_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Memory, null, tint = glass.neonAmber, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "AI Model Registry, Ollama & Budgets",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Local Ollama/LM Studio discovery • ${pol.tokensUsedToday}/${pol.dailyTokenLimit} tokens • PII Redaction ${if (pol.dataMinimizationEnabled) "ON" else "OFF"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.neonCyan
                            )
                        }
                    }
                    Text("Open", style = MaterialTheme.typography.labelLarge, color = glass.neonAmber)
                }
            }
        }

        // 6.5. Phase 8: Team Workspaces, RBAC & User-Owned Self-Hosted Server Control Plane
        item {
            SpatialGlassCard(
                accentColor = glass.neonCyan,
                onClick = { showTeamSelfHostedDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_team_self_hosted_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.AdminPanelSettings, null, tint = glass.neonCyan, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Team RBAC & Self-Hosted Servers",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiState.workspace.teamMembers.size.coerceAtLeast(1)} member(s) • ${uiState.workspace.selfHostedServers.size} server(s) • ${uiState.activeProjectScopedSecrets.size} scoped secret(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.neonCyan
                            )
                        }
                    }
                    Text("Open", style = MaterialTheme.typography.labelLarge, color = glass.neonCyan)
                }
            }
        }

        // 6.8. Phase 9: Marketplace, Signed Plugins, Templates, A2A/MCP & Analytics
        item {
            SpatialGlassCard(
                accentColor = glass.neonAmber,
                onClick = { showMarketplaceDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_marketplace_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Extension, null, tint = glass.neonAmber, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Marketplace, Plugins, A2A & Analytics",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${uiState.workspace.installedPlugins.size} plugin(s) • ${uiState.workspace.protocolEndpoints.size} A2A/MCP peer(s) • ${uiState.activeProjectEvaluationBenchmarks.firstOrNull()?.gradeLabel?.let { "Grade $it" } ?: "Eval Ready"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.neonAmber
                            )
                        }
                    }
                    Text("Open", style = MaterialTheme.typography.labelLarge, color = glass.neonAmber)
                }
            }
        }

        // 7. BYOK Multi-Provider Gateway Pro + Dedicated API Keys & Role Routing Studio
        item {
            ByokGatewayProSection(
                apiKeys = uiState.workspace.apiKeys,
                globalAutoSwitch = uiState.settings.globalAutoSwitch,
                testingKeyId = uiState.testingKeyId,
                lastTestResults = uiState.lastKeyTestResults,
                reducedMotion = uiState.settings.reducedMotion,
                onToggleGlobalAutoSwitch = { viewModel.setGlobalAutoSwitch(it) },
                onOpenAddKey = { showAddKeyDialog = true },
                onMovePriority = { id, up -> viewModel.moveByokKeyPriority(id, up) },
                onTestKey = { id -> viewModel.testByokKeyLive(id) },
                onSetKeyState = { id, state -> viewModel.setByokKeyState(id, state) },
                onResetUsage = { id -> viewModel.resetByokKeyUsage(id) },
                onDeleteKey = { id -> viewModel.deleteByokKey(id) },
                onOpenDedicatedManager = { showDedicatedApiKeysScreen = true }
            )
        }

        // 7. Encrypted Workspace Backup & Security Provenance Audit Log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Security, null, tint = glass.neonMint, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.securityAudit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                }
                TextButton(
                    onClick = { showBackupDialog = true },
                    modifier = Modifier.testTag("open_encrypted_backup_btn")
                ) {
                    Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.encryptedBackupTitle)
                }
            }
        }

        items(uiState.workspace.audits.take(12), key = { it.id }) { aud ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = aud.category,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (aud.severity == "CRITICAL" || aud.severity == "WARN") glass.neonCoral else glass.neonCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(aud.provenance, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(aud.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }

    if (showLanguagePicker) {
        WorldLanguagePickerDialog(
            currentCode = uiState.settings.languageCode,
            onSelect = { code ->
                viewModel.setLanguage(code)
                showLanguagePicker = false
            },
            onDismiss = { showLanguagePicker = false }
        )
    }

    if (showAddKeyDialog) {
        AddByokKeyProDialog(
            onTestConnection = { prov, url, secret, model, localSrv ->
                viewModel.testRawByokConnection(prov, url, secret, model, localSrv)
            },
            onDismiss = { showAddKeyDialog = false },
            onSave = { provider, label, secret, model, url, cap, localSrv, roles, verified ->
                viewModel.addByokKey(provider, label, secret, model, url, cap, localSrv, roles, verified)
                showAddKeyDialog = false
            }
        )
    }

    if (showModelRegistryDialog) {
        val activeProject = uiState.workspace.projects.firstOrNull { it.id == uiState.workspace.activeProjectId }
        val activeAgents = uiState.workspace.agents.filter { it.projectId == uiState.workspace.activeProjectId }
        ModelRegistryAndBudgetsDialog(
            projectName = activeProject?.name ?: "Ritav Workspace",
            activeAgents = activeAgents,
            modelRegistry = uiState.workspace.modelRegistry,
            budgetPolicy = uiState.workspace.aiBudgetPolicy,
            onDiscoverLocalModels = { backend, url ->
                viewModel.discoverAndRegisterLocalModels(backend, url)
            },
            onAssignModelToAgent = { agentId, entry ->
                viewModel.assignRegistryModelToAgent(agentId, entry)
            },
            onUpdateBudgetPolicy = { policy ->
                viewModel.updateAiBudgetPolicy(policy)
            },
            onResetBudgetUsage = {
                viewModel.resetDailyAiBudgetUsage()
            },
            onRunToolSandbox = { toolName, args ->
                viewModel.runToolCallSandbox(toolName, args)
            },
            onDismiss = { showModelRegistryDialog = false }
        )
    }

    if (showTeamSelfHostedDialog) {
        val activeProj = uiState.activeProject
        TeamAndSelfHostedStudioDialog(
            projectId = activeProj?.id ?: uiState.workspace.activeProjectId,
            projectName = activeProj?.name ?: "Ritav Workspace",
            members = uiState.workspace.teamMembers,
            servers = uiState.workspace.selfHostedServers,
            scopedSecrets = uiState.activeProjectScopedSecrets,
            auditRecords = uiState.activeProjectTeamAudits,
            onInviteMember = { name, email, role, ttl, projOnly, srvIds ->
                viewModel.inviteTeamMember(name, email, role, ttl, projOnly, srvIds)
            },
            onSetMemberRevoked = { id, rev -> viewModel.setTeamMemberRevoked(id, rev) },
            onRegisterServer = { name, url, pool, maxJ, tok, ownerId ->
                viewModel.registerSelfHostedServer(name, url, pool, maxJ, tok, ownerId)
            },
            onToggleServerOwnerCapability = { srvId, cap, actorId ->
                viewModel.toggleServerOwnerCapability(srvId, cap, actorId)
            },
            onProbeServer = { srvId -> viewModel.probeSelfHostedServerLive(srvId) },
            onSetServerStatus = { srvId, st -> viewModel.setSelfHostedServerStatus(srvId, st) },
            onDispatchTestPoolJob = { actorId, cap, pool ->
                viewModel.dispatchTeamWorkerJob(actorId, cap, pool)
            },
            onAddScopedSecret = { name, raw, roles, actorId ->
                viewModel.addScopedTeamSecret(name, raw, roles, actorId)
            },
            onVerifySecretAccess = { secId, actorId ->
                viewModel.verifyScopedSecretAccess(secId, actorId)
            },
            onRevokeSecret = { secId, actorId ->
                viewModel.revokeScopedTeamSecret(secId, actorId)
            },
            onDismiss = { showTeamSelfHostedDialog = false }
        )
    }

    if (showMarketplaceDialog) {
        val activeProj = uiState.activeProject
        EcosystemMarketplaceDialog(
            projectId = activeProj?.id ?: uiState.workspace.activeProjectId,
            projectName = activeProj?.name ?: "Ritav Workspace",
            activeAgents = uiState.activeProjectAgents,
            installedPlugins = uiState.workspace.installedPlugins,
            protocolEndpoints = uiState.workspace.protocolEndpoints,
            evaluationBenchmarks = uiState.activeProjectEvaluationBenchmarks,
            onInstallOrUpgradePlugin = { plg, perms, upg ->
                viewModel.installOrUpgradeMarketplacePlugin(plg, perms, upg)
            },
            onRollbackPlugin = { id -> viewModel.rollbackMarketplacePlugin(id) },
            onUninstallPlugin = { id -> viewModel.uninstallMarketplacePlugin(id) },
            onSpawnPluginNode = { id -> viewModel.spawnPluginCustomNode(id) },
            onInstallTemplate = { tplId -> viewModel.installWorkflowTemplate(tplId) },
            onRegisterAndProbeEndpoint = { name, proto, url ->
                viewModel.registerAndProbeProtocolEndpoint(name, proto, url)
            },
            onDiscoverMcpTools = { endpointId -> viewModel.discoverMcpTools(endpointId) },
            onCallMcpTool = { endpointId, toolName, argsJson, approved ->
                viewModel.callMcpTool(endpointId, toolName, argsJson, approved)
            },
            onSendA2aTask = { endpointId, taskText, approved ->
                viewModel.sendA2aTask(endpointId, taskText, approved)
            },
            onRunEvaluationBenchmark = { viewModel.runWorkspaceEvaluationBenchmark() },
            onDismiss = { showMarketplaceDialog = false }
        )
    }

    if (showAccountDialog) {
        var name by remember { mutableStateOf(account.displayName) }
        var email by remember { mutableStateOf(account.email) }
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("Local Account & Entitlement") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Stores only minimal local profile metadata on your device. All AI computation and workspace storage remain 100% on your own hardware (zero cloud database fees).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Account Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateLocalAccount(name, email, signIn = true)
                    showAccountDialog = false
                }) { Text("Save & Sign In") }
            },
            dismissButton = {
                if (account.isSignedIn) {
                    TextButton(onClick = {
                        viewModel.updateLocalAccount("", "", signIn = false)
                        showAccountDialog = false
                    }) { Text("Sign Out", color = glass.neonCoral) }
                } else {
                    TextButton(onClick = { showAccountDialog = false }) { Text("Close") }
                }
            }
        )
    }

    if (showBackupDialog) {
        val jsonPreview = remember(uiState.workspace) { viewModel.exportWorkspacePreviewJson().take(1800) }
        EncryptedWorkspaceBackupDialog(
            plaintextPreview = jsonPreview,
            onExportEncrypted = { pass -> viewModel.exportEncryptedBackup(pass) },
            onImportEncrypted = { env, pass -> viewModel.importEncryptedBackup(env, pass) },
            onDismiss = { showBackupDialog = false }
        )
    }

    if (showAvatarStudio) {
        AvatarStudioDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showAvatarStudio = false }
        )
    }
}

@Composable
private fun WorldLanguagePickerDialog(
    currentCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) WorldLanguages.all
        else WorldLanguages.all.filter {
            it.englishName.contains(query, ignoreCase = true) ||
                it.nativeName.contains(query, ignoreCase = true) ||
                it.code.contains(query, ignoreCase = true) ||
                it.region.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Language (${WorldLanguages.all.size} World Languages)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Gujarati, Hindi, English, Arabic, Japanese...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("language_search_input")
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.code }) { lang ->
                        val active = lang.code.equals(currentCode, ignoreCase = true)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(lang.code) }
                                .testTag("lang_item_${lang.code}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) glass.neonCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(lang.nativeName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text("${lang.englishName} • ${lang.region}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = if (active) "ACTIVE" else lang.code.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) glass.neonCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

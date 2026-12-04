package ai.ritav.agiagent

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ai.ritav.agiagent.data.AppThemeMode
import ai.ritav.agiagent.data.SlackOAuthCallbackBus
import ai.ritav.agiagent.data.GitLabOAuthCallbackBus
import ai.ritav.agiagent.i18n.LocalAppStrings
import ai.ritav.agiagent.i18n.LocalizedStrings
import ai.ritav.agiagent.i18n.WorldLanguages
import ai.ritav.agiagent.sensors.LocalDeviceMotionState
import ai.ritav.agiagent.sensors.MotionGestureController
import ai.ritav.agiagent.ui.components.AuroraAmbientBackground
import ai.ritav.agiagent.ui.components.AvatarAccessory
import ai.ritav.agiagent.ui.components.DockDestinationItem
import ai.ritav.agiagent.ui.components.FloatingGlassDock
import ai.ritav.agiagent.ui.components.LocalFavoriteAvatarAccessory
import ai.ritav.agiagent.ui.components.ProMaxToastBanner
import ai.ritav.agiagent.ui.components.SpatialGlassRail
import ai.ritav.agiagent.ui.screens.ApprovalsConnectorsScreen
import ai.ritav.agiagent.ui.screens.BlueprintGraphScreen
import ai.ritav.agiagent.ui.screens.ChatsWorkspaceScreen
import ai.ritav.agiagent.ui.screens.Monitor3DScreen
import ai.ritav.agiagent.ui.screens.SettingsScreen
import ai.ritav.agiagent.ui.screens.SplashScreen
import ai.ritav.agiagent.ui.theme.RitavTheme
import ai.ritav.agiagent.viewmodel.RitavUiState
import ai.ritav.agiagent.viewmodel.RitavViewModel

enum class MainDestination {
    GRAPH,
    CHATS,
    APPROVALS,
    MONITOR_3D,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        SlackOAuthCallbackBus.publish(intent.data?.toString())
        GitLabOAuthCallbackBus.publish(intent.data?.toString())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SlackOAuthCallbackBus.publish(intent?.data?.toString())
        GitLabOAuthCallbackBus.publish(intent?.data?.toString())
        setContent {
            val viewModel: RitavViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }

            // Phase 4: Lifecycle-aware hardware Accelerometer + Gyroscope controller
            val motionController = remember { MotionGestureController(applicationContext) }
            val motionState by motionController.motionState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current
            val sensorsAllowed = uiState.settings.sensorGesturesEnabled && !uiState.settings.reducedMotion

            LaunchedEffect(uiState.settings.sensorSensitivity) {
                motionController.updateSensitivity(uiState.settings.sensorSensitivity)
            }

            DisposableEffect(lifecycleOwner, sensorsAllowed) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            if (sensorsAllowed) {
                                motionController.start(uiState.settings.sensorSensitivity)
                            }
                        }
                        Lifecycle.Event.ON_PAUSE -> motionController.stop()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (sensorsAllowed && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    motionController.start(uiState.settings.sensorSensitivity)
                } else {
                    motionController.stop()
                }
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    motionController.stop()
                }
            }

            val activeLang = WorldLanguages.byCode(uiState.settings.languageCode)
            val appStrings = LocalizedStrings.forCode(activeLang.code)
            val layoutDir = if (activeLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            val favoriteAccessory = remember(uiState.settings.favoriteAccessory) {
                AvatarAccessory.fromName(uiState.settings.favoriteAccessory)
            }

            val isSystemDark = isSystemInDarkTheme()
            val resolvedDarkTheme = when (uiState.settings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }

            LaunchedEffect(resolvedDarkTheme) {
                if (resolvedDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                }
            }

            CompositionLocalProvider(
                LocalAppStrings provides appStrings,
                LocalLayoutDirection provides layoutDir,
                LocalDeviceMotionState provides motionState,
                LocalFavoriteAvatarAccessory provides favoriteAccessory
            ) {
                ai.ritav.agiagent.ui.theme.RitavThemeProvider(themeMode = uiState.settings.themeMode) {
                    Crossfade(
                        targetState = showSplash,
                        animationSpec = tween(if (uiState.settings.reducedMotion) 0 else 460),
                        label = "splashToWorkspace"
                    ) { inSplash ->
                        if (inSplash) {
                            SplashScreen(
                                reducedMotion = uiState.settings.reducedMotion,
                                onFinished = { showSplash = false }
                            )
                        } else {
                            RitavWorkspaceShell(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RitavWorkspaceShell(
    uiState: RitavUiState,
    viewModel: RitavViewModel
) {
    val strings = LocalAppStrings.current
    val motionState = LocalDeviceMotionState.current
    var activeTab by rememberSaveable { mutableStateOf(MainDestination.GRAPH) }
    var lastHandledShakeId by remember { mutableLongStateOf(motionState.lastShakeEventId) }

    // Optional Shake-to-Auto-Layout gesture hook
    LaunchedEffect(motionState.lastShakeEventId, uiState.settings.shakeToAutoLayout, uiState.settings.reducedMotion) {
        if (motionState.lastShakeEventId > lastHandledShakeId) {
            lastHandledShakeId = motionState.lastShakeEventId
            if (uiState.settings.shakeToAutoLayout && !uiState.settings.reducedMotion) {
                viewModel.autoLayoutActiveGraph()
            }
        }
    }

    BackHandler(enabled = activeTab != MainDestination.GRAPH) {
        activeTab = MainDestination.GRAPH
    }

    val dockItems = listOf(
        DockDestinationItem(MainDestination.GRAPH, strings.tabGraph, Icons.Default.AccountTree, 0, "nav_GRAPH"),
        DockDestinationItem(MainDestination.CHATS, strings.tabChats, Icons.Default.Forum, 0, "nav_CHATS"),
        DockDestinationItem(MainDestination.APPROVALS, strings.tabApprovals, Icons.Default.VerifiedUser, uiState.pendingApprovalCount, "nav_APPROVALS"),
        DockDestinationItem(MainDestination.MONITOR_3D, strings.tabMonitor, Icons.Default.Public, 0, "nav_MONITOR_3D"),
        DockDestinationItem(MainDestination.SETTINGS, strings.tabSettings, Icons.Default.Settings, 0, "nav_SETTINGS")
    )

    AuroraAmbientBackground(reducedMotion = uiState.settings.reducedMotion) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useGlassRail = maxWidth >= 600.dp
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0

            if (useGlassRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .imePadding()
                ) {
                    SpatialGlassRail(
                        items = dockItems,
                        selectedKey = activeTab,
                        onSelect = { activeTab = it }
                    )
                    WorkspaceContentColumn(
                        activeTab = activeTab,
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenAgentChat = { agentId ->
                            viewModel.openChatThread(agentId, isGroup = false)
                            activeTab = MainDestination.CHATS
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .imePadding()
                ) {
                    WorkspaceContentColumn(
                        activeTab = activeTab,
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenAgentChat = { agentId ->
                            viewModel.openChatThread(agentId, isGroup = false)
                            activeTab = MainDestination.CHATS
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    if (!isImeVisible) {
                        FloatingGlassDock(
                            items = dockItems,
                            selectedKey = activeTab,
                            onSelect = { activeTab = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceContentColumn(
    activeTab: MainDestination,
    uiState: RitavUiState,
    viewModel: RitavViewModel,
    onOpenAgentChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = uiState.bannerMessage != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it }
        ) {
            ProMaxToastBanner(
                message = uiState.bannerMessage.orEmpty(),
                isAlert = uiState.emergencyStopActive ||
                    (uiState.bannerMessage?.contains("Blocked", ignoreCase = true) == true) ||
                    (uiState.bannerMessage?.contains("Mismatch", ignoreCase = true) == true),
                onDismiss = { viewModel.dismissBanner() }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val duration = if (uiState.settings.reducedMotion) 0 else 220
                    fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
                },
                label = "tabTransition"
            ) { destination ->
                when (destination) {
                    MainDestination.GRAPH -> BlueprintGraphScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenAgentChat = onOpenAgentChat
                    )
                    MainDestination.CHATS -> ChatsWorkspaceScreen(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                    MainDestination.APPROVALS -> ApprovalsConnectorsScreen(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                    MainDestination.MONITOR_3D -> Monitor3DScreen(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                    MainDestination.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

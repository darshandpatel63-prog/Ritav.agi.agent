package ai.ritav.agiagent.ui.integrations

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.ritav.agiagent.data.GitHubReadOnlyAction
import ai.ritav.agiagent.data.GitHubDeviceAuthorization
import ai.ritav.agiagent.data.GitHubOAuthRevocation
import ai.ritav.agiagent.data.GitHubDeviceOAuth
import ai.ritav.agiagent.data.GitHubOAuthScope
import ai.ritav.agiagent.data.OAuthCallbackResult
import ai.ritav.agiagent.data.OAuthPkce
import ai.ritav.agiagent.data.OAuthPkceSession
import ai.ritav.agiagent.data.SlackOAuthCallbackBus
import ai.ritav.agiagent.data.SlackOAuthClient
import ai.ritav.agiagent.data.SlackWorkspaceUninstall
import ai.ritav.agiagent.data.SlackOAuthScope
import ai.ritav.agiagent.data.GitLabOAuthCallbackBus
import ai.ritav.agiagent.data.GitLabOAuthClient
import ai.ritav.agiagent.data.GitLabOAuthRevocation
import ai.ritav.agiagent.data.GitLabOAuthScope
import ai.ritav.agiagent.data.MicrosoftGraphDeviceAuthorization
import ai.ritav.agiagent.data.MicrosoftGraphDeviceOAuth
import ai.ritav.agiagent.data.MicrosoftGraphReadOnlyAction
import ai.ritav.agiagent.data.MicrosoftGraphReadOnlyActions
import ai.ritav.agiagent.data.SlackReadOnlyAction
import ai.ritav.agiagent.data.SlackReadOnlyActions
import ai.ritav.agiagent.data.SlackMessagingActions
import ai.ritav.agiagent.data.TelegramMessagingActions
import ai.ritav.agiagent.data.TelegramMessageRejectedException
import ai.ritav.agiagent.data.DiscordMessagingActions
import ai.ritav.agiagent.data.GitHubReadOnlyActions
import ai.ritav.agiagent.data.GitLabReadOnlyAction
import ai.ritav.agiagent.data.GitLabReadOnlyActions
import ai.ritav.agiagent.data.IntegrationConnectorEngine
import ai.ritav.agiagent.data.OpenApiEndpointAction
import ai.ritav.agiagent.data.ParsedOpenApiSpec
import ai.ritav.agiagent.data.UniversalApiRequest
import ai.ritav.agiagent.data.UniversalApiResponse
import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.ui.theme.BiolumCoral
import ai.ritav.agiagent.ui.theme.ElectricCyan
import ai.ritav.agiagent.ui.theme.LocalRitavGlass
import ai.ritav.agiagent.ui.theme.SolarAmber
import ai.ritav.agiagent.ui.theme.VerifiedMint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Phase 3 Integrations Hub Dialog:
 * 1) Saved Connectors (communication, developer and design APIs — Keystore-backed auth)
 * 2) Universal REST & GraphQL Live Test Console
 * 3) OpenAPI 3.x / Swagger 2.0 Spec Importer (SAF file picker, paste JSON, or HTTPS URL) -> 1-tap Blueprint Node spawner
 */
@Composable
fun IntegrationsHubDialog(
    projectName: String,
    isLocalOnly: Boolean,
    savedIntegrations: List<SavedIntegrationConnector>,
    testingConnectorId: String?,
    onSaveConnector: (
        name: String,
        preset: BuiltInConnectorPreset,
        baseUrl: String,
        authType: ConnectorAuthType,
        authHeaderName: String,
        authQueryParamName: String,
        rawSecret: String,
        defaultHeadersRaw: String,
        isLocalServer: Boolean
    ) -> Unit,
    onTestConnector: (String) -> Unit,
    onDeleteConnector: (String) -> Unit,
    onRequestGitHubDeviceAuthorization: suspend (String, List<GitHubOAuthScope>) -> Result<GitHubDeviceAuthorization>,
    onConnectGitHubDeviceAuthorization: suspend (String, GitHubDeviceAuthorization, (Long) -> Unit, String?) -> Result<Unit>,
    onRefreshGitHubOAuth: (String) -> Unit,
    onConfirmGitHubRemoteRevocation: (String) -> Unit,
    onConfirmGitLabRemoteRevocation: (String) -> Unit,
    onConnectSlackOAuth: suspend (String, String, String, String, String?) -> Result<Unit>,
    onConnectGitLabOAuth: suspend (String, String, String, String, String?) -> Result<Unit>,
    onRequestMicrosoftGraphDeviceAuthorization: suspend (String) -> Result<MicrosoftGraphDeviceAuthorization>,
    onConnectMicrosoftGraphDeviceAuthorization: suspend (String, MicrosoftGraphDeviceAuthorization, (Long) -> Unit, String?) -> Result<Unit>,
    onConfirmSlackAccessTokenRevocation: (String) -> Unit,
    onConfirmSlackWorkspaceUninstall: (String) -> Unit,
    onExecuteConsoleRequest: suspend (UniversalApiRequest) -> UniversalApiResponse,
    onFetchOpenApiUrl: suspend (String) -> Result<ParsedOpenApiSpec>,
    onSpawnHttpNode: (
        nodeName: String,
        subtitle: String,
        config: Map<String, String>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }

    // --- Tab 1: Add Connector Form State ---
    var showAddForm by remember { mutableStateOf(savedIntegrations.isEmpty()) }
    var selectedPreset by remember { mutableStateOf(BuiltInConnectorPreset.GITHUB) }
    var connName by remember { mutableStateOf(BuiltInConnectorPreset.GITHUB.displayName) }
    var connBaseUrl by remember { mutableStateOf(BuiltInConnectorPreset.GITHUB.defaultBaseUrl) }
    var connAuthType by remember { mutableStateOf(BuiltInConnectorPreset.GITHUB.defaultAuthType) }
    var connAuthHeader by remember { mutableStateOf(BuiltInConnectorPreset.GITHUB.defaultAuthHeaderName) }
    var connQueryParam by remember { mutableStateOf("api_key") }
    var connSecret by remember { mutableStateOf("") }
    var connHeadersRaw by remember {
        mutableStateOf(
            BuiltInConnectorPreset.GITHUB.defaultHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }
        )
    }
    var connIsLocalServer by remember { mutableStateOf(false) }

    // GitHub Device Flow state is ephemeral and never saved to workspace.
    var githubClientId by remember { mutableStateOf("") }
    var githubPendingClientId by remember { mutableStateOf<String?>(null) }
    var githubReconnectConnectorId by remember { mutableStateOf<String?>(null) }
    var githubPendingConnectorId by remember { mutableStateOf<String?>(null) }
    var githubRequestedScopes by remember { mutableStateOf(GitHubDeviceOAuth.defaultScopes().toSet()) }
    var githubDeviceAuthorization by remember { mutableStateOf<GitHubDeviceAuthorization?>(null) }
    var githubDeviceBusy by remember { mutableStateOf(false) }
    var githubDeviceStatus by remember { mutableStateOf("") }
    var githubDeviceError by remember { mutableStateOf<String?>(null) }
    var githubRemoteRevokeConnectorId by remember { mutableStateOf<String?>(null) }
    var githubRemoteRevokeError by remember { mutableStateOf<String?>(null) }
    var gitLabRemoteRevokeConnectorId by remember { mutableStateOf<String?>(null) }
    var gitLabRemoteRevokeError by remember { mutableStateOf<String?>(null) }

    // Slack OAuth PKCE state is memory-only. Neither verifier nor callback code is persisted.
    var slackClientId by remember { mutableStateOf("") }
    var slackRequestedScopes by remember { mutableStateOf(setOf(SlackOAuthScope.CHAT_WRITE)) }
    var slackPendingAuthorization by remember { mutableStateOf<OAuthPkceSession?>(null) }
    var slackPendingClientId by remember { mutableStateOf<String?>(null) }
    var slackReconnectConnectorId by remember { mutableStateOf<String?>(null) }
    var slackPendingConnectorId by remember { mutableStateOf<String?>(null) }
    var slackConnectBusy by remember { mutableStateOf(false) }
    var slackConnectStatus by remember { mutableStateOf("") }
    var slackConnectError by remember { mutableStateOf<String?>(null) }
    var slackAccessRevokeConnectorId by remember { mutableStateOf<String?>(null) }
    var slackWorkspaceUninstallConnectorId by remember { mutableStateOf<String?>(null) }
    var slackWorkspaceUninstallError by remember { mutableStateOf<String?>(null) }
    // Outbound Slack drafts and confirmation targets exist only in this dialog session.
    var slackMessageChannelInput by remember { mutableStateOf("") }
    var slackMessageText by remember { mutableStateOf("") }
    var slackMessageReviewConnectorId by remember { mutableStateOf<String?>(null) }
    var slackMessageSending by remember { mutableStateOf(false) }
    var slackMessageDeliveryUncertain by remember { mutableStateOf(false) }
    var slackMessageStatus by remember { mutableStateOf("") }
    var slackMessageStatusConnectorId by remember { mutableStateOf<String?>(null) }
    var slackMessageError by remember { mutableStateOf<String?>(null) }

    // Telegram Bot drafts and confirmation targets exist only in this dialog session.
    var telegramChatIdInput by remember { mutableStateOf("") }
    var telegramMessageText by remember { mutableStateOf("") }
    var telegramMessageReviewConnectorId by remember { mutableStateOf<String?>(null) }
    var telegramMessageSending by remember { mutableStateOf(false) }
    var telegramMessageDeliveryUncertain by remember { mutableStateOf(false) }
    var telegramMessageStatus by remember { mutableStateOf("") }
    var telegramMessageStatusConnectorId by remember { mutableStateOf<String?>(null) }
    var telegramMessageError by remember { mutableStateOf<String?>(null) }

    // Discord webhook drafts and confirmation targets exist only in this dialog session.
    var discordMessageText by remember { mutableStateOf("") }
    var discordMessageReviewConnectorId by remember { mutableStateOf<String?>(null) }
    var discordMessageSending by remember { mutableStateOf(false) }
    var discordMessageDeliveryUncertain by remember { mutableStateOf(false) }
    var discordMessageStatus by remember { mutableStateOf("") }
    var discordMessageStatusConnectorId by remember { mutableStateOf<String?>(null) }
    var discordMessageError by remember { mutableStateOf<String?>(null) }

    // GitLab PKCE state remains memory-only until a validated callback is exchanged.
    var gitLabClientId by remember { mutableStateOf("") }
    var gitLabRequestedScopes by remember { mutableStateOf(GitLabOAuthClient.defaultScopes().toSet()) }
    var gitLabPendingAuthorization by remember { mutableStateOf<OAuthPkceSession?>(null) }
    var gitLabPendingClientId by remember { mutableStateOf<String?>(null) }
    var gitLabReconnectConnectorId by remember { mutableStateOf<String?>(null) }
    var gitLabPendingConnectorId by remember { mutableStateOf<String?>(null) }
    var gitLabConnectBusy by remember { mutableStateOf(false) }
    var gitLabConnectStatus by remember { mutableStateOf("") }
    var gitLabConnectError by remember { mutableStateOf<String?>(null) }

    // Microsoft Graph device-code state is transient; device credentials never enter workspace state.
    var microsoftGraphClientId by remember { mutableStateOf("") }
    var microsoftGraphReconnectConnectorId by remember { mutableStateOf<String?>(null) }
    var microsoftGraphPendingClientId by remember { mutableStateOf<String?>(null) }
    var microsoftGraphPendingConnectorId by remember { mutableStateOf<String?>(null) }
    var microsoftGraphAuthorization by remember { mutableStateOf<MicrosoftGraphDeviceAuthorization?>(null) }
    var microsoftGraphConnectBusy by remember { mutableStateOf(false) }
    var microsoftGraphConnectStatus by remember { mutableStateOf("") }
    var microsoftGraphConnectError by remember { mutableStateOf<String?>(null) }

    // --- Tab 2: Live REST / GraphQL Console State ---
    var consoleMethod by remember { mutableStateOf("GET") }
    var consoleConnectorId by remember { mutableStateOf("") }
    var consoleUrl by remember { mutableStateOf("https://api.github.com/zen") }
    var consoleHeaders by remember { mutableStateOf("Accept: application/json") }
    var consoleQuery by remember { mutableStateOf("") }
    var consoleBody by remember { mutableStateOf("") }
    var consoleGqlVars by remember { mutableStateOf("") }
    var consoleJsonPath by remember { mutableStateOf("") }
    var consoleRunning by remember { mutableStateOf(false) }
    var consoleResponse by remember { mutableStateOf<UniversalApiResponse?>(null) }
    var selectedGitHubAction by remember { mutableStateOf(GitHubReadOnlyAction.MY_REPOSITORIES) }
    var githubRepositoryInput by remember { mutableStateOf("") }
    var githubWorkflowRunId by remember { mutableStateOf("") }
    var githubActionError by remember { mutableStateOf<String?>(null) }
    var githubActionApplied by remember { mutableStateOf(false) }
    var selectedGitLabAction by remember { mutableStateOf(GitLabReadOnlyAction.MY_PROJECTS) }
    var gitLabProjectId by remember { mutableStateOf("") }
    var gitLabActionError by remember { mutableStateOf<String?>(null) }
    var gitLabActionApplied by remember { mutableStateOf(false) }
    var selectedSlackAction by remember { mutableStateOf(SlackReadOnlyAction.WORKSPACE_MEMBERS) }
    var slackChannelIdInput by remember { mutableStateOf("") }
    var slackActionError by remember { mutableStateOf<String?>(null) }
    var slackActionApplied by remember { mutableStateOf(false) }
    var microsoftGraphProfileError by remember { mutableStateOf<String?>(null) }
    var microsoftGraphProfileApplied by remember { mutableStateOf(false) }

    // --- Tab 3: OpenAPI 3.x / Swagger 2.0 Importer State ---
    var openApiUrl by remember { mutableStateOf("") }
    var openApiRawJson by remember { mutableStateOf("") }
    var openApiSearch by remember { mutableStateOf("") }
    var openApiConnectorId by remember { mutableStateOf("") }
    var openApiLoading by remember { mutableStateOf(false) }
    var openApiError by remember { mutableStateOf<String?>(null) }
    var parsedSpec by remember { mutableStateOf<ParsedOpenApiSpec?>(null) }

    LaunchedEffect(Unit) {
        SlackOAuthCallbackBus.callbackUris.collect { callbackUri ->
            val pending = slackPendingAuthorization ?: return@collect
            val clientId = slackPendingClientId ?: return@collect
            if (pending.isExpired()) {
                slackPendingAuthorization = null
                slackPendingClientId = null
                slackPendingConnectorId = null
                slackConnectError = "Slack sign-in expired. Start a new authorization request."
                slackConnectStatus = ""
                return@collect
            }
            when (val callback = OAuthPkce.validateCallback(
                callbackUri = callbackUri,
                registeredRedirectUri = SlackOAuthClient.REDIRECT_URI,
                expectedState = pending.state
            )) {
                is OAuthCallbackResult.Authorized -> {
                    // Consume the in-memory PKCE session before suspending for token exchange.
                    // A duplicate/deep-link replay must not start a second exchange with the same code.
                    val reconnectConnectorId = slackPendingConnectorId
                    slackPendingAuthorization = null
                    slackPendingClientId = null
                    slackPendingConnectorId = null
                    slackConnectBusy = true
                    slackConnectError = null
                    slackConnectStatus = if (reconnectConnectorId != null) "Exchanging Slack reauthorization securely..." else "Exchanging Slack authorization securely..."
                    onConnectSlackOAuth(
                        clientId,
                        SlackOAuthClient.REDIRECT_URI,
                        callback.authorizationCode,
                        pending.codeVerifier,
                        reconnectConnectorId
                    ).onSuccess {
                        slackPendingAuthorization = null
                        slackPendingClientId = null
                        slackPendingConnectorId = null
                        slackReconnectConnectorId = null
                        slackClientId = ""
                        slackConnectStatus = "Slack authorization saved securely."
                        showAddForm = false
                    }.onFailure { error ->
                        slackConnectError = error.message ?: "Slack OAuth connection failed. Start again."
                        slackPendingAuthorization = null
                        slackPendingClientId = null
                        slackPendingConnectorId = null
                    }
                    slackConnectBusy = false
                }
                is OAuthCallbackResult.Denied -> {
                    slackConnectError = "Slack authorization was denied: ${callback.errorCode}"
                    slackPendingAuthorization = null
                    slackPendingClientId = null
                    slackPendingConnectorId = null
                    slackConnectStatus = ""
                }
                is OAuthCallbackResult.Rejected -> {
                    slackConnectError = callback.reason
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        GitLabOAuthCallbackBus.callbackUris.collect { callbackUri ->
            val pending = gitLabPendingAuthorization ?: return@collect
            val clientId = gitLabPendingClientId ?: return@collect
            if (pending.isExpired()) {
                gitLabPendingAuthorization = null
                gitLabPendingClientId = null
                gitLabPendingConnectorId = null
                gitLabConnectError = "GitLab sign-in expired. Start a new authorization request."
                gitLabConnectStatus = ""
                return@collect
            }
            when (val callback = OAuthPkce.validateCallback(
                callbackUri = callbackUri,
                registeredRedirectUri = GitLabOAuthClient.REDIRECT_URI,
                expectedState = pending.state
            )) {
                is OAuthCallbackResult.Authorized -> {
                    // Consume the in-memory PKCE session before suspending for token exchange.
                    // A duplicate/deep-link replay must not start a second exchange with the same code.
                    val reconnectConnectorId = gitLabPendingConnectorId
                    gitLabPendingAuthorization = null
                    gitLabPendingClientId = null
                    gitLabPendingConnectorId = null
                    gitLabConnectBusy = true
                    gitLabConnectError = null
                    gitLabConnectStatus = if (reconnectConnectorId != null) "Exchanging GitLab reauthorization securely..." else "Exchanging GitLab authorization securely..."
                    onConnectGitLabOAuth(
                        clientId,
                        GitLabOAuthClient.REDIRECT_URI,
                        callback.authorizationCode,
                        pending.codeVerifier,
                        reconnectConnectorId
                    ).onSuccess {
                        gitLabPendingAuthorization = null
                        gitLabPendingClientId = null
                        gitLabPendingConnectorId = null
                        gitLabReconnectConnectorId = null
                        gitLabClientId = ""
                        gitLabConnectStatus = "GitLab authorization saved securely."
                        showAddForm = false
                    }.onFailure { error ->
                        gitLabConnectError = error.message ?: "GitLab OAuth connection failed. Start again."
                        gitLabPendingAuthorization = null
                        gitLabPendingClientId = null
                        gitLabPendingConnectorId = null
                    }
                    gitLabConnectBusy = false
                }
                is OAuthCallbackResult.Denied -> {
                    gitLabConnectError = "GitLab authorization was denied: ${callback.errorCode}"
                    gitLabPendingAuthorization = null
                    gitLabPendingClientId = null
                    gitLabPendingConnectorId = null
                    gitLabConnectStatus = ""
                }
                is OAuthCallbackResult.Rejected -> {
                    gitLabConnectError = callback.reason
                }
            }
        }
    }

    val openApiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.onSuccess { text ->
                openApiRawJson = text
                IntegrationConnectorEngine.parseOpenApiSpecJson(text).onSuccess { spec ->
                    parsedSpec = spec
                    openApiError = null
                }.onFailure { err ->
                    openApiError = err.message ?: "Invalid OpenAPI JSON"
                }
            }.onFailure { err ->
                openApiError = "Could not read file: ${err.message}"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Api, contentDescription = null, tint = ElectricCyan)
                Column {
                    Text("API & Integrations Hub", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "$projectName • ${if (isLocalOnly) "LOCAL-ONLY (Outbound Blocked)" else "HTTPS + SSRF Guard ON"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLocalOnly) SolarAmber else VerifiedMint
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Connectors (${savedIntegrations.size})", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("integrations_tab_connectors")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("API Console", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("integrations_tab_console")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("OpenAPI 3.x", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("integrations_tab_openapi")
                    )
                }

                when (selectedTab) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isLocalOnly) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SolarAmber.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Lock, null, tint = SolarAmber, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Project is LOCAL-ONLY. You can still configure Keystore connectors now; live HTTP dispatch requires a non-local project.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SolarAmber
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Saved Connectors (${savedIntegrations.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = {
                                        githubReconnectConnectorId = null
                                        githubPendingConnectorId = null
                                        githubDeviceAuthorization = null
                                        githubPendingClientId = null
                                        slackReconnectConnectorId = null
                                        slackPendingConnectorId = null
                                        slackPendingAuthorization = null
                                        slackPendingClientId = null
                                        gitLabReconnectConnectorId = null
                                        gitLabPendingConnectorId = null
                                        gitLabPendingAuthorization = null
                                        gitLabPendingClientId = null
                                        microsoftGraphAuthorization = null
                                        microsoftGraphPendingClientId = null
                                        microsoftGraphPendingConnectorId = null
                                        microsoftGraphConnectError = null
                                        microsoftGraphConnectStatus = ""
                                        microsoftGraphReconnectConnectorId = null
                                        showAddForm = !showAddForm
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("toggle_add_connector_btn")
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (showAddForm) "Hide Form" else "New Connector", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            if (showAddForm) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = glass.glassTop,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Select Built-in Preset", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            BuiltInConnectorPreset.entries.forEach { preset ->
                                                FilterChip(
                                                    selected = selectedPreset == preset,
                                                    onClick = {
                                                        selectedPreset = preset
                                                        connName = preset.displayName
                                                        connBaseUrl = preset.defaultBaseUrl
                                                        connAuthType = preset.defaultAuthType
                                                        connAuthHeader = preset.defaultAuthHeaderName
                                                        connHeadersRaw = preset.defaultHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }
                                                    },
                                                    label = { Text(preset.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = connName,
                                            onValueChange = { connName = it },
                                            label = { Text("Connector Name *") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("connector_name_input")
                                        )
                                        OutlinedTextField(
                                            value = connBaseUrl,
                                            onValueChange = { connBaseUrl = it },
                                            label = { Text("Base HTTPS Endpoint URL *") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("connector_url_input")
                                        )
                                        Text("Authentication (Stored in Android Keystore)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ConnectorAuthType.entries.forEach { auth ->
                                                FilterChip(
                                                    selected = connAuthType == auth,
                                                    onClick = {
                                                        connAuthType = auth
                                                        if (auth == ConnectorAuthType.API_KEY_HEADER && connAuthHeader == "Authorization") {
                                                            connAuthHeader = "X-API-Key"
                                                        } else if (auth == ConnectorAuthType.BEARER_TOKEN) {
                                                            connAuthHeader = "Authorization"
                                                        }
                                                    },
                                                    label = { Text(auth.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        if (connAuthType == ConnectorAuthType.API_KEY_HEADER || connAuthType == ConnectorAuthType.BEARER_TOKEN) {
                                            OutlinedTextField(
                                                value = connAuthHeader,
                                                onValueChange = { connAuthHeader = it },
                                                label = { Text("Auth Header Name") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (connAuthType == ConnectorAuthType.QUERY_PARAM_KEY) {
                                            OutlinedTextField(
                                                value = connQueryParam,
                                                onValueChange = { connQueryParam = it },
                                                label = { Text("Query Parameter Name") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (connAuthType != ConnectorAuthType.NONE) {
                                            OutlinedTextField(
                                                value = connSecret,
                                                onValueChange = { connSecret = it },
                                                label = {
                                                    Text(
                                                        if (connAuthType == ConnectorAuthType.URL_PATH_TOKEN)
                                                            "Bot / Webhook Token Path (Encrypted in Keystore)"
                                                        else "Secret Token / Key (Encrypted in Keystore)"
                                                    )
                                                },
                                                visualTransformation = PasswordVisualTransformation(),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("connector_secret_input")
                                            )
                                        }
                                        if (selectedPreset == BuiltInConnectorPreset.GITHUB) {
                                            HorizontalDivider(color = glass.dockBorder)
                                            Text("GitHub OAuth Device Flow", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Use your own GitHub OAuth App. Enable Device Flow in its settings, then enter its public Client ID. No app secret is used.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            OutlinedTextField(
                                                value = githubClientId,
                                                onValueChange = { githubClientId = it.trim() },
                                                enabled = githubDeviceAuthorization == null && !githubDeviceBusy,
                                                label = { Text("GitHub OAuth App Client ID") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("github_oauth_client_id")
                                            )
                                            Text("Requested permissions", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                GitHubOAuthScope.entries.chunked(2).forEach { scopeRow ->
                                                    Row(
                                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        scopeRow.forEach { scopeOption ->
                                                            FilterChip(
                                                                selected = scopeOption in githubRequestedScopes,
                                                                enabled = githubDeviceAuthorization == null && !githubDeviceBusy,
                                                                onClick = {
                                                                    githubRequestedScopes = if (scopeOption in githubRequestedScopes) {
                                                                        githubRequestedScopes - scopeOption
                                                                    } else {
                                                                        githubRequestedScopes + scopeOption
                                                                    }
                                                                },
                                                                label = { Text(scopeOption.label, style = MaterialTheme.typography.labelSmall) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                "Private repositories (repo) is broad access. Select only the permissions needed. The default is profile read + offline access.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                            if (isLocalOnly) {
                                                Text("GitHub OAuth is disabled because this project is LOCAL-ONLY.", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                                            }
                                            if (githubReconnectConnectorId != null) Text("This authorization updates the selected GitHub connector in place; no duplicate connector is created.", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        githubDeviceBusy = true
                                                        githubDeviceError = null
                                                        githubDeviceStatus = "Requesting a GitHub device code..."
                                                        githubDeviceAuthorization = null
                                                        githubPendingClientId = null
                                                        githubPendingConnectorId = githubReconnectConnectorId
                                                        val requestClientId = githubClientId.trim()
                                                        val requestScopes = GitHubOAuthScope.entries.filter { it in githubRequestedScopes }
                                                        onRequestGitHubDeviceAuthorization(requestClientId, requestScopes)
                                                            .onSuccess { authorization ->
                                                                githubPendingClientId = requestClientId
                                                                githubDeviceAuthorization = authorization
                                                                githubDeviceStatus = "Enter this code at GitHub. Return here after approval."
                                                            }
                                                            .onFailure { error ->
                                                                githubDeviceError = error.message ?: "Could not start GitHub authorization."
                                                                githubDeviceStatus = ""
                                                            }
                                                        githubDeviceBusy = false
                                                    }
                                                },
                                                enabled = !isLocalOnly && !githubDeviceBusy && githubDeviceAuthorization == null && githubClientId.isNotBlank() && githubRequestedScopes.isNotEmpty(),
                                                modifier = Modifier.fillMaxWidth().testTag("github_device_request")
                                            ) {
                                                if (githubDeviceBusy && githubDeviceAuthorization == null) {
                                                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                }
                                                Text("Request GitHub Verification Code")
                                            }
                                            githubDeviceAuthorization?.let { authorization ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = SolarAmber.copy(alpha = 0.12f),
                                                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.45f)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text("Your one-time GitHub code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Text(authorization.userCode, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                                        Text("Expires in ${authorization.expiresInSeconds / 60} minutes • Device code stays private in memory.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                                                    clipboard?.setPrimaryClip(ClipData.newPlainText("GitHub verification code", authorization.userCode))
                                                                    githubDeviceStatus = if (clipboard != null) "Verification code copied." else "Clipboard is unavailable."
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                            ) { Text("Copy code", style = MaterialTheme.typography.labelSmall) }
                                                            Button(
                                                                onClick = {
                                                                    runCatching {
                                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authorization.verificationUri)))
                                                                    }.onFailure {
                                                                        githubDeviceError = "Could not open GitHub. Visit ${authorization.verificationUri} manually."
                                                                    }
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black)
                                                            ) { Text("Open GitHub", style = MaterialTheme.typography.labelSmall) }
                                                        }
                                                        Button(
                                                            onClick = {
                                                                scope.launch {
                                                                    githubDeviceBusy = true
                                                                    githubDeviceError = null
                                                                    githubDeviceStatus = "Waiting for GitHub approval..."
                                                                    onConnectGitHubDeviceAuthorization(
                                                                        githubPendingClientId.orEmpty(),
                                                                        authorization,
                                                                        { interval ->
                                                                            githubDeviceStatus = "Waiting for approval • next check in ${interval}s"
                                                                        },
                                                                        githubPendingConnectorId
                                                                    ).onSuccess {
                                                                        githubDeviceAuthorization = null
                                                                        githubPendingClientId = null
                                                                        githubPendingConnectorId = null
                                                                        githubReconnectConnectorId = null
                                                                        githubClientId = ""
                                                                        connSecret = ""
                                                                        githubDeviceStatus = "GitHub authorization saved securely."
                                                                        showAddForm = false
                                                                    }.onFailure { error ->
                                                                        githubDeviceError = error.message ?: "GitHub connection failed."
                                                                    }
                                                                    githubDeviceBusy = false
                                                                }
                                                            },
                                                            enabled = !githubDeviceBusy,
                                                            modifier = Modifier.fillMaxWidth().testTag("github_device_finish")
                                                        ) {
                                                            if (githubDeviceBusy) {
                                                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                                                Spacer(modifier = Modifier.width(6.dp))
                                                            }
                                                            Text("I've Approved on GitHub — Connect")
                                                        }
                                                        TextButton(
                                                            onClick = {
                                                                githubDeviceAuthorization = null
                                                                githubPendingClientId = null
                                                                githubPendingConnectorId = null
                                                                githubDeviceStatus = "Device authorization cancelled locally."
                                                                githubDeviceError = null
                                                            },
                                                            enabled = !githubDeviceBusy
                                                        ) { Text("Cancel device flow") }
                                                    }
                                                }
                                            }
                                            if (githubDeviceStatus.isNotBlank()) {
                                                Text(githubDeviceStatus, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            }
                                            githubDeviceError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral) }
                                        }
                                        if (selectedPreset == BuiltInConnectorPreset.MICROSOFT_GRAPH) {
                                            HorizontalDivider(color = glass.dockBorder)
                                            Text("Microsoft Graph Device Code OAuth", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Register your Microsoft Entra application as a public client and enable device-code public-client flow. Enter only its Application (client) ID. Ritav never asks for a client secret.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                            OutlinedTextField(
                                                value = microsoftGraphClientId,
                                                onValueChange = { microsoftGraphClientId = it.trim() },
                                                enabled = microsoftGraphAuthorization == null && !microsoftGraphConnectBusy,
                                                label = { Text("Microsoft Entra Application (client) ID") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("microsoft_graph_oauth_client_id")
                                            )
                                            Text(
                                                "Requested delegated permissions: User.Read + offline_access. This grants user-profile access only; Mail, Files, Calendar and Chat scopes are not requested.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isLocalOnly) Text("Microsoft Graph OAuth is disabled because this project is LOCAL-ONLY.", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                                            if (microsoftGraphReconnectConnectorId != null) Text("This authorization updates the selected Microsoft Graph connector in place.", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        microsoftGraphConnectBusy = true
                                                        microsoftGraphConnectError = null
                                                        microsoftGraphConnectStatus = "Requesting a Microsoft verification code..."
                                                        microsoftGraphAuthorization = null
                                                        microsoftGraphPendingClientId = null
                                                        microsoftGraphPendingConnectorId = microsoftGraphReconnectConnectorId
                                                        val requestClientId = microsoftGraphClientId.trim()
                                                        onRequestMicrosoftGraphDeviceAuthorization(requestClientId)
                                                            .onSuccess { authorization ->
                                                                microsoftGraphPendingClientId = requestClientId
                                                                microsoftGraphAuthorization = authorization
                                                                microsoftGraphConnectStatus = "Enter this code at Microsoft's official device sign-in page."
                                                            }
                                                            .onFailure { error ->
                                                                microsoftGraphConnectError = error.message ?: "Could not start Microsoft Graph authorization."
                                                                microsoftGraphConnectStatus = ""
                                                                microsoftGraphPendingConnectorId = null
                                                            }
                                                        microsoftGraphConnectBusy = false
                                                    }
                                                },
                                                enabled = !isLocalOnly && !microsoftGraphConnectBusy && microsoftGraphAuthorization == null && microsoftGraphClientId.isNotBlank(),
                                                modifier = Modifier.fillMaxWidth().testTag("microsoft_graph_device_request")
                                            ) { Text("Request Microsoft Verification Code") }
                                            microsoftGraphAuthorization?.let { authorization ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = SolarAmber.copy(alpha = 0.12f),
                                                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.45f)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text("Your one-time Microsoft code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Text(authorization.userCode, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                                        Text("Expires in ${authorization.expiresInSeconds / 60} minutes • The device code stays private in memory.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Microsoft verification code", authorization.userCode))
                                                                    microsoftGraphConnectStatus = if (clipboard != null) "Verification code copied." else "Clipboard is unavailable."
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                            ) { Text("Copy code", style = MaterialTheme.typography.labelSmall) }
                                                            Button(
                                                                onClick = {
                                                                    runCatching {
                                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authorization.verificationUri)))
                                                                    }.onFailure {
                                                                        microsoftGraphConnectError = "Could not open Microsoft. Visit ${MicrosoftGraphDeviceOAuth.VERIFICATION_URI} manually."
                                                                    }
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black)
                                                            ) { Text("Open Microsoft", style = MaterialTheme.typography.labelSmall) }
                                                        }
                                                        Button(
                                                            onClick = {
                                                                scope.launch {
                                                                    microsoftGraphConnectBusy = true
                                                                    microsoftGraphConnectError = null
                                                                    microsoftGraphConnectStatus = "Waiting for Microsoft approval..."
                                                                    onConnectMicrosoftGraphDeviceAuthorization(
                                                                        microsoftGraphPendingClientId.orEmpty(),
                                                                        authorization,
                                                                        { interval -> microsoftGraphConnectStatus = "Waiting for approval • next check in ${interval}s" },
                                                                        microsoftGraphPendingConnectorId
                                                                    ).onSuccess {
                                                                        microsoftGraphAuthorization = null
                                                                        microsoftGraphPendingClientId = null
                                                                        microsoftGraphPendingConnectorId = null
                                                                        microsoftGraphReconnectConnectorId = null
                                                                        microsoftGraphClientId = ""
                                                                        connSecret = ""
                                                                        microsoftGraphConnectStatus = "Microsoft Graph authorization saved securely."
                                                                        showAddForm = false
                                                                    }.onFailure { error ->
                                                                        microsoftGraphConnectError = error.message ?: "Microsoft Graph connection failed."
                                                                    }
                                                                    microsoftGraphConnectBusy = false
                                                                }
                                                            },
                                                            enabled = !microsoftGraphConnectBusy,
                                                            modifier = Modifier.fillMaxWidth().testTag("microsoft_graph_device_finish")
                                                        ) { Text(if (microsoftGraphConnectBusy) "Waiting for approval..." else "I've Approved on Microsoft — Connect") }
                                                        TextButton(
                                                            onClick = {
                                                                microsoftGraphAuthorization = null
                                                                microsoftGraphPendingClientId = null
                                                                microsoftGraphPendingConnectorId = null
                                                                microsoftGraphConnectStatus = "Microsoft authorization cancelled locally."
                                                                microsoftGraphConnectError = null
                                                            },
                                                            enabled = !microsoftGraphConnectBusy
                                                        ) { Text("Cancel device flow") }
                                                    }
                                                }
                                            }
                                            if (microsoftGraphConnectStatus.isNotBlank()) Text(microsoftGraphConnectStatus, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            microsoftGraphConnectError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral) }
                                        }
                                        if (selectedPreset == BuiltInConnectorPreset.MICROSOFT_GRAPH) {
                                            HorizontalDivider(color = glass.dockBorder)
                                            Text("Microsoft Graph Device Code OAuth", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Register your Microsoft Entra application as a public client and enable device-code public-client flow. Enter only its Application (client) ID. Ritav never asks for a client secret.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                            OutlinedTextField(
                                                value = microsoftGraphClientId,
                                                onValueChange = { microsoftGraphClientId = it.trim() },
                                                enabled = microsoftGraphAuthorization == null && !microsoftGraphConnectBusy,
                                                label = { Text("Microsoft Entra Application (client) ID") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("microsoft_graph_oauth_client_id")
                                            )
                                            Text(
                                                "Requested delegated permissions: User.Read + offline_access. This grants user-profile access only; Mail, Files, Calendar and Chat scopes are not requested.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isLocalOnly) Text("Microsoft Graph OAuth is disabled because this project is LOCAL-ONLY.", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                                            if (microsoftGraphReconnectConnectorId != null) Text("This authorization updates the selected Microsoft Graph connector in place.", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        microsoftGraphConnectBusy = true
                                                        microsoftGraphConnectError = null
                                                        microsoftGraphConnectStatus = "Requesting a Microsoft verification code..."
                                                        microsoftGraphAuthorization = null
                                                        microsoftGraphPendingClientId = null
                                                        microsoftGraphPendingConnectorId = microsoftGraphReconnectConnectorId
                                                        val requestClientId = microsoftGraphClientId.trim()
                                                        onRequestMicrosoftGraphDeviceAuthorization(requestClientId)
                                                            .onSuccess { authorization ->
                                                                microsoftGraphPendingClientId = requestClientId
                                                                microsoftGraphAuthorization = authorization
                                                                microsoftGraphConnectStatus = "Enter this code at Microsoft's official device sign-in page."
                                                            }
                                                            .onFailure { error ->
                                                                microsoftGraphConnectError = error.message ?: "Could not start Microsoft Graph authorization."
                                                                microsoftGraphConnectStatus = ""
                                                                microsoftGraphPendingConnectorId = null
                                                            }
                                                        microsoftGraphConnectBusy = false
                                                    }
                                                },
                                                enabled = !isLocalOnly && !microsoftGraphConnectBusy && microsoftGraphAuthorization == null && microsoftGraphClientId.isNotBlank(),
                                                modifier = Modifier.fillMaxWidth().testTag("microsoft_graph_device_request")
                                            ) { Text("Request Microsoft Verification Code") }
                                            microsoftGraphAuthorization?.let { authorization ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = SolarAmber.copy(alpha = 0.12f),
                                                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.45f)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text("Your one-time Microsoft code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Text(authorization.userCode, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                                        Text("Expires in ${authorization.expiresInSeconds / 60} minutes • The device code stays private in memory.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Microsoft verification code", authorization.userCode))
                                                                    microsoftGraphConnectStatus = if (clipboard != null) "Verification code copied." else "Clipboard is unavailable."
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                            ) { Text("Copy code", style = MaterialTheme.typography.labelSmall) }
                                                            Button(
                                                                onClick = {
                                                                    runCatching {
                                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authorization.verificationUri)))
                                                                    }.onFailure {
                                                                        microsoftGraphConnectError = "Could not open Microsoft. Visit ${MicrosoftGraphDeviceOAuth.VERIFICATION_URI} manually."
                                                                    }
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black)
                                                            ) { Text("Open Microsoft", style = MaterialTheme.typography.labelSmall) }
                                                        }
                                                        Button(
                                                            onClick = {
                                                                scope.launch {
                                                                    microsoftGraphConnectBusy = true
                                                                    microsoftGraphConnectError = null
                                                                    microsoftGraphConnectStatus = "Waiting for Microsoft approval..."
                                                                    onConnectMicrosoftGraphDeviceAuthorization(
                                                                        microsoftGraphPendingClientId.orEmpty(),
                                                                        authorization,
                                                                        { interval -> microsoftGraphConnectStatus = "Waiting for approval • next check in ${interval}s" },
                                                                        microsoftGraphPendingConnectorId
                                                                    ).onSuccess {
                                                                        microsoftGraphAuthorization = null
                                                                        microsoftGraphPendingClientId = null
                                                                        microsoftGraphPendingConnectorId = null
                                                                        microsoftGraphReconnectConnectorId = null
                                                                        microsoftGraphClientId = ""
                                                                        connSecret = ""
                                                                        microsoftGraphConnectStatus = "Microsoft Graph authorization saved securely."
                                                                        showAddForm = false
                                                                    }.onFailure { error ->
                                                                        microsoftGraphConnectError = error.message ?: "Microsoft Graph connection failed."
                                                                    }
                                                                    microsoftGraphConnectBusy = false
                                                                }
                                                            },
                                                            enabled = !microsoftGraphConnectBusy,
                                                            modifier = Modifier.fillMaxWidth().testTag("microsoft_graph_device_finish")
                                                        ) { Text(if (microsoftGraphConnectBusy) "Waiting for approval..." else "I've Approved on Microsoft — Connect") }
                                                        TextButton(
                                                            onClick = {
                                                                microsoftGraphAuthorization = null
                                                                microsoftGraphPendingClientId = null
                                                                microsoftGraphPendingConnectorId = null
                                                                microsoftGraphConnectStatus = "Microsoft authorization cancelled locally."
                                                                microsoftGraphConnectError = null
                                                            },
                                                            enabled = !microsoftGraphConnectBusy
                                                        ) { Text("Cancel device flow") }
                                                    }
                                                }
                                            }
                                            if (microsoftGraphConnectStatus.isNotBlank()) Text(microsoftGraphConnectStatus, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            microsoftGraphConnectError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral) }
                                        }
                                        if (selectedPreset == BuiltInConnectorPreset.GITLAB) {
                                            HorizontalDivider(color = glass.dockBorder)
                                            Text("GitLab OAuth 2.0 + PKCE", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Use your own GitLab.com OAuth application and set it as a public (non-confidential) client. Register the exact redirect URI below and enable only the scopes you need. Ritav never sends a client secret.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = glass.glassTop,
                                                border = BorderStroke(1.dp, glass.dockBorder),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        GitLabOAuthClient.REDIRECT_URI,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(onClick = {
                                                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                                                        clipboard?.setPrimaryClip(ClipData.newPlainText("GitLab OAuth redirect URI", GitLabOAuthClient.REDIRECT_URI))
                                                        gitLabConnectStatus = "GitLab redirect URI copied."
                                                    }) { Text("Copy") }
                                                }
                                            }
                                            OutlinedTextField(
                                                value = gitLabClientId,
                                                onValueChange = { gitLabClientId = it.trim() },
                                                enabled = gitLabPendingAuthorization == null && !gitLabConnectBusy,
                                                label = { Text("GitLab OAuth Application ID") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("gitlab_oauth_client_id")
                                            )
                                            Text("Requested permissions", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                GitLabOAuthScope.entries.chunked(2).forEach { scopeRow ->
                                                    Row(
                                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        scopeRow.forEach { scopeOption ->
                                                            FilterChip(
                                                                selected = scopeOption in gitLabRequestedScopes,
                                                                enabled = gitLabPendingAuthorization == null && !gitLabConnectBusy,
                                                                onClick = {
                                                                    gitLabRequestedScopes = if (scopeOption in gitLabRequestedScopes) {
                                                                        gitLabRequestedScopes - scopeOption
                                                                    } else {
                                                                        gitLabRequestedScopes + scopeOption
                                                                    }
                                                                },
                                                                label = { Text(scopeOption.label, style = MaterialTheme.typography.labelSmall) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                "Default: read_user + read_api. These are read-only scopes. read_repository is optional for repository file access; Ritav never requests the broad read/write api scope.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isLocalOnly) {
                                                Text("GitLab OAuth is disabled because this project is LOCAL-ONLY.", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                                            }
                                            if (gitLabReconnectConnectorId != null) Text("This authorization updates the selected GitLab connector in place.", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            Button(
                                                onClick = {
                                                    val clientId = gitLabClientId.trim()
                                                    val selectedScopes = GitLabOAuthScope.entries.filter { it in gitLabRequestedScopes }
                                                    GitLabOAuthClient.createAuthorizationSession(clientId, selectedScopes)
                                                        .onSuccess { session ->
                                                            gitLabPendingAuthorization = session
                                                            gitLabPendingClientId = clientId
                                                            gitLabPendingConnectorId = gitLabReconnectConnectorId
                                                            gitLabConnectError = null
                                                            gitLabConnectStatus = if (gitLabPendingConnectorId != null) "Opening GitLab reauthorization in your browser..." else "Opening GitLab consent in your browser..."
                                                            runCatching {
                                                                context.startActivity(
                                                                    Intent(Intent.ACTION_VIEW, Uri.parse(session.authorizationUrl))
                                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                )
                                                            }.onFailure {
                                                                gitLabPendingAuthorization = null
                                                                gitLabPendingClientId = null
                                                                gitLabConnectError = "Could not open GitLab consent. Check that a browser is installed."
                                                            }
                                                        }
                                                        .onFailure { error ->
                                                            gitLabConnectError = error.message ?: "Could not start GitLab OAuth."
                                                        }
                                                },
                                                enabled = !isLocalOnly && !gitLabConnectBusy &&
                                                    gitLabPendingAuthorization == null && gitLabClientId.isNotBlank() &&
                                                    gitLabRequestedScopes.isNotEmpty(),
                                                modifier = Modifier.fillMaxWidth().testTag("gitlab_oauth_start")
                                            ) { Text("Connect GitLab Account") }
                                            if (gitLabPendingAuthorization != null) {
                                                Text(
                                                    "Waiting for GitLab consent. After approval, GitLab returns to Ritav automatically. PKCE verifier and callback code remain in memory only.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = VerifiedMint
                                                )
                                                TextButton(
                                                    onClick = {
                                                        gitLabPendingAuthorization = null
                                                        gitLabPendingClientId = null
                                                        gitLabPendingConnectorId = null
                                                        gitLabConnectStatus = "GitLab OAuth cancelled locally."
                                                        gitLabConnectError = null
                                                    },
                                                    enabled = !gitLabConnectBusy
                                                ) { Text("Cancel GitLab connection") }
                                            }
                                            if (gitLabConnectStatus.isNotBlank()) {
                                                Text(gitLabConnectStatus, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            }
                                            gitLabConnectError?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                            }
                                        }
                                        if (selectedPreset == BuiltInConnectorPreset.SLACK_WEB_API) {
                                            HorizontalDivider(color = glass.dockBorder)
                                            Text("Slack OAuth 2.0 + PKCE", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Use your own Slack app. Enable PKCE in OAuth & Permissions (one-way setting), register the exact redirect URI below, and configure these as User Token Scopes only. Mobile custom-scheme redirects cannot request bot scopes.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = glass.glassTop,
                                                border = BorderStroke(1.dp, glass.dockBorder),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        SlackOAuthClient.REDIRECT_URI,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(onClick = {
                                                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                                                        clipboard?.setPrimaryClip(ClipData.newPlainText("Slack OAuth redirect URI", SlackOAuthClient.REDIRECT_URI))
                                                        slackConnectStatus = "Slack redirect URI copied."
                                                    }) { Text("Copy") }
                                                }
                                            }
                                            OutlinedTextField(
                                                value = slackClientId,
                                                onValueChange = { slackClientId = it.trim() },
                                                enabled = slackPendingAuthorization == null && !slackConnectBusy,
                                                label = { Text("Slack App Client ID") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("slack_oauth_client_id")
                                            )
                                            Text("Requested user permissions", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                SlackOAuthScope.entries.chunked(2).forEach { scopeRow ->
                                                    Row(
                                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        scopeRow.forEach { scopeOption ->
                                                            FilterChip(
                                                                selected = scopeOption in slackRequestedScopes,
                                                                enabled = slackPendingAuthorization == null && !slackConnectBusy,
                                                                onClick = {
                                                                    slackRequestedScopes = if (scopeOption in slackRequestedScopes) {
                                                                        slackRequestedScopes - scopeOption
                                                                    } else {
                                                                        slackRequestedScopes + scopeOption
                                                                    }
                                                                },
                                                                label = { Text(scopeOption.label, style = MaterialTheme.typography.labelSmall) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                "Selected permissions are sent as user_scope. This mobile PKCE flow never requests Slack bot scopes.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isLocalOnly) {
                                                Text("Slack OAuth is disabled because this project is LOCAL-ONLY.", style = MaterialTheme.typography.labelSmall, color = SolarAmber)
                                            }
                                            if (slackReconnectConnectorId != null) Text("This authorization updates the selected Slack connector in place.", style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            Button(
                                                onClick = {
                                                    val clientId = slackClientId.trim()
                                                    val selectedScopes = SlackOAuthScope.entries.filter { it in slackRequestedScopes }
                                                    SlackOAuthClient.createAuthorizationSession(clientId, selectedScopes)
                                                        .onSuccess { session ->
                                                            slackPendingAuthorization = session
                                                            slackPendingClientId = clientId
                                                            slackPendingConnectorId = slackReconnectConnectorId
                                                            slackConnectError = null
                                                            slackConnectStatus = if (slackPendingConnectorId != null) "Opening Slack reauthorization in your browser..." else "Opening Slack consent in your browser..."
                                                            runCatching {
                                                                context.startActivity(
                                                                    Intent(Intent.ACTION_VIEW, Uri.parse(session.authorizationUrl))
                                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                )
                                                            }.onFailure {
                                                                slackPendingAuthorization = null
                                                                slackPendingClientId = null
                                                                slackConnectError = "Could not open Slack consent. Check that a browser is installed."
                                                            }
                                                        }
                                                        .onFailure { error ->
                                                            slackConnectError = error.message ?: "Could not start Slack OAuth."
                                                        }
                                                },
                                                enabled = !isLocalOnly && !slackConnectBusy &&
                                                    slackPendingAuthorization == null && slackClientId.isNotBlank() &&
                                                    slackRequestedScopes.isNotEmpty(),
                                                modifier = Modifier.fillMaxWidth().testTag("slack_oauth_start")
                                            ) {
                                                Text("Connect Slack Account")
                                            }
                                            if (slackPendingAuthorization != null) {
                                                Text(
                                                    "Waiting for Slack consent. After approval, Slack returns to Ritav automatically. The PKCE verifier remains in memory only.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = VerifiedMint
                                                )
                                                TextButton(
                                                    onClick = {
                                                        slackPendingAuthorization = null
                                                        slackPendingClientId = null
                                                        slackPendingConnectorId = null
                                                        slackConnectStatus = "Slack OAuth cancelled locally."
                                                        slackConnectError = null
                                                    },
                                                    enabled = !slackConnectBusy
                                                ) { Text("Cancel Slack connection") }
                                            }
                                            if (slackConnectStatus.isNotBlank()) {
                                                Text(slackConnectStatus, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                            }
                                            slackConnectError?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                            }
                                        }
                                        OutlinedTextField(
                                            value = connHeadersRaw,
                                            onValueChange = { connHeadersRaw = it },
                                            label = { Text("Default Headers (Key: Value per line)") },
                                            minLines = 2,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Allow Local LAN / Loopback Server", style = MaterialTheme.typography.labelMedium)
                                                Text("Enable only for self-hosted/LAN APIs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Switch(checked = connIsLocalServer, onCheckedChange = { connIsLocalServer = it })
                                        }
                                        if (selectedPreset != BuiltInConnectorPreset.MICROSOFT_GRAPH) {
                                        if (selectedPreset != BuiltInConnectorPreset.MICROSOFT_GRAPH) {
                                        Button(
                                            onClick = {
                                                if (connName.isNotBlank() && connBaseUrl.isNotBlank()) {
                                                    onSaveConnector(
                                                        connName.trim(),
                                                        selectedPreset,
                                                        connBaseUrl.trim(),
                                                        connAuthType,
                                                        connAuthHeader.trim().ifBlank { "Authorization" },
                                                        connQueryParam.trim().ifBlank { "api_key" },
                                                        connSecret.trim(),
                                                        connHeadersRaw.trim(),
                                                        connIsLocalServer
                                                    )
                                                    connSecret = ""
                                                    showAddForm = false
                                                }
                                            },
                                            enabled = connName.isNotBlank() && connBaseUrl.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black),
                                            modifier = Modifier.fillMaxWidth().testTag("save_connector_btn")
                                        ) {
                                            Icon(Icons.Default.VpnKey, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Save Encrypted Connector", fontWeight = FontWeight.Bold)
                                        }
                                        } else {
                                            Text(
                                                "Use the Microsoft verification-code flow above to connect or reauthorize. Manual token Save is disabled for this preset.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        } else {
                                            Text(
                                                "Use the Microsoft verification-code flow above to connect or reauthorize. Manual token Save is disabled for this preset.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (savedIntegrations.isEmpty()) {
                                Text(
                                    text = "No API connectors saved yet. Add GitHub, Telegram, Slack, Discord, Notion, GraphQL, or any custom REST endpoint above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                savedIntegrations.forEach { conn ->
                                    val isTesting = testingConnectorId == conn.id
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = glass.glassTop,
                                        border = BorderStroke(1.dp, glass.dockBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(conn.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        text = IntegrationConnectorEngine.displayConnectorBaseUrl(conn),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = ElectricCyan,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onDeleteConnector(conn.id) },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = if (conn.usesOAuthTokens) "Remove local OAuth connector; provider authorization may remain active" else "Delete connector",
                                                        tint = BiolumCoral,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${conn.authType.label}${if (conn.maskedSecretTail.isNotBlank()) " • Keystore ${conn.maskedSecretTail}" else ""} • ${conn.lastTestStatus}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    conn.lastTestStatus.startsWith("REAUTHORIZE REQUIRED") -> BiolumCoral
                                                    conn.lastTestStatus.startsWith("OK") -> VerifiedMint
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 2
                                            )
                                            if (conn.usesOAuthTokens && conn.lastTestStatus.startsWith("REAUTHORIZE REQUIRED")) {
                                                Text(
                                                    "The provider rejected the saved authorization. Reauthorize below; Ritav will preserve this connector and its project association.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SolarAmber
                                                )
                                            }
                                            if (conn.usesOAuthTokens && conn.preset == BuiltInConnectorPreset.GITHUB) {
                                                OutlinedButton(
                                                    onClick = {
                                                        githubClientId = conn.oauthClientId
                                                        githubRequestedScopes = GitHubOAuthScope.entries.filter { it.wireValue in conn.oauthGrantedScopes }.toSet()
                                                            .ifEmpty { GitHubDeviceOAuth.defaultScopes().toSet() }
                                                        githubReconnectConnectorId = conn.id
                                                        githubDeviceAuthorization = null
                                                        githubPendingClientId = null
                                                        githubPendingConnectorId = null
                                                        githubDeviceError = null
                                                        githubDeviceStatus = ""
                                                        selectedPreset = BuiltInConnectorPreset.GITHUB
                                                        showAddForm = true
                                                        selectedTab = 0
                                                    },
                                                    enabled = !isTesting && !isLocalOnly && conn.oauthClientId.isNotBlank(),
                                                    modifier = Modifier.testTag("reauthorize_github_oauth"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) { Text("Reauthorize GitHub", style = MaterialTheme.typography.labelSmall) }
                                                Text(
                                                    text = "GitHub OAuth • ${conn.oauthGrantedScopes.joinToString().ifBlank { "Scopes not returned" }} • ${if (conn.oauthHasRefreshToken) "Refresh available" else "Reconnect for refresh"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan,
                                                    maxLines = 2
                                                )
                                                OutlinedButton(
                                                    onClick = { onRefreshGitHubOAuth(conn.id) },
                                                    enabled = !isTesting && conn.oauthHasRefreshToken,
                                                    modifier = Modifier.testTag("refresh_github_oauth_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text(if (isTesting) "Refreshing..." else "Refresh OAuth Token", style = MaterialTheme.typography.labelSmall)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        val settingsUrl = GitHubOAuthRevocation.authorizationSettingsUrl(conn.oauthClientId).getOrElse {
                                                            githubRemoteRevokeError = it.message ?: "GitHub access settings URL is invalid."
                                                            return@OutlinedButton
                                                        }
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(Intent.ACTION_VIEW, Uri.parse(settingsUrl))
                                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            )
                                                        }.onSuccess {
                                                            githubRemoteRevokeError = null
                                                        }.onFailure {
                                                            githubRemoteRevokeError = "Could not open GitHub. Visit the official access settings in your browser."
                                                        }
                                                    },
                                                    enabled = !isTesting && conn.oauthClientId.isNotBlank(),
                                                    modifier = Modifier.testTag("open_github_oauth_settings_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Open GitHub access settings", style = MaterialTheme.typography.labelSmall)
                                                }
                                                OutlinedButton(
                                                    onClick = { githubRemoteRevokeConnectorId = conn.id },
                                                    enabled = !isTesting,
                                                    modifier = Modifier.testTag("confirm_github_remote_revoke_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("I've revoked access on GitHub", style = MaterialTheme.typography.labelSmall)
                                                }
                                                Text(
                                                    "Revoke Ritav in GitHub first. This app cannot verify the remote change; confirmation below only removes saved local access.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SolarAmber
                                                )
                                                githubRemoteRevokeError?.let { message ->
                                                    Text(message, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                                }
                                            }
                                            if (conn.usesOAuthTokens && conn.preset == BuiltInConnectorPreset.MICROSOFT_GRAPH) {
                                                OutlinedButton(
                                                    onClick = {
                                                        microsoftGraphClientId = conn.oauthClientId
                                                        microsoftGraphReconnectConnectorId = conn.id
                                                        microsoftGraphAuthorization = null
                                                        microsoftGraphPendingClientId = null
                                                        microsoftGraphPendingConnectorId = null
                                                        microsoftGraphConnectError = null
                                                        microsoftGraphConnectStatus = ""
                                                        selectedPreset = BuiltInConnectorPreset.MICROSOFT_GRAPH
                                                        showAddForm = true
                                                        selectedTab = 0
                                                    },
                                                    enabled = !isTesting && !isLocalOnly && conn.oauthClientId.isNotBlank(),
                                                    modifier = Modifier.testTag("reauthorize_microsoft_graph_oauth"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) { Text("Reauthorize Microsoft Graph", style = MaterialTheme.typography.labelSmall) }
                                                Text(
                                                    text = "Microsoft Graph delegated OAuth • ${conn.oauthGrantedScopes.joinToString().ifBlank { "Scopes not returned" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    "Access tokens refresh on demand before Graph requests. Rotated refresh credentials are verified in Android Keystore.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (conn.usesOAuthTokens && conn.preset == BuiltInConnectorPreset.MICROSOFT_GRAPH) {
                                                OutlinedButton(
                                                    onClick = {
                                                        microsoftGraphClientId = conn.oauthClientId
                                                        microsoftGraphReconnectConnectorId = conn.id
                                                        microsoftGraphAuthorization = null
                                                        microsoftGraphPendingClientId = null
                                                        microsoftGraphPendingConnectorId = null
                                                        microsoftGraphConnectError = null
                                                        microsoftGraphConnectStatus = ""
                                                        selectedPreset = BuiltInConnectorPreset.MICROSOFT_GRAPH
                                                        showAddForm = true
                                                        selectedTab = 0
                                                    },
                                                    enabled = !isTesting && !isLocalOnly && conn.oauthClientId.isNotBlank(),
                                                    modifier = Modifier.testTag("reauthorize_microsoft_graph_oauth"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) { Text("Reauthorize Microsoft Graph", style = MaterialTheme.typography.labelSmall) }
                                                Text(
                                                    text = "Microsoft Graph delegated OAuth • ${conn.oauthGrantedScopes.joinToString().ifBlank { "Scopes not returned" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    "Access tokens refresh on demand before Graph requests. Rotated refresh credentials are verified in Android Keystore.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (conn.usesOAuthTokens && conn.preset == BuiltInConnectorPreset.GITLAB) {
                                                OutlinedButton(
                                                    onClick = {
                                                        gitLabClientId = conn.oauthClientId
                                                        gitLabRequestedScopes = GitLabOAuthScope.entries.filter { it.wireValue in conn.oauthGrantedScopes }.toSet()
                                                            .ifEmpty { GitLabOAuthClient.defaultScopes().toSet() }
                                                        gitLabReconnectConnectorId = conn.id
                                                        gitLabPendingAuthorization = null
                                                        gitLabPendingClientId = null
                                                        gitLabPendingConnectorId = null
                                                        gitLabConnectError = null
                                                        gitLabConnectStatus = ""
                                                        selectedPreset = BuiltInConnectorPreset.GITLAB
                                                        showAddForm = true
                                                        selectedTab = 0
                                                    },
                                                    enabled = !isTesting && !isLocalOnly && conn.oauthClientId.isNotBlank(),
                                                    modifier = Modifier.testTag("reauthorize_gitlab_oauth"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) { Text("Reauthorize GitLab", style = MaterialTheme.typography.labelSmall) }
                                                Text(
                                                    text = "GitLab OAuth • ${conn.oauthGrantedScopes.joinToString().ifBlank { "Scopes not returned" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    "Access tokens refresh before expiry when GitLab provides a refresh token. Rotated tokens are verified in Android Keystore.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(
                                                                    Intent.ACTION_VIEW,
                                                                    Uri.parse(GitLabOAuthRevocation.authorizationSettingsUrl())
                                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            )
                                                        }.onSuccess {
                                                            gitLabRemoteRevokeError = null
                                                        }.onFailure {
                                                            gitLabRemoteRevokeError = "Could not open GitLab. Visit the official Authorized applications settings in your browser."
                                                        }
                                                    },
                                                    enabled = !isTesting,
                                                    modifier = Modifier.testTag("open_gitlab_oauth_settings_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Open GitLab access settings", style = MaterialTheme.typography.labelSmall)
                                                }
                                                OutlinedButton(
                                                    onClick = { gitLabRemoteRevokeConnectorId = conn.id },
                                                    enabled = !isTesting,
                                                    modifier = Modifier.testTag("confirm_gitlab_remote_revoke_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("I've revoked access on GitLab", style = MaterialTheme.typography.labelSmall)
                                                }
                                                Text(
                                                    "GitLab must revoke this OAuth application in Authorized applications first. Ritav cannot verify the remote change; the confirmation below only removes saved local access.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SolarAmber
                                                )
                                                gitLabRemoteRevokeError?.let { message ->
                                                    Text(message, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                                }
                                            }
                                            if (conn.usesOAuthTokens && conn.preset == BuiltInConnectorPreset.SLACK_WEB_API) {
                                                OutlinedButton(
                                                    onClick = {
                                                        slackClientId = conn.oauthClientId
                                                        slackRequestedScopes = SlackOAuthScope.entries.filter { it.wireValue in conn.oauthGrantedScopes }.toSet()
                                                            .ifEmpty { setOf(SlackOAuthScope.CHAT_WRITE) }
                                                        slackReconnectConnectorId = conn.id
                                                        slackPendingAuthorization = null
                                                        slackPendingClientId = null
                                                        slackPendingConnectorId = null
                                                        slackConnectError = null
                                                        slackConnectStatus = ""
                                                        selectedPreset = BuiltInConnectorPreset.SLACK_WEB_API
                                                        showAddForm = true
                                                        selectedTab = 0
                                                    },
                                                    enabled = !isTesting && !isLocalOnly && conn.oauthClientId.isNotBlank(),
                                                    modifier = Modifier.testTag("reauthorize_slack_oauth"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) { Text("Reauthorize Slack", style = MaterialTheme.typography.labelSmall) }
                                                Text(
                                                    text = "Slack user OAuth • ${conn.oauthGrantedScopes.joinToString().ifBlank { "Scopes not returned" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    "Access tokens refresh automatically before Slack API requests. Refresh tokens expire after 30 days.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                HorizontalDivider(color = glass.dockBorder)
                                                Text(
                                                    "Send a Slack message",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "This sends one user-authored message through this Slack account only after you review and confirm it. Ritav agents cannot trigger this screen silently.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (SlackMessagingActions.REQUIRED_SCOPE !in conn.oauthGrantedScopes) {
                                                    Text(
                                                        "The connected Slack grant does not include chat:write. Reauthorize this connector and select Send messages to enable outbound messaging.",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SolarAmber
                                                    )
                                                }
                                                OutlinedTextField(
                                                    value = slackMessageChannelInput,
                                                    onValueChange = {
                                                        slackMessageChannelInput = it
                                                        slackMessageError = null
                                                    },
                                                    label = { Text("Slack channel / conversation ID") },
                                                    singleLine = true,
                                                    enabled = !slackMessageSending,
                                                    modifier = Modifier.fillMaxWidth().testTag("slack_message_channel_id")
                                                )
                                                OutlinedTextField(
                                                    value = slackMessageText,
                                                    onValueChange = {
                                                        slackMessageText = it
                                                        slackMessageError = null
                                                    },
                                                    label = { Text("Message") },
                                                    minLines = 2,
                                                    maxLines = 5,
                                                    enabled = !slackMessageSending,
                                                    modifier = Modifier.fillMaxWidth().testTag("slack_message_text")
                                                )
                                                Text(
                                                    "${slackMessageText.length}/${SlackMessagingActions.MAX_MESSAGE_LENGTH} characters",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Button(
                                                    onClick = {
                                                        SlackMessagingActions.buildPostMessageBody(
                                                            slackMessageChannelInput,
                                                            slackMessageText
                                                        ).onSuccess {
                                                            slackMessageError = null
                                                            slackMessageDeliveryUncertain = false
                                                            slackMessageReviewConnectorId = conn.id
                                                        }.onFailure { error ->
                                                            slackMessageError = error.message ?: "Review the Slack channel and message."
                                                        }
                                                    },
                                                    enabled = !isLocalOnly &&
                                                        !isTesting &&
                                                        !slackMessageSending &&
                                                        !slackMessageDeliveryUncertain &&
                                                        SlackMessagingActions.canSendMessage(conn) &&
                                                        slackMessageText.isNotBlank() &&
                                                        slackMessageText.length <= SlackMessagingActions.MAX_MESSAGE_LENGTH,
                                                    modifier = Modifier.fillMaxWidth().testTag("slack_message_review")
                                                ) {
                                                    Text("Review message before sending")
                                                }
                                                if (slackMessageStatusConnectorId == conn.id && slackMessageStatus.isNotBlank()) {
                                                    Text(
                                                        slackMessageStatus,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = VerifiedMint
                                                    )
                                                }
                                                slackMessageError?.let {
                                                    Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                                }
                                                if (slackMessageDeliveryUncertain) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            slackMessageDeliveryUncertain = false
                                                            slackMessageError = "Check Slack first; then review the message again only if it was not delivered."
                                                        },
                                                        enabled = !slackMessageSending && !isLocalOnly,
                                                        modifier = Modifier.testTag("slack_message_retry_after_check")
                                                    ) { Text("I checked Slack — allow another review", style = MaterialTheme.typography.labelSmall) }
                                                }
                                                OutlinedButton(
                                                    onClick = { slackAccessRevokeConnectorId = conn.id },
                                                    enabled = !isTesting,
                                                    modifier = Modifier.testTag("revoke_slack_access_token_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Revoke Slack access token", style = MaterialTheme.typography.labelSmall)
                                                }
                                                Text(
                                                    "Slack revokes one access token only. For complete workspace removal, use Slack's Manage apps page and remove Ritav there. After Slack confirms the uninstall in its UI, return here and confirm so Ritav can wipe local OAuth credentials.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SolarAmber
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(
                                                                    Intent.ACTION_VIEW,
                                                                    Uri.parse(SlackWorkspaceUninstall.manageAppsUrl())
                                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            )
                                                        }.onSuccess {
                                                            slackWorkspaceUninstallError = null
                                                        }.onFailure {
                                                            slackWorkspaceUninstallError = "Could not open Slack. Use your workspace name > Tools & settings > Manage apps > Installed Apps."
                                                        }
                                                    },
                                                    enabled = !isTesting,
                                                    modifier = Modifier.testTag("open_slack_manage_apps_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("Open Slack Manage Apps", style = MaterialTheme.typography.labelSmall)
                                                }
                                                OutlinedButton(
                                                    onClick = { slackWorkspaceUninstallConnectorId = conn.id },
                                                    enabled = !isTesting,
                                                    modifier = Modifier.testTag("confirm_slack_workspace_uninstall_${conn.id}"),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text("I've removed Ritav from Slack", style = MaterialTheme.typography.labelSmall)
                                                }
                                                slackWorkspaceUninstallError?.let {
                                                    Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                                }
                                            }
                                            if (conn.preset == BuiltInConnectorPreset.TELEGRAM_BOT) {
                                                HorizontalDivider(color = glass.dockBorder)
                                                Text(
                                                    "Send a Telegram message",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "Uses this saved bot token. Enter a numeric chat ID or public @username. A user usually must start the bot first; for groups/channels, add the bot and grant posting permission.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                OutlinedTextField(
                                                    value = telegramChatIdInput,
                                                    onValueChange = {
                                                        telegramChatIdInput = it
                                                        telegramMessageError = null
                                                    },
                                                    label = { Text("Telegram chat ID or @username") },
                                                    singleLine = true,
                                                    enabled = !telegramMessageSending,
                                                    modifier = Modifier.fillMaxWidth().testTag("telegram_message_chat_id")
                                                )
                                                OutlinedTextField(
                                                    value = telegramMessageText,
                                                    onValueChange = {
                                                        telegramMessageText = it
                                                        telegramMessageError = null
                                                    },
                                                    label = { Text("Message") },
                                                    minLines = 2,
                                                    maxLines = 5,
                                                    enabled = !telegramMessageSending,
                                                    modifier = Modifier.fillMaxWidth().testTag("telegram_message_text")
                                                )
                                                Text(
                                                    "${telegramMessageText.length}/${TelegramMessagingActions.MAX_MESSAGE_LENGTH} characters",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Button(
                                                    onClick = {
                                                        TelegramMessagingActions.buildSendMessageBody(
                                                            telegramChatIdInput,
                                                            telegramMessageText
                                                        ).onSuccess {
                                                            telegramMessageError = null
                                                            telegramMessageDeliveryUncertain = false
                                                            telegramMessageReviewConnectorId = conn.id
                                                        }.onFailure { error ->
                                                            telegramMessageError = error.message
                                                                ?: "Review the Telegram chat and message."
                                                        }
                                                    },
                                                    enabled = !isLocalOnly &&
                                                        !isTesting &&
                                                        !telegramMessageSending &&
                                                        !telegramMessageDeliveryUncertain &&
                                                        TelegramMessagingActions.canSendMessage(conn) &&
                                                        telegramMessageText.isNotBlank() &&
                                                        telegramMessageText.length <= TelegramMessagingActions.MAX_MESSAGE_LENGTH,
                                                    modifier = Modifier.fillMaxWidth().testTag("telegram_message_review")
                                                ) {
                                                    Text("Review message before sending")
                                                }
                                                if (telegramMessageStatusConnectorId == conn.id && telegramMessageStatus.isNotBlank()) {
                                                    Text(
                                                        telegramMessageStatus,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = VerifiedMint
                                                    )
                                                }
                                                telegramMessageError?.let {
                                                    Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                                }
                                                if (telegramMessageDeliveryUncertain) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            telegramMessageDeliveryUncertain = false
                                                            telegramMessageError = "Check Telegram first; reopen the review only if the message was not delivered."
                                                        },
                                                        enabled = !telegramMessageSending && !isLocalOnly,
                                                        modifier = Modifier.testTag("telegram_message_retry_after_check")
                                                    ) {
                                                        Text("I checked Telegram — allow another review", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            if (conn.preset == BuiltInConnectorPreset.DISCORD_WEBHOOK) {
                                                HorizontalDivider(color = glass.dockBorder)
                                                Text(
                                                    "Send a Discord webhook message",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "Posts only to the channel configured by this saved webhook. Its URL token stays in Android Keystore; mention parsing is disabled. Generic Test Live and graph-node actions are disabled; use this owner-reviewed send flow.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                OutlinedTextField(
                                                    value = discordMessageText,
                                                    onValueChange = {
                                                        discordMessageText = it
                                                        discordMessageError = null
                                                    },
                                                    label = { Text("Message") },
                                                    minLines = 2,
                                                    maxLines = 5,
                                                    enabled = !discordMessageSending,
                                                    modifier = Modifier.fillMaxWidth().testTag("discord_message_text")
                                                )
                                                Text(
                                                    "${discordMessageText.length}/${DiscordMessagingActions.MAX_MESSAGE_LENGTH} characters",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Button(
                                                    onClick = {
                                                        DiscordMessagingActions.buildExecuteBody(discordMessageText)
                                                            .onSuccess {
                                                                discordMessageError = null
                                                                discordMessageDeliveryUncertain = false
                                                                discordMessageReviewConnectorId = conn.id
                                                            }.onFailure { error ->
                                                                discordMessageError = error.message ?: "Review the Discord message."
                                                            }
                                                    },
                                                    enabled = !isLocalOnly &&
                                                        !isTesting &&
                                                        !discordMessageSending &&
                                                        !discordMessageDeliveryUncertain &&
                                                        DiscordMessagingActions.canSendMessage(conn) &&
                                                        discordMessageText.isNotBlank() &&
                                                        discordMessageText.length <= DiscordMessagingActions.MAX_MESSAGE_LENGTH,
                                                    modifier = Modifier.fillMaxWidth().testTag("discord_message_review")
                                                ) {
                                                    Text("Review message before sending")
                                                }
                                                if (discordMessageStatusConnectorId == conn.id && discordMessageStatus.isNotBlank()) {
                                                    Text(discordMessageStatus, style = MaterialTheme.typography.labelSmall, color = VerifiedMint)
                                                }
                                                discordMessageError?.let {
                                                    Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                                }
                                                if (discordMessageDeliveryUncertain) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            discordMessageDeliveryUncertain = false
                                                            discordMessageError = "Check Discord first; reopen the review only if the message was not delivered."
                                                        },
                                                        enabled = !discordMessageSending && !isLocalOnly,
                                                        modifier = Modifier.testTag("discord_message_retry_after_check")
                                                    ) {
                                                        Text("I checked Discord — allow another review", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { onTestConnector(conn.id) },
                                                    enabled = !isTesting && conn.preset != BuiltInConnectorPreset.DISCORD_WEBHOOK,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    if (isTesting) {
                                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                    } else {
                                                        Icon(Icons.Default.Bolt, null, modifier = Modifier.size(14.dp))
                                                    }
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (isTesting) "Testing..." else "Test Live", style = MaterialTheme.typography.labelSmall)
                                                }
                                                Button(
                                                    onClick = {
                                                        onSpawnHttpNode(
                                                            conn.name,
                                                            "${conn.preset.defaultMethod} ${conn.preset.testPath.ifBlank { conn.baseUrl.take(36) }}",
                                                            mapOf(
                                                                "connectorId" to conn.id,
                                                                "method" to conn.preset.defaultMethod,
                                                                "url" to conn.preset.testPath,
                                                                "body" to conn.preset.sampleBody
                                                            )
                                                        )
                                                        onDismiss()
                                                    },
                                                    enabled = conn.preset != BuiltInConnectorPreset.DISCORD_WEBHOOK,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black)
                                                ) {
                                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("+ Graph Node", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        val selectedGitHubConnector = savedIntegrations.firstOrNull {
                            it.id == consoleConnectorId &&
                                it.preset == BuiltInConnectorPreset.GITHUB &&
                                GitHubReadOnlyActions.isOfficialApiBaseUrl(it.baseUrl)
                        }
                        val githubActionLocked = githubActionApplied && selectedGitHubConnector != null
                        val selectedGitLabConnector = savedIntegrations.firstOrNull {
                            it.id == consoleConnectorId &&
                                it.preset == BuiltInConnectorPreset.GITLAB &&
                                GitLabReadOnlyActions.isOfficialApiBaseUrl(it.baseUrl)
                        }
                        val gitLabActionLocked = gitLabActionApplied && selectedGitLabConnector != null
                        val selectedSlackConnector = savedIntegrations.firstOrNull {
                            it.id == consoleConnectorId &&
                                it.preset == BuiltInConnectorPreset.SLACK_WEB_API &&
                                it.usesOAuthTokens &&
                                SlackReadOnlyActions.isOfficialApiBaseUrl(it.baseUrl)
                        }
                        val slackActionLocked = slackActionApplied && selectedSlackConnector != null
                        val selectedMicrosoftGraphConnector = savedIntegrations.firstOrNull {
                            it.id == consoleConnectorId &&
                                it.preset == BuiltInConnectorPreset.MICROSOFT_GRAPH &&
                                it.usesOAuthTokens &&
                                MicrosoftGraphReadOnlyActions.isOfficialApiBaseUrl(it.baseUrl)
                        }
                        val microsoftGraphCanReadProfile = selectedMicrosoftGraphConnector?.let {
                            MicrosoftGraphReadOnlyActions.canReadProfile(it)
                        } == true
                        val microsoftGraphProfileLocked =
                            microsoftGraphProfileApplied && selectedMicrosoftGraphConnector != null
                        val readOnlyActionLocked =
                            githubActionLocked || gitLabActionLocked || slackActionLocked || microsoftGraphProfileLocked
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedGitHubConnector != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElectricCyan.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text("GitHub read-only shortcuts", style = MaterialTheme.typography.labelLarge, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                        Text(
                                            "These shortcuts issue GET requests only. They do not create, edit, close or delete repository content.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            GitHubReadOnlyAction.entries.forEach { action ->
                                                FilterChip(
                                                    selected = selectedGitHubAction == action,
                                                    onClick = {
                                                        selectedGitHubAction = action
                                                        githubActionApplied = false
                                                        githubActionError = null
                                                    },
                                                    enabled = !githubActionApplied,
                                                    label = { Text(action.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        if (selectedGitHubAction.requiresRepository) {
                                            OutlinedTextField(
                                                value = githubRepositoryInput,
                                                onValueChange = {
                                                    githubRepositoryInput = it
                                                    githubActionError = null
                                                    githubActionApplied = false
                                                },
                                                label = { Text("Repository (owner/name)") },
                                                placeholder = { Text("octocat/Hello-World") },
                                                singleLine = true,
                                                enabled = !githubActionApplied,
                                                modifier = Modifier.fillMaxWidth().testTag("github_readonly_repository_input")
                                            )
                                        }
                                        if (selectedGitHubAction.requiresWorkflowRunId) {
                                            OutlinedTextField(
                                                value = githubWorkflowRunId,
                                                onValueChange = {
                                                    githubWorkflowRunId = it
                                                    githubActionError = null
                                                    githubActionApplied = false
                                                },
                                                label = { Text("Workflow run ID") },
                                                placeholder = { Text("1234567890") },
                                                singleLine = true,
                                                enabled = !githubActionApplied,
                                                modifier = Modifier.fillMaxWidth().testTag("github_workflow_run_id_input")
                                            )
                                        }
                                        Text(
                                            "Fine-grained token permission: ${selectedGitHubAction.permissionHint}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (githubActionApplied) {
                                            Text(
                                                "Applied as a locked GET request. Switch to Advanced Console only when you intentionally need a custom API call.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VerifiedMint
                                            )
                                            OutlinedButton(
                                                onClick = { githubActionApplied = false },
                                                modifier = Modifier.testTag("github_advanced_console_btn")
                                            ) {
                                                Text("Switch to Advanced Console", style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    GitHubReadOnlyActions.buildPath(selectedGitHubAction, githubRepositoryInput, githubWorkflowRunId)
                                                        .onSuccess { path ->
                                                            consoleMethod = "GET"
                                                            consoleHeaders = "Accept: application/json"
                                                            consoleUrl = path
                                                            consoleQuery = ""
                                                            consoleBody = ""
                                                            consoleGqlVars = ""
                                                            consoleJsonPath = ""
                                                            githubActionError = null
                                                            githubActionApplied = true
                                                        }
                                                        .onFailure { error ->
                                                            githubActionError = error.message ?: "Invalid repository."
                                                        }
                                                },
                                                enabled = (!selectedGitHubAction.requiresRepository || githubRepositoryInput.isNotBlank()) &&
                                                    (!selectedGitHubAction.requiresWorkflowRunId || githubWorkflowRunId.isNotBlank()),
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black),
                                                modifier = Modifier.testTag("apply_github_readonly_action_btn")
                                            ) {
                                                Text("Apply Read-only Action", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        githubActionError?.let { message ->
                                            Text(message, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                        }
                                    }
                                }
                            }
                            if (selectedGitLabConnector != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElectricCyan.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text("GitLab read-only shortcuts", style = MaterialTheme.typography.labelLarge, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                        Text(
                                            "These shortcuts issue fixed GET requests only. They do not create or edit issues, merge requests, projects, or pipelines.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            GitLabReadOnlyAction.entries.forEach { action ->
                                                FilterChip(
                                                    selected = selectedGitLabAction == action,
                                                    onClick = {
                                                        selectedGitLabAction = action
                                                        gitLabActionApplied = false
                                                        gitLabActionError = null
                                                    },
                                                    enabled = !gitLabActionApplied,
                                                    label = { Text(action.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        if (selectedGitLabAction.requiresProjectId) {
                                            OutlinedTextField(
                                                value = gitLabProjectId,
                                                onValueChange = {
                                                    gitLabProjectId = it
                                                    gitLabActionError = null
                                                    gitLabActionApplied = false
                                                },
                                                label = { Text("Numeric GitLab project ID") },
                                                placeholder = { Text("120") },
                                                singleLine = true,
                                                enabled = !gitLabActionApplied,
                                                modifier = Modifier.fillMaxWidth().testTag("gitlab_readonly_project_id_input")
                                            )
                                        }
                                        Text(
                                            "OAuth/PAT permission: read_api (GET-only shortcuts)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (gitLabActionApplied) {
                                            Text(
                                                "Applied as a locked GET request. Switch to Advanced Console only when you intentionally need a custom API call.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VerifiedMint
                                            )
                                            OutlinedButton(
                                                onClick = { gitLabActionApplied = false },
                                                modifier = Modifier.testTag("gitlab_advanced_console_btn")
                                            ) {
                                                Text("Switch to Advanced Console", style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    GitLabReadOnlyActions.buildPath(selectedGitLabAction, gitLabProjectId)
                                                        .onSuccess { path ->
                                                            consoleMethod = "GET"
                                                            consoleHeaders = "Accept: application/json"
                                                            consoleUrl = path
                                                            consoleQuery = ""
                                                            consoleBody = ""
                                                            consoleGqlVars = ""
                                                            consoleJsonPath = ""
                                                            gitLabActionError = null
                                                            gitLabActionApplied = true
                                                        }
                                                        .onFailure { error ->
                                                            gitLabActionError = error.message ?: "Invalid GitLab project ID."
                                                        }
                                                },
                                                enabled = !selectedGitLabAction.requiresProjectId || gitLabProjectId.isNotBlank(),
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black),
                                                modifier = Modifier.testTag("apply_gitlab_readonly_action_btn")
                                            ) {
                                                Text("Apply Read-only Action", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        gitLabActionError?.let { message ->
                                            Text(message, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                        }
                                    }
                                }
                            }
                            if (selectedSlackConnector != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElectricCyan.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text("Slack read-only shortcuts", style = MaterialTheme.typography.labelLarge, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                        Text(
                                            "These official Web API shortcuts issue GET requests only. They list workspace members, public channels or recent messages from one public channel. They never send or change messages.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SlackReadOnlyAction.entries.forEach { action ->
                                                FilterChip(
                                                    selected = selectedSlackAction == action,
                                                    enabled = !slackActionApplied && action.requiredScope in selectedSlackConnector.oauthGrantedScopes,
                                                    onClick = {
                                                        selectedSlackAction = action
                                                        slackActionApplied = false
                                                        slackActionError = null
                                                    },
                                                    label = { Text(action.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        if (selectedSlackAction.requiresChannelId) {
                                            OutlinedTextField(
                                                value = slackChannelIdInput,
                                                onValueChange = {
                                                    slackChannelIdInput = it.trim()
                                                    slackActionError = null
                                                    slackActionApplied = false
                                                },
                                                label = { Text("Public Slack channel ID") },
                                                placeholder = { Text("C012ABCDEF3") },
                                                singleLine = true,
                                                enabled = !slackActionApplied,
                                                modifier = Modifier.fillMaxWidth().testTag("slack_readonly_channel_id_input")
                                            )
                                        }
                                        Text(
                                            "Required granted scope: ${selectedSlackAction.requiredScope}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (selectedSlackAction.requiredScope !in selectedSlackConnector.oauthGrantedScopes) {
                                            Text(
                                                "This Slack connector did not grant the required scope. Reconnect and explicitly select it in Slack consent before using this shortcut.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                        }
                                        if (slackActionApplied) {
                                            Text(
                                                "Applied as a locked GET request. Switch to Advanced Console only when you intentionally need a custom API call.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VerifiedMint
                                            )
                                            OutlinedButton(
                                                onClick = { slackActionApplied = false },
                                                modifier = Modifier.testTag("slack_advanced_console_btn")
                                            ) {
                                                Text("Switch to Advanced Console", style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    SlackReadOnlyActions.buildPath(selectedSlackAction, slackChannelIdInput)
                                                        .onSuccess { path ->
                                                            consoleMethod = "GET"
                                                            consoleHeaders = "Accept: application/json"
                                                            consoleUrl = path
                                                            consoleQuery = ""
                                                            consoleBody = ""
                                                            consoleGqlVars = ""
                                                            consoleJsonPath = ""
                                                            slackActionError = null
                                                            slackActionApplied = true
                                                        }
                                                        .onFailure { error ->
                                                            slackActionError = error.message ?: "Invalid Slack channel ID."
                                                        }
                                                },
                                                enabled = selectedSlackAction.requiredScope in selectedSlackConnector.oauthGrantedScopes &&
                                                    (!selectedSlackAction.requiresChannelId || slackChannelIdInput.isNotBlank()),
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black),
                                                modifier = Modifier.testTag("apply_slack_readonly_action_btn")
                                            ) {
                                                Text("Apply Read-only Action", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        slackActionError?.let { message ->
                                            Text(message, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                        }
                                    }
                                }
                            }
                            if (selectedMicrosoftGraphConnector != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElectricCyan.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text(
                                            "Microsoft Graph read-only shortcut",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ElectricCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Reads only the signed-in account's own profile with GET /me. It does not access other users, mail, files, calendar or chat.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "Required delegated scope: User.Read",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!microsoftGraphCanReadProfile) {
                                            Text(
                                                "This connector is disabled or its saved OAuth grant does not include User.Read. Reauthorize Microsoft Graph before using this shortcut.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                        }
                                        if (microsoftGraphProfileApplied) {
                                            Text(
                                                "Applied as a fixed GET /me request. The method and path remain locked; it cannot be saved as an agent workflow node.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VerifiedMint
                                            )
                                            OutlinedButton(
                                                onClick = { microsoftGraphProfileApplied = false },
                                                modifier = Modifier.testTag("microsoft_graph_profile_advanced_console_btn")
                                            ) {
                                                Text("Switch to Advanced Console", style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    MicrosoftGraphReadOnlyActions.buildPath(MicrosoftGraphReadOnlyAction.MY_PROFILE)
                                                        .onSuccess { path ->
                                                            consoleMethod = "GET"
                                                            consoleHeaders = "Accept: application/json"
                                                            consoleUrl = path
                                                            consoleQuery = ""
                                                            consoleBody = ""
                                                            consoleGqlVars = ""
                                                            consoleJsonPath = ""
                                                            microsoftGraphProfileError = null
                                                            microsoftGraphProfileApplied = true
                                                        }
                                                        .onFailure { error ->
                                                            microsoftGraphProfileError = error.message
                                                                ?: "Could not apply the Microsoft Graph profile shortcut."
                                                        }
                                                },
                                                enabled = !isLocalOnly && microsoftGraphCanReadProfile,
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black),
                                                modifier = Modifier.testTag("apply_microsoft_graph_profile_btn")
                                            ) {
                                                Text("Apply My Profile (GET only)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        microsoftGraphProfileError?.let { message ->
                                            Text(message, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                                        }
                                    }
                                }
                            }
                            if (readOnlyActionLocked) {
                                Text("GET • Read-only shortcut locked", style = MaterialTheme.typography.labelSmall, color = VerifiedMint, fontWeight = FontWeight.Bold)
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("GET", "POST", "PUT", "PATCH", "DELETE", "GRAPHQL").forEach { m ->
                                        FilterChip(
                                            selected = consoleMethod == m,
                                            onClick = { consoleMethod = m },
                                            label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                            if (savedIntegrations.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = consoleConnectorId.isBlank(),
                                        onClick = {
                                            consoleConnectorId = ""
                                            githubActionApplied = false
                                            githubActionError = null
                                            gitLabActionApplied = false
                                            gitLabActionError = null
                                            slackActionApplied = false
                                            slackActionError = null
                                            microsoftGraphProfileApplied = false
                                            microsoftGraphProfileError = null
                                        },
                                        label = { Text("Direct URL", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    savedIntegrations.forEach { conn ->
                                        FilterChip(
                                            selected = consoleConnectorId == conn.id,
                                            onClick = {
                                                consoleConnectorId = conn.id
                                                consoleUrl = conn.preset.testPath
                                                consoleMethod = conn.preset.defaultMethod
                                                if (conn.preset.sampleBody.isNotBlank()) consoleBody = conn.preset.sampleBody
                                                githubActionApplied = false
                                                githubActionError = null
                                                gitLabActionApplied = false
                                                gitLabActionError = null
                                                slackActionApplied = false
                                                slackActionError = null
                                                microsoftGraphProfileApplied = false
                                                microsoftGraphProfileError = null
                                            },
                                            label = { Text(conn.name, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = consoleUrl,
                                onValueChange = { consoleUrl = it },
                                readOnly = readOnlyActionLocked,
                                label = { Text(if (consoleConnectorId.isNotBlank()) "Relative Path or Full URL" else "HTTPS Endpoint URL *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("api_console_url_input")
                            )
                            OutlinedTextField(
                                value = consoleHeaders,
                                onValueChange = { consoleHeaders = it },
                                readOnly = readOnlyActionLocked,
                                label = { Text("Headers (Key: Value per line)") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = consoleQuery,
                                onValueChange = { consoleQuery = it },
                                readOnly = readOnlyActionLocked,
                                label = { Text("Query Params (key=value)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (consoleMethod != "GET") {
                                OutlinedTextField(
                                    value = consoleBody,
                                    onValueChange = { consoleBody = it },
                                    label = { Text(if (consoleMethod == "GRAPHQL") "GraphQL Query" else "Request Body (JSON/Text)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (consoleMethod == "GRAPHQL") {
                                OutlinedTextField(
                                    value = consoleGqlVars,
                                    onValueChange = { consoleGqlVars = it },
                                    label = { Text("GraphQL Variables JSON (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OutlinedTextField(
                                value = consoleJsonPath,
                                onValueChange = { consoleJsonPath = it },
                                label = { Text("JSON Dot-Path Extractor (optional, e.g. data.0.name)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val selectedConn = savedIntegrations.firstOrNull { it.id == consoleConnectorId }
                                        consoleRunning = true
                                        scope.launch {
                                            consoleResponse = onExecuteConsoleRequest(
                                                UniversalApiRequest(
                                                    url = consoleUrl.trim(),
                                                    method = consoleMethod,
                                                    headers = IntegrationConnectorEngine.parseHeadersBlock(consoleHeaders),
                                                    queryParams = IntegrationConnectorEngine.parseQueryParamsBlock(consoleQuery),
                                                    body = consoleBody,
                                                    graphqlVariables = consoleGqlVars,
                                                    connector = selectedConn,
                                                    isLocalOnlyProject = isLocalOnly,
                                                    responseJsonPath = consoleJsonPath.trim()
                                                )
                                            )
                                            consoleRunning = false
                                        }
                                    },
                                    enabled = !consoleRunning && (consoleUrl.isNotBlank() || consoleConnectorId.isNotBlank()),
                                    colors = ButtonDefaults.buttonColors(containerColor = VerifiedMint, contentColor = Color.Black),
                                    modifier = Modifier.weight(1f).testTag("send_console_request_btn")
                                ) {
                                    if (consoleRunning) {
                                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.Black)
                                    } else {
                                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (consoleRunning) "Sending..." else "Send Request", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onSpawnHttpNode(
                                            "$consoleMethod API",
                                            consoleUrl.ifBlank { "Connector Call" }.take(38),
                                            mapOf(
                                                "connectorId" to consoleConnectorId,
                                                "method" to consoleMethod,
                                                "url" to consoleUrl.trim(),
                                                "headers" to consoleHeaders.trim(),
                                                "queryParams" to consoleQuery.trim(),
                                                "body" to consoleBody,
                                                "graphqlVariables" to consoleGqlVars.trim(),
                                                "responseJsonPath" to consoleJsonPath.trim()
                                            )
                                        )
                                        onDismiss()
                                    },
                                    enabled = !microsoftGraphProfileLocked,
                                    modifier = Modifier.testTag("save_console_as_node_btn")
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                                    Text("Node", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            consoleResponse?.let { resp ->
                                val tint = if (resp.success) VerifiedMint else BiolumCoral
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tint.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, tint.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = if (resp.success) "HTTP ${resp.httpCode} OK • ${resp.latencyMs}ms • ${resp.locationLabel}"
                                            else "${resp.locationLabel} • ${resp.errorMessage ?: "Failed"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tint,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!resp.extractedValue.isNullOrBlank()) {
                                            Text(
                                                text = "Extracted (${consoleJsonPath}): ${resp.extractedValue}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ElectricCyan,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        if (resp.responseBody.isNotBlank()) {
                                            Text(
                                                text = resp.responseBody.take(1200),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 10,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { openApiFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                    modifier = Modifier.weight(1f).testTag("pick_openapi_file_btn")
                                ) {
                                    Icon(Icons.Default.FileOpen, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Pick JSON File", style = MaterialTheme.typography.labelSmall)
                                }
                                Button(
                                    onClick = {
                                        IntegrationConnectorEngine.parseOpenApiSpecJson(openApiRawJson).onSuccess { spec ->
                                            parsedSpec = spec
                                            openApiError = null
                                        }.onFailure { err ->
                                            openApiError = err.message ?: "Parse failed"
                                        }
                                    },
                                    enabled = openApiRawJson.isNotBlank(),
                                    modifier = Modifier.weight(1f).testTag("parse_openapi_json_btn")
                                ) {
                                    Text("Parse Pasted JSON", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = openApiUrl,
                                    onValueChange = { openApiUrl = it },
                                    label = { Text("HTTPS OpenAPI JSON URL") },
                                    placeholder = { Text("https://petstore3.swagger.io/api/v3/openapi.json") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (openApiUrl.isNotBlank()) {
                                            openApiLoading = true
                                            openApiError = null
                                            scope.launch {
                                                onFetchOpenApiUrl(openApiUrl.trim()).onSuccess { spec ->
                                                    parsedSpec = spec
                                                    openApiError = null
                                                }.onFailure { err ->
                                                    openApiError = err.message ?: "Fetch failed"
                                                }
                                                openApiLoading = false
                                            }
                                        }
                                    },
                                    enabled = !openApiLoading && openApiUrl.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                                ) {
                                    if (openApiLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.CloudDownload, contentDescription = "Fetch OpenAPI spec", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            if (parsedSpec == null) {
                                OutlinedTextField(
                                    value = openApiRawJson,
                                    onValueChange = { openApiRawJson = it },
                                    label = { Text("Paste OpenAPI 3.x / Swagger 2.0 JSON") },
                                    placeholder = { Text("""{"openapi":"3.0.3","info":{"title":"My API"},"servers":[{"url":"https://api.example.com"}],"paths":{"/items":{"get":{"summary":"List items"}}}}""") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth().testTag("openapi_json_input")
                                )
                            }

                            openApiError?.let { err ->
                                Text(err, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                            }

                            parsedSpec?.let { spec ->
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${spec.title} v${spec.version} (${spec.endpoints.size} endpoints)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = VerifiedMint,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (spec.baseUrl.isNotBlank()) {
                                            Text(spec.baseUrl, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                    TextButton(onClick = { parsedSpec = null }) { Text("Reset") }
                                }
                                if (savedIntegrations.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = openApiConnectorId.isBlank(),
                                            onClick = { openApiConnectorId = "" },
                                            label = { Text("No Auth", style = MaterialTheme.typography.labelSmall) }
                                        )
                                        savedIntegrations.forEach { c ->
                                            FilterChip(
                                                selected = openApiConnectorId == c.id,
                                                onClick = { openApiConnectorId = c.id },
                                                label = { Text("Auth: ${c.name}", style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = openApiSearch,
                                    onValueChange = { openApiSearch = it },
                                    label = { Text("Filter endpoints...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val filtered = remember(spec, openApiSearch) {
                                    if (openApiSearch.isBlank()) spec.endpoints
                                    else spec.endpoints.filter {
                                        it.path.contains(openApiSearch, ignoreCase = true) ||
                                            it.summary.contains(openApiSearch, ignoreCase = true) ||
                                            it.method.contains(openApiSearch, ignoreCase = true)
                                    }
                                }
                                LazyColumn(
                                    modifier = Modifier.heightIn(max = 220.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(filtered.take(60), key = { "${it.method}_${it.path}" }) { ep ->
                                        OpenApiEndpointRow(
                                            endpoint = ep,
                                            onAddNode = {
                                                onSpawnHttpNode(
                                                    ep.operationId.take(28),
                                                    "${ep.method} ${ep.path}",
                                                    mapOf(
                                                        "connectorId" to openApiConnectorId,
                                                        "method" to ep.method,
                                                        "url" to ep.fullUrl,
                                                        "body" to if (ep.hasRequestBody) """{"input": "{{input}}"}""" else ""
                                                    )
                                                )
                                                onDismiss()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )

    githubRemoteRevokeConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && it.usesOAuthTokens && it.preset == BuiltInConnectorPreset.GITHUB
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = { githubRemoteRevokeConnectorId = null },
                title = { Text("Confirm GitHub access revocation") },
                text = {
                    Text(
                        "Only continue after GitHub Settings shows this OAuth app as revoked. Ritav cannot independently verify that change. Continuing removes this connector and wipes its local access token, refresh token and expiry metadata."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onConfirmGitHubRemoteRevocation(connector.id)
                            githubRemoteRevokeConnectorId = null
                        }
                    ) { Text("Confirm and remove locally") }
                },
                dismissButton = {
                    TextButton(onClick = { githubRemoteRevokeConnectorId = null }) { Text("Cancel") }
                }
            )
        }
    }

    gitLabRemoteRevokeConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && it.usesOAuthTokens &&
                it.preset == BuiltInConnectorPreset.GITLAB
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = { gitLabRemoteRevokeConnectorId = null },
                title = { Text("Confirm GitLab access revocation") },
                text = {
                    Text(
                        "Only continue after GitLab's Authorized applications list shows the OAuth application you registered for Ritav as revoked. GitLab must perform this provider-side action; Ritav cannot independently verify it. Continuing removes this local connector and wipes its access token, refresh token and expiry metadata."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onConfirmGitLabRemoteRevocation(connector.id)
                            gitLabRemoteRevokeConnectorId = null
                        }
                    ) { Text("Confirm and remove locally") }
                },
                dismissButton = {
                    TextButton(onClick = { gitLabRemoteRevokeConnectorId = null }) { Text("Cancel") }
                }
            )
        }
    }

    slackAccessRevokeConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && it.usesOAuthTokens &&
                it.preset == BuiltInConnectorPreset.SLACK_WEB_API
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = { slackAccessRevokeConnectorId = null },
                title = { Text("Revoke Slack access token?") },
                text = {
                    Text(
                        "Ritav will call Slack auth.revoke for the current access token. This revokes one token only; it does not uninstall the Slack app from the workspace, and Slack may still allow the installation to generate new tokens. After Slack confirms success, Ritav wipes its locally stored access token, refresh token and expiry metadata. For full removal, remove the app from the Slack workspace."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onConfirmSlackAccessTokenRevocation(connector.id)
                            slackAccessRevokeConnectorId = null
                        }
                    ) { Text("Revoke token and wipe locally") }
                },
                dismissButton = {
                    TextButton(onClick = { slackAccessRevokeConnectorId = null }) { Text("Cancel") }
                }
            )
        }
    }

    slackWorkspaceUninstallConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && it.usesOAuthTokens &&
                it.preset == BuiltInConnectorPreset.SLACK_WEB_API
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = { slackWorkspaceUninstallConnectorId = null },
                title = { Text("Confirm Slack workspace app removal") },
                text = {
                    Text(
                        "Only continue after Slack shows the Ritav app has been removed from the correct workspace: workspace name > Tools & settings > Manage apps > Installed Apps > Ritav > App Details > Configuration > Remove App. Some workspaces require a Workspace Owner or app manager. This browser action is not independently verified by Ritav. Continuing removes this local connector and wipes its access token, refresh token and expiry metadata."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onConfirmSlackWorkspaceUninstall(connector.id)
                            slackWorkspaceUninstallConnectorId = null
                        }
                    ) { Text("Confirm removed and wipe locally") }
                },
                dismissButton = {
                    TextButton(onClick = { slackWorkspaceUninstallConnectorId = null }) { Text("Cancel") }
                }
            )
        }
    }

    slackMessageReviewConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && SlackMessagingActions.canSendMessage(it)
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = {
                    if (!slackMessageSending) slackMessageReviewConnectorId = null
                },
                title = { Text("Confirm Slack message") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Account: ${connector.name}")
                        Text("Conversation: ${slackMessageChannelInput.trim()}")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = glass.glassTop,
                            border = BorderStroke(1.dp, glass.dockBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                slackMessageText,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "Slack will receive this exact text. Sending cannot be undone from Ritav.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarAmber
                        )
                        slackMessageError?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                        }
                        if (slackMessageDeliveryUncertain) {
                            Text(
                                "No automatic retry will occur. Check Slack first to avoid sending a duplicate.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarAmber
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !slackMessageSending && !isLocalOnly && !slackMessageDeliveryUncertain,
                        onClick = {
                            val body = SlackMessagingActions.buildPostMessageBody(
                                slackMessageChannelInput,
                                slackMessageText
                            ).getOrElse {
                                slackMessageError = it.message ?: "Review the channel and message."
                                return@TextButton
                            }
                            scope.launch {
                                slackMessageSending = true
                                slackMessageError = null
                                try {
                                    val response = onExecuteConsoleRequest(
                                        UniversalApiRequest(
                                            url = SlackMessagingActions.POST_MESSAGE_PATH,
                                            method = "POST",
                                            body = body,
                                            connector = connector,
                                            isLocalOnlyProject = isLocalOnly
                                        )
                                    )
                                    if (!response.success) {
                                        if (response.httpCode == 0 || response.httpCode >= 500) {
                                            slackMessageDeliveryUncertain = true
                                            slackMessageError = "Slack delivery could not be confirmed. Check the conversation before trying again."
                                        } else {
                                            slackMessageError = response.errorMessage
                                                ?: "Slack did not accept the message request."
                                        }
                                    } else {
                                        SlackMessagingActions.parsePostMessageResponse(response.responseBody)
                                            .onSuccess {
                                                slackMessageStatusConnectorId = connector.id
                                                slackMessageStatus = "Slack confirmed the message was sent."
                                                slackMessageText = ""
                                                slackMessageDeliveryUncertain = false
                                                slackMessageReviewConnectorId = null
                                            }
                                            .onFailure { error ->
                                                if (error !is SlackMessageRejectedException) {
                                                    slackMessageDeliveryUncertain = true
                                                    slackMessageError = "Slack returned an unrecognized result. Check the conversation before retrying."
                                                } else {
                                                    slackMessageError = error.message
                                                        ?: "Slack did not accept the message."
                                                }
                                            }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    slackMessageError = error.message
                                        ?: "The Slack message request could not be completed."
                                } finally {
                                    slackMessageSending = false
                                }
                            }
                        }
                    ) {
                        if (slackMessageSending) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(when {
                            slackMessageSending -> "Sending..."
                            slackMessageDeliveryUncertain -> "Delivery unconfirmed"
                            else -> "Send this message"
                        })
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !slackMessageSending,
                        onClick = { slackMessageReviewConnectorId = null }
                    ) { Text("Cancel") }
                }
            )
        }
    }

    telegramMessageReviewConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && TelegramMessagingActions.canSendMessage(it)
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = {
                    if (!telegramMessageSending) telegramMessageReviewConnectorId = null
                },
                title = { Text("Confirm Telegram message") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Bot: ${connector.name}")
                        Text("Recipient: ${telegramChatIdInput.trim()}")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = glass.glassTop,
                            border = BorderStroke(1.dp, glass.dockBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                telegramMessageText,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "Telegram will receive this exact text. Sending cannot be undone from Ritav.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarAmber
                        )
                        telegramMessageError?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                        }
                        if (telegramMessageDeliveryUncertain) {
                            Text(
                                "No automatic retry will occur. Check Telegram first to avoid a duplicate.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarAmber
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !telegramMessageSending && !isLocalOnly && !telegramMessageDeliveryUncertain,
                        onClick = {
                            val body = TelegramMessagingActions.buildSendMessageBody(
                                telegramChatIdInput,
                                telegramMessageText
                            ).getOrElse {
                                telegramMessageError = it.message ?: "Review the chat and message."
                                return@TextButton
                            }
                            scope.launch {
                                telegramMessageSending = true
                                telegramMessageError = null
                                try {
                                    val response = onExecuteConsoleRequest(
                                        UniversalApiRequest(
                                            url = TelegramMessagingActions.SEND_MESSAGE_PATH,
                                            method = "POST",
                                            body = body,
                                            connector = connector,
                                            isLocalOnlyProject = isLocalOnly,
                                            ownerConfirmedTelegramSend = true
                                        )
                                    )
                                    if (!response.success) {
                                        if (response.httpCode == 0 || response.httpCode >= 500) {
                                            telegramMessageDeliveryUncertain = true
                                            telegramMessageError = "Telegram delivery could not be confirmed. Check the chat before trying again."
                                        } else {
                                            telegramMessageError = response.errorMessage
                                                ?: "Telegram did not accept the message request."
                                        }
                                    } else {
                                        TelegramMessagingActions.parseSendMessageResponse(response.responseBody)
                                            .onSuccess {
                                                telegramMessageStatusConnectorId = connector.id
                                                telegramMessageStatus = "Telegram confirmed the message was sent."
                                                telegramMessageText = ""
                                                telegramMessageDeliveryUncertain = false
                                                telegramMessageReviewConnectorId = null
                                            }
                                            .onFailure { error ->
                                                if (error !is TelegramMessageRejectedException) {
                                                    telegramMessageDeliveryUncertain = true
                                                    telegramMessageError = "Telegram returned an unrecognized result. Check the chat before retrying."
                                                } else {
                                                    telegramMessageError = error.message
                                                        ?: "Telegram did not accept the message."
                                                }
                                            }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    telegramMessageDeliveryUncertain = true
                                    telegramMessageError = "Telegram delivery could not be confirmed. Check the chat before retrying."
                                } finally {
                                    telegramMessageSending = false
                                }
                            }
                        }
                    ) {
                        if (telegramMessageSending) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(when {
                            telegramMessageSending -> "Sending..."
                            telegramMessageDeliveryUncertain -> "Delivery unconfirmed"
                            else -> "Send this message"
                        })
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !telegramMessageSending,
                        onClick = { telegramMessageReviewConnectorId = null }
                    ) { Text("Cancel") }
                }
            )
        }
    }

    discordMessageReviewConnectorId?.let { connectorId ->
        savedIntegrations.firstOrNull {
            it.id == connectorId && DiscordMessagingActions.canSendMessage(it)
        }?.let { connector ->
            AlertDialog(
                onDismissRequest = {
                    if (!discordMessageSending) discordMessageReviewConnectorId = null
                },
                title = { Text("Confirm Discord webhook message") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Webhook: ${connector.name}")
                        Text("Target: the Discord channel selected when this webhook was created.")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = glass.glassTop,
                            border = BorderStroke(1.dp, glass.dockBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                discordMessageText,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "Discord will receive this exact text. Mention notifications are disabled. Sending cannot be undone from Ritav.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarAmber
                        )
                        discordMessageError?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = BiolumCoral)
                        }
                        if (discordMessageDeliveryUncertain) {
                            Text(
                                "No automatic retry will occur. Check Discord first to avoid a duplicate.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarAmber
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !discordMessageSending && !isLocalOnly && !discordMessageDeliveryUncertain,
                        onClick = {
                            val body = DiscordMessagingActions.buildExecuteBody(discordMessageText).getOrElse {
                                discordMessageError = it.message ?: "Review the Discord message."
                                return@TextButton
                            }
                            scope.launch {
                                discordMessageSending = true
                                discordMessageError = null
                                try {
                                    val response = onExecuteConsoleRequest(
                                        UniversalApiRequest(
                                            url = DiscordMessagingActions.EXECUTE_PATH,
                                            method = "POST",
                                            queryParams = mapOf("wait" to "true"),
                                            body = body,
                                            connector = connector,
                                            isLocalOnlyProject = isLocalOnly,
                                            ownerConfirmedDiscordSend = true
                                        )
                                    )
                                    if (!response.success) {
                                        when {
                                            response.httpCode == 0 || response.httpCode >= 500 -> {
                                                discordMessageDeliveryUncertain = true
                                                discordMessageError = "Discord delivery could not be confirmed. Check the channel before trying again."
                                            }
                                            response.httpCode == 429 -> {
                                                discordMessageError = "Discord rate-limited this webhook. Wait before reviewing another send."
                                            }
                                            else -> {
                                                discordMessageError = "Discord rejected this webhook message. Check the saved webhook and message length."
                                            }
                                        }
                                    } else {
                                        DiscordMessagingActions.parseExecuteResponse(response.responseBody)
                                            .onSuccess {
                                                discordMessageStatusConnectorId = connector.id
                                                discordMessageStatus = "Discord confirmed the message was created."
                                                discordMessageText = ""
                                                discordMessageDeliveryUncertain = false
                                                discordMessageReviewConnectorId = null
                                            }
                                            .onFailure {
                                                discordMessageDeliveryUncertain = true
                                                discordMessageError = "Discord returned an unrecognized receipt. Check the channel before retrying."
                                            }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    discordMessageDeliveryUncertain = true
                                    discordMessageError = "Discord delivery could not be confirmed. Check the channel before retrying."
                                } finally {
                                    discordMessageSending = false
                                }
                            }
                        }
                    ) {
                        if (discordMessageSending) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(when {
                            discordMessageSending -> "Sending..."
                            discordMessageDeliveryUncertain -> "Delivery unconfirmed"
                            else -> "Send this message"
                        })
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !discordMessageSending,
                        onClick = { discordMessageReviewConnectorId = null }
                    ) { Text("Cancel") }
                }
            )
        }
    }

}

@Composable
private fun OpenApiEndpointRow(
    endpoint: OpenApiEndpointAction,
    onAddNode: () -> Unit
) {
    val glass = LocalRitavGlass.current
    val methodColor = when (endpoint.method) {
        "GET" -> VerifiedMint
        "POST" -> ElectricCyan
        "PUT", "PATCH" -> SolarAmber
        "DELETE" -> BiolumCoral
        else -> ElectricCyan
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = glass.glassTop,
        border = BorderStroke(1.dp, methodColor.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = endpoint.method,
                        style = MaterialTheme.typography.labelSmall,
                        color = methodColor,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = endpoint.path,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (endpoint.summary.isNotBlank()) {
                    Text(
                        text = endpoint.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = onAddNode,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                colors = ButtonDefaults.buttonColors(containerColor = methodColor, contentColor = Color.Black)
            ) {
                Text("+ Node", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

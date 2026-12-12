package ai.ritav.agiagent.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DeviceActionOutcome(
    val success: Boolean,
    val message: String,
    val rawOutput: String = ""
)

/**
 * Real Cross-Device OS Control & Android App Execution Bridge:
 * - On Android: executes real OS Intents to launch installed apps, share text/messages directly into apps,
 *   open websites, or draft emails (100% Play-Policy compliant).
 * - On Windows / macOS / Linux / iOS: talks directly over LAN/Tailscale to the Ritav Desktop/iOS Companion
 *   (RitavAgiAgent.exe / RitavAgiAgent.app / RitavAgiAgent Linux binary) with X-Ritav-Token authentication.
 */
object DeviceControlBridge {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun launchAndroidApp(context: Context, packageName: String, appLabel: String): DeviceActionOutcome {
        return runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return DeviceActionOutcome(
                    success = false,
                    message = "Cannot launch '$appLabel' ($packageName) — no launchable activity exported."
                )
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            DeviceActionOutcome(
                success = true,
                message = "Launched $appLabel on your Android device!"
            )
        }.getOrElse { err ->
            DeviceActionOutcome(
                success = false,
                message = "Could not open $appLabel: ${err.message ?: err.javaClass.simpleName}"
            )
        }
    }

    fun shareTextToAndroidApp(
        context: Context,
        packageName: String,
        appLabel: String,
        text: String
    ): DeviceActionOutcome {
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            DeviceActionOutcome(
                success = true,
                message = "Sent payload directly to $appLabel!"
            )
        }.getOrElse {
            launchAndroidApp(context, packageName, appLabel)
        }
    }

    fun openUrlOnAndroid(context: Context, rawUrl: String): DeviceActionOutcome {
        val cleanUrl = if (rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true)) {
            rawUrl.trim()
        } else {
            "https://${rawUrl.trim()}"
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            DeviceActionOutcome(success = true, message = "Opened $cleanUrl in browser.")
        }.getOrElse { err ->
            DeviceActionOutcome(success = false, message = "Failed to open URL: ${err.message}")
        }
    }

    suspend fun pingRemoteOsDevice(device: RemoteDeviceBridgeConfig): DeviceActionOutcome = withContext(Dispatchers.IO) {
        val cleanBase = device.hostUrl.trim().trimEnd('/')
        val urlCheck = SecurityEngine.validateEndpointUrl(cleanBase, markedAsLocalServer = true)
        if (!urlCheck.allowed) {
            return@withContext DeviceActionOutcome(false, urlCheck.reason)
        }
        runCatching {
            val req = Request.Builder()
                .url("$cleanBase/api/health")
                .get()
                .header("X-Ritav-Token", device.pairingToken.trim())
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val info = runCatching {
                        val obj = JSONObject(body)
                        val os = obj.optString("os", device.platform.label)
                        val host = obj.optString("hostname", device.name)
                        "$os ($host) online & paired!"
                    }.getOrElse { "${device.platform.label} Companion online (HTTP ${resp.code})" }
                    DeviceActionOutcome(true, info, body)
                } else {
                    DeviceActionOutcome(false, "HTTP ${resp.code} from ${device.name} — verify Pairing Token.")
                }
            }
        }.getOrElse { err ->
            DeviceActionOutcome(
                false,
                "Could not reach ${device.name} ($cleanBase): ${err.javaClass.simpleName}. Make sure RitavAgiAgent desktop app is running on the same Wi-Fi/LAN."
            )
        }
    }

    /**
     * Dispatches a real OS control command to a paired Windows, macOS, Linux, or iOS Companion Bridge:
     * action: "open-app" | "steam-discover" | "steam-launch-game" | "open-url" | "run-command" | "system-info"
     */
    suspend fun executeRemoteOsControl(
        device: RemoteDeviceBridgeConfig,
        action: String,
        target: String
    ): DeviceActionOutcome = withContext(Dispatchers.IO) {
        val requiredCapability = when (action) {
            "open-app", "steam-launch-game" -> ai.ritav.agiagent.domain.HostCapabilityScope.OPEN_APP
            "steam-discover" -> ai.ritav.agiagent.domain.HostCapabilityScope.STEAM_LIBRARY_READ
            "open-url" -> ai.ritav.agiagent.domain.HostCapabilityScope.OPEN_URL
            "run-command" -> ai.ritav.agiagent.domain.HostCapabilityScope.RUN_TERMINAL
            "open-project", "inspect-project" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_WORKSPACE
            "read-project-file" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_READ
            "preview-project-file-edit", "preview-project-file-patch", "preview-creative-document-edit", "apply-creative-document-edit", "rollback-creative-document-edit", "apply-project-file-edit", "rollback-project-file-edit",
            "list-project-file-backups" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE
            "list-approved-project-file-backups" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE
            "export-project-file-backup", "delete-project-file-backup" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE
            "system-info" -> ai.ritav.agiagent.domain.HostCapabilityScope.SYSTEM_TELEMETRY
            else -> return@withContext DeviceActionOutcome(false, "Unsupported remote action.")
        }
        if (device.revoked || device.hostStatus == ai.ritav.agiagent.domain.RemoteHostStatus.REVOKED) {
            return@withContext DeviceActionOutcome(false, "This host is blocked on the controller.")
        }
        if (requiredCapability !in device.allowedCapabilities) {
            return@withContext DeviceActionOutcome(false, "Controller permission '${requiredCapability.label}' is disabled.")
        }
        val hostCapabilities = device.hostGrantedCapabilities
            ?: return@withContext DeviceActionOutcome(false, "Host permissions are not verified. Ping the host first.")
        if (requiredCapability !in hostCapabilities) {
            return@withContext DeviceActionOutcome(false, "The desktop host owner has not granted '${requiredCapability.label}'.")
        }
        if (action == "read-project-file" || action == "preview-project-file-edit" || action == "preview-project-file-patch" || action == "preview-creative-document-edit" || action == "apply-creative-document-edit" || action == "rollback-creative-document-edit" ||
            action == "apply-project-file-edit" || action == "rollback-project-file-edit" ||
            action == "list-project-file-backups" || action == "list-approved-project-file-backups" ||
            action == "export-project-file-backup" || action == "delete-project-file-backup") {
            val firewall = SecurityEngine.inspectOutboundText("$action $target")
            if (!firewall.allowed) {
                return@withContext DeviceActionOutcome(false, firewall.reason)
            }
        }

        val cleanBase = device.hostUrl.trim().trimEnd('/')
        val urlCheck = SecurityEngine.validateEndpointUrl(cleanBase, markedAsLocalServer = true)
        if (!urlCheck.allowed) {
            return@withContext DeviceActionOutcome(false, urlCheck.reason)
        }
        val endpoint = when (action) {
            "open-app" -> "$cleanBase/api/control/open-app"
            "steam-discover" -> "$cleanBase/api/control/steam-discover"
            "steam-launch-game" -> "$cleanBase/api/control/steam-launch-game"
            "open-url" -> "$cleanBase/api/control/open-url"
            "run-command" -> "$cleanBase/api/control/run-command"
            "open-project" -> "$cleanBase/api/control/open-project"
            "inspect-project" -> "$cleanBase/api/control/inspect-project"
            "read-project-file" -> "$cleanBase/api/control/read-project-file"
            "preview-project-file-edit" -> "$cleanBase/api/control/preview-project-file-edit"
            "preview-creative-document-edit" -> "$cleanBase/api/control/preview-creative-document-edit"
            "apply-creative-document-edit" -> "$cleanBase/api/control/apply-creative-document-edit"
            "rollback-creative-document-edit" -> "$cleanBase/api/control/rollback-creative-document-edit"
            "preview-project-file-patch" -> "$cleanBase/api/control/preview-project-file-patch"
            "apply-project-file-edit" -> "$cleanBase/api/control/apply-project-file-edit"
            "rollback-project-file-edit" -> "$cleanBase/api/control/rollback-project-file-edit"
            "list-project-file-backups" -> "$cleanBase/api/control/list-project-file-backups"
            "list-approved-project-file-backups" -> "$cleanBase/api/control/list-approved-project-file-backups"
            "export-project-file-backup" -> "$cleanBase/api/control/export-project-file-backup"
            "delete-project-file-backup" -> "$cleanBase/api/control/delete-project-file-backup"
            else -> "$cleanBase/api/control/system-info"
        }
        val payload = if (action == "preview-project-file-edit" || action == "preview-project-file-patch" || action == "preview-creative-document-edit" || action == "apply-creative-document-edit" || action == "rollback-creative-document-edit" ||
            action == "apply-project-file-edit" || action == "rollback-project-file-edit" ||
            action == "list-project-file-backups" || action == "list-approved-project-file-backups" ||
            action == "export-project-file-backup" || action == "delete-project-file-backup") {
            // Keep the bounded replacement request nested as JSON; stringifying it again doubles escapes.
            JSONObject().put("target", JSONObject(target)).toString()
        } else if (action == "open-project" || action == "inspect-project" || action == "read-project-file") {
            JSONObject().put("target", target).toString()
        } else {
            JSONObject()
                .put("target", target)
                .put("command", target)
                .put("url", target)
                .put("app", target)
                .toString()
        }

        runCatching {
            val token = device.pairingToken.trim()
            val timestamp = System.currentTimeMillis()
            val nonce = UUID.randomUUID().toString()
            val endpointPath = endpoint.removePrefix(cleanBase)
            val signature = IntegrationConnectorEngine.computeWebhookHmacSha256(
                "POST|$endpointPath|$timestamp|$nonce|$payload",
                token
            )
            val req = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(jsonType))
                .header("Content-Type", "application/json")
                .header("X-Ritav-Token", token)
                .header("X-Ritav-Timestamp", timestamp.toString())
                .header("X-Ritav-Nonce", nonce)
                .header("X-Ritav-Signature", signature)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsedMsg = runCatching {
                    val obj = JSONObject(body)
                    obj.optString("output").ifBlank { obj.optString("message") }.ifBlank { body.take(260) }
                }.getOrElse { body.take(260) }
                if (resp.isSuccessful) {
                    DeviceActionOutcome(true, "${device.platform.label} (${device.name}): $parsedMsg", body)
                } else {
                    DeviceActionOutcome(false, "${device.name} refused (HTTP ${resp.code}): $parsedMsg", body)
                }
            }
        }.getOrElse { err ->
            DeviceActionOutcome(
                false,
                "Failed to reach ${device.name}: ${err.message ?: err.javaClass.simpleName}"
            )
        }
    }
}

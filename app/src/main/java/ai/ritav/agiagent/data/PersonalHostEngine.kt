package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.HostCapabilityScope
import ai.ritav.agiagent.domain.LocalDeviceIdentity
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.domain.RemoteHostStatus
import ai.ritav.agiagent.domain.RemoteHostAdapterInfo
import ai.ritav.agiagent.domain.RemoteOsPlatform
import ai.ritav.agiagent.domain.RemoteTaskDispatchLog
import ai.ritav.agiagent.domain.RemoteTransportMode
import ai.ritav.agiagent.security.KeystoreSecretVault
import ai.ritav.agiagent.security.SecurityEngine
import ai.ritav.agiagent.security.WorkspaceCryptoEnvelope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ParsedQrPairingPayload(
    val hostId: String,
    val name: String,
    val platform: RemoteOsPlatform,
    val lanUrl: String,
    val vpnMeshUrl: String,
    val relayUrl: String,
    val pairingToken: String,
    val hostPublicFingerprint: String,
    val expiresAtMs: Long
)

data class TransportCandidate(
    val mode: RemoteTransportMode,
    val baseUrl: String,
    val useEncryptedEnvelope: Boolean
)

data class HostPolicyVerdict(
    val allowed: Boolean,
    val statusCode: String,
    val reason: String
)

data class RemoteDispatchOutcome(
    val log: RemoteTaskDispatchLog,
    val resolvedHostStatus: RemoteHostStatus,
    val activeTransportLabel: String,
    val hostGrantedCapabilities: List<HostCapabilityScope>? = null,
    val hostAdapters: List<RemoteHostAdapterInfo>? = null
)

@Serializable
private data class EncryptedRelayTaskBody(
    val action: String,
    val target: String,
    val deviceId: String,
    val timestampMs: Long,
    val nonce: String
)

/**
 * Phase 6 Ritav Personal Host & Remote Access Engine:
 * - Cryptographic local device identity & signed expiring QR pairing URI (`ritav-pair://v1?...`)
 * - Direct LAN/VPN transport candidates with HMAC-SHA256 authenticated control requests
 * - Client-side AES-256-GCM relay envelope builder; a public relay receiver is not part of the desktop host yet
 * - Per-host capability enforcement & instant revocation
 * - Honest WAITING_OFFLINE reporting: never fakes execution when a remote computer is unreachable.
 */
object PersonalHostEngine {

    private val jsonCodec = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun vaultKeyForHost(deviceId: String): String = "host_secret_$deviceId"

    fun createLocalDeviceIdentity(deviceName: String = "Ritav Android Controller"): LocalDeviceIdentity {
        val randomBytes = ByteArray(24).also { secureRandom.nextBytes(it) }
        val fp = sha256Hex(randomBytes)
        val shortId = "ctrl_${fp.take(10)}"
        return LocalDeviceIdentity(
            deviceId = shortId,
            deviceName = deviceName.trim().ifBlank { "Ritav Android Controller" },
            publicFingerprintSha256 = fp.take(32),
            createdAtMs = System.currentTimeMillis()
        )
    }

    /**
     * Generates a signed, expiring `ritav-pair://v1?...` URI suitable for QR pairing between
     * Ritav Personal Host (Windows/macOS/Linux) and Ritav Android.
     */
    fun generateQrPairingUri(
        name: String,
        platform: RemoteOsPlatform,
        lanUrl: String,
        vpnMeshUrl: String = "",
        relayUrl: String = "",
        pairingToken: String,
        hostFingerprint: String = "",
        ttlMinutes: Int = 15,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val hostId = "host_${UUID.randomUUID().toString().take(8)}"
        val fp = hostFingerprint.ifBlank { sha256Hex("$hostId:$name:${platform.name}".toByteArray()).take(24) }
        val expMs = nowMs + (ttlMinutes.coerceIn(1, 120) * 60_000L)
        val canonical = "$hostId|${platform.name}|${lanUrl.trim()}|${vpnMeshUrl.trim()}|${relayUrl.trim()}|$fp|$expMs"
        val sig = IntegrationConnectorEngine.computeWebhookHmacSha256(canonical, pairingToken.trim()).take(32)

        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        val params = linkedMapOf(
            "id" to hostId,
            "name" to name.trim().ifBlank { "${platform.label} Personal Host" },
            "os" to platform.name,
            "lan" to lanUrl.trim().trimEnd('/'),
            "vpn" to vpnMeshUrl.trim().trimEnd('/'),
            "relay" to relayUrl.trim().trimEnd('/'),
            "token" to pairingToken.trim(),
            "fp" to fp,
            "exp" to expMs.toString(),
            "sig" to sig
        ).filterValues { it.isNotBlank() }

        return "ritav-pair://v1?" + params.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }
    }

    /**
     * Parses and validates a `ritav-pair://v1?...` QR pairing payload.
     * Verifies URI scheme, expiration window, HMAC signature integrity, and endpoint URL safety.
     */
    fun parseQrPairingUri(
        rawUri: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ParsedQrPairingPayload> = runCatching {
        val trimmed = rawUri.trim()
        require(trimmed.startsWith("ritav-pair://v1?", ignoreCase = true)) {
            "Invalid pairing payload. Expected 'ritav-pair://v1?...' QR URI."
        }
        val uri = URI(trimmed)
        val query = uri.rawQuery.orEmpty()
        require(query.isNotBlank()) { "Pairing QR URI is missing parameters." }

        val params = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                params[k] = v
            }
        }

        val hostId = params["id"].orEmpty().trim()
        val name = params["name"].orEmpty().trim().ifBlank { "Personal Host" }
        val osStr = params["os"].orEmpty().trim().uppercase(Locale.US)
        val platform = RemoteOsPlatform.entries.firstOrNull { it.name == osStr } ?: RemoteOsPlatform.WINDOWS
        val lanUrl = params["lan"].orEmpty().trim().trimEnd('/')
        val vpnUrl = params["vpn"].orEmpty().trim().trimEnd('/')
        val relayUrl = params["relay"].orEmpty().trim().trimEnd('/')
        val token = params["token"].orEmpty().trim()
        val fp = params["fp"].orEmpty().trim()
        val expMs = params["exp"]?.toLongOrNull() ?: 0L
        val sig = params["sig"].orEmpty().trim()

        require(token.length >= 8) { "Pairing token must be at least 8 characters." }
        require(lanUrl.isNotBlank() || vpnUrl.isNotBlank() || relayUrl.isNotBlank()) {
            "Pairing payload must specify at least one LAN, VPN/Mesh, or HTTPS Relay endpoint."
        }

        if (expMs > 0L) {
            require(nowMs <= expMs) { "Pairing QR code has expired. Generate a fresh QR code on your computer." }
        }

        if (sig.isNotBlank() && hostId.isNotBlank()) {
            val canonical = "$hostId|${platform.name}|$lanUrl|$vpnUrl|$relayUrl|$fp|$expMs"
            val expectedSig = IntegrationConnectorEngine.computeWebhookHmacSha256(canonical, token).take(32)
            require(constantTimeEquals(sig, expectedSig)) {
                "Pairing QR signature mismatch — payload may have been modified."
            }
        }

        if (lanUrl.isNotBlank()) {
            val check = SecurityEngine.validateEndpointUrl(lanUrl, markedAsLocalServer = true)
            require(check.allowed) { "LAN URL rejected: ${check.reason}" }
        }
        if (vpnUrl.isNotBlank()) {
            val check = SecurityEngine.validateEndpointUrl(vpnUrl, markedAsLocalServer = true)
            require(check.allowed) { "VPN/Mesh URL rejected: ${check.reason}" }
        }
        if (relayUrl.isNotBlank()) {
            val check = SecurityEngine.validateEndpointUrl(relayUrl, markedAsLocalServer = false)
            require(check.allowed) { "Relay URL must be public HTTPS: ${check.reason}" }
        }

        ParsedQrPairingPayload(
            hostId = hostId.ifBlank { "host_${UUID.randomUUID().toString().take(8)}" },
            name = name,
            platform = platform,
            lanUrl = lanUrl,
            vpnMeshUrl = vpnUrl,
            relayUrl = relayUrl,
            pairingToken = token,
            hostPublicFingerprint = fp.ifBlank { sha256Hex(token.toByteArray()).take(24) },
            expiresAtMs = expMs
        )
    }

    /**
     * Resolves ordered transports. Auto failover uses only the direct transports implemented here.
     * E2EE relay is explicit because this repository does not ship a relay/rendezvous server.
     */
    fun resolveOrderedTransports(device: RemoteDeviceBridgeConfig): List<TransportCandidate> {
        val lan = device.hostUrl.trim().trimEnd('/').takeIf { it.isNotBlank() }
        val vpn = device.vpnMeshUrl.trim().trimEnd('/').takeIf { it.isNotBlank() }
        val relay = device.relayUrl.trim().trimEnd('/').takeIf { it.isNotBlank() }

        val list = mutableListOf<TransportCandidate>()
        when (device.transportMode) {
            RemoteTransportMode.LAN_DIRECT -> {
                lan?.let { list.add(TransportCandidate(RemoteTransportMode.LAN_DIRECT, it, useEncryptedEnvelope = false)) }
            }
            RemoteTransportMode.VPN_MESH -> {
                vpn?.let { list.add(TransportCandidate(RemoteTransportMode.VPN_MESH, it, useEncryptedEnvelope = false)) }
            }
            RemoteTransportMode.ENCRYPTED_RELAY -> {
                relay?.let { list.add(TransportCandidate(RemoteTransportMode.ENCRYPTED_RELAY, it, useEncryptedEnvelope = true)) }
            }
            RemoteTransportMode.AUTO_FAILOVER -> {
                lan?.let { list.add(TransportCandidate(RemoteTransportMode.LAN_DIRECT, it, useEncryptedEnvelope = false)) }
                vpn?.let { list.add(TransportCandidate(RemoteTransportMode.VPN_MESH, it, useEncryptedEnvelope = false)) }
            }
        }
        return list
    }

    /**
     * Enforces host revocation, per-capability scoping, and Zero-Trust sensitive-data firewall
     * BEFORE any remote packet leaves the Android device.
     */
    fun checkHostDispatchPolicy(
        device: RemoteDeviceBridgeConfig,
        action: String,
        target: String
    ): HostPolicyVerdict {
        if (device.revoked || device.hostStatus == RemoteHostStatus.REVOKED) {
            return HostPolicyVerdict(
                allowed = false,
                statusCode = "REVOKED",
                reason = "Host '${device.name}' is revoked. Re-pair or restore access before dispatching commands."
            )
        }

        val requiredCapability = when (action.lowercase(Locale.US)) {
            "open-app" -> HostCapabilityScope.OPEN_APP
            "open-url" -> HostCapabilityScope.OPEN_URL
            "run-command" -> HostCapabilityScope.RUN_TERMINAL
            "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
            "file-workspace", "open-project", "inspect-project" -> HostCapabilityScope.FILE_WORKSPACE
            "browser-action" -> HostCapabilityScope.BROWSER_CONTROL
            else -> HostCapabilityScope.RUN_TERMINAL
        }

        if (requiredCapability !in device.allowedCapabilities) {
            return HostPolicyVerdict(
                allowed = false,
                statusCode = "DENIED_PERMISSION",
                reason = "Controller permission '${requiredCapability.label}' is disabled for '${device.name}'."
            )
        }
        val hostCapabilities = device.hostGrantedCapabilities
        if (hostCapabilities == null) {
            return HostPolicyVerdict(
                allowed = false,
                statusCode = "HOST_POLICY_UNKNOWN",
                reason = "Desktop host permissions are not verified. Tap Ping and retry after the host reports its allowlist."
            )
        }
        if (requiredCapability !in hostCapabilities) {
            return HostPolicyVerdict(
                allowed = false,
                statusCode = "DENIED_HOST_POLICY",
                reason = "The desktop host owner has not granted '${requiredCapability.label}'. Both host and controller must allow the action."
            )
        }

        val fw = SecurityEngine.inspectOutboundText("$action $target")
        if (!fw.allowed) {
            return HostPolicyVerdict(
                allowed = false,
                statusCode = "DENIED_PERMISSION",
                reason = fw.reason
            )
        }

        return HostPolicyVerdict(allowed = true, statusCode = "ALLOWED", reason = "Policy verified")
    }

    /**
     * Seals a remote task payload into an AES-256-GCM encrypted JSON envelope for E2EE Relay traversal.
     * The relay server only sees ciphertext; only the paired host holding the shared pairing secret can decrypt it.
     */
    fun sealEncryptedRelayTask(
        action: String,
        target: String,
        deviceId: String,
        sharedSecret: String,
        timestampMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val body = EncryptedRelayTaskBody(
            action = action,
            target = target,
            deviceId = deviceId,
            timestampMs = timestampMs,
            nonce = UUID.randomUUID().toString().take(12)
        )
        val plain = jsonCodec.encodeToString(body)
        return WorkspaceCryptoEnvelope.encryptJson(plain, sharedSecret)
    }

    fun openEncryptedRelayTask(envelope: String, sharedSecret: String): Result<String> {
        return WorkspaceCryptoEnvelope.decryptJson(envelope, sharedSecret)
    }

    /**
     * Resolves the host pairing secret from Android Keystore vault (or legacy config field).
     */
    fun resolveHostSecret(device: RemoteDeviceBridgeConfig, vault: KeystoreSecretVault?): String {
        val vaulted = vault?.readSecret(vaultKeyForHost(device.id))
        if (!vaulted.isNullOrBlank()) return vaulted
        return device.pairingToken.trim()
    }

    /**
     * Probes all configured transports in priority order (LAN -> VPN -> Relay) and reports
     * honest ONLINE vs OFFLINE / WAITING_HOST status without ever faking connectivity.
     */
    suspend fun probeHostTransports(
        device: RemoteDeviceBridgeConfig,
        controllerIdentity: LocalDeviceIdentity,
        vault: KeystoreSecretVault? = null
    ): RemoteDispatchOutcome = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        if (device.revoked || device.hostStatus == RemoteHostStatus.REVOKED) {
            return@withContext RemoteDispatchOutcome(
                log = RemoteTaskDispatchLog(
                    id = "rlog_${UUID.randomUUID().toString().take(8)}",
                    deviceId = device.id,
                    deviceName = device.name,
                    action = "health-probe",
                    target = device.transportMode.label,
                    transportUsed = "None",
                    status = "REVOKED",
                    outputPreview = "Host access has been revoked on this controller.",
                    latencyMs = 1L,
                    timestampMs = System.currentTimeMillis()
                ),
                resolvedHostStatus = RemoteHostStatus.REVOKED,
                activeTransportLabel = "Revoked"
            )
        }

        val candidates = resolveOrderedTransports(device)
        if (candidates.isEmpty()) {
            return@withContext RemoteDispatchOutcome(
                log = RemoteTaskDispatchLog(
                    id = "rlog_${UUID.randomUUID().toString().take(8)}",
                    deviceId = device.id,
                    deviceName = device.name,
                    action = "health-probe",
                    target = "all",
                    transportUsed = "Unconfigured",
                    status = "WAITING_OFFLINE",
                    outputPreview = "No LAN, VPN/Mesh, or HTTPS Relay endpoint configured for '${device.name}'.",
                    latencyMs = 1L,
                    timestampMs = System.currentTimeMillis()
                ),
                resolvedHostStatus = RemoteHostStatus.OFFLINE,
                activeTransportLabel = "Not Configured"
            )
        }

        val secret = resolveHostSecret(device, vault)
        val diagnostics = mutableListOf<String>()

        for (candidate in candidates) {
            val urlCheck = SecurityEngine.validateEndpointUrl(
                candidate.baseUrl,
                markedAsLocalServer = !candidate.useEncryptedEnvelope
            )
            if (!urlCheck.allowed) {
                diagnostics.add("${candidate.mode.label}: blocked (${urlCheck.reason})")
                continue
            }

            val ts = System.currentTimeMillis().toString()
            val sig = if (secret.isNotBlank()) {
                IntegrationConnectorEngine.computeWebhookHmacSha256("GET|/api/health|$ts|${controllerIdentity.deviceId}", secret)
            } else ""

            val attempt = runCatching {
                val req = Request.Builder()
                    .url("${candidate.baseUrl}/api/health")
                    .get()
                    .header("X-Ritav-Token", secret)
                    .header("X-Ritav-Device-Id", controllerIdentity.deviceId)
                    .header("X-Ritav-Fingerprint", controllerIdentity.publicFingerprintSha256)
                    .header("X-Ritav-Timestamp", ts)
                    .header("X-Ritav-Signature", sig)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val (parsed, hostCapabilities, hostAdapters) = parseHealthBody(body, device)
                        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        return@withContext RemoteDispatchOutcome(
                            log = RemoteTaskDispatchLog(
                                id = "rlog_${UUID.randomUUID().toString().take(8)}",
                                deviceId = device.id,
                                deviceName = device.name,
                                action = "health-probe",
                                target = candidate.baseUrl,
                                transportUsed = candidate.mode.label,
                                status = "EXECUTED",
                                outputPreview = parsed,
                                encryptedEnvelopeUsed = candidate.useEncryptedEnvelope,
                                latencyMs = dt,
                                timestampMs = System.currentTimeMillis()
                            ),
                            resolvedHostStatus = RemoteHostStatus.ONLINE,
                            activeTransportLabel = candidate.mode.label,
                            hostGrantedCapabilities = hostCapabilities,
                            hostAdapters = hostAdapters
                        )
                    } else {
                        "HTTP ${resp.code}"
                    }
                }
            }.getOrElse { err -> err.javaClass.simpleName }

            diagnostics.add("${candidate.mode.label}: $attempt")
        }

        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        RemoteDispatchOutcome(
            log = RemoteTaskDispatchLog(
                id = "rlog_${UUID.randomUUID().toString().take(8)}",
                deviceId = device.id,
                deviceName = device.name,
                action = "health-probe",
                target = "${candidates.size} transport(s)",
                transportUsed = device.transportMode.label,
                status = "WAITING_OFFLINE",
                outputPreview = "Host '${device.name}' is currently OFFLINE / WAITING (${diagnostics.joinToString(" • ")}). Task execution was NOT simulated.",
                latencyMs = dt,
                timestampMs = System.currentTimeMillis()
            ),
            resolvedHostStatus = RemoteHostStatus.WAITING_HOST,
            activeTransportLabel = "Waiting (Offline)"
        )
    }

    /**
     * Dispatches a real remote task across LAN -> VPN/Mesh -> E2EE Relay with strict policy checks,
     * cryptographic HMAC signing, and honest WAITING_OFFLINE reporting if the host is unreachable.
     */
    suspend fun dispatchRemoteTask(
        device: RemoteDeviceBridgeConfig,
        action: String,
        target: String,
        controllerIdentity: LocalDeviceIdentity,
        vault: KeystoreSecretVault? = null
    ): RemoteDispatchOutcome = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val policy = checkHostDispatchPolicy(device, action, target)
        if (!policy.allowed) {
            return@withContext RemoteDispatchOutcome(
                log = RemoteTaskDispatchLog(
                    id = "rlog_${UUID.randomUUID().toString().take(8)}",
                    deviceId = device.id,
                    deviceName = device.name,
                    action = action,
                    target = safeDispatchLogTarget(action, target),
                    transportUsed = "Policy Gate",
                    status = policy.statusCode,
                    outputPreview = policy.reason,
                    latencyMs = 1L,
                    timestampMs = System.currentTimeMillis()
                ),
                resolvedHostStatus = if (policy.statusCode == "REVOKED") RemoteHostStatus.REVOKED else device.hostStatus,
                activeTransportLabel = policy.statusCode
            )
        }

        val candidates = resolveOrderedTransports(device)
        if (candidates.isEmpty()) {
            return@withContext RemoteDispatchOutcome(
                log = RemoteTaskDispatchLog(
                    id = "rlog_${UUID.randomUUID().toString().take(8)}",
                    deviceId = device.id,
                    deviceName = device.name,
                    action = action,
                    target = safeDispatchLogTarget(action, target),
                    transportUsed = "None",
                    status = "WAITING_OFFLINE",
                    outputPreview = "No transport URL configured. Pair your host via QR or enter a LAN/VPN/Relay endpoint.",
                    latencyMs = 1L,
                    timestampMs = System.currentTimeMillis()
                ),
                resolvedHostStatus = RemoteHostStatus.OFFLINE,
                activeTransportLabel = "Offline"
            )
        }

        val secret = resolveHostSecret(device, vault)
        val diagnostics = mutableListOf<String>()

        for (candidate in candidates) {
            val urlCheck = SecurityEngine.validateEndpointUrl(
                candidate.baseUrl,
                markedAsLocalServer = !candidate.useEncryptedEnvelope
            )
            if (!urlCheck.allowed) {
                diagnostics.add("${candidate.mode.label}: blocked")
                continue
            }

            val tsMs = System.currentTimeMillis()
            val (endpointPath, payloadJson) = if (candidate.useEncryptedEnvelope) {
                val sealed = sealEncryptedRelayTask(
                    action = action,
                    target = target,
                    deviceId = controllerIdentity.deviceId,
                    sharedSecret = secret.ifBlank { controllerIdentity.publicFingerprintSha256 },
                    timestampMs = tsMs
                ).getOrElse { err ->
                    diagnostics.add("${candidate.mode.label}: encrypt failed (${err.message})")
                    continue
                }
                val relayBody = JsonObject(
                    mapOf(
                        "hostId" to JsonPrimitive(device.id),
                        "controllerId" to JsonPrimitive(controllerIdentity.deviceId),
                        "e2eeEnvelope" to JsonPrimitive(sealed)
                    )
                ).toString()
                "/api/relay/dispatch" to relayBody
            } else {
                val path = when (action.lowercase(Locale.US)) {
                    "open-app" -> "/api/control/open-app"
                    "open-project" -> "/api/control/open-project"
                    "inspect-project" -> "/api/control/inspect-project"
                    "open-url" -> "/api/control/open-url"
                    "run-command" -> "/api/control/run-command"
                    "browser-action" -> "/api/control/browser-action"
                    else -> "/api/control/system-info"
                }
                val directBody = when {
                    action.equals("browser-action", ignoreCase = true) -> {
                        JsonObject(
                            mapOf(
                                "target" to jsonCodec.parseToJsonElement(target),
                                "controllerId" to JsonPrimitive(controllerIdentity.deviceId)
                            )
                        ).toString()
                    }
                    action.equals("open-project", ignoreCase = true) ||
                        action.equals("inspect-project", ignoreCase = true) -> {
                        // The structured project path is sent once to stay within the bounded host request.
                        JsonObject(
                            mapOf(
                                "target" to JsonPrimitive(target),
                                "controllerId" to JsonPrimitive(controllerIdentity.deviceId)
                            )
                        ).toString()
                    }
                    else -> {
                        JsonObject(
                            mapOf(
                                "action" to JsonPrimitive(action),
                                "target" to JsonPrimitive(target),
                                "command" to JsonPrimitive(target),
                                "url" to JsonPrimitive(target),
                                "app" to JsonPrimitive(target),
                                "controllerId" to JsonPrimitive(controllerIdentity.deviceId)
                            )
                        ).toString()
                    }
                }
                path to directBody
            }

            val nonce = UUID.randomUUID().toString()
            val sig = if (secret.isNotBlank()) {
                IntegrationConnectorEngine.computeWebhookHmacSha256(
                    "POST|$endpointPath|$tsMs|$nonce|$payloadJson",
                    secret
                )
            } else ""

            val attemptErr = runCatching {
                val req = Request.Builder()
                    .url("${candidate.baseUrl}$endpointPath")
                    .post(payloadJson.toRequestBody(jsonMediaType))
                    .header("Content-Type", "application/json")
                    .header("X-Ritav-Token", secret)
                    .header("X-Ritav-Device-Id", controllerIdentity.deviceId)
                    .header("X-Ritav-Fingerprint", controllerIdentity.publicFingerprintSha256)
                    .header("X-Ritav-Timestamp", tsMs.toString())
                    .header("X-Ritav-Nonce", nonce)
                    .header("X-Ritav-Signature", sig)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsedOut = parseCommandOutput(rawBody)
                        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        return@withContext RemoteDispatchOutcome(
                            log = RemoteTaskDispatchLog(
                                id = "rlog_${UUID.randomUUID().toString().take(8)}",
                                deviceId = device.id,
                                deviceName = device.name,
                                action = action,
                                target = safeDispatchLogTarget(action, target),
                                transportUsed = candidate.mode.label,
                                status = "EXECUTED",
                                outputPreview = parsedOut,
                                encryptedEnvelopeUsed = candidate.useEncryptedEnvelope,
                                latencyMs = dt,
                                timestampMs = System.currentTimeMillis()
                            ),
                            resolvedHostStatus = RemoteHostStatus.ONLINE,
                            activeTransportLabel = candidate.mode.label
                        )
                    } else {
                        "HTTP ${resp.code}: ${rawBody.take(80)}"
                    }
                }
            }.getOrElse { err -> err.javaClass.simpleName }

            diagnostics.add("${candidate.mode.label}: $attemptErr")
        }

        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        RemoteDispatchOutcome(
            log = RemoteTaskDispatchLog(
                id = "rlog_${UUID.randomUUID().toString().take(8)}",
                deviceId = device.id,
                deviceName = device.name,
                action = action,
                target = safeDispatchLogTarget(action, target),
                transportUsed = device.transportMode.label,
                status = "WAITING_OFFLINE",
                outputPreview = "Host '${device.name}' is OFFLINE / WAITING (${diagnostics.joinToString(" • ")}). Command queued status reported honestly — not executed.",
                latencyMs = dt,
                timestampMs = System.currentTimeMillis()
            ),
            resolvedHostStatus = RemoteHostStatus.WAITING_HOST,
            activeTransportLabel = "Waiting (Offline)"
        )
    }

    /**
     * Generates a deterministic 15x15 visual matrix from the pairing payload fingerprint
     * (used as a clean visual identity badge alongside the copyable `ritav-pair://v1?...` URI).
     */
    fun generatePairingVisualMatrix(payload: String, gridSize: Int = 15): Array<BooleanArray> {
        val hash = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val grid = Array(gridSize) { BooleanArray(gridSize) }
        fun drawFinder(top: Int, left: Int) {
            for (r in 0..4) {
                for (c in 0..4) {
                    val border = r == 0 || r == 4 || c == 0 || c == 4
                    val center = r == 2 && c == 2
                    grid[top + r][left + c] = border || center
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, gridSize - 5)
        drawFinder(gridSize - 5, 0)
        var bitIdx = 0
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val inTopLeft = r < 6 && c < 6
                val inTopRight = r < 6 && c >= gridSize - 6
                val inBottomLeft = r >= gridSize - 6 && c < 6
                if (!inTopLeft && !inTopRight && !inBottomLeft) {
                    val b = hash[(bitIdx / 8) % hash.size].toInt()
                    grid[r][c] = ((b ushr (bitIdx % 8)) and 1) == 1
                    bitIdx++
                }
            }
        }
        return grid
    }

    /**
     * Generates Personal Host launch commands with the secure loopback-only default.
     * Non-loopback access requires an explicit operator opt-in and a trusted VPN/LAN.
     */
    fun buildPersonalHostInstallerSnippet(
        platform: RemoteOsPlatform,
        controllerIdentity: LocalDeviceIdentity,
        port: Int = 7742
    ): String {
        val safePort = port.coerceIn(1024, 65535)
        return when (platform) {
            RemoteOsPlatform.WINDOWS -> """
                # Ritav Personal Host (Windows PowerShell)
                # Secure default: local-only. This is safe for a dashboard on the same computer.
                ${'$'}env:RITAV_PORT = "$safePort"
                ${'$'}env:RITAV_BIND_ADDRESS = "127.0.0.1"
                # For Tailscale-only access, replace 127.0.0.1 with your Tailscale IP and enable:
                # ${'$'}env:RITAV_BIND_ADDRESS = "100.x.y.z"
                # ${'$'}env:RITAV_ALLOW_INSECURE_LAN = "true"
                # For a trusted Wi-Fi LAN only, use 0.0.0.0 and enable the same opt-in.
                # Host owner allowlist defaults to system-info only.
                ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info"
                # Optional: explicitly grant app launching and URL opening:
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url"
                # Optional approved project folders (Windows paths separated by semicolons):
                # ${'$'}env:RITAV_ALLOWED_PROJECT_ROOTS = "C:\Users\Owner\Projects;D:\Work"
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,file-workspace"
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,file-workspace,file-content-read"
                # Optional VS Code edit/apply/backup-recovery; controller must separately grant Edit Project Files:
                # Backups default to %LOCALAPPDATA%\\Ritav\\PersonalHost\\file-backups; an override must remain inside LOCALAPPDATA.
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit/apply/backup-recovery; controller must separately grant Edit Project Files:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Backups default to ~/Library/Application Support/Ritav/PersonalHost/file-backups.
                # Optional owner-controlled absolute backup directory:
                # Optional: set RITAV_FILE_BACKUP_DIR to an absolute owner-controlled directory inside ~/Library/Application Support.
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit/apply/backup-recovery; controller must separately grant Edit Project Files:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Backups default to $XDG_STATE_HOME/ritav/personal-host/file-backups or ~/.local/state/ritav/personal-host/file-backups.
                # Optional owner-controlled absolute backup directory:
                # Optional: set RITAV_FILE_BACKUP_DIR to an absolute owner-controlled directory outside the project workspace.
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,file-workspace,file-content-read,file-content-write"
                # Backups default to %LOCALAPPDATA%\\Ritav\\PersonalHost\\file-backups (inside the current user's ACL).
                # Optional override must remain inside LOCALAPPDATA:
                # ${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_FILE_BACKUP_DIR = "${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:LOCALAPPDATA\\Ritav\\PersonalHost\\file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}HOME/Library/Application Support/Ritav/PersonalHost/file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,file-workspace,file-content-read,file-content-write"
                # Backups default to %LOCALAPPDATA%\\Ritav\\PersonalHost\\file-backups (inside the current user's ACL).
                # Optional override must remain inside LOCALAPPDATA:
                # ${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_FILE_BACKUP_DIR = "${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:LOCALAPPDATA\\Ritav\\PersonalHost\\file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}HOME/.local/state/ritav/personal-host/file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,file-workspace,file-content-read,file-content-write"
                # Backups default to %LOCALAPPDATA%\\Ritav\\PersonalHost\\file-backups (inside the current user's ACL).
                # Optional override must remain inside LOCALAPPDATA:
                # ${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_FILE_BACKUP_DIR = "${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:LOCALAPPDATA\\Ritav\\PersonalHost\\file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}HOME/Library/Application Support/Ritav/PersonalHost/file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,file-workspace,file-content-read,file-content-write"
                # Backups default to %LOCALAPPDATA%\\Ritav\\PersonalHost\\file-backups (inside the current user's ACL).
                # Optional override must remain inside LOCALAPPDATA:
                # ${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:RITAV_FILE_BACKUP_DIR = "${'
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
}env:LOCALAPPDATA\\Ritav\\PersonalHost\\file-backups"
                # Optional dedicated Chrome browser control (owner opt-in):
                # ${'$'}env:RITAV_ALLOWED_CAPABILITIES = "system-info,open-app,open-url,browser-control"
                # ${'$'}env:RITAV_BROWSER_ALLOWED_ORIGINS = "https://example.com"
                # ${'$'}env:RITAV_CHROME_DEBUGGING_PORT = "9222"
                # chrome.exe --remote-debugging-port=9222 --user-data-dir="${'$'}env:LOCALAPPDATA\Ritav\Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                .\RitavAgiAgent.exe
            """.trimIndent()
            RemoteOsPlatform.MACOS -> """
                # Ritav Personal Host (macOS); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  /Applications/RitavAgiAgent.app/Contents/MacOS/ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # open -na "Google Chrome" --args --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/Library/Application Support/Ritav/Chrome-Control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.LINUX -> """
                # Ritav Personal Host (Linux); host allowlist defaults to system-info only.
                RITAV_PORT=$safePort RITAV_BIND_ADDRESS=127.0.0.1 \
                  ./ritav-agi-agent
                # For Tailscale: bind the Tailscale IP and set RITAV_ALLOW_INSECURE_LAN=true.
                # Optional approved project folders (native path separator: colon):
                # export RITAV_ALLOWED_PROJECT_ROOTS="${'$'}HOME/Projects:${'$'}HOME/Work"
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace
                # Optional one-file VS Code text read; grant only when needed by the paired Android controller:
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read
                # Optional VS Code edit preview only (preview performs no writes):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-app,file-workspace,file-content-read,file-content-write
                # Optional dedicated Chrome browser control (owner opt-in):
                # export RITAV_ALLOWED_CAPABILITIES=system-info,open-url,browser-control
                # export RITAV_BROWSER_ALLOWED_ORIGINS=https://example.com
                # export RITAV_CHROME_DEBUGGING_PORT=9222
                # google-chrome --remote-debugging-port=9222 --user-data-dir="${'$'}HOME/.local/share/ritav/chrome-control"
                # Never attach your everyday browser profile or sign into sensitive accounts.
                # Never port-forward this plain-HTTP service to the public internet.
                # Optional: tailscale ip -4
            """.trimIndent()
            RemoteOsPlatform.IOS -> """
                # Ritav iOS Companion Bridge
                # Open Ritav iOS -> Settings -> Personal Host Bridge -> Port $safePort
                # Trusted Controller ID: ${controllerIdentity.deviceId}
            """.trimIndent()
        }
    }

    private fun parseHealthBody(
        body: String,
        device: RemoteDeviceBridgeConfig
    ): Triple<String, List<HostCapabilityScope>?, List<RemoteHostAdapterInfo>?> {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val os = (obj["os"] as? JsonPrimitive)?.contentOrNull ?: device.platform.label
            val host = (obj["hostname"] as? JsonPrimitive)?.contentOrNull ?: device.name
            val capabilities = obj["capabilities"]?.jsonArray?.mapNotNull { value ->
                when ((value as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US)) {
                    "open-app" -> HostCapabilityScope.OPEN_APP
                    "open-url" -> HostCapabilityScope.OPEN_URL
                    "run-command" -> HostCapabilityScope.RUN_TERMINAL
                    "system-info" -> HostCapabilityScope.SYSTEM_TELEMETRY
                    "file-workspace" -> HostCapabilityScope.FILE_WORKSPACE
                    "file-content-read" -> HostCapabilityScope.FILE_CONTENT_READ
                    "file-content-write" -> HostCapabilityScope.FILE_CONTENT_WRITE
                    "browser-control" -> HostCapabilityScope.BROWSER_CONTROL
                    else -> null
                }
            }?.distinct()
            val adapters = DesktopHostAdapterPolicy.parseManifest(obj["adapters"]?.toString())
            val grants = when {
                capabilities == null -> "host allowlist not reported"
                capabilities.isEmpty() -> "no host capabilities granted"
                else -> capabilities.joinToString { it.label }
            }
            val adapterSummary = when {
                adapters == null -> "adapter manifest not reported"
                adapters.isEmpty() -> "no dedicated app adapters"
                else -> "adapters: " + adapters.joinToString { "${it.displayName} ${it.version}" }
            }
            Triple("$os ($host) ONLINE • Host grants: $grants • $adapterSummary", capabilities, adapters)
        }.getOrElse {
            Triple("${device.platform.label} Personal Host ONLINE • Host allowlist not reported", null, null)
        }
    }

    internal fun safeDispatchLogTarget(action: String, target: String): String = when (action.lowercase(Locale.US)) {
        "browser-action" -> "[BROWSER ACTION PAYLOAD REDACTED]"
        "open-project" -> "[PROJECT PATH REDACTED]"
        "inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"
        else -> target.take(120)
    }

    private fun parseCommandOutput(body: String): String {
        return runCatching {
            val obj = jsonCodec.parseToJsonElement(body).jsonObject
            val out = (obj["output"] as? JsonPrimitive)?.contentOrNull
            val msg = (obj["message"] as? JsonPrimitive)?.contentOrNull
            out?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() } ?: body.take(300)
        }.getOrElse { body.take(300).ifBlank { "Executed cleanly." } }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}

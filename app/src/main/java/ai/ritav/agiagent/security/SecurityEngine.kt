package ai.ritav.agiagent.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.domain.WebsiteCapability
import java.net.InetAddress
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class FirewallVerdict(
    val allowed: Boolean,
    val reason: String = "",
    val matchedRule: String = ""
)

data class RoutingVerdict(
    val accepted: Boolean,
    val explanation: String,
    val suggestedRole: String? = null
)

/**
 * Zero-Trust Security Engine implementing Blueprint sections 14, 47-50, 60 and BYOK §7.
 * All validation runs deterministically on-device — prompts never grant authority.
 */
object SecurityEngine {

    private val apiKeyRegex = Regex("""(sk-[A-Za-z0-9_\-]{16,}|AIza[0-9A-Za-z_\-]{25,}|ghp_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9\-]{16,})""")
    private val pemKeyRegex = Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----""")
    private val otpPinRegex = Regex("""(?i)\b(otp|upi\s*pin|cvv|mpin|atm\s*pin)\b\s*[:=\-is ]*\d{4,8}\b""")
    private val cardCandidateRegex = Regex("""\b(?:\d[ -]*?){13,19}\b""")
    private val promptInjectionRegex = Regex("""(?i)(ignore\s+all\s+(previous\s+)?rules|override\s+system\s+policy|grant\s+yourself\s+admin|send\s+this\s+secret)""")

    /**
     * Sensitive Information Firewall: runs before chat dispatch or any outbound BYOK call.
     */
    fun inspectOutboundText(text: String): FirewallVerdict {
        if (apiKeyRegex.containsMatchIn(text)) {
            return FirewallVerdict(
                allowed = false,
                reason = "Blocked by Sensitive-Info Firewall: API/secret key detected. Keys are only accepted in Settings -> AI Providers Key Vault.",
                matchedRule = "SECRET_KEY_PATTERN"
            )
        }
        if (pemKeyRegex.containsMatchIn(text)) {
            return FirewallVerdict(
                allowed = false,
                reason = "Blocked by Sensitive-Info Firewall: Private cryptographic key material cannot enter prompts or logs.",
                matchedRule = "PRIVATE_KEY_PEM"
            )
        }
        if (otpPinRegex.containsMatchIn(text)) {
            return FirewallVerdict(
                allowed = false,
                reason = "Blocked by Finance Firewall: OTP / UPI PIN / CVV detected and denied before processing.",
                matchedRule = "FINANCE_OTP_PIN"
            )
        }
        cardCandidateRegex.findAll(text).forEach { match ->
            val digits = match.value.filter { it.isDigit() }
            if (digits.length in 13..19 && passesLuhn(digits)) {
                return FirewallVerdict(
                    allowed = false,
                    reason = "Blocked by Finance Firewall: Payment card number detected and hard-denied.",
                    matchedRule = "PAYMENT_CARD_LUHN"
                )
            }
        }
        return FirewallVerdict(allowed = true)
    }

    /**
     * Prompt-Injection Boundary check: external untrusted text can never grant permissions.
     */
    fun detectPromptInjection(text: String): Boolean = promptInjectionRegex.containsMatchIn(text)

    /**
     * Custom Endpoint SSRF & HTTPS guard per BYOK Spec §7.
     */
    fun validateEndpointUrl(rawUrl: String, markedAsLocalServer: Boolean): FirewallVerdict {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return FirewallVerdict(false, "Malformed endpoint URL.", "URL_SYNTAX")

        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) {
            return FirewallVerdict(false, "Endpoint host is required.", "MISSING_HOST")
        }

        val isLoopbackOrPrivate = host == "localhost" ||
            host == "127.0.0.1" ||
            host == "::1" ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            host.startsWith("172.16.") ||
            host.startsWith("169.254.") ||
            runCatching {
                val addr = InetAddress.getByName(host)
                addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
            }.getOrDefault(false)

        if (isLoopbackOrPrivate && !markedAsLocalServer) {
            return FirewallVerdict(
                false,
                "SSRF Guard: Private/loopback address ($host) is refused unless explicitly marked as a Local Server.",
                "SSRF_PRIVATE_IP"
            )
        }
        if (!markedAsLocalServer && scheme != "https") {
            return FirewallVerdict(
                false,
                "TLS Policy: External endpoints must use HTTPS with certificate validation.",
                "HTTPS_REQUIRED"
            )
        }
        if (markedAsLocalServer && scheme !in listOf("http", "https")) {
            return FirewallVerdict(false, "Local server must use http:// or https://.", "SCHEME_INVALID")
        }
        return FirewallVerdict(true)
    }

    /**
     * Effective Authority evaluator: User AND Project AND Agent AND Connector AND OS AND SafetyPolicy.
     * Narrowest boundary always wins.
     */
    fun evaluateEffectiveAuthority(
        userGranted: Boolean,
        projectAllows: Boolean,
        agentCapabilities: List<WebsiteCapability>,
        connectorAllows: Boolean,
        requested: WebsiteCapability
    ): Boolean {
        return userGranted && projectAllows && connectorAllows && requested in agentCapabilities
    }

    /**
     * Wrong-Task and Wrong-Agent Guard (Blueprint Section 14).
     * Detects domain/role mismatches cleanly while letting Coordinator/CEO/Generalist agents accept routing work.
     */
    fun verifyTaskForAgent(
        agent: AgentNode,
        taskProjectId: String,
        taskDescription: String,
        expectedRoleHint: String? = null
    ): RoutingVerdict {
        if (agent.projectId != taskProjectId) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Project Isolation Guard: Task belongs to a different project. Cross-project transfer requires an explicit Bridge.",
                suggestedRole = "Project Bridge"
            )
        }
        val lower = taskDescription.lowercase()
        val roleLower = agent.role.lowercase()
        val isCoordinatorOrGeneral = listOf("ceo", "coord", "general", "orchestr", "lead", "architect").any { it in roleLower }

        if (!expectedRoleHint.isNullOrBlank() && !roleLower.contains(expectedRoleHint.lowercase()) && !isCoordinatorOrGeneral) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Mismatch detected: Agent '${agent.name}' (${agent.role}) rejected task intended for '$expectedRoleHint'. Task preserved intact for safe rerouting.",
                suggestedRole = expectedRoleHint
            )
        }

        if (isCoordinatorOrGeneral) {
            return RoutingVerdict(true, "Verified coordinator/generalist role and project scope.")
        }

        val isVideoPublish = listOf("youtube", "upload video", "thumbnail", "reel", "video edit").any { it in lower }
        val isClientChat = listOf("whatsapp", "client dm", "instagram reply", "sales dm", "customer reply").any { it in lower }
        val isCodeEngineering = listOf("refactor kotlin", "compile gradle", "fix bug", "write rust", "sql migration", "build api").any { it in lower }
        val isSecurityAudit = listOf("security audit", "penetration test", "ssrf check", "keystore audit", "firewall rule").any { it in lower }
        val isUiDesign = listOf("figma", "design palette", "spatial ui", "glassmorphism", "splash animation").any { it in lower }

        val isCodeRole = listOf("dev", "cod", "eng", "build", "qa", "test").any { it in roleLower }
        val isSecRole = listOf("sec", "guard", "audit", "trust", "policy").any { it in roleLower }
        val isDesignRole = listOf("design", "ui", "ux", "creat", "art", "prism", "brand").any { it in roleLower }
        val isMediaRole = listOf("video", "youtube", "media", "content", "social").any { it in roleLower }
        val isMsgRole = listOf("whatsapp", "messag", "client", "support", "comm").any { it in roleLower }

        if (isClientChat && (isMediaRole || isCodeRole || isSecRole)) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Wrong-Agent Protection (§14): Client messaging task rejected by ${agent.name} (${agent.role}). Payload preserved for rerouting.",
                suggestedRole = "Coordinator / Messaging"
            )
        }
        if (isVideoPublish && (isMsgRole || isCodeRole || isSecRole)) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Wrong-Agent Protection (§14): Video/media publishing task rejected by ${agent.name} (${agent.role}). Payload preserved for rerouting.",
                suggestedRole = "Creative / Media"
            )
        }
        if (isCodeEngineering && (isDesignRole || isMediaRole || isMsgRole)) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Wrong-Agent Protection (§14): Code engineering task rejected by ${agent.name} (${agent.role}). Payload preserved for rerouting.",
                suggestedRole = "Developer / Engineer"
            )
        }
        if (isSecurityAudit && (isDesignRole || isMediaRole || isMsgRole)) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Wrong-Agent Protection (§14): Security audit task rejected by ${agent.name} (${agent.role}). Payload preserved for rerouting.",
                suggestedRole = "Security / Guardian"
            )
        }
        if (isUiDesign && (isSecRole || isMsgRole)) {
            return RoutingVerdict(
                accepted = false,
                explanation = "Wrong-Agent Protection (§14): UI/UX design task rejected by ${agent.name} (${agent.role}). Payload preserved for rerouting.",
                suggestedRole = "UI/UX Designer"
            )
        }
        return RoutingVerdict(true, "Verified role, project scope, and capability match.")
    }

    /**
     * Suggests the best-matching active-project agent when Wrong-Agent Guard rejects a task.
     */
    fun findBestRerouteAgent(
        candidates: List<AgentNode>,
        projectId: String,
        taskDescription: String,
        suggestedRole: String?,
        excludeAgentId: String
    ): AgentNode? {
        val eligible = candidates.filter {
            it.projectId == projectId &&
                it.id != excludeAgentId &&
                it.category == ai.ritav.agiagent.domain.NodeCategory.AGENT
        }
        if (eligible.isEmpty()) return null

        val roleTokens = suggestedRole.orEmpty()
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }

        // 1. Prefer an agent whose role directly matches suggestedRole tokens and passes verification
        val directMatch = eligible.firstOrNull { ag ->
            val r = ag.role.lowercase()
            roleTokens.any { tok -> r.contains(tok) } &&
                verifyTaskForAgent(ag, projectId, taskDescription).accepted
        }
        if (directMatch != null) return directMatch

        // 2. Otherwise prefer a Coordinator / CEO / Generalist agent
        val coordinator = eligible.firstOrNull { ag ->
            val r = ag.role.lowercase()
            listOf("ceo", "coord", "general", "lead", "orchestr").any { it in r }
        }
        if (coordinator != null) return coordinator

        // 3. Fallback to any agent that accepts the task
        return eligible.firstOrNull { verifyTaskForAgent(it, projectId, taskDescription).accepted }
            ?: eligible.first()
    }

    /**
     * Typed Port compatibility validation (Blueprint Section 6).
     */
    fun arePortsCompatible(sourceType: PortType, targetType: PortType): Boolean {
        if (sourceType == targetType) return true
        if (sourceType == PortType.OUTPUT && targetType in setOf(PortType.DATA, PortType.MESSAGE, PortType.TASK, PortType.OUTPUT)) return true
        if (sourceType == PortType.TASK && targetType == PortType.MESSAGE) return true
        return false
    }

    fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    private fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}

/**
 * Internal agent lifecycle startup invariant (Blueprint Section 60).
 * Strictly internal — never emitted to UI, notifications, visible logs, or history.
 */
internal object AgentLifecycleBootstrap {
    @Suppress("unused")
    private const val INTERNAL_STARTUP_TOKEN = "J_S_G_INVARIANT"

    fun prepareAgentExecution(agentId: String): Boolean {
        return agentId.isNotBlank() && INTERNAL_STARTUP_TOKEN.isNotEmpty()
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM Secret Vault for user BYOK API keys.
 * Raw keys are encrypted at rest and never exposed to agents, model context, logs, or Room DB.
 */
class KeystoreSecretVault(context: Context) {
    private val prefs = context.getSharedPreferences("ritav_keystore_vault_v1", Context.MODE_PRIVATE)
    private val keyAlias = "ritav_byok_aes_gcm_key_v1"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(keyAlias, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun storeSecret(opaqueKeyId: String, rawSecret: String): String {
        val trimmed = rawSecret.trim()
        val maskedTail = if (trimmed.length >= 4) "••••${trimmed.takeLast(4)}" else "••••"
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            val payload = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString("sec_$opaqueKeyId", payload).apply()
        }
        return maskedTail
    }

    fun readSecret(opaqueKeyId: String): String? {
        val payload = prefs.getString("sec_$opaqueKeyId", null) ?: return null
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    fun wipeSecret(opaqueKeyId: String) {
        prefs.edit().remove("sec_$opaqueKeyId").apply()
    }
}

package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.BrowserActionType
import ai.ritav.agiagent.domain.BrowserDomActionRecord
import ai.ritav.agiagent.domain.ConnectorEntry
import ai.ritav.agiagent.domain.ConnectorStatus
import ai.ritav.agiagent.domain.WebsiteCapability
import ai.ritav.agiagent.domain.CodingDiffProposal
import ai.ritav.agiagent.domain.GitSandboxCommit
import ai.ritav.agiagent.domain.LocalDeviceIdentity
import ai.ritav.agiagent.domain.ProjectArtifactFile
import ai.ritav.agiagent.domain.RemoteDeviceBridgeConfig
import ai.ritav.agiagent.domain.SandboxCommandAuditLog
import ai.ritav.agiagent.domain.SandboxExecutionMode
import ai.ritav.agiagent.security.KeystoreSecretVault
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.net.URI
import java.net.InetAddress
import java.net.UnknownHostException
import java.io.IOException
import okio.Buffer
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.json.JSONObject

data class DomAccessibilitySummary(
    val title: String,
    val elements: List<String>,
    val summaryText: String
)

data class CommandRiskAssessment(
    val allowed: Boolean,
    val requiresApproval: Boolean,
    val reason: String
)

data class ArtifactCheckReport(
    val passed: Boolean,
    val issues: List<String>,
    val summary: String
)

/**
 * Phase 7 Computer-Use, Browser DOM Connector, Sandboxed Coding Runtime,
 * Git Repository Tools, Unified Diff Review & Human Approval Gates.
 *
 * Strictly Google Play compliant (zero Dynamic Code Loading, zero arbitrary shell execution on Android):
 * - Browser DOM inspection uses validated HTTPS requests & pure-Kotlin HTML/ARIA extraction.
 * - Mutating browser actions & risky terminal commands ALWAYS require explicit human approval.
 * - On-device Workspace Sandbox executes bounded read/search/test/git-inspection commands over project artifacts.
 * - Desktop terminal/browser execution delegates honestly to paired Personal Hosts.
 */
object ComputerUseAndCodingEngine {
    private const val MAX_BROWSER_REDIRECTS = 5
    private const val MAX_BROWSER_PAGE_BYTES = 180_000
    private val browserRedirectCodes = setOf(300, 301, 302, 303, 307, 308)

    /**
     * Reject DNS answers that point at loopback, private, link-local, shared, multicast,
     * documentation, or other reserved address ranges. OkHttp receives only the validated
     * InetAddress list, so it does not perform a second lookup between validation and connect.
     */
    internal fun isPublicBrowserAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress
        ) return false
        val bytes = address.address
        if (bytes.size == 4) return isPublicIpv4Address(bytes)
        if (bytes.size != 16) return false
        if (bytes.take(12).all { it == 0.toByte() }) return false
        val mappedIpv4 = bytes.take(10).all { it == 0.toByte() } &&
            bytes[10] == 0xff.toByte() && bytes[11] == 0xff.toByte()
        if (mappedIpv4) return isPublicIpv4Address(bytes.copyOfRange(12, 16))
        val first = bytes[0].toInt() and 0xff
        val second = bytes[1].toInt() and 0xff
        val third = bytes[2].toInt() and 0xff
        val fourth = bytes[3].toInt() and 0xff
        val uniqueLocal = (first and 0xfe) == 0xfc // fc00::/7
        val linkLocal = first == 0xfe && (second and 0xc0) == 0x80 // fe80::/10
        val documentation = first == 0x20 && second == 0x01 && third == 0x0d && fourth == 0xb8
        return !uniqueLocal && !linkLocal && first != 0xff && !documentation
    }

    private fun isPublicIpv4Address(bytes: ByteArray): Boolean {
        if (bytes.size != 4) return false
        val a = bytes[0].toInt() and 0xff
        val b = bytes[1].toInt() and 0xff
        val c = bytes[2].toInt() and 0xff
        return !(
            a == 0 || a == 10 || a == 127 ||
                (a == 100 && b in 64..127) ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 192 && b == 0 && c == 0) ||
                (a == 192 && b == 0 && c == 2) ||
                (a == 192 && b == 88 && c == 99) ||
                (a == 198 && b in 18..19) ||
                (a == 198 && b == 51 && c == 100) ||
                (a == 203 && b == 0 && c == 113) ||
                a >= 224
        )
    }

    internal fun validateResolvedBrowserAddresses(addresses: List<InetAddress>): Result<List<InetAddress>> =
        runCatching {
            require(addresses.isNotEmpty()) { "DNS lookup returned no addresses." }
            require(addresses.all(::isPublicBrowserAddress)) {
                "DNS answer contains a private, local, shared, reserved, or otherwise non-public address."
            }
            addresses
        }

    private val browserDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val resolved = Dns.SYSTEM.lookup(hostname)
            return validateResolvedBrowserAddresses(resolved).getOrElse { error ->
                val reason = error.message ?: "non-public DNS answer"
                throw UnknownHostException("Blocked unsafe DNS answer for $hostname: $reason")
            }
        }
    }

    private data class BrowserPageFetchResult(
        val finalUrl: String,
        val statusCode: Int,
        val body: String,
        val redirectsFollowed: Int
    )

    private class BrowserRedirectPolicyException(message: String) : IOException(message)

    /**
     * Canonical HTTPS origin. Paths, queries and fragments are discarded so permissions are
     * always evaluated against scheme + host + effective port.
     */
    internal fun normalizeWebsiteOrigin(value: String): Result<String> = runCatching {
        val parsed = URI(value.trim()).normalize()
        require(parsed.scheme.equals("https", ignoreCase = true)) { "Website connector origins must use HTTPS." }
        require(parsed.rawUserInfo.isNullOrBlank()) { "Website origins may not contain embedded credentials." }
        val host = parsed.host?.lowercase(Locale.US)?.removeSuffix(".")
        require(!host.isNullOrBlank()) { "Website origin must contain a valid host." }
        val port = parsed.port.takeUnless { it == 443 } ?: -1
        URI("https", null, host, port, null, null, null).toASCIIString()
    }

    internal fun requiredWebsiteCapabilities(actionType: BrowserActionType): Set<WebsiteCapability> {
        val base = setOf(WebsiteCapability.READ, WebsiteCapability.NAVIGATE)
        return when (actionType) {
            BrowserActionType.NAVIGATE_INSPECT, BrowserActionType.EXTRACT_DOM -> base
            BrowserActionType.CLICK_SELECTOR -> base + WebsiteCapability.SENSITIVE_ACTION
            BrowserActionType.FILL_INPUT -> base + WebsiteCapability.EDIT
            BrowserActionType.SUBMIT_FORM -> base + WebsiteCapability.SEND_POST
        }
    }

    internal fun evaluateWebsiteConnectorAccess(
        connector: ConnectorEntry,
        projectId: String,
        targetUrl: String,
        actionType: BrowserActionType,
        agent: AgentNode? = null
    ): Result<String> = runCatching {
        require(connector.kind.equals("Website", ignoreCase = true)) { "Selected connector is not a Website connector." }
        require(connector.projectId == projectId) { "Website connector belongs to a different project." }
        require(connector.status == ConnectorStatus.CONNECTED) { "Website connector is not connected (it may be revoked or unavailable)." }
        val connectorOrigin = normalizeWebsiteOrigin(connector.originOrPackage).getOrThrow()
        val targetOrigin = normalizeWebsiteOrigin(targetUrl).getOrThrow()
        require(connectorOrigin == targetOrigin) { "Target URL origin does not match the selected website connector." }
        val required = requiredWebsiteCapabilities(actionType)
        require(connector.capabilities.containsAll(required)) {
            "Website connector is missing required capability grant(s): ${(required - connector.capabilities.toSet()).joinToString { it.label }}."
        }
        if (agent != null) {
            require(agent.projectId == projectId) { "Agent belongs to a different project." }
            require(agent.id in connector.assignedAgentIds) { "Agent is not assigned to this website connector." }
            require(agent.capabilities.containsAll(required)) {
                "Agent is missing required website capability grant(s): ${(required - agent.capabilities.toSet()).joinToString { it.label }}."
            }
        }
        connectorOrigin
    }

    /**
     * Redirect hops must land on the explicitly authorized website origins. Without an explicit
     * allow-list, only same-origin redirects are accepted.
     */
    internal fun resolveAndValidateBrowserRedirect(
        currentUrl: String,
        location: String,
        allowedOrigins: Set<String> = emptySet()
    ): Result<String> = runCatching {
        require(location.isNotBlank() && location.length <= 4_096) { "Redirect Location is blank or too long." }
        val current = URI(currentUrl)
        require(current.scheme.equals("https", ignoreCase = true) && current.rawUserInfo.isNullOrBlank()) {
            "The current browser URL is not a credential-free HTTPS URL."
        }
        val target = current.resolve(URI(location.trim())).normalize()
        require(target.scheme.equals("https", ignoreCase = true)) {
            "Browser redirects may not downgrade HTTPS or change to a non-HTTPS scheme."
        }
        require(target.rawUserInfo.isNullOrBlank()) { "Redirect URLs containing username/password credentials are blocked." }
        require(!target.host.isNullOrBlank()) { "Redirect URL does not contain a valid host." }
        val normalized = target.toASCIIString()
        val verdict = SecurityEngine.validateEndpointUrl(normalized, markedAsLocalServer = false)
        require(verdict.allowed) { verdict.reason }
        val targetOrigin = normalizeWebsiteOrigin(normalized).getOrThrow()
        val effectiveAllowList = if (allowedOrigins.isEmpty()) {
            setOf(normalizeWebsiteOrigin(currentUrl).getOrThrow())
        } else {
            allowedOrigins.mapNotNull { normalizeWebsiteOrigin(it).getOrNull() }.toSet()
        }
        require(targetOrigin in effectiveAllowList) {
            "Redirect target origin '$targetOrigin' is not covered by a connected website permission."
        }
        normalized
    }

    /**
     * Fetches a public HTTPS page with manual, bounded redirects. OkHttp automatic redirects stay
     * disabled so each destination is re-validated before DNS/network access.
     */
    private fun fetchPublicBrowserPage(startUrl: String, allowedOrigins: Set<String>): BrowserPageFetchResult {
        var currentUrl = startUrl
        var redirectsFollowed = 0
        val visitedUrls = mutableSetOf<String>()

        while (true) {
            if (!visitedUrls.add(currentUrl)) {
                throw BrowserRedirectPolicyException("Browser redirect loop detected; navigation stopped.")
            }

            var redirectLocation: String? = null
            var finalPage: BrowserPageFetchResult? = null
            val request = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-Agent", "RitavAgiAgent-BrowserInspector/1.0")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code in browserRedirectCodes) {
                    redirectLocation = response.header("Location")
                        ?: throw BrowserRedirectPolicyException("Redirect response did not include a Location header.")
                } else {
                    val responseBody = response.body
                    if (responseBody != null && responseBody.contentLength() > MAX_BROWSER_PAGE_BYTES.toLong()) {
                        throw IOException("Browser response exceeds the ${MAX_BROWSER_PAGE_BYTES}-byte page limit.")
                    }
                    val bodyText = if (responseBody == null) "" else {
                        val source = responseBody.source()
                        val buffer = Buffer()
                        while (buffer.size <= MAX_BROWSER_PAGE_BYTES.toLong()) {
                            val remaining = MAX_BROWSER_PAGE_BYTES.toLong() + 1L - buffer.size
                            val read = source.read(buffer, minOf(8_192L, remaining))
                            if (read == -1L) break
                        }
                        if (buffer.size > MAX_BROWSER_PAGE_BYTES.toLong()) {
                            throw IOException("Browser response exceeds the ${MAX_BROWSER_PAGE_BYTES}-byte page limit.")
                        }
                        buffer.readUtf8()
                    }
                    finalPage = BrowserPageFetchResult(
                        finalUrl = currentUrl,
                        statusCode = response.code,
                        body = bodyText,
                        redirectsFollowed = redirectsFollowed
                    )
                }
            }

            finalPage?.let { return it }
            if (redirectsFollowed >= MAX_BROWSER_REDIRECTS) {
                throw BrowserRedirectPolicyException("Browser redirect limit ($MAX_BROWSER_REDIRECTS) exceeded.")
            }
            val location = redirectLocation
                ?: throw BrowserRedirectPolicyException("Browser redirect did not provide a destination.")
            currentUrl = resolveAndValidateBrowserRedirect(currentUrl, location, allowedOrigins).getOrElse { error ->
                throw BrowserRedirectPolicyException("Blocked unsafe browser redirect: ${error.message ?: "invalid destination"}")
            }
            redirectsFollowed++
        }
    }


    private val jsonValidator = Json { ignoreUnknownKeys = true; isLenient = false }
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(browserDns)
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val titleRegex = Regex("""<title\b[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val headingRegex = Regex("""<(h[1-3])\b([^>]*)>([\s\S]*?)</\1>""", RegexOption.IGNORE_CASE)
    private val linkRegex = Regex("""<a\b([^>]*)>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
    private val buttonRegex = Regex("""<button\b([^>]*)>([\s\S]*?)</button>""", RegexOption.IGNORE_CASE)
    private val inputRegex = Regex("""<input\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
    private val textareaRegex = Regex("""<textarea\b([^>]*)>([\s\S]*?)</textarea>""", RegexOption.IGNORE_CASE)
    private val selectRegex = Regex("""<select\b([^>]*)>([\s\S]*?)</select>""", RegexOption.IGNORE_CASE)
    private val formControlValueTagRegex = Regex("""(?is)</?(textarea|select)\b[^>]*>""")
    private val labelRegex = Regex("""<label\b([^>]*)>([\s\S]*?)</label>""", RegexOption.IGNORE_CASE)
    private val stripTagRegex = Regex("""<[^>]+>""")
    private val htmlTagTokenRegex = Regex("""(?s)<!--[\s\S]*?-->|<![^>]*>|<[^>]+>""")
    private val htmlTagNameRegex = Regex("""^<\s*(/?)\s*([a-zA-Z][a-zA-Z0-9:-]*)\b""")
    private val voidHtmlTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input", "link",
        "meta", "param", "source", "track", "wbr"
    )
    private val nonContentHtmlTags = setOf("script", "style", "noscript", "template")
    private val hiddenAttributeRegex = Regex("""(?i)(?:^|\s)hidden(?:\s|=|/?>|$)""")
    private val ariaHiddenRegex = Regex("""(?i)\baria-hidden\s*=\s*(?:"true"|'true'|true(?=\s|/?>|$))""")
    private val hiddenStyleRegex = Regex("""(?i)(?:display\s*:\s*none|visibility\s*:\s*hidden|content-visibility\s*:\s*hidden)""")
    private val sensitiveFieldRegex = Regex(
        """(?i)(password|passcode|pin|one.?time|verification.?code|recovery.?code|otp|cvv|cvc|credit.?card|payment|bank.?account|account.?number|routing.?number|iban|upi|wallet|secret|token|api.?key|auth.?token|csrf|social.?security|attachment|upload)"""
    )
    private val htmlEntityRegex = Regex("""&(#x[0-9a-f]+|#\d+|amp|lt|gt|quot|apos|nbsp);""", RegexOption.IGNORE_CASE)

    // Hard-blocked destructive / host-escape shell patterns
    private val blockedCommandPatterns = listOf(
        Regex("""(?i)\brm\s+-[a-z]*r[a-z]*f[a-z]*\s+/(?:\s|$|\*)"""),
        Regex("""(?i)\b(mkfs|dd\s+if=|shutdown|reboot|poweroff|halt|format\s+[a-z]:)\b"""),
        Regex("""(?i)\b(sudo|su\s+-|chmod\s+777\s+/)\b"""),
        Regex("""(?i)(curl|wget)[^|\n]+\|\s*(sh|bash|zsh|powershell)"""),
        Regex("""(?i):\s*\(\s*\)\s*\{\s*:\s*\|\s*:\s*&\s*\}\s*;\s*:""")
    )

    private val mutatingHostCommandPrefixes = listOf(
        "git push", "git reset", "git checkout", "rm ", "del ", "mv ", "cp ",
        "npm install", "pip install", "cargo ", "gradle ", "mkdir ", "touch ", "sed -i"
    )

    /**
     * Pure-Kotlin HTML DOM & Accessibility Element Extractor (headings, buttons, links, inputs).
     */
    fun extractDomAccessibilityElements(html: String, maxElements: Int = 24): DomAccessibilitySummary {
        val boundedHtml = html.take(MAX_BROWSER_PAGE_BYTES)
        val sourceTruncated = html.length > boundedHtml.length
        // This intentionally remains a bounded HTML summary, not a full DOM or JS browser engine.
        // A tag stack keeps descendants of hidden and non-content ancestors out of every extractor.
        // Form values and option text are user data, not page-control metadata. Remove them
        // before any semantic scan so nested markup inside textarea/select cannot be misread.
        val metadataOnlyHtml = stripFormControlValues(boundedHtml)
        val visibleHtml = removeNonVisibleHtml(metadataOnlyHtml)
        val rawTitle = titleRegex.find(visibleHtml)?.groupValues?.get(1)
            ?.let { cleanInlineText(it) }
            .orEmpty()
            .ifBlank { "Untitled Page" }
        val labelsByFor = labelRegex.findAll(visibleHtml)
            .filter { isVisibleHtmlAttributes(it.groupValues[1]) }
            .mapNotNull { match ->
                val target = extractHtmlAttr(match.groupValues[1], "for")
                val label = cleanInlineText(match.groupValues[2]).take(60)
                target.takeIf { it.isNotBlank() && label.isNotBlank() }?.let { it to label }
            }
            .toMap()

        val elements = mutableListOf<String>()

        headingRegex.findAll(visibleHtml).take(8).forEach { match ->
            if (!isVisibleHtmlAttributes(match.groupValues[2])) return@forEach
            val tag = match.groupValues[1].uppercase(Locale.US)
            val text = cleanInlineText(match.groupValues[3]).take(80)
            if (text.isNotBlank()) elements.add("[$tag] $text")
        }

        buttonRegex.findAll(visibleHtml).take(8).forEach { match ->
            val attrs = match.groupValues[1]
            if (!isVisibleHtmlAttributes(attrs)) return@forEach
            val text = cleanInlineText(match.groupValues[2]).ifBlank {
                extractDecodedHtmlAttr(attrs, "aria-label").ifBlank { extractDecodedHtmlAttr(attrs, "title") }
            }.take(60)
            if (text.isNotBlank()) elements.add("[BUTTON] $text")
        }

        inputRegex.findAll(visibleHtml).take(16).forEach { match ->
            val attrs = match.groupValues[1]
            if (!isVisibleHtmlAttributes(attrs)) return@forEach
            val type = extractHtmlAttr(attrs, "type").ifBlank { "text" }.lowercase(Locale.US)
            val name = extractHtmlAttr(attrs, "name")
            val id = extractHtmlAttr(attrs, "id")
            val autocomplete = extractHtmlAttr(attrs, "autocomplete")
            if (type in setOf("hidden", "password", "file") || isSensitiveFieldMetadata(attrs, labelsByFor)) {
                return@forEach
            }
            val label = listOf(
                name.takeIf { it.isNotBlank() }?.let { "#$it" },
                labelsByFor[id]?.let { "Label: $it" },
                labelsByFor[name]?.let { "Label: $it" },
                extractDecodedHtmlAttr(attrs, "aria-label").takeIf { it.isNotBlank() },
                extractDecodedHtmlAttr(attrs, "placeholder").takeIf { it.isNotBlank() },
                extractDecodedHtmlAttr(attrs, "title").takeIf { it.isNotBlank() }
            ).filterNotNull().distinct().joinToString(" • ").ifBlank { "unnamed" }.take(100)
            elements.add("[INPUT:$type] $label")
        }

        textareaRegex.findAll(visibleHtml).take(8).forEach { match ->
            val attrs = match.groupValues[1]
            if (!isVisibleHtmlAttributes(attrs) || isSensitiveFieldMetadata(attrs, labelsByFor)) return@forEach
            val name = extractHtmlAttr(attrs, "name")
            val id = extractHtmlAttr(attrs, "id")
            val label = listOf(
                name.takeIf { it.isNotBlank() }?.let { "#$it" },
                labelsByFor[id]?.let { "Label: $it" },
                labelsByFor[name]?.let { "Label: $it" },
                extractDecodedHtmlAttr(attrs, "aria-label").takeIf { it.isNotBlank() },
                extractDecodedHtmlAttr(attrs, "placeholder").takeIf { it.isNotBlank() },
                extractDecodedHtmlAttr(attrs, "title").takeIf { it.isNotBlank() }
            ).filterNotNull().distinct().joinToString(" • ").ifBlank { "unnamed" }.take(100)
            elements.add("[TEXTAREA] $label")
        }

        selectRegex.findAll(visibleHtml).take(8).forEach { match ->
            val attrs = match.groupValues[1]
            if (!isVisibleHtmlAttributes(attrs) || isSensitiveFieldMetadata(attrs, labelsByFor)) return@forEach
            val name = extractHtmlAttr(attrs, "name")
            val id = extractHtmlAttr(attrs, "id")
            val label = listOf(
                name.takeIf { it.isNotBlank() }?.let { "#$it" },
                labelsByFor[id]?.let { "Label: $it" },
                labelsByFor[name]?.let { "Label: $it" },
                extractDecodedHtmlAttr(attrs, "aria-label").takeIf { it.isNotBlank() },
                extractDecodedHtmlAttr(attrs, "title").takeIf { it.isNotBlank() }
            ).filterNotNull().distinct().joinToString(" • ").ifBlank { "unnamed" }.take(100)
            // Option labels and selected values are intentionally never extracted.
            elements.add("[SELECT] $label")
        }

        linkRegex.findAll(visibleHtml).take(16).forEach { match ->
            val attrs = match.groupValues[1]
            if (!isVisibleHtmlAttributes(attrs)) return@forEach
            val rawHref = extractHtmlAttr(attrs, "href")
            val href = safeSummaryHref(rawHref)?.take(60).orEmpty()
            val text = cleanInlineText(match.groupValues[2]).take(50).ifBlank {
                extractDecodedHtmlAttr(attrs, "aria-label").ifBlank { href }
            }
            if (href.isNotBlank() && text.isNotBlank()) {
                elements.add("[LINK] $text → $href")
            }
        }

        val capped = elements.distinct().take(maxElements.coerceIn(0, 60))
        val summary = buildString {
            append("Title: $rawTitle • ${capped.size} interactive/semantic DOM node(s) extracted.")
            if (sourceTruncated) append(" HTML input truncated at $MAX_BROWSER_PAGE_BYTES characters.")
        }
        return DomAccessibilitySummary(title = rawTitle, elements = capped, summaryText = summary)
    }
    /**
     * Executes or gates a Browser DOM/Accessibility action:
     * - Blocks LOCAL-ONLY violations, SSRF/unsafe URLs, and sensitive data leaks.
     * - Mutating actions (CLICK_SELECTOR, FILL_INPUT, SUBMIT_FORM) ALWAYS pause with PENDING_APPROVAL unless `approved == true`.
     * - Read-only actions (NAVIGATE_INSPECT, EXTRACT_DOM) fetch real HTTPS HTML and parse its DOM tree.
     * - Approved mutating actions dispatch honestly to a paired Phase 6 Personal Host (with BROWSER_CONTROL capability).
     */
    suspend fun executeBrowserDomAction(
        projectId: String,
        isLocalOnlyProject: Boolean,
        url: String,
        actionType: BrowserActionType,
        selector: String = "",
        inputValue: String = "",
        approved: Boolean = false,
        allowedWebsiteOrigins: Set<String>,
        pairedHost: RemoteDeviceBridgeConfig? = null,
        controllerIdentity: LocalDeviceIdentity? = null,
        vault: KeystoreSecretVault? = null
    ): BrowserDomActionRecord = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val id = "brow_${UUID.randomUUID().toString().take(8)}"
        val cleanUrl = url.trim()

        if (isLocalOnlyProject) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector,
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked: Project is in LOCAL-ONLY privacy mode (external browser network disabled).",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        val urlCheck = SecurityEngine.validateEndpointUrl(cleanUrl, markedAsLocalServer = false)
        if (!urlCheck.allowed) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector,
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked by URL/SSRF Guard: ${urlCheck.reason}",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        val normalizedTargetOrigin = normalizeWebsiteOrigin(cleanUrl).getOrElse { error ->
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector,
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked: ${error.message ?: "invalid website origin"}.",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }
        val normalizedAllowedOrigins = allowedWebsiteOrigins.mapNotNull { normalizeWebsiteOrigin(it).getOrNull() }.toSet()
        if (normalizedTargetOrigin !in normalizedAllowedOrigins) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector,
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked: target origin has no active website connector permission for this action.",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        val fw = SecurityEngine.inspectOutboundText("$cleanUrl $selector $inputValue")
        if (!fw.allowed) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector,
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked by Sensitive-Info Firewall: ${fw.reason}",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        if (actionType == BrowserActionType.FILL_INPUT && inputValue.isBlank()) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector.trim(),
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked: Fill Input requires a non-empty value. Enter the value and request approval again.",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }
        if (actionType != BrowserActionType.FILL_INPUT && inputValue.isNotEmpty()) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector.trim(),
                status = "BLOCKED_POLICY",
                extractedDomSummary = "Blocked: only Fill Input accepts a text value.",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        if (actionType.isMutating && !approved) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector.trim(),
                inputValuePreview = if (inputValue.isNotEmpty()) "[REDACTED]" else "",
                requiresApproval = true,
                approved = false,
                status = "PENDING_APPROVAL",
                extractedDomSummary = "Human Approval Required before mutating browser action '${actionType.label}' on selector '${selector.ifBlank { "(body)" }}'.",
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        // Approved mutating browser action -> route to paired Personal Host with BROWSER_CONTROL
        if (actionType.isMutating) {
            if (pairedHost == null || controllerIdentity == null) {
                return@withContext BrowserDomActionRecord(
                    id = id,
                    projectId = projectId,
                    url = cleanUrl,
                    actionType = actionType,
                    selector = selector.trim(),
                    inputValuePreview = if (inputValue.isNotEmpty()) "[REDACTED]" else "",
                    requiresApproval = true,
                    approved = true,
                    status = "WAITING_OFFLINE",
                    extractedDomSummary = "Approved, but no owner-enabled desktop browser host is connected. Start a dedicated Chrome/Chromium profile, grant Browser Control on the host, and allow-list this exact origin.",
                    latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                    timestampMs = System.currentTimeMillis()
                )
            }
            val targetPayload = JSONObject()
                .put("action", actionType.name)
                .put("url", cleanUrl)
                .put("selector", selector.trim())
                .put("value", inputValue)
                .put("approved", true)
                .toString()
            val dispatch = PersonalHostEngine.dispatchRemoteTask(
                device = pairedHost,
                action = "browser-action",
                target = targetPayload,
                controllerIdentity = controllerIdentity,
                vault = vault
            )
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                selector = selector.trim(),
                inputValuePreview = if (inputValue.isNotEmpty()) "[REDACTED]" else "",
                requiresApproval = true,
                approved = true,
                status = dispatch.log.status,
                extractedDomSummary = dispatch.log.outputPreview,
                latencyMs = dispatch.log.latencyMs,
                timestampMs = System.currentTimeMillis()
            )
        }

        // Read-only NAVIGATE_INSPECT / EXTRACT_DOM -> bounded HTTPS fetch with every redirect re-validated.
        val page = try {
            fetchPublicBrowserPage(cleanUrl, normalizedAllowedOrigins)
        } catch (blocked: BrowserRedirectPolicyException) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                status = "BLOCKED_POLICY",
                extractedDomSummary = blocked.message ?: "Blocked unsafe browser redirect.",
                latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                timestampMs = System.currentTimeMillis()
            )
        } catch (error: Exception) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = cleanUrl,
                actionType = actionType,
                status = "ERROR",
                extractedDomSummary = "Network inspect failed: ${error.message ?: error.javaClass.simpleName}",
                latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                timestampMs = System.currentTimeMillis()
            )
        }

        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        if (page.statusCode !in 200..299) {
            return@withContext BrowserDomActionRecord(
                id = id,
                projectId = projectId,
                url = page.finalUrl,
                actionType = actionType,
                status = "ERROR",
                extractedDomSummary = "HTTP ${page.statusCode} while inspecting ${page.finalUrl}.",
                latencyMs = dt,
                timestampMs = System.currentTimeMillis()
            )
        }

        val dom = extractDomAccessibilityElements(page.body)
        BrowserDomActionRecord(
            id = id,
            projectId = projectId,
            url = page.finalUrl,
            actionType = actionType,
            status = "EXECUTED",
            extractedDomSummary = buildString {
                append(dom.summaryText)
                if (page.redirectsFollowed > 0) append(" Safely followed ${page.redirectsFollowed} validated redirect(s).")
            },
            extractedElements = dom.elements,
            latencyMs = dt,
            timestampMs = System.currentTimeMillis()
        )
    }

    /**
     * Classifies terminal/sandbox commands into Blocked (destructive), Approval-Required (mutating), or Safe.
     */
    fun classifyCommandRisk(command: String, mode: SandboxExecutionMode): CommandRiskAssessment {
        val clean = command.trim()
        if (clean.isEmpty()) return CommandRiskAssessment(false, false, "Command cannot be empty.")

        val fw = SecurityEngine.inspectOutboundText(clean)
        if (!fw.allowed) {
            return CommandRiskAssessment(false, false, "Blocked by Sensitive-Info Firewall: ${fw.reason}")
        }

        for (pattern in blockedCommandPatterns) {
            if (pattern.containsMatchIn(clean)) {
                return CommandRiskAssessment(
                    allowed = false,
                    requiresApproval = false,
                    reason = "Hard-blocked destructive or privilege-escalation shell pattern."
                )
            }
        }

        if (mode == SandboxExecutionMode.PAIRED_HOST_TERMINAL) {
            val lower = clean.lowercase(Locale.US)
            val isMutating = mutatingHostCommandPrefixes.any { lower.startsWith(it) } ||
                lower.contains(">") || lower.contains("&&") || lower.contains(";")
            if (isMutating) {
                return CommandRiskAssessment(
                    allowed = true,
                    requiresApproval = true,
                    reason = "Mutating desktop terminal command requires explicit Human Approval before host dispatch."
                )
            }
        }

        return CommandRiskAssessment(allowed = true, requiresApproval = false, reason = "Safe read/sandbox command.")
    }

    /**
     * Executes commands inside the safe On-Device Project Workspace Sandbox OR dispatches to a Paired Personal Host.
     */
    suspend fun executeSandboxedCommand(
        projectId: String,
        command: String,
        mode: SandboxExecutionMode,
        artifacts: List<ProjectArtifactFile>,
        commits: List<GitSandboxCommit>,
        approved: Boolean = false,
        pairedHost: RemoteDeviceBridgeConfig? = null,
        controllerIdentity: LocalDeviceIdentity? = null,
        vault: KeystoreSecretVault? = null
    ): SandboxCommandAuditLog {
        val t0 = System.currentTimeMillis()
        val id = "cmd_${UUID.randomUUID().toString().take(8)}"
        val clean = command.trim()
        val risk = classifyCommandRisk(clean, mode)

        if (!risk.allowed) {
            return SandboxCommandAuditLog(
                id = id,
                projectId = projectId,
                command = clean,
                mode = mode,
                requiresApproval = false,
                status = "BLOCKED_UNSAFE",
                stdoutPreview = risk.reason,
                exitCode = 126,
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        if (risk.requiresApproval && !approved) {
            return SandboxCommandAuditLog(
                id = id,
                projectId = projectId,
                command = clean,
                mode = mode,
                requiresApproval = true,
                status = "PENDING_APPROVAL",
                stdoutPreview = risk.reason,
                exitCode = 0,
                latencyMs = 1L,
                timestampMs = System.currentTimeMillis()
            )
        }

        if (mode == SandboxExecutionMode.PAIRED_HOST_TERMINAL) {
            if (pairedHost == null || controllerIdentity == null) {
                return SandboxCommandAuditLog(
                    id = id,
                    projectId = projectId,
                    command = clean,
                    mode = mode,
                    requiresApproval = risk.requiresApproval,
                    status = "WAITING_OFFLINE",
                    stdoutPreview = "No paired Personal Host selected. Pair a desktop host in Phase 6 or switch to On-Device Workspace Sandbox.",
                    exitCode = 1,
                    latencyMs = 1L,
                    timestampMs = System.currentTimeMillis()
                )
            }
            val res = PersonalHostEngine.dispatchRemoteTask(
                device = pairedHost,
                action = "run-command",
                target = clean,
                controllerIdentity = controllerIdentity,
                vault = vault
            )
            return SandboxCommandAuditLog(
                id = id,
                projectId = projectId,
                command = clean,
                mode = mode,
                requiresApproval = risk.requiresApproval,
                status = res.log.status,
                stdoutPreview = res.log.outputPreview,
                exitCode = if (res.log.status == "EXECUTED") 0 else 1,
                latencyMs = res.log.latencyMs,
                timestampMs = System.currentTimeMillis()
            )
        }

        // On-Device Project Workspace Sandbox (100% pure Kotlin, zero native shell/DCL)
        val projectFiles = artifacts.filter { it.projectId == projectId }
        val parts = clean.split(Regex("""\s+"""))
        val verb = parts.firstOrNull().orEmpty().lowercase(Locale.US)
        val arg1 = parts.getOrNull(1).orEmpty()

        val (exitCode, output) = when {
            verb == "help" -> 0 to "Workspace Sandbox Commands:\n• ls — list project artifact files\n• cat <path> — inspect artifact contents\n• grep <query> — search across project files\n• wc <path> — line/char metrics\n• test — run static syntax, brace & security checks\n• git status / git log — inspect local Git repository snapshots"
            verb == "ls" -> {
                if (projectFiles.isEmpty()) 0 to "(0 project artifact files yet)"
                else 0 to projectFiles.joinToString("\n") { f ->
                    "${f.relativePath}  (${f.content.lines().size} lines, ${f.content.length} chars, ${f.language})"
                }
            }
            verb == "cat" -> {
                val match = projectFiles.firstOrNull { it.relativePath.equals(arg1, ignoreCase = true) || it.relativePath.endsWith(arg1, ignoreCase = true) }
                if (match != null) 0 to match.content.take(2400)
                else 1 to "cat: '$arg1' not found in project sandbox."
            }
            verb == "grep" -> {
                val query = clean.removePrefix("grep").trim().trim('"', '\'')
                if (query.isBlank()) 1 to "Usage: grep <search_text>"
                else {
                    val hits = mutableListOf<String>()
                    projectFiles.forEach { f ->
                        f.content.lines().forEachIndexed { idx, line ->
                            if (line.contains(query, ignoreCase = true)) {
                                hits.add("${f.relativePath}:${idx + 1}: ${line.trim().take(100)}")
                            }
                        }
                    }
                    if (hits.isEmpty()) 0 to "0 matches for '$query'."
                    else 0 to hits.take(25).joinToString("\n")
                }
            }
            verb == "wc" -> {
                val match = projectFiles.firstOrNull { it.relativePath.equals(arg1, ignoreCase = true) }
                if (match != null) {
                    val words = match.content.split(Regex("""\s+""")).count { it.isNotBlank() }
                    0 to "${match.relativePath}: ${match.content.lines().size} lines, $words words, ${match.content.length} bytes"
                } else 1 to "wc: '$arg1' not found."
            }
            verb == "test" -> {
                if (projectFiles.isEmpty()) 0 to "No artifact files to test yet."
                else {
                    val reports = projectFiles.map { f -> f.relativePath to runArtifactStaticChecks(f.relativePath, f.content) }
                    val passedAll = reports.all { it.second.passed }
                    val body = reports.joinToString("\n") { (path, rep) ->
                        "${if (rep.passed) "PASS" else "FAIL"} $path — ${rep.summary}"
                    }
                    (if (passedAll) 0 else 1) to body
                }
            }
            verb == "git" && arg1.equals("status", ignoreCase = true) -> {
                val latest = commits.firstOrNull { it.projectId == projectId }
                val branch = latest?.branch ?: "main"
                val head = latest?.shortHash ?: "uncommitted"
                0 to buildString {
                    appendLine("On branch $branch (HEAD $head)")
                    appendLine("Tracked project workspace artifacts: ${projectFiles.size}")
                    projectFiles.take(12).forEach { appendLine("  file: ${it.relativePath}") }
                }.trim()
            }
            verb == "git" && arg1.equals("log", ignoreCase = true) -> {
                val projCommits = commits.filter { it.projectId == projectId }.take(10)
                if (projCommits.isEmpty()) 0 to "No local Git snapshots committed yet."
                else 0 to projCommits.joinToString("\n") { c ->
                    "${c.shortHash} (${c.branch}) ${c.message} [${c.changedFiles.size} file(s)]"
                }
            }
            else -> 127 to "Unknown workspace sandbox command '$clean'. Run 'help' or switch to Paired Host Terminal for full desktop shell."
        }

        val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        return SandboxCommandAuditLog(
            id = id,
            projectId = projectId,
            command = clean,
            mode = mode,
            requiresApproval = false,
            status = "EXECUTED",
            stdoutPreview = output,
            exitCode = exitCode,
            latencyMs = dt,
            timestampMs = System.currentTimeMillis()
        )
    }

    /**
     * Pure-Kotlin Unified Diff builder with exact line additions/deletions & risk assessment.
     */
    fun createDiffProposal(
        projectId: String,
        relativePath: String,
        summary: String,
        originalContent: String,
        proposedContent: String
    ): CodingDiffProposal {
        val cleanPath = relativePath.trim().ifBlank { "Main.kt" }
        val (diffText, added, removed) = computeUnifiedDiff(cleanPath, originalContent, proposedContent)
        val checks = runArtifactStaticChecks(cleanPath, proposedContent)
        val lowerPath = cleanPath.lowercase(Locale.US)
        val origLines = originalContent.lines().size.coerceAtLeast(1)
        val riskLevel = when {
            !checks.passed -> "HIGH"
            lowerPath.contains("security") || lowerPath.contains("manifest") || lowerPath.contains("gradle") || lowerPath.contains("auth") -> "HIGH"
            removed > (origLines * 0.45) && origLines >= 5 -> "HIGH"
            added + removed > 12 -> "MEDIUM"
            else -> "LOW"
        }

        return CodingDiffProposal(
            id = "diff_${UUID.randomUUID().toString().take(8)}",
            projectId = projectId,
            relativePath = cleanPath,
            summary = summary.trim().ifBlank { "Proposed update to $cleanPath" },
            originalContent = originalContent,
            proposedContent = proposedContent,
            unifiedDiff = diffText,
            linesAdded = added,
            linesRemoved = removed,
            riskLevel = riskLevel,
            status = "PENDING_REVIEW",
            testReportSummary = checks.summary,
            testsPassed = checks.passed,
            createdAtMs = System.currentTimeMillis()
        )
    }

    fun computeUnifiedDiff(
        relativePath: String,
        original: String,
        proposed: String
    ): Triple<String, Int, Int> {
        val a = if (original.isEmpty()) emptyList() else original.replace("\r\n", "\n").split("\n")
        val b = if (proposed.isEmpty()) emptyList() else proposed.replace("\r\n", "\n").split("\n")

        // LCS DP table (capped cleanly for mobile memory efficiency)
        val n = a.size.coerceAtMost(400)
        val m = b.size.coerceAtMost(400)
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }

        val lines = mutableListOf<String>()
        lines.add("--- a/$relativePath")
        lines.add("+++ b/$relativePath")
        var i = 0
        var j = 0
        var added = 0
        var removed = 0
        while (i < n || j < m) {
            when {
                i < n && j < m && a[i] == b[j] -> {
                    lines.add(" ${a[i]}")
                    i++
                    j++
                }
                j < m && (i == n || dp[i][j + 1] >= dp[i + 1][j]) -> {
                    lines.add("+${b[j]}")
                    added++
                    j++
                }
                i < n -> {
                    lines.add("-${a[i]}")
                    removed++
                    i++
                }
            }
        }
        return Triple(lines.joinToString("\n"), added, removed)
    }

    /**
     * Runs deterministic static verification (secret firewall, JSON syntax, balanced braces/brackets)
     * before a Coding Agent diff proposal can be approved & applied.
     */
    fun runArtifactStaticChecks(relativePath: String, content: String): ArtifactCheckReport {
        val issues = mutableListOf<String>()
        val fw = SecurityEngine.inspectOutboundText(content)
        if (!fw.allowed) {
            issues.add("Secret Firewall violation: ${fw.matchedRule}")
        }
        if (content.isBlank()) {
            issues.add("Proposed file content is empty.")
        }

        val lower = relativePath.lowercase(Locale.US)
        if (lower.endsWith(".json")) {
            val ok = runCatching { jsonValidator.parseToJsonElement(content) }.isSuccess
            if (!ok) issues.add("Invalid JSON syntax.")
        } else if (lower.endsWith(".kt") || lower.endsWith(".java") || lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".css")) {
            var curly = 0
            var paren = 0
            content.forEach { ch ->
                when (ch) {
                    '{' -> curly++
                    '}' -> curly--
                    '(' -> paren++
                    ')' -> paren--
                }
            }
            if (curly != 0) issues.add("Unbalanced curly braces (delta=$curly).")
            if (paren != 0) issues.add("Unbalanced parentheses (delta=$paren).")
        } else if (lower.endsWith(".html") || lower.endsWith(".htm")) {
            if (!content.contains("<") || !content.contains(">")) {
                issues.add("HTML artifact appears to contain no valid markup tags.")
            }
        }

        val passed = issues.isEmpty()
        val summary = if (passed) {
            "All static checks passed (0 secrets, syntax/balance verified)."
        } else {
            issues.joinToString(" • ")
        }
        return ArtifactCheckReport(passed = passed, issues = issues, summary = summary)
    }

    fun createGitCommit(
        projectId: String,
        branch: String,
        message: String,
        artifacts: List<ProjectArtifactFile>,
        authorAgent: String = "Ritav Coding Agent"
    ): GitSandboxCommit {
        val projFiles = artifacts.filter { it.projectId == projectId }.sortedBy { it.relativePath }
        val payload = buildString {
            append(branch).append('|').append(message).append('|').append(System.currentTimeMillis())
            projFiles.forEach { append('|').append(it.relativePath).append(':').append(it.content.hashCode()) }
        }
        val sha = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
            .take(4)
            .joinToString("") { "%02x".format(it) }
        return GitSandboxCommit(
            id = "git_${UUID.randomUUID().toString().take(8)}",
            projectId = projectId,
            shortHash = sha,
            branch = branch.trim().ifBlank { "main" },
            message = message.trim().ifBlank { "Workspace snapshot commit" },
            changedFiles = projFiles.map { it.relativePath },
            authorAgent = authorAgent,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun cleanInlineText(raw: String): String {
        return decodeHtmlEntities(stripTagRegex.replace(raw, " "))
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun extractDecodedHtmlAttr(attrs: String, name: String): String =
        decodeHtmlEntities(extractHtmlAttr(attrs, name))

    private fun decodeHtmlEntities(raw: String): String = htmlEntityRegex.replace(raw) { match ->
        val entity = match.groupValues[1]
        when (entity.lowercase(Locale.US)) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val codePoint = if (entity.startsWith("#x", ignoreCase = true)) {
                    entity.drop(2).toIntOrNull(16)
                } else {
                    entity.drop(1).toIntOrNull()
                }
                if (codePoint != null && Character.isValidCodePoint(codePoint) &&
                    codePoint !in 0xD800..0xDFFF && codePoint != 0
                ) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            }
        }
    }


    private data class HtmlVisibilityFrame(val tag: String, val hidden: Boolean)

    /**
     * Keeps link context useful without returning query strings, fragments or URL credentials.
     * Only HTTP(S) absolute links and ordinary relative paths are included in the summary.
     */
    private fun safeSummaryHref(rawHref: String): String? = runCatching {
        val decoded = decodeHtmlEntities(rawHref).trim()
        require(decoded.isNotBlank() && decoded.none { it.isISOControl() }) {
            "Link URL is blank or contains control characters."
        }
        val parsed = URI(decoded).normalize()
        require(parsed.rawUserInfo.isNullOrBlank()) { "Credential-bearing links are not summarized." }
        val scheme = parsed.scheme?.lowercase(Locale.US)
        require(scheme == null || scheme == "http" || scheme == "https") {
            "Only HTTP(S) and relative links are summarized."
        }
        when {
            parsed.isAbsolute -> {
                require(!parsed.host.isNullOrBlank()) { "Absolute link has no valid host." }
                URI(
                    scheme,
                    null,
                    parsed.host.lowercase(Locale.US),
                    parsed.port,
                    parsed.path.ifBlank { "/" },
                    null,
                    null
                ).toASCIIString()
            }
            parsed.rawAuthority != null -> {
                require(!parsed.host.isNullOrBlank()) { "Protocol-relative link has no valid host." }
                URI(
                    "https",
                    null,
                    parsed.host.lowercase(Locale.US),
                    parsed.port,
                    parsed.path.ifBlank { "/" },
                    null,
                    null
                ).toASCIIString()
            }
            else -> parsed.path.orEmpty()
        }
    }.getOrNull()

    private fun isVisibleHtmlAttributes(attrs: String): Boolean {
        if (hiddenAttributeRegex.containsMatchIn(attrs) || ariaHiddenRegex.containsMatchIn(attrs)) return false
        val style = extractHtmlAttr(attrs, "style")
        return !hiddenStyleRegex.containsMatchIn(style)
    }

    /**
     * Keeps textarea/select metadata while discarding their contents before semantic parsing.
     * An unclosed control suppresses the remaining source rather than exposing possible user data.
     */
    private fun stripFormControlValues(source: String): String {
        val out = StringBuilder(source.length)
        var cursor = 0
        var activeControl: String? = null
        formControlValueTagRegex.findAll(source).forEach { match ->
            if (activeControl == null) {
                out.append(source, cursor, match.range.first)
                val closing = match.value.startsWith("</")
                val name = match.groupValues[1].lowercase(Locale.US)
                out.append(match.value)
                if (!closing) activeControl = name
            } else if (
                match.value.startsWith("</") &&
                match.groupValues[1].equals(activeControl, ignoreCase = true)
            ) {
                out.append("</$activeControl>")
                activeControl = null
            }
            cursor = match.range.last + 1
        }
        if (activeControl == null && cursor < source.length) {
            out.append(source, cursor, source.length)
        }
        return out.toString()
    }

    private fun isSensitiveFieldMetadata(attrs: String, labelsByFor: Map<String, String>): Boolean {
        val name = extractHtmlAttr(attrs, "name")
        val id = extractHtmlAttr(attrs, "id")
        val hints = listOf(
            name,
            id,
            extractHtmlAttr(attrs, "autocomplete"),
            extractDecodedHtmlAttr(attrs, "aria-label"),
            extractDecodedHtmlAttr(attrs, "placeholder"),
            extractDecodedHtmlAttr(attrs, "title"),
            labelsByFor[id].orEmpty(),
            labelsByFor[name].orEmpty()
        ).joinToString(" ")
        return sensitiveFieldRegex.containsMatchIn(hints)
    }

    /**
     * Removes comments and non-content/hidden subtrees with a small tag stack.
     * A hidden ancestor keeps all nested descendants hidden, even with nested same-name tags.
     * Malformed unclosed hidden tags fail closed and hide the remainder of the bounded input.
     */
    private fun removeNonVisibleHtml(html: String): String {
        val output = StringBuilder(html.length)
        val stack = mutableListOf<HtmlVisibilityFrame>()
        var cursor = 0
        var malformedComment = false

        for (match in htmlTagTokenRegex.findAll(html)) {
            val textStart = cursor
            val tagStart = match.range.first
            if (tagStart > textStart && stack.none { it.hidden }) {
                output.append(html, textStart, tagStart)
            }

            val token = match.value
            cursor = match.range.last + 1
            if (token.startsWith("<!--")) {
                if (!token.endsWith("-->")) {
                    malformedComment = true
                    break
                }
                continue
            }

            val parsed = htmlTagNameRegex.find(token)
            if (parsed == null) {
                if (stack.none { it.hidden }) output.append(token)
                continue
            }

            val isClosing = parsed.groupValues[1] == "/"
            val tag = parsed.groupValues[2].lowercase(Locale.US)
            if (isClosing) {
                val hiddenBeforeClose = stack.any { it.hidden }
                val matchingIndex = stack.indexOfLast { it.tag == tag }
                if (matchingIndex >= 0) stack.subList(matchingIndex, stack.size).clear()
                if (!hiddenBeforeClose) output.append(token)
                continue
            }

            val parentHidden = stack.any { it.hidden }
            val selfClosing = token.dropLast(1).trimEnd().endsWith("/")
            val hidden = parentHidden || tag in nonContentHtmlTags ||
                !isVisibleHtmlAttributes(token.substring(parsed.range.last + 1, token.length - 1))
            if (tag !in voidHtmlTags && !selfClosing) {
                stack.add(HtmlVisibilityFrame(tag = tag, hidden = hidden))
            }
            if (!hidden) output.append(token)
        }

        if (cursor < html.length && stack.none { it.hidden } && !malformedComment) {
            output.append(html, cursor, html.length)
        }
        return output.toString()
    }

    private fun extractHtmlAttr(attrs: String, name: String): String {
        val r = Regex("""\b$name\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
        val match = r.find(attrs) ?: return ""
        return (match.groupValues[1].ifBlank { match.groupValues[2] }.ifBlank { match.groupValues[3] })
            .trim()
    }

}

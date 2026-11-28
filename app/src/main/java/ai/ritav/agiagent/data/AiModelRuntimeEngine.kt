package ai.ritav.agiagent.data

import ai.ritav.agiagent.data.vector.LocalVectorMemoryRepository
import ai.ritav.agiagent.domain.AiBudgetAndPrivacyPolicy
import ai.ritav.agiagent.domain.LocalLlmBackend
import ai.ritav.agiagent.domain.ModelRegistryEntry
import ai.ritav.agiagent.domain.ProviderType
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class DataMinimizationResult(
    val sanitizedText: String,
    val redactionCount: Int,
    val redactedCategories: List<String>
)

data class BudgetCheckVerdict(
    val allowed: Boolean,
    val reason: String,
    val remainingTokens: Int,
    val remainingUsd: Double
)

data class ParsedToolInvocation(
    val toolName: String,
    val arguments: Map<String, String>
)

data class ToolCallTraceEntry(
    val stepIndex: Int,
    val toolName: String,
    val argumentsSummary: String,
    val output: String,
    val durationMs: Long,
    val success: Boolean
)

/**
 * Phase 4 AI Model Registry, Local Ollama / LM Studio / llama.cpp Discovery Adapter,
 * Outbound Data Minimization (PII Redaction), Token/Cost Budget Enforcer, and
 * Safe Structured Agent Tool-Calling Runtime.
 */
object AiModelRuntimeEngine {

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private val discoveryClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    // Deterministic Data Minimization Regexes (executed strictly on-device before cloud egress)
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
    private val phoneCandidateRegex = Regex("""(?<!\d)(?:\+\d{1,3}[\s\-]?)?(?:\(\d{2,4}\)[\s\-]?)?\d{2,5}(?:[\s\-]\d{2,5}){1,3}(?!\d)|(?<!\d)\+\d{1,3}[\s\-]?\d{8,12}(?!\d)""")
    private val govId12Regex = Regex("""\b\d{4}[\s\-]?\d{4}[\s\-]?\d{4}\b""")
    private val ssnRegex = Regex("""\b\d{3}-\d{2}-\d{4}\b""")
    private val ipv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(?:25[0-5]|2[0-4]\d|1?\d?\d)\b""")

    private val toolCallMarkerRegex = Regex("""\[\[TOOL_CALL:\s*""")

    /**
     * Built-in curated catalog of compatible cloud + local models (merged with live-discovered Ollama/LM Studio models).
     */
    fun defaultRegistryCatalog(): List<ModelRegistryEntry> = listOf(
        ModelRegistryEntry(
            id = "reg_on_device_core",
            modelId = "local-gguf-import-required",
            displayName = "On-Device GGUF (import required)",
            providerType = ProviderType.ON_DEVICE_LOCAL,
            isLocal = true,
            endpointUrl = "local://gguf-runtime",
            contextWindowTokens = 2_048,
            supportsToolCalling = false,
            supportsStructuredJson = false,
            inputCostPer1MTokensUsd = 0.0,
            outputCostPer1MTokensUsd = 0.0,
            familyLabel = "on-device"
        ),
        ModelRegistryEntry(
            id = "reg_gemini_3_flash",
            modelId = "gemini-3-flash-preview",
            displayName = "Gemini 3 Flash Preview",
            providerType = ProviderType.GEMINI,
            isLocal = false,
            contextWindowTokens = 1_048_576,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.15,
            outputCostPer1MTokensUsd = 0.60,
            familyLabel = "gemini"
        ),
        ModelRegistryEntry(
            id = "reg_gemini_31_pro",
            modelId = "gemini-3.1-pro-preview",
            displayName = "Gemini 3.1 Pro Preview",
            providerType = ProviderType.GEMINI,
            isLocal = false,
            contextWindowTokens = 1_048_576,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 1.25,
            outputCostPer1MTokensUsd = 5.00,
            familyLabel = "gemini"
        ),
        ModelRegistryEntry(
            id = "reg_claude_sonnet_4",
            modelId = "claude-sonnet-4-20250514",
            displayName = "Claude Sonnet 4",
            providerType = ProviderType.ANTHROPIC,
            isLocal = false,
            contextWindowTokens = 200_000,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 3.00,
            outputCostPer1MTokensUsd = 15.00,
            familyLabel = "claude"
        ),
        ModelRegistryEntry(
            id = "reg_openai_4o_mini",
            modelId = "gpt-4o-mini",
            displayName = "GPT-4o Mini",
            providerType = ProviderType.OPENAI_COMPAT,
            isLocal = false,
            contextWindowTokens = 128_000,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.15,
            outputCostPer1MTokensUsd = 0.60,
            familyLabel = "openai"
        ),
        ModelRegistryEntry(
            id = "reg_groq_llama33",
            modelId = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B (Groq)",
            providerType = ProviderType.GROQ,
            isLocal = false,
            contextWindowTokens = 131_072,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.59,
            outputCostPer1MTokensUsd = 0.79,
            familyLabel = "llama"
        ),
        ModelRegistryEntry(
            id = "reg_mistral_codestral",
            modelId = "codestral-latest",
            displayName = "Mistral Codestral",
            providerType = ProviderType.MISTRAL,
            isLocal = false,
            contextWindowTokens = 256_000,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.30,
            outputCostPer1MTokensUsd = 0.90,
            familyLabel = "mistral"
        ),
        ModelRegistryEntry(
            id = "reg_ollama_llama32",
            modelId = "llama3.2",
            displayName = "Llama 3.2 (Ollama Local)",
            providerType = ProviderType.LOCAL_SERVER,
            isLocal = true,
            localBackend = LocalLlmBackend.OLLAMA,
            endpointUrl = LocalLlmBackend.OLLAMA.defaultBaseUrl,
            contextWindowTokens = 131_072,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.0,
            outputCostPer1MTokensUsd = 0.0,
            familyLabel = "llama"
        ),
        ModelRegistryEntry(
            id = "reg_ollama_qwen25_coder",
            modelId = "qwen2.5-coder",
            displayName = "Qwen 2.5 Coder (Ollama Local)",
            providerType = ProviderType.LOCAL_SERVER,
            isLocal = true,
            localBackend = LocalLlmBackend.OLLAMA,
            endpointUrl = LocalLlmBackend.OLLAMA.defaultBaseUrl,
            contextWindowTokens = 32_768,
            supportsToolCalling = true,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.0,
            outputCostPer1MTokensUsd = 0.0,
            familyLabel = "qwen2"
        ),
        ModelRegistryEntry(
            id = "reg_ollama_deepseek_r1",
            modelId = "deepseek-r1:8b",
            displayName = "DeepSeek R1 8B (Ollama Local)",
            providerType = ProviderType.LOCAL_SERVER,
            isLocal = true,
            localBackend = LocalLlmBackend.OLLAMA,
            endpointUrl = LocalLlmBackend.OLLAMA.defaultBaseUrl,
            contextWindowTokens = 65_536,
            supportsToolCalling = false,
            supportsStructuredJson = true,
            inputCostPer1MTokensUsd = 0.0,
            outputCostPer1MTokensUsd = 0.0,
            familyLabel = "deepseek"
        )
    )

    fun mergedCatalog(userRegistry: List<ModelRegistryEntry>): List<ModelRegistryEntry> {
        val byKey = linkedMapOf<String, ModelRegistryEntry>()
        userRegistry.forEach { byKey["${it.providerType.name}:${it.modelId.lowercase()}"] = it }
        defaultRegistryCatalog().forEach { entry ->
            byKey.putIfAbsent("${entry.providerType.name}:${entry.modelId.lowercase()}", entry)
        }
        return byKey.values.toList()
    }

    /**
     * Outbound Data Minimization (Blueprint §4 & §10 Phase 4):
     * Scrubs personal identifiers (emails, phone numbers, 12-digit IDs, SSNs, IPv4 addresses)
     * strictly on-device before prompts cross to external cloud AI providers.
     */
    fun minimizeOutboundPrompt(text: String): DataMinimizationResult {
        if (text.isBlank()) return DataMinimizationResult(text, 0, emptyList())
        var out = text
        var count = 0
        val categories = linkedSetOf<String>()

        fun applyRule(regex: Regex, placeholder: String, category: String) {
            val matches = regex.findAll(out).count()
            if (matches > 0) {
                out = regex.replace(out, placeholder)
                count += matches
                categories.add(category)
            }
        }

        applyRule(emailRegex, "[REDACTED_EMAIL]", "Email")
        applyRule(ssnRegex, "[REDACTED_GOV_ID]", "Gov ID")
        applyRule(govId12Regex, "[REDACTED_ID]", "12-Digit ID")
        applyRule(ipv4Regex, "[REDACTED_IP]", "IP Address")
        var phoneMatches = 0
        out = phoneCandidateRegex.replace(out) { match ->
            val digitCount = match.value.count { it.isDigit() }
            if (digitCount in 10..15) {
                phoneMatches++
                "[REDACTED_PHONE]"
            } else {
                match.value
            }
        }
        if (phoneMatches > 0) {
            count += phoneMatches
            categories.add("Phone")
        }

        return DataMinimizationResult(
            sanitizedText = out,
            redactionCount = count,
            redactedCategories = categories.toList()
        )
    }

    fun currentDayKey(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun normalizedPolicyForToday(policy: AiBudgetAndPrivacyPolicy): AiBudgetAndPrivacyPolicy {
        val today = currentDayKey()
        return if (policy.lastResetDayKey == today) {
            policy
        } else {
            policy.copy(
                tokensUsedToday = 0,
                estimatedCostUsdToday = 0.0,
                requestsCountToday = 0,
                lastResetDayKey = today
            )
        }
    }

    fun estimateTokens(text: String): Int = ((text.length + 3) / 4).coerceAtLeast(1)

    fun estimateCostUsd(
        inputTokens: Int,
        outputTokens: Int,
        entry: ModelRegistryEntry?,
        isLocal: Boolean
    ): Double {
        if (isLocal || entry == null || entry.isLocal) return 0.0
        val inCost = (inputTokens.toDouble() / 1_000_000.0) * entry.inputCostPer1MTokensUsd
        val outCost = (outputTokens.toDouble() / 1_000_000.0) * entry.outputCostPer1MTokensUsd
        return (inCost + outCost).coerceAtLeast(0.0)
    }

    fun evaluateBudget(
        policy: AiBudgetAndPrivacyPolicy,
        estimatedInputTokens: Int,
        isLocalExecution: Boolean
    ): BudgetCheckVerdict {
        val norm = normalizedPolicyForToday(policy)
        val remTokens = (norm.dailyTokenLimit - norm.tokensUsedToday).coerceAtLeast(0)
        val remUsd = (norm.dailyCostLimitUsd - norm.estimatedCostUsdToday).coerceAtLeast(0.0)
        if (isLocalExecution) {
            return BudgetCheckVerdict(
                allowed = true,
                reason = "Local execution ($0.00 cloud spend)",
                remainingTokens = remTokens,
                remainingUsd = remUsd
            )
        }
        if (norm.dailyTokenLimit > 0 && norm.tokensUsedToday + estimatedInputTokens > norm.dailyTokenLimit) {
            return BudgetCheckVerdict(
                allowed = false,
                reason = "Daily token budget exceeded (${norm.tokensUsedToday}/${norm.dailyTokenLimit} tokens used today).",
                remainingTokens = 0,
                remainingUsd = remUsd
            )
        }
        if (norm.dailyCostLimitUsd > 0.0 && norm.estimatedCostUsdToday >= norm.dailyCostLimitUsd) {
            return BudgetCheckVerdict(
                allowed = false,
                reason = "Daily USD cost budget reached ($${String.format(Locale.US, "%.2f", norm.estimatedCostUsdToday)}/$${String.format(Locale.US, "%.2f", norm.dailyCostLimitUsd)}).",
                remainingTokens = remTokens,
                remainingUsd = 0.0
            )
        }
        return BudgetCheckVerdict(
            allowed = true,
            reason = "Within daily budget",
            remainingTokens = remTokens,
            remainingUsd = remUsd
        )
    }

    /**
     * Live model discovery against a local/LAN Ollama (`/api/tags`) or LM Studio / llama.cpp (`/v1/models`) server.
     */
    suspend fun discoverLocalServerModels(
        backend: LocalLlmBackend,
        rawBaseUrl: String
    ): Result<List<ModelRegistryEntry>> = withContext(Dispatchers.IO) {
        val cleanBase = rawBaseUrl.trim().trimEnd('/').ifBlank { backend.defaultBaseUrl.trimEnd('/') }
        val urlCheck = SecurityEngine.validateEndpointUrl(cleanBase, markedAsLocalServer = true)
        if (!urlCheck.allowed) {
            return@withContext Result.failure(IllegalArgumentException(urlCheck.reason))
        }
        val discoveryUrl = when (backend) {
            LocalLlmBackend.OLLAMA -> {
                val root = cleanBase.removeSuffix("/v1")
                "$root/api/tags"
            }
            else -> {
                if (cleanBase.endsWith("/models")) cleanBase else "$cleanBase/models"
            }
        }
        runCatching {
            val req = Request.Builder()
                .url(discoveryUrl)
                .get()
                .header("Accept", "application/json")
                .header("User-Agent", "Ritav-AgiAgent-Android/4.0")
                .build()
            discoveryClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code} from $discoveryUrl: ${body.take(140)}")
                }
                val models = if (backend == LocalLlmBackend.OLLAMA) {
                    parseOllamaTagsJson(body, cleanBase.removeSuffix("/v1"))
                } else {
                    parseOpenAiModelsJson(body, backend, cleanBase)
                }
                require(models.isNotEmpty()) {
                    "Server responded at $discoveryUrl, but zero models are loaded. Pull or load a model in ${backend.displayName}."
                }
                models
            }
        }
    }

    fun parseOllamaTagsJson(rawJson: String, endpointUrl: String): List<ModelRegistryEntry> {
        val root = runCatching { jsonParser.parseToJsonElement(rawJson.trim()).jsonObject }.getOrNull() ?: return emptyList()
        val arr = root["models"] as? JsonArray ?: return emptyList()
        val now = System.currentTimeMillis()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val sizeBytes = (obj["size"] as? JsonPrimitive)?.longOrNull ?: 0L
            val details = obj["details"] as? JsonObject
            val family = (details?.get("family") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val paramSize = (details?.get("parameter_size") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val sizeStr = if (sizeBytes > 0L) {
                val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb)
                else "${(sizeBytes / (1024L * 1024L)).coerceAtLeast(1L)} MB"
            } else {
                paramSize
            }
            ModelRegistryEntry(
                id = "ollama_${name.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                modelId = name,
                displayName = if (paramSize.isNotBlank()) "$name ($paramSize • Ollama)" else "$name (Ollama)",
                providerType = ProviderType.LOCAL_SERVER,
                isLocal = true,
                localBackend = LocalLlmBackend.OLLAMA,
                endpointUrl = endpointUrl.trimEnd('/'),
                contextWindowTokens = 32_768,
                supportsToolCalling = !name.contains("embed", ignoreCase = true),
                supportsStructuredJson = true,
                inputCostPer1MTokensUsd = 0.0,
                outputCostPer1MTokensUsd = 0.0,
                sizeLabel = sizeStr,
                familyLabel = family.ifBlank { "ollama" },
                discoveredAtMs = now
            )
        }
    }

    fun parseOpenAiModelsJson(
        rawJson: String,
        backend: LocalLlmBackend,
        endpointUrl: String
    ): List<ModelRegistryEntry> {
        val root = runCatching { jsonParser.parseToJsonElement(rawJson.trim()).jsonObject }.getOrNull() ?: return emptyList()
        val arr = (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray) ?: return emptyList()
        val now = System.currentTimeMillis()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = ((obj["id"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["name"] as? JsonPrimitive)?.contentOrNull)?.trim().orEmpty()
            if (id.isBlank()) return@mapNotNull null
            ModelRegistryEntry(
                id = "${backend.name.lowercase()}_${id.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                modelId = id,
                displayName = "$id (${backend.displayName})",
                providerType = ProviderType.LOCAL_SERVER,
                isLocal = true,
                localBackend = backend,
                endpointUrl = endpointUrl.trimEnd('/'),
                contextWindowTokens = 32_768,
                supportsToolCalling = true,
                supportsStructuredJson = true,
                inputCostPer1MTokensUsd = 0.0,
                outputCostPer1MTokensUsd = 0.0,
                familyLabel = backend.name.lowercase(),
                discoveredAtMs = now
            )
        }
    }

    // --- Safe Structured Agent Tool Calling Runtime ---

    fun availableBuiltInToolsDescription(): String = """
        Built-in local tools (invoke via [[TOOL_CALL: {"name":"<tool>","arguments":{...}}]]):
        - calculator: {"expression": "12 * (4 + 5)"} -> Safe arithmetic evaluation
        - json_extract: {"json": "{...}", "path": "data.items.0.title"} -> Extract nested JSON field
        - search_local_memory: {"query": "architecture rules"} -> Search Room local vector DB
        - get_device_clock: {} -> Returns current UTC timestamp
    """.trimIndent()

    fun parseStructuredToolCalls(text: String, maxCalls: Int = 4): List<ParsedToolInvocation> {
        if (text.isBlank() || maxCalls <= 0) return emptyList()
        val limit = maxCalls.coerceAtMost(6)
        val fence = String(charArrayOf(96, 96, 96))
        val executableText = text.replace(Regex("(?s)" + Regex.escape(fence) + ".*?" + Regex.escape(fence)), "")
        val calls = mutableListOf<ParsedToolInvocation>()

        for (marker in toolCallMarkerRegex.findAll(executableText)) {
            if (calls.size >= limit) break
            val lineStart = executableText.lastIndexOf('\n', marker.range.first - 1) + 1
            if (executableText.substring(lineStart, marker.range.first).isNotBlank()) continue
            var cursor = marker.range.last + 1
            while (cursor < executableText.length && executableText[cursor].isWhitespace()) cursor++
            if (cursor >= executableText.length || executableText[cursor] != '{') continue

            val jsonStart = cursor
            var depth = 0
            var inString = false
            var escaped = false
            var jsonEnd = -1
            while (cursor < executableText.length) {
                val ch = executableText[cursor]
                if (inString) {
                    if (escaped) escaped = false
                    else if (ch == '\\') escaped = true
                    else if (ch == '"') inString = false
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                jsonEnd = cursor
                                break
                            }
                        }
                    }
                }
                cursor++
            }
            if (jsonEnd < jsonStart) continue
            val suffixStart = jsonEnd + 1
            val closingMarker = executableText.indexOf("]]", suffixStart)
            if (closingMarker < 0 || executableText.substring(suffixStart, closingMarker).isNotBlank()) continue
            val lineEnd = executableText.indexOf('\n', closingMarker + 2).let { if (it < 0) executableText.length else it }
            if (executableText.substring(closingMarker + 2, lineEnd).isNotBlank()) continue

            val obj = runCatching {
                jsonParser.parseToJsonElement(executableText.substring(jsonStart, jsonEnd + 1)).jsonObject
            }.getOrNull() ?: continue
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (name.isBlank() || name.length > 128) continue
            val argsObj = obj["arguments"] as? JsonObject
            val argsMap = buildMap {
                argsObj?.forEach { (key, value) ->
                    if (key.length <= 128) {
                        put(key, (value as? JsonPrimitive)?.contentOrNull ?: value.toString().take(8_000))
                    }
                }
            }
            calls.add(ParsedToolInvocation(toolName = name, arguments = argsMap))
        }
        return calls
    }

    suspend fun executeBuiltInTool(
        invocation: ParsedToolInvocation,
        stepIndex: Int,
        projectId: String,
        vectorRepo: LocalVectorMemoryRepository? = null,
        agentId: String? = null
    ): ToolCallTraceEntry {
        val t0 = System.currentTimeMillis()
        val argsSummary = invocation.arguments.entries.joinToString(", ") { "${it.key}=${it.value.take(40)}" }
        return when (invocation.toolName.lowercase()) {
            "calculator" -> {
                val expr = invocation.arguments["expression"].orEmpty()
                val eval = if (expr.length > 120) Result.failure(IllegalArgumentException("Expression exceeds 120 characters.")) else evaluateSafeArithmetic(expr)
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                eval.fold(
                    onSuccess = { v ->
                        val formatted = if (abs(v - v.toLong().toDouble()) < 1e-9) v.toLong().toString()
                        else String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
                        ToolCallTraceEntry(stepIndex, "calculator", argsSummary, formatted, dt, true)
                    },
                    onFailure = { err ->
                        ToolCallTraceEntry(stepIndex, "calculator", argsSummary, "Error: ${err.message}", dt, false)
                    }
                )
            }
            "json_extract" -> {
                val rawJson = invocation.arguments["json"].orEmpty()
                val path = invocation.arguments["path"].orEmpty()
                val extracted = if (rawJson.length > 64_000 || path.length > 256) null
                    else IntegrationConnectorEngine.extractJsonDotPath(rawJson, path)
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                if (extracted != null) {
                    ToolCallTraceEntry(stepIndex, "json_extract", argsSummary, extracted, dt, true)
                } else {
                    ToolCallTraceEntry(stepIndex, "json_extract", argsSummary, "Path '$path' not found in JSON.", dt, false)
                }
            }
            "search_local_memory" -> {
                val query = invocation.arguments["query"].orEmpty().take(512)
                val dt0 = System.currentTimeMillis()
                if (vectorRepo == null) {
                    ToolCallTraceEntry(stepIndex, "search_local_memory", argsSummary, "Vector repository unavailable in headless mode.", 1L, false)
                } else {
                    val res = vectorRepo.semanticSearch(query, projectId, agentId, includeQuarantined = false, topK = 3, minScore = 0.12f)
                    val dt = (System.currentTimeMillis() - dt0).coerceAtLeast(1L)
                    val out = if (res.hits.isEmpty()) {
                        "0 local memories matched '$query'."
                    } else {
                        res.hits.joinToString("\n") { h ->
                            "- [${(h.hybridScore * 100).toInt()}%] ${h.entity.title}: ${h.entity.content.take(140)}"
                        }
                    }
                    ToolCallTraceEntry(stepIndex, "search_local_memory", argsSummary, out, dt, true)
                }
            }
            "get_device_clock" -> {
                val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                ToolCallTraceEntry(stepIndex, "get_device_clock", argsSummary, fmt.format(Date()), dt, true)
            }
            else -> {
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                ToolCallTraceEntry(stepIndex, invocation.toolName, argsSummary, "Blocked: Unknown tool '${invocation.toolName}'.", dt, false)
            }
        }
    }

    /**
     * Pure Kotlin recursive-descent arithmetic evaluator (zero script/eval injection surface).
     * Supports +, -, *, /, parentheses, unary minus, and decimals.
     */
    fun evaluateSafeArithmetic(expression: String): Result<Double> = runCatching {
        val clean = expression.replace(" ", "")
        require(clean.isNotEmpty() && clean.length <= 120) { "Expression must be 1..120 characters." }
        require(clean.all { it.isDigit() || it in "+-*/()." }) { "Only numbers and + - * / ( ) are allowed." }

        var pos = 0
        fun peek(): Char? = if (pos < clean.length) clean[pos] else null

        lateinit var parseExpr: () -> Double
        lateinit var parseFactor: () -> Double

        fun parseTerm(): Double {
            var left = parseFactor()
            while (peek() == '*' || peek() == '/') {
                val op = clean[pos++]
                val right = parseFactor()
                if (op == '*') left *= right
                else {
                    require(abs(right) > 1e-12) { "Division by zero." }
                    left /= right
                }
            }
            return left
        }

        parseFactor = {
            when (peek()) {
                '+' -> {
                    pos++
                    parseFactor()
                }
                '-' -> {
                    pos++
                    -parseFactor()
                }
                '(' -> {
                    pos++
                    val v = parseExpr()
                    require(peek() == ')') { "Missing closing parenthesis." }
                    pos++
                    v
                }
                else -> {
                    val start = pos
                    var dots = 0
                    while (peek()?.let { it.isDigit() || it == '.' } == true) {
                        if (clean[pos] == '.') dots++
                        require(dots <= 1) { "Invalid decimal number." }
                        pos++
                    }
                    require(pos > start) { "Unexpected token at index $pos." }
                    clean.substring(start, pos).toDouble()
                }
            }
        }

        parseExpr = {
            var left = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = clean[pos++]
                val right = parseTerm()
                left = if (op == '+') left + right else left - right
            }
            left
        }

        val value = parseExpr()
        require(pos == clean.length) { "Trailing unexpected characters at index $pos." }
        value
    }
}

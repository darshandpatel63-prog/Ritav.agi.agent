package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.ProtocolInteropEndpoint
import ai.ritav.agiagent.security.BoundedHttpResponseReader
import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class McpToolDefinition(
    val name: String,
    val description: String,
    val inputSchemaJson: String
)

data class ProtocolTaskResult(
    val success: Boolean,
    val status: String,
    val output: String,
    val taskId: String = ""
)

/**
 * Bounded, user-approved MCP and A2A invocation.
 *
 * Discovery is read-only. Every remote tool call and A2A task submission requires
 * an explicit approval flag from the caller. No remote code is downloaded or executed.
 */
object AgentProtocolRuntime {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private const val MAX_PROTOCOL_RESPONSE_BYTES = 256 * 1024
    private val ids = AtomicLong(1L)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun probeMcpEndpoint(url: String): ProtocolProbeOutcome = withContext(Dispatchers.IO) {
        // Classify endpoint policy before protocol work. Never infer policy from exception text:
        // unrelated errors can contain words such as HTTPS in documentation URLs.
        val verdict = SecurityEngine.validateEndpointUrl(
            url,
            markedAsLocalServer = SecurityEngine.isExplicitLocalEndpoint(url)
        )
        if (!verdict.allowed) {
            return@withContext ProtocolProbeOutcome(
                status = "BLOCKED_POLICY",
                detail = "Blocked by Endpoint Guard: ${verdict.reason}"
            )
        }

        runProtocol {
            val session = initializeMcp(url)
            val response = postRpc(
                url,
                JSONObject().put("jsonrpc", "2.0").put("id", ids.getAndIncrement())
                    .put("method", "tools/list").put("params", JSONObject()),
                session
            )
            val tools = response.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            tools.length()
        }.fold(
            onSuccess = { toolCount ->
                ProtocolProbeOutcome(
                    status = "VERIFIED",
                    detail = "MCP Streamable HTTP verified. Discovered $toolCount tool(s).",
                    discoveredCapabilities = listOf("mcp-tools", "tools/list", "tools/call")
                )
            },
            onFailure = { error ->
                ProtocolProbeOutcome(
                    status = "OFFLINE",
                    detail = "MCP probe failed: ${error.message ?: error.javaClass.simpleName}"
                )
            }
        )
    }

    suspend fun discoverMcpTools(endpoint: ProtocolInteropEndpoint): Result<List<McpToolDefinition>> =
        withContext(Dispatchers.IO) {
            runProtocol {
                requireVerified(endpoint, "MCP_SERVER")
                val session = initializeMcp(endpoint.endpointUrl)
                val result = postRpc(
                    endpoint.endpointUrl,
                    JSONObject().put("jsonrpc", "2.0").put("id", ids.getAndIncrement())
                        .put("method", "tools/list").put("params", JSONObject()),
                    session
                ).getJSONObject("result")
                val tools = result.optJSONArray("tools") ?: JSONArray()
                buildList {
                    for (i in 0 until tools.length()) {
                        val item = tools.optJSONObject(i) ?: continue
                        val name = item.optString("name").trim()
                        if (name.isBlank() || name.length > 128) continue
                        val schema = item.optJSONObject("inputSchema") ?: JSONObject()
                        add(McpToolDefinition(name, item.optString("description").take(1200), schema.toString()))
                    }
                }.take(100)
            }
        }

    suspend fun callMcpTool(
        endpoint: ProtocolInteropEndpoint,
        toolName: String,
        argumentsJson: String,
        approved: Boolean
    ): Result<ProtocolTaskResult> = withContext(Dispatchers.IO) {
        runProtocol {
            require(approved) { "APPROVAL_REQUIRED: Review the server, tool name and arguments before running it." }
            requireVerified(endpoint, "MCP_SERVER")
            require(toolName.matches(Regex("[A-Za-z0-9_.:-]{1,128}"))) { "Invalid MCP tool name." }
            require(argumentsJson.length <= 32_000) { "Tool arguments exceed the 32 KB limit." }
            val arguments = JSONObject(argumentsJson)
            val session = initializeMcp(endpoint.endpointUrl)
            val available = postRpc(
                endpoint.endpointUrl,
                JSONObject().put("jsonrpc", "2.0").put("id", ids.getAndIncrement())
                    .put("method", "tools/list").put("params", JSONObject()),
                session
            ).optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val advertisedTool = (0 until available.length())
                .mapNotNull { available.optJSONObject(it) }
                .firstOrNull { it.optString("name") == toolName }
            require(advertisedTool != null) { "Tool '$toolName' is not advertised by this verified MCP server." }
            validateMcpArguments(advertisedTool.optJSONObject("inputSchema") ?: JSONObject(), arguments)

            val response = postRpc(
                endpoint.endpointUrl,
                JSONObject().put("jsonrpc", "2.0").put("id", ids.getAndIncrement())
                    .put("method", "tools/call")
                    .put("params", JSONObject().put("name", toolName).put("arguments", arguments)),
                session
            ).getJSONObject("result")
            require(!response.optBoolean("isError", false)) {
                extractMcpText(response).ifBlank { "MCP server reported tool execution failure." }
            }
            ProtocolTaskResult(
                success = true,
                status = "COMPLETED",
                output = extractMcpText(response).take(12_000).ifBlank { "Tool completed; server returned no text content." }
            )
        }
    }

    suspend fun sendA2aTask(
        endpoint: ProtocolInteropEndpoint,
        taskText: String,
        approved: Boolean
    ): Result<ProtocolTaskResult> = withContext(Dispatchers.IO) {
        runProtocol {
            require(approved) { "APPROVAL_REQUIRED: Review the peer and task before sending." }
            requireVerified(endpoint, "A2A_CARD")
            require(taskText.isNotBlank() && taskText.length <= 16_000) { "Task must be 1..16000 characters." }
            val payload = JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", ids.getAndIncrement())
                .put("method", "tasks/send")
                .put("params", JSONObject()
                    .put("id", "ritav-${System.currentTimeMillis()}-${ids.get()}")
                    .put("message", JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("type", "text").put("text", taskText)))))
            val taskEndpoint = endpoint.rpcEndpointUrl.ifBlank { endpoint.endpointUrl }
            val response = postRpc(taskEndpoint, payload, null).getJSONObject("result")
            val status = response.optJSONObject("status")?.optString("state").orEmpty().ifBlank { "ACCEPTED" }
            val normalizedStatus = status.lowercase()
            ProtocolTaskResult(
                success = normalizedStatus !in setOf("failed", "rejected", "canceled", "cancelled"),
                status = status,
                taskId = response.optString("id"),
                output = extractA2aText(response).take(12_000).ifBlank { response.toString().take(12_000) }
            )
        }
    }

    private inline fun <T> runProtocol(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }

    private fun requireVerified(endpoint: ProtocolInteropEndpoint, expectedType: String) {
        require(endpoint.verifiedStatus == "VERIFIED") { "Endpoint must be probed and VERIFIED before invocation." }
        require(endpoint.protocolType == expectedType) { "Endpoint protocol mismatch: expected $expectedType." }
        val targetUrl = if (expectedType == "A2A_CARD") endpoint.rpcEndpointUrl.ifBlank { endpoint.endpointUrl } else endpoint.endpointUrl
        val verdict = SecurityEngine.validateEndpointUrl(
            targetUrl,
            markedAsLocalServer = SecurityEngine.isExplicitLocalEndpoint(targetUrl)
        )
        require(verdict.allowed) { verdict.reason }
    }

    private fun initializeMcp(url: String): String? {
        val response = postRpc(
            url,
            JSONObject().put("jsonrpc", "2.0").put("id", ids.getAndIncrement())
                .put("method", "initialize")
                .put("params", JSONObject()
                    .put("protocolVersion", "2025-06-18")
                    .put("capabilities", JSONObject())
                    .put("clientInfo", JSONObject().put("name", "Ritav").put("version", "1.0"))),
            null
        )
        val session = response.optString("_ritavSession").takeIf { it.isNotBlank() }
        postNotification(url, "notifications/initialized", session)
        return session
    }

    private fun postNotification(url: String, method: String, sessionId: String?) {
        val body = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", JSONObject())
        val builder = Request.Builder().url(url).post(body.toString().toRequestBody(jsonType))
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
        sessionId?.let { builder.header("Mcp-Session-Id", it) }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 202) {
                error("MCP notification failed with HTTP ${response.code}.")
            }
            response.body?.close()
        }
    }

    private fun postRpc(url: String, payload: JSONObject, sessionId: String?): JSONObject {
        val builder = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType))
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
            .header("MCP-Protocol-Version", "2025-06-18")
        sessionId?.let { builder.header("Mcp-Session-Id", it) }
        client.newCall(builder.build()).execute().use { response ->
            val session = response.header("Mcp-Session-Id")
            val raw = BoundedHttpResponseReader.readUtf8(response.body, MAX_PROTOCOL_RESPONSE_BYTES)
            if (!response.isSuccessful && response.code != 202) {
                error("Protocol HTTP ${response.code}: ${raw.take(500)}")
            }
            if (raw.isBlank()) return JSONObject().put("_ritavSession", session.orEmpty())
            val jsonText = if (raw.trimStart().startsWith("data:") || raw.contains("\ndata:")) {
                raw.lineSequence().filter { it.startsWith("data:") }
                    .map { it.removePrefix("data:").trim() }.lastOrNull { it.isNotBlank() }.orEmpty()
            } else raw
            val parsed = JSONObject(jsonText)
            if (parsed.has("error")) error(parsed.optJSONObject("error")?.optString("message") ?: "JSON-RPC error")
            if (session != null) parsed.put("_ritavSession", session)
            return parsed
        }
    }

    private fun validateMcpArguments(schema: JSONObject, arguments: JSONObject) {
        val required = schema.optJSONArray("required") ?: JSONArray()
        for (index in 0 until required.length()) {
            val key = required.optString(index)
            require(arguments.has(key)) { "Missing required argument '$key'." }
        }
        val properties = schema.optJSONObject("properties")
        val additionalAllowed = schema.optBoolean("additionalProperties", true)
        val keys = arguments.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val definition = properties?.optJSONObject(key)
            if (definition == null) {
                require(additionalAllowed) { "Unexpected argument '$key'." }
                continue
            }
            val value = arguments.opt(key)
            when (definition.optString("type")) {
                "string" -> require(value is String) { "Argument '$key' must be a string." }
                "integer" -> require(value is Int || value is Long) { "Argument '$key' must be an integer." }
                "number" -> require(value is Number) { "Argument '$key' must be numeric." }
                "boolean" -> require(value is Boolean) { "Argument '$key' must be a boolean." }
                "object" -> require(value is JSONObject) { "Argument '$key' must be an object." }
                "array" -> require(value is JSONArray) { "Argument '$key' must be an array." }
            }
            if (value is String) {
                val maxLength = definition.optInt("maxLength", Int.MAX_VALUE)
                require(value.length <= maxLength) { "Argument '$key' exceeds maxLength $maxLength." }
            }
        }
    }

    private fun extractMcpText(result: JSONObject): String {
        val content = result.optJSONArray("content") ?: return result.toString()
        return buildList {
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                if (item.optString("type") == "text") add(item.optString("text"))
            }
        }.joinToString("\n")
    }

    private fun extractA2aText(result: JSONObject): String {
        val artifacts = result.optJSONArray("artifacts") ?: JSONArray()
        val chunks = mutableListOf<String>()
        for (i in 0 until artifacts.length()) {
            val parts = artifacts.optJSONObject(i)?.optJSONArray("parts") ?: continue
            for (j in 0 until parts.length()) {
                val part = parts.optJSONObject(j) ?: continue
                if (part.optString("type") == "text") chunks += part.optString("text")
            }
        }
        if (chunks.isEmpty()) {
            val status = result.optJSONObject("status")
            val messageParts = status?.optJSONObject("message")?.optJSONArray("parts")
            if (messageParts != null) {
                for (i in 0 until messageParts.length()) {
                    messageParts.optJSONObject(i)?.optString("text")?.takeIf { it.isNotBlank() }?.let(chunks::add)
                }
            }
        }
        return chunks.joinToString("\n")
    }
}

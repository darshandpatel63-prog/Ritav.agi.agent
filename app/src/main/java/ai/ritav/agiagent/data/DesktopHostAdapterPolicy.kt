package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.RemoteHostAdapterInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Parses the optional adapter catalog from an authenticated desktop-host health response.
 * Adapter discovery is metadata only; it never grants execution permissions.
 */
object DesktopHostAdapterPolicy {
    private const val MAX_ADAPTERS = 20
    private const val MAX_DISPLAY_NAME = 60
    private const val MAX_VERSION = 32
    private val allowedIds = DesktopIntegrationCatalog.presets.map { it.id }.toSet()

    /**
     * Returns null when the host omitted or malformed the field, and an empty list when it
     * explicitly reported no adapters. Unknown IDs and malformed entries are ignored.
     */
    fun parseManifest(rawJson: String?): List<RemoteHostAdapterInfo>? {
        if (rawJson == null) return null
        return runCatching {
            val values = Json.parseToJsonElement(rawJson).jsonArray
            values.asSequence()
                .mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    val id = (obj["id"] as? kotlinx.serialization.json.JsonPrimitive)
                        ?.takeIf { it.isString }?.contentOrNull?.trim()?.lowercase()
                        ?: return@mapNotNull null
                    val name = (obj["displayName"] as? kotlinx.serialization.json.JsonPrimitive)
                        ?.takeIf { it.isString }?.contentOrNull?.trim()
                        ?: return@mapNotNull null
                    val version = (obj["version"] as? kotlinx.serialization.json.JsonPrimitive)
                        ?.takeIf { it.isString }?.contentOrNull?.trim()
                        ?: return@mapNotNull null
                    if (id !in allowedIds || name.isEmpty() || name.length > MAX_DISPLAY_NAME ||
                        version.isEmpty() || version.length > MAX_VERSION ||
                        name.any { it.isISOControl() } || version.any { it.isISOControl() }
                    ) return@mapNotNull null
                    RemoteHostAdapterInfo(id = id, displayName = name, version = version)
                }
                .distinctBy { it.id }
                .take(MAX_ADAPTERS)
                .toList()
        }.getOrNull()
    }
}

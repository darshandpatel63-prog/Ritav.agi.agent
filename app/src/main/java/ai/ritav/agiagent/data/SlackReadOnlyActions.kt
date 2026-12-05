package ai.ritav.agiagent.data

/**
 * Slack Web API read-only shortcuts. Each action yields a fixed relative GET path.
 * The only caller-provided path segment is a validated public channel ID.
 */
enum class SlackReadOnlyAction(
    val label: String,
    val requiredScope: String,
    val permissionHint: String,
    val requiresChannelId: Boolean
) {
    WORKSPACE_MEMBERS("Workspace members", "users:read", "users:read", false),
    PUBLIC_CHANNELS("Public channels", "channels:read", "channels:read", false),
    PUBLIC_CHANNEL_HISTORY("Recent public-channel messages", "channels:history", "channels:history", true)
}

object SlackReadOnlyActions {
    fun isOfficialApiBaseUrl(baseUrl: String): Boolean =
        baseUrl.trim().trimEnd('/').equals("https://slack.com/api", ignoreCase = true)

    fun buildPath(
        action: SlackReadOnlyAction,
        channelId: String = ""
    ): Result<String> = when (action) {
        SlackReadOnlyAction.WORKSPACE_MEMBERS ->
            Result.success("/users.list?limit=100")
        SlackReadOnlyAction.PUBLIC_CHANNELS ->
            Result.success("/conversations.list?types=public_channel&exclude_archived=true&limit=100")
        SlackReadOnlyAction.PUBLIC_CHANNEL_HISTORY -> {
            val normalized = channelId.trim()
            if (!Regex("^C[A-Z0-9]{8,31}$").matches(normalized)) {
                Result.failure(IllegalArgumentException("Enter a valid public Slack channel ID (C followed by letters/numbers)."))
            } else {
                Result.success("/conversations.history?channel=$normalized&limit=50")
            }
        }
    }
}

package ai.ritav.agiagent.data

/**
 * Builds GitHub's official app-specific authorization settings page.
 *
 * Revocation itself must be performed by the account owner in GitHub's UI.
 * This keeps confidential OAuth app credentials out of the Android public client.
 */
object GitHubOAuthRevocation {
    const val SETTINGS_BASE_URL = "https://github.com/settings/connections/applications"

    fun authorizationSettingsUrl(clientId: String): Result<String> = runCatching {
        require(clientId.length in 1..256 && clientId.matches(Regex("^[A-Za-z0-9._-]+$"))) {
            "GitHub OAuth client ID is invalid."
        }
        "$SETTINGS_BASE_URL/$clientId"
    }
}

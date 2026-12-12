package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector

/** A single fixed, delegated, GET-only Microsoft Graph shortcut. */
enum class MicrosoftGraphReadOnlyAction(
    val label: String,
    val requiredScope: String
) {
    MY_PROFILE("My Microsoft profile", "User.Read")
}

object MicrosoftGraphReadOnlyActions {
    private const val PROFILE_FIELDS =
        "id,displayName,givenName,surname,mail,userPrincipalName,jobTitle,officeLocation,preferredLanguage"

    fun isOfficialApiBaseUrl(baseUrl: String): Boolean =
        baseUrl.trim().trimEnd('/').equals("https://graph.microsoft.com/v1.0", ignoreCase = true)

    fun hasUserReadScope(scopes: List<String>): Boolean =
        scopes.any { scope ->
            scope.equals(MicrosoftGraphReadOnlyAction.MY_PROFILE.requiredScope, ignoreCase = true) ||
                scope.endsWith("/${MicrosoftGraphReadOnlyAction.MY_PROFILE.requiredScope}", ignoreCase = true)
        }

    fun canReadProfile(connector: SavedIntegrationConnector): Boolean =
        connector.enabled &&
            connector.usesOAuthTokens &&
            connector.preset == BuiltInConnectorPreset.MICROSOFT_GRAPH &&
            connector.authType == ConnectorAuthType.BEARER_TOKEN &&
            isOfficialApiBaseUrl(connector.baseUrl) &&
            hasUserReadScope(connector.oauthGrantedScopes)

    /**
     * Returns the only allowed profile route. No caller-controlled URL, user ID,
     * HTTP method, or extra OData parameters are accepted.
     */
    fun buildPath(action: MicrosoftGraphReadOnlyAction): Result<String> = when (action) {
        MicrosoftGraphReadOnlyAction.MY_PROFILE ->
            Result.success("/me?\$select=$PROFILE_FIELDS")
    }
}

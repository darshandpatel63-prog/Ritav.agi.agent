package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicrosoftGraphReadOnlyActionsTest {
    private fun connector(
        baseUrl: String = "https://graph.microsoft.com/v1.0",
        preset: BuiltInConnectorPreset = BuiltInConnectorPreset.MICROSOFT_GRAPH,
        usesOAuth: Boolean = true,
        enabled: Boolean = true,
        authType: ConnectorAuthType = ConnectorAuthType.BEARER_TOKEN,
        scopes: List<String> = listOf("User.Read", "offline_access")
    ) = SavedIntegrationConnector(
        id = "msgraph_test",
        projectId = "project_test",
        name = "Microsoft Graph test",
        preset = preset,
        baseUrl = baseUrl,
        authType = authType,
        enabled = enabled,
        usesOAuthTokens = usesOAuth,
        oauthGrantedScopes = scopes
    )

    @Test
    fun acceptsOnlyTheOfficialMicrosoftGraphV1BaseUrl() {
        assertTrue(MicrosoftGraphReadOnlyActions.isOfficialApiBaseUrl("https://graph.microsoft.com/v1.0"))
        assertTrue(MicrosoftGraphReadOnlyActions.isOfficialApiBaseUrl(" https://graph.microsoft.com/v1.0/ "))
        assertFalse(MicrosoftGraphReadOnlyActions.isOfficialApiBaseUrl("https://graph.microsoft.com/v1.0.evil"))
        assertFalse(MicrosoftGraphReadOnlyActions.isOfficialApiBaseUrl("https://evil.example/v1.0"))
        assertFalse(MicrosoftGraphReadOnlyActions.isOfficialApiBaseUrl("http://graph.microsoft.com/v1.0"))
    }

    @Test
    fun buildsOnlyTheSignedInUsersFixedProfileGetPath() {
        assertEquals(
            "/me?\$select=id,displayName,givenName,surname,mail,userPrincipalName,jobTitle,officeLocation,preferredLanguage",
            MicrosoftGraphReadOnlyActions.buildPath(MicrosoftGraphReadOnlyAction.MY_PROFILE).getOrThrow()
        )
        assertEquals(1, MicrosoftGraphReadOnlyAction.entries.size)
    }

    @Test
    fun requiresAnEnabledOfficialBearerOauthConnectorAndUserReadGrant() {
        assertTrue(MicrosoftGraphReadOnlyActions.canReadProfile(connector()))
        assertTrue(MicrosoftGraphReadOnlyActions.canReadProfile(connector(scopes = listOf("https://graph.microsoft.com/User.Read"))))
        assertFalse(MicrosoftGraphReadOnlyActions.canReadProfile(connector(scopes = listOf("offline_access"))))
        assertFalse(MicrosoftGraphReadOnlyActions.canReadProfile(connector(enabled = false)))
        assertFalse(MicrosoftGraphReadOnlyActions.canReadProfile(connector(usesOAuth = false)))
        assertFalse(MicrosoftGraphReadOnlyActions.canReadProfile(connector(authType = ConnectorAuthType.API_KEY_HEADER)))
        assertFalse(MicrosoftGraphReadOnlyActions.canReadProfile(connector(baseUrl = "https://graph.microsoft.com/v1.0.evil")))
        assertFalse(MicrosoftGraphReadOnlyActions.canReadProfile(connector(preset = BuiltInConnectorPreset.CUSTOM_REST)))
    }
}

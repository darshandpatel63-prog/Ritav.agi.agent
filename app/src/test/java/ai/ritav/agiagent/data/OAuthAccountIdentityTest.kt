package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthAccountIdentityTest {

    @Test
    fun parsesStableAccountIdentifiersForAllFourProviders() {
        val github = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.GITHUB,
            """{"id":123456,"login":"developer-one"}"""
        )
        assertEquals("v1:", github.fingerprint().take(3))

        val slack = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.SLACK_WEB_API,
            """{"ok":true,"user_id":"U12345678","team_id":"T87654321"}"""
        )
        assertEquals("v1:", slack.fingerprint().take(3))

        val gitlab = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.GITLAB,
            """{"id":987654,"username":"developer-two"}"""
        )
        assertEquals("v1:", gitlab.fingerprint().take(3))

        val microsoft = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.MICROSOFT_GRAPH,
            """{"id":"01234567-89ab-cdef-0123-456789abcdef"}"""
        )
        assertEquals("v1:", microsoft.fingerprint().take(3))

        listOf(github, slack, gitlab, microsoft).forEach {
            assertTrue(OAuthAccountIdentityClient.isValidFingerprint(it.fingerprint()))
        }
    }

    @Test
    fun fingerprintsAreStableAndProviderOrSlackWorkspaceBound() {
        val githubA = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.GITHUB,
            """{"id":123456,"login":"first-name"}"""
        )
        val githubSameIdRenamed = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.GITHUB,
            """{"id":123456,"login":"renamed-account"}"""
        )
        val githubOther = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.GITHUB,
            """{"id":123457,"login":"other-account"}"""
        )
        assertEquals(githubA.fingerprint(), githubSameIdRenamed.fingerprint())
        assertNotEquals(githubA.fingerprint(), githubOther.fingerprint())

        val slackTeamA = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.SLACK_WEB_API,
            """{"ok":true,"user_id":"U12345678","team_id":"T11111111"}"""
        )
        val slackTeamB = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.SLACK_WEB_API,
            """{"ok":true,"user_id":"U12345678","team_id":"T22222222"}"""
        )
        assertNotEquals(slackTeamA.fingerprint(), slackTeamB.fingerprint())
    }

    @Test
    fun slackEnterpriseInstallUsesEnterpriseIdWhenNoTeamIdIsReturned() {
        val enterpriseScoped = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.SLACK_WEB_API,
            """{"ok":true,"user_id":"W12345678","enterprise_id":"E12345678"}"""
        )
        val workspaceScoped = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.SLACK_WEB_API,
            """{"ok":true,"user_id":"W12345678","team_id":"T12345678","enterprise_id":"E12345678"}"""
        )
        assertNotEquals(enterpriseScoped.fingerprint(), workspaceScoped.fingerprint())
    }

    @Test
    fun identityDiagnosticsDoNotExposeRawProviderOrWorkspaceIds() {
        val identity = OAuthAccountIdentityClient.parseIdentityResponse(
            BuiltInConnectorPreset.SLACK_WEB_API,
            """{"ok":true,"user_id":"U_PRIVATE_ACCOUNT","team_id":"T_PRIVATE_WORKSPACE"}"""
        )
        assertFalse(identity.toString().contains("U_PRIVATE_ACCOUNT"))
        assertFalse(identity.toString().contains("T_PRIVATE_WORKSPACE"))
        assertFalse(identity.fingerprint().contains("U_PRIVATE_ACCOUNT"))
        assertFalse(identity.fingerprint().contains("T_PRIVATE_WORKSPACE"))
    }

    @Test
    fun rejectsIncompleteOrUntrustedProviderIdentityResponses() {
        assertTrue(runCatching {
            OAuthAccountIdentityClient.parseIdentityResponse(
                BuiltInConnectorPreset.GITHUB,
                """{"login":"no-numeric-id"}"""
            )
        }.isFailure)
        assertTrue(runCatching {
            OAuthAccountIdentityClient.parseIdentityResponse(
                BuiltInConnectorPreset.SLACK_WEB_API,
                """{"ok":false,"error":"not_authed","user_id":"U12345678","team_id":"T12345678"}"""
            )
        }.isFailure)
        assertTrue(runCatching {
            OAuthAccountIdentityClient.parseIdentityResponse(
                BuiltInConnectorPreset.SLACK_WEB_API,
                """{"ok":true,"user_id":"U12345678"}"""
            )
        }.isFailure)
        assertTrue(runCatching {
            OAuthAccountIdentityClient.parseIdentityResponse(
                BuiltInConnectorPreset.GITLAB,
                """{"id":"not-numeric"}"""
            )
        }.isFailure)
        assertTrue(runCatching {
            OAuthAccountIdentityClient.parseIdentityResponse(
                BuiltInConnectorPreset.MICROSOFT_GRAPH,
                """{"id":"not-a-guid"}"""
            )
        }.isFailure)
    }

    @Test
    fun identityLookupUsesOnlyFixedHttpsProviderEndpoints() {
        val endpoints = listOf(
            OAuthAccountIdentityClient.GITHUB_IDENTITY_ENDPOINT,
            OAuthAccountIdentityClient.SLACK_IDENTITY_ENDPOINT,
            OAuthAccountIdentityClient.GITLAB_IDENTITY_ENDPOINT,
            OAuthAccountIdentityClient.MICROSOFT_GRAPH_IDENTITY_ENDPOINT
        )
        assertEquals(4, endpoints.distinct().size)
        assertTrue(endpoints.all { it.startsWith("https://") })
        assertFalse(endpoints.any { it.contains("localhost") || it.contains("@") })
        assertTrue(OAuthAccountIdentityClient.isValidFingerprint("v1:" + "a".repeat(64)))
        assertFalse(OAuthAccountIdentityClient.isValidFingerprint("v1:" + "A".repeat(64)))
        assertFalse(OAuthAccountIdentityClient.isValidFingerprint("v2:" + "a".repeat(64)))
    }
}

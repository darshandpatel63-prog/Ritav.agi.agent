package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubOAuthRevocationTest {

    @Test
    fun opensTheOfficialClientSpecificAuthorizationSettingsPage() {
        assertEquals(
            "https://github.com/settings/connections/applications/Iv1.0123456789abcdef",
            GitHubOAuthRevocation.authorizationSettingsUrl("Iv1.0123456789abcdef").getOrThrow()
        )
    }

    @Test
    fun rejectsMalformedClientIdsThatCouldChangeTheSettingsUrl() {
        listOf("", "../other", "owner/app", "client?tab=grants", "client#fragment", "bad\\nclient").forEach { invalid ->
            assertTrue(
                "Expected client ID to be rejected: $invalid",
                GitHubOAuthRevocation.authorizationSettingsUrl(invalid).isFailure
            )
        }
    }
}

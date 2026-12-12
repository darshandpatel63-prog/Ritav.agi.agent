package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GitLabOAuthRevocationTest {

    @Test
    fun opensTheFixedOfficialAuthorizedApplicationsPage() {
        assertEquals(
            "https://gitlab.com/-/profile/applications",
            GitLabOAuthRevocation.authorizationSettingsUrl()
        )
    }
}

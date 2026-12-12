package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SlackWorkspaceUninstallTest {

    @Test
    fun opensTheFixedOfficialManageAppsPage() {
        assertEquals(
            "https://slack.com/apps/manage",
            SlackWorkspaceUninstall.manageAppsUrl()
        )
    }
}

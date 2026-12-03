package ai.ritav.agiagent

import ai.ritav.agiagent.data.GitHubReadOnlyAction
import ai.ritav.agiagent.data.GitHubReadOnlyActions
import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInConnectorPresetTest {

    @Test
    fun githubPresetVerifiesAuthenticationWithTheAuthenticatedUserEndpoint() {
        val github = BuiltInConnectorPreset.GITHUB
        assertEquals("https://api.github.com", github.defaultBaseUrl)
        assertEquals(ConnectorAuthType.BEARER_TOKEN, github.defaultAuthType)
        assertEquals("Authorization", github.defaultAuthHeaderName)
        assertEquals("application/vnd.github+json", github.defaultHeaders["Accept"])
        assertEquals("2026-03-10", github.defaultHeaders["X-GitHub-Api-Version"])
        assertEquals("/user", github.testPath)
        assertEquals("GET", github.defaultMethod)
    }

    @Test
    fun savedGitHubOAuthConnectorStoresOnlyPublicMetadataAndDefaultsOffForExistingConnectors() {
        val legacy = SavedIntegrationConnector(
            id = "conn_legacy",
            projectId = "project",
            name = "GitHub PAT",
            baseUrl = BuiltInConnectorPreset.GITHUB.defaultBaseUrl
        )
        assertFalse(legacy.usesOAuthTokens)
        assertFalse(legacy.oauthHasRefreshToken)

        val oauth = SavedIntegrationConnector(
            id = "oauth_github_test",
            projectId = "project",
            name = "GitHub OAuth",
            preset = BuiltInConnectorPreset.GITHUB,
            baseUrl = BuiltInConnectorPreset.GITHUB.defaultBaseUrl,
            authType = ConnectorAuthType.BEARER_TOKEN,
            usesOAuthTokens = true,
            oauthClientId = "public-client-id",
            oauthExpiresAtEpochMs = 1_900_000_000_000L,
            oauthRefreshExpiresAtEpochMs = 2_000_000_000_000L,
            oauthGrantedScopes = listOf("read:user", "offline_access"),
            oauthHasRefreshToken = true
        )
        assertTrue(oauth.usesOAuthTokens)
        assertTrue(oauth.oauthHasRefreshToken)
        assertEquals("public-client-id", oauth.oauthClientId)
        assertEquals(listOf("read:user", "offline_access"), oauth.oauthGrantedScopes)
        assertFalse(oauth.toString().contains("access_token"))
        assertFalse(oauth.toString().contains("refresh_token"))
    }

    @Test
    fun githubShortcutsOnlyEnableForTheOfficialApiOrigin() {
        assertTrue(GitHubReadOnlyActions.isOfficialApiBaseUrl("https://api.github.com"))
        assertTrue(GitHubReadOnlyActions.isOfficialApiBaseUrl("HTTPS://API.GITHUB.COM/"))
        assertFalse(GitHubReadOnlyActions.isOfficialApiBaseUrl("http://api.github.com"))
        assertFalse(GitHubReadOnlyActions.isOfficialApiBaseUrl("https://api.github.com.attacker.example"))
        assertFalse(GitHubReadOnlyActions.isOfficialApiBaseUrl("https://api.github.com/v1"))
    }

    @Test
    fun githubReadOnlyShortcutsBuildOnlyBoundedGetPaths() {
        assertEquals("/user/repos?sort=updated&per_page=30", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.MY_REPOSITORIES).getOrThrow())
        assertEquals("/repos/darshandpatel63-prog/Ritav.agi.agent", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.REPOSITORY_DETAILS, "darshandpatel63-prog/Ritav.agi.agent").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/issues?state=open&per_page=30", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.OPEN_ISSUES, "octocat/Hello-World").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/pulls?state=open&per_page=30", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.OPEN_PULL_REQUESTS, "octocat/Hello-World").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/commits?per_page=20", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.RECENT_COMMITS, "octocat/Hello-World").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/actions/runs?per_page=20", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.RECENT_WORKFLOW_RUNS, "octocat/Hello-World").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/actions/runs/1234567890", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.WORKFLOW_RUN_DETAILS, "octocat/Hello-World", "1234567890").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/actions/runs/1234567890/jobs?per_page=30", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.WORKFLOW_RUN_JOBS, "octocat/Hello-World", "1234567890").getOrThrow())
        assertEquals("/repos/octocat/Hello-World/actions/runs/1234567890/artifacts?per_page=30", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.WORKFLOW_RUN_ARTIFACTS, "octocat/Hello-World", "1234567890").getOrThrow())
    }

    @Test
    fun githubWorkflowRunDetailsRejectNonCanonicalOrOutOfRangeRunIds() {
        listOf("", "0", "-1", "+1", "0007", "1.2", "abc", "9223372036854775808").forEach { invalid ->
            assertTrue(
                "Expected workflow run ID to be rejected: $invalid",
                GitHubReadOnlyActions.buildPath(
                    GitHubReadOnlyAction.WORKFLOW_RUN_DETAILS,
                    "octocat/Hello-World",
                    invalid
                ).isFailure
            )
        }
    }

    @Test
    fun githubReadOnlyShortcutsRejectUntrustedRepositoryPathSegments() {
        listOf(
            "",
            "octocat",
            "octocat/Hello-World/extra",
            "../repo",
            "owner/../admin",
            "owner/repo?per_page=500",
            "owner/repo#fragment",
            "owner/%2Fadmin",
            "owner\\repo",
            "owner name/repo",
            "-owner/repo",
            "owner/-repo"
        ).forEach { invalid ->
            assertTrue("Expected repository path to be rejected: $invalid", GitHubReadOnlyActions.buildPath(GitHubReadOnlyAction.REPOSITORY_DETAILS, invalid).isFailure)
        }
    }

    @Test
    fun developerAndCreativeApiPresetsUseOfficialEndpointsAndHeaders() {
        val gitLab = BuiltInConnectorPreset.GITLAB
        assertEquals("https://gitlab.com/api/v4", gitLab.defaultBaseUrl)
        assertEquals(ConnectorAuthType.API_KEY_HEADER, gitLab.defaultAuthType)
        assertEquals("PRIVATE-TOKEN", gitLab.defaultAuthHeaderName)
        assertEquals("/user", gitLab.testPath)

        val figma = BuiltInConnectorPreset.FIGMA
        assertEquals("https://api.figma.com/v1", figma.defaultBaseUrl)
        assertEquals(ConnectorAuthType.API_KEY_HEADER, figma.defaultAuthType)
        assertEquals("X-Figma-Token", figma.defaultAuthHeaderName)
        assertEquals("/me", figma.testPath)
    }

    @Test
    fun communicationAndMicrosoftPresetsUseDocumentedAuthenticationShapes() {
        val slack = BuiltInConnectorPreset.SLACK_WEB_API
        assertEquals("https://slack.com/api", slack.defaultBaseUrl)
        assertEquals(ConnectorAuthType.BEARER_TOKEN, slack.defaultAuthType)
        assertEquals("/auth.test", slack.testPath)
        assertEquals("POST", slack.defaultMethod)

        val graph = BuiltInConnectorPreset.MICROSOFT_GRAPH
        assertEquals("https://graph.microsoft.com/v1.0", graph.defaultBaseUrl)
        assertEquals(ConnectorAuthType.BEARER_TOKEN, graph.defaultAuthType)
        assertEquals("/me", graph.testPath)
    }

    @Test
    fun linearPresetStartsWithAReadOnlyViewerQuery() {
        val linear = BuiltInConnectorPreset.LINEAR_GRAPHQL
        assertEquals("https://api.linear.app/graphql", linear.defaultBaseUrl)
        assertEquals(ConnectorAuthType.API_KEY_HEADER, linear.defaultAuthType)
        assertEquals("Authorization", linear.defaultAuthHeaderName)
        assertEquals("GRAPHQL", linear.defaultMethod)
        assertTrue(linear.sampleBody.contains("viewer"))
        assertTrue(linear.sampleBody.startsWith("query "))
    }
}

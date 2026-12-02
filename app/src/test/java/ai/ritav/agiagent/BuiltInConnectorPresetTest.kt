package ai.ritav.agiagent

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.ConnectorAuthType
import org.junit.Assert.assertEquals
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

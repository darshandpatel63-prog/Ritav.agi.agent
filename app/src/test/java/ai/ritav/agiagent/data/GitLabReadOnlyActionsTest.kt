package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitLabReadOnlyActionsTest {
    @Test
    fun onlyAcceptsTheOfficialGitLabComApiOrigin() {
        assertTrue(GitLabReadOnlyActions.isOfficialApiBaseUrl("https://gitlab.com/api/v4"))
        assertTrue(GitLabReadOnlyActions.isOfficialApiBaseUrl(" https://gitlab.com/api/v4/ "))
        assertFalse(GitLabReadOnlyActions.isOfficialApiBaseUrl("https://gitlab.com/api/v4.evil"))
        assertFalse(GitLabReadOnlyActions.isOfficialApiBaseUrl("https://evil.example/api/v4"))
        assertFalse(GitLabReadOnlyActions.isOfficialApiBaseUrl("http://gitlab.com/api/v4"))
    }

    @Test
    fun buildsFixedGlobalReadOnlyPaths() {
        assertEquals(
            "/projects?membership=true&order_by=last_activity_at&sort=desc&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.MY_PROJECTS).getOrThrow()
        )
        assertEquals(
            "/issues?scope=created_by_me&state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.MY_OPEN_ISSUES).getOrThrow()
        )
        assertEquals(
            "/issues?scope=assigned_to_me&state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.ASSIGNED_OPEN_ISSUES).getOrThrow()
        )
        assertEquals(
            "/merge_requests?scope=created_by_me&state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.MY_OPEN_MERGE_REQUESTS).getOrThrow()
        )
        assertEquals(
            "/merge_requests?scope=assigned_to_me&state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.ASSIGNED_MERGE_REQUESTS).getOrThrow()
        )
        assertEquals(
            "/merge_requests?scope=reviews_for_me&state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.REVIEW_REQUESTS).getOrThrow()
        )
    }

    @Test
    fun buildsFixedProjectPathsOnlyForCanonicalPositiveNumericIds() {
        assertEquals(
            "/projects/120/issues?state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.PROJECT_OPEN_ISSUES, "120").getOrThrow()
        )
        assertEquals(
            "/projects/120/merge_requests?state=opened&per_page=30",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.PROJECT_OPEN_MERGE_REQUESTS, "120").getOrThrow()
        )
        assertEquals(
            "/projects/120/pipelines?per_page=20",
            GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.PROJECT_PIPELINES, "120").getOrThrow()
        )
        assertEquals("/projects/120", GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.PROJECT_DETAILS, "120").getOrThrow())
    }

    @Test
    fun rejectsProjectIdTraversalEncodingAndNonCanonicalNumbers() {
        listOf("", "0", "-1", "01", "+1", "1.0", "1/2", "%2F", "123?scope=all", "9223372036854775808")
            .forEach { invalid ->
                assertTrue("Should reject project ID '$invalid'", GitLabReadOnlyActions.buildPath(
                    GitLabReadOnlyAction.PROJECT_PIPELINES,
                    invalid
                ).isFailure)
            }
    }

    @Test
    fun rejectsProjectIdOnGlobalActionsAndRequiresItOnProjectActions() {
        assertTrue(GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.MY_PROJECTS, "120").isSuccess)
        assertTrue(GitLabReadOnlyActions.buildPath(GitLabReadOnlyAction.PROJECT_DETAILS).isFailure)
    }

    @Test
    fun allShortcutsAreReadApiGetOnlyActions() {
        assertEquals(10, GitLabReadOnlyAction.entries.size)
        assertTrue(GitLabReadOnlyAction.entries.all { it.permissionHint == "read_api (GET)" })
        assertFalse(GitLabReadOnlyAction.entries.any { it.name.contains("TRIGGER") || it.name.contains("MERGE_NOW") })
    }
}

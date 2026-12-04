package ai.ritav.agiagent.data

/**
 * GitLab.com REST shortcuts. Each action maps to one fixed relative GET path.
 * User-supplied data is limited to a canonical positive numeric project ID;
 * no HTTP method, origin, URL segment or query string is accepted from the caller.
 */
enum class GitLabReadOnlyAction(
    val label: String,
    val permissionHint: String,
    val requiresProjectId: Boolean
) {
    MY_PROJECTS("My projects", "read_api (GET)", false),
    MY_OPEN_ISSUES("Issues I created", "read_api (GET)", false),
    ASSIGNED_OPEN_ISSUES("Issues assigned to me", "read_api (GET)", false),
    MY_OPEN_MERGE_REQUESTS("Merge requests I created", "read_api (GET)", false),
    ASSIGNED_MERGE_REQUESTS("Merge requests assigned to me", "read_api (GET)", false),
    REVIEW_REQUESTS("Merge requests for my review", "read_api (GET)", false),
    PROJECT_DETAILS("Project details", "read_api (GET)", true),
    PROJECT_OPEN_ISSUES("Project open issues", "read_api (GET)", true),
    PROJECT_OPEN_MERGE_REQUESTS("Project open merge requests", "read_api (GET)", true),
    PROJECT_PIPELINES("Project pipelines", "read_api (GET)", true)
}

object GitLabReadOnlyActions {
    fun isOfficialApiBaseUrl(baseUrl: String): Boolean =
        baseUrl.trim().trimEnd('/').equals("https://gitlab.com/api/v4", ignoreCase = true)

    fun buildPath(
        action: GitLabReadOnlyAction,
        projectId: String = ""
    ): Result<String> {
        if (!action.requiresProjectId) {
            return Result.success(
                when (action) {
                    GitLabReadOnlyAction.MY_PROJECTS ->
                        "/projects?membership=true&order_by=last_activity_at&sort=desc&per_page=30"
                    GitLabReadOnlyAction.MY_OPEN_ISSUES ->
                        "/issues?scope=created_by_me&state=opened&per_page=30"
                    GitLabReadOnlyAction.ASSIGNED_OPEN_ISSUES ->
                        "/issues?scope=assigned_to_me&state=opened&per_page=30"
                    GitLabReadOnlyAction.MY_OPEN_MERGE_REQUESTS ->
                        "/merge_requests?scope=created_by_me&state=opened&per_page=30"
                    GitLabReadOnlyAction.ASSIGNED_MERGE_REQUESTS ->
                        "/merge_requests?scope=assigned_to_me&state=opened&per_page=30"
                    GitLabReadOnlyAction.REVIEW_REQUESTS ->
                        "/merge_requests?scope=reviews_for_me&state=opened&per_page=30"
                    else -> return Result.failure(IllegalArgumentException("This GitLab action requires a project ID."))
                }
            )
        }

        val numericProjectId = projectId.toLongOrNull()
        if (numericProjectId == null || numericProjectId <= 0L || projectId != numericProjectId.toString()) {
            return Result.failure(
                IllegalArgumentException("Enter a canonical positive numeric GitLab project ID.")
            )
        }

        val path = when (action) {
            GitLabReadOnlyAction.PROJECT_DETAILS -> "/projects/$numericProjectId"
            GitLabReadOnlyAction.PROJECT_OPEN_ISSUES -> "/projects/$numericProjectId/issues?state=opened&per_page=30"
            GitLabReadOnlyAction.PROJECT_OPEN_MERGE_REQUESTS -> "/projects/$numericProjectId/merge_requests?state=opened&per_page=30"
            GitLabReadOnlyAction.PROJECT_PIPELINES -> "/projects/$numericProjectId/pipelines?per_page=20"
            else -> return Result.failure(IllegalArgumentException("This GitLab action does not accept a project ID."))
        }
        return Result.success(path)
    }
}

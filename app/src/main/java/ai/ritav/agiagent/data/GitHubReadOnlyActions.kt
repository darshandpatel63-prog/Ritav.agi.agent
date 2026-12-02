package ai.ritav.agiagent.data

/**
 * Prebuilt GitHub REST actions that are intentionally read-only.
 * Each action maps to one fixed GET endpoint; no caller-provided HTTP verb or URL is accepted.
 */
enum class GitHubReadOnlyAction(
    val label: String,
    val permissionHint: String,
    val requiresRepository: Boolean,
    val requiresWorkflowRunId: Boolean
) {
    MY_REPOSITORIES("My repositories", "Metadata: read", false, false),
    REPOSITORY_DETAILS("Repository details", "Metadata: read", true, false),
    OPEN_ISSUES("Open issues", "Issues: read", true, false),
    OPEN_PULL_REQUESTS("Open pull requests", "Pull requests: read", true, false),
    RECENT_COMMITS("Recent commits", "Contents: read", true, false),
    RECENT_WORKFLOW_RUNS("Recent workflow runs", "Actions: read", true, false),
    WORKFLOW_RUN_DETAILS("Workflow run details", "Actions: read", true, true),
    WORKFLOW_RUN_JOBS("Workflow run jobs", "Actions: read", true, true),
    WORKFLOW_RUN_ARTIFACTS("Workflow run artifacts", "Actions: read", true, true)
}

object GitHubReadOnlyActions {
    fun isOfficialApiBaseUrl(baseUrl: String): Boolean =
        baseUrl.trim().trimEnd('/').equals("https://api.github.com", ignoreCase = true)

    private val ownerPattern = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$")
    private val repositoryPattern = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$")

    /**
     * Returns a bounded relative API path for a fixed GET shortcut.
     * Repository identifiers are validated as two plain path segments; URL fragments,
     * query strings, encoded separators, whitespace and control characters are rejected.
     */
    fun buildPath(
        action: GitHubReadOnlyAction,
        repository: String = "",
        workflowRunId: String = ""
    ): Result<String> {
        if (action == GitHubReadOnlyAction.MY_REPOSITORIES) {
            return Result.success("/user/repos?sort=updated&per_page=30")
        }

        val parts = repository.trim().split('/')
        if (parts.size != 2) {
            return Result.failure(
                IllegalArgumentException("Enter a repository as owner/repository.")
            )
        }

        val owner = parts[0]
        val repo = parts[1]
        val valid = ownerPattern.matches(owner) &&
            repositoryPattern.matches(repo) &&
            repo != "." &&
            repo != ".." &&
            repository.length <= 140 &&
            repository.none { it.isWhitespace() || it.isISOControl() || it == '?' || it == '#' || it == '%' || it.code == 92 }

        if (!valid) {
            return Result.failure(
                IllegalArgumentException("Repository must contain a valid owner/name using letters, numbers, dots, underscores or hyphens.")
            )
        }

        val numericRunId = workflowRunId.trim().toLongOrNull()
        if (action.requiresWorkflowRunId && (numericRunId == null || numericRunId <= 0L || workflowRunId.trim() != numericRunId.toString())) {
            return Result.failure(
                IllegalArgumentException("Enter a positive numeric GitHub workflow run ID.")
            )
        }

        val path = when (action) {
            GitHubReadOnlyAction.MY_REPOSITORIES -> "/user/repos?sort=updated&per_page=30"
            GitHubReadOnlyAction.REPOSITORY_DETAILS -> "/repos/$owner/$repo"
            GitHubReadOnlyAction.OPEN_ISSUES -> "/repos/$owner/$repo/issues?state=open&per_page=30"
            GitHubReadOnlyAction.OPEN_PULL_REQUESTS -> "/repos/$owner/$repo/pulls?state=open&per_page=30"
            GitHubReadOnlyAction.RECENT_COMMITS -> "/repos/$owner/$repo/commits?per_page=20"
            GitHubReadOnlyAction.RECENT_WORKFLOW_RUNS -> "/repos/$owner/$repo/actions/runs?per_page=20"
            GitHubReadOnlyAction.WORKFLOW_RUN_DETAILS -> "/repos/$owner/$repo/actions/runs/$numericRunId"
            GitHubReadOnlyAction.WORKFLOW_RUN_JOBS -> "/repos/$owner/$repo/actions/runs/$numericRunId/jobs?per_page=30"
            GitHubReadOnlyAction.WORKFLOW_RUN_ARTIFACTS -> "/repos/$owner/$repo/actions/runs/$numericRunId/artifacts?per_page=30"
        }
        return Result.success(path)
    }
}

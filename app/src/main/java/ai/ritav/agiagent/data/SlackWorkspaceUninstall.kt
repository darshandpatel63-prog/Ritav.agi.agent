package ai.ritav.agiagent.data

/**
 * Fixed official Slack workspace app-management entry point.
 *
 * The public Android client cannot call apps.uninstall because Slack requires
 * the app's confidential client secret. The workspace owner removes the app
 * in Slack's Installed Apps UI and separately confirms that action in Ritav.
 */
object SlackWorkspaceUninstall {
    const val MANAGE_APPS_URL = "https://slack.com/apps/manage"

    fun manageAppsUrl(): String = MANAGE_APPS_URL
}

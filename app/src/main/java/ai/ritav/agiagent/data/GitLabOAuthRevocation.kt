package ai.ritav.agiagent.data

/**
 * Opens GitLab's official page listing OAuth applications authorized by the current account.
 *
 * Revocation itself is a browser action performed by the account owner. The Android
 * public client does not embed the confidential client secret required by the revoke API.
 */
object GitLabOAuthRevocation {
    const val AUTHORIZED_APPLICATIONS_URL = "https://gitlab.com/-/profile/applications"

    fun authorizationSettingsUrl(): String = AUTHORIZED_APPLICATIONS_URL
}

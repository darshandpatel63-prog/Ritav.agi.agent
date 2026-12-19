package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.security.KeystoreSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

/**
 * Demand-driven GitLab token resolver. Refresh tokens rotate, so a per-connector
 * mutex serializes refresh and the vault verifies replacement credentials before use.
 */
object GitLabOAuthAccessTokenResolver {
    const val REFRESH_EARLY_WINDOW_MS = 60_000L
    private val refreshLocks = ConcurrentHashMap<String, Mutex>()

    fun shouldRefreshAccessToken(expiresAtEpochMs: Long?, nowEpochMs: Long): Boolean {
        if (expiresAtEpochMs == null) return true
        val threshold = if (nowEpochMs > Long.MAX_VALUE - REFRESH_EARLY_WINDOW_MS) {
            Long.MAX_VALUE
        } else nowEpochMs + REFRESH_EARLY_WINDOW_MS
        return expiresAtEpochMs <= threshold
    }

    fun isRefreshTokenExpired(refreshExpiresAtEpochMs: Long?, nowEpochMs: Long): Boolean =
        refreshExpiresAtEpochMs != null && refreshExpiresAtEpochMs <= nowEpochMs

    fun isAccessTokenExpired(expiresAtEpochMs: Long?, nowEpochMs: Long): Boolean =
        expiresAtEpochMs == null || expiresAtEpochMs <= nowEpochMs

    suspend fun resolveAccessToken(
        connector: SavedIntegrationConnector,
        vault: KeystoreSecretVault,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        if (!connector.usesOAuthTokens || connector.preset != BuiltInConnectorPreset.GITLAB) {
            return Result.failure(IllegalArgumentException("This connector does not support GitLab OAuth token resolution."))
        }
        if (connector.oauthClientId.isBlank()) {
            return Result.failure(IllegalStateException("GitLab OAuth Application ID is missing. Reconnect the account."))
        }
        val lock = refreshLocks.computeIfAbsent(connector.id) { Mutex() }
        return try {
            val lockWaitStartedAtNanos = System.nanoTime()
            lock.lock()
            try {
                val resolutionNowEpochMs = OAuthAccessTokenResolverSupport.epochMillisAfterLockWait(
                    nowEpochMs,
                    lockWaitStartedAtNanos
                )
                val fallback = OAuthTokenMetadata(
                    tokenType = "Bearer",
                    expiresAtEpochMs = connector.oauthExpiresAtEpochMs,
                    refreshExpiresAtEpochMs = connector.oauthRefreshExpiresAtEpochMs,
                    grantedScopes = connector.oauthGrantedScopes,
                    hasRefreshToken = connector.oauthHasRefreshToken
                )
                val metadata = OAuthTokenVault.readMetadata(vault, connector.id, fallback)
                val accessToken = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                val needsRefresh = accessToken.isNullOrBlank() ||
                    shouldRefreshAccessToken(metadata.expiresAtEpochMs, resolutionNowEpochMs)

                if (!needsRefresh) {
                    if (isAccessTokenExpired(metadata.expiresAtEpochMs, resolutionNowEpochMs)) {
                        return Result.failure(OAuthReauthorizationRequiredException("GitLab access token expired. Reconnect the account."))
                    }
                    return Result.success(accessToken!!)
                }

                val accessTokenStillUsable = OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(
                    metadata.expiresAtEpochMs,
                    resolutionNowEpochMs
                )
                val refreshToken = OAuthTokenVault.readRefreshToken(vault, connector.id)?.trim()
                if (refreshToken.isNullOrBlank()) {
                    return if (!accessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(accessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("GitLab access token expired and no refresh token is available. Reconnect the account."))
                    }
                }
                if (isRefreshTokenExpired(metadata.refreshExpiresAtEpochMs, resolutionNowEpochMs)) {
                    return if (!accessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(accessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("GitLab refresh token expired. Reconnect the account."))
                    }
                }

                val refreshed = GitLabOAuthClient.refreshAccessToken(connector.oauthClientId, refreshToken)
                    .getOrElse { error ->
                        return Result.failure(
                            if (error is OAuthReauthorizationRequiredException) error
                            else IllegalStateException("GitLab token refresh failed temporarily. Retry the request; reconnect only if GitLab revoked the authorization.")
                        )
                    }

                OAuthTokenVault.store(
                    vault = vault,
                    connectorId = connector.id,
                    tokens = refreshed,
                    previousRefreshToken = refreshToken,
                    nowEpochMs = System.currentTimeMillis(),
                    previousRefreshExpiresAtEpochMs = metadata.refreshExpiresAtEpochMs
                ).getOrElse {
                    return Result.failure(IllegalStateException("Rotated GitLab credentials could not be verified in Android Keystore."))
                }
                val resolved = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                if (resolved.isNullOrBlank()) {
                    Result.failure(IllegalStateException("GitLab access token is unavailable after refresh. Reconnect the account."))
                } else Result.success(resolved)
            } finally {
                lock.unlock()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(IllegalStateException("GitLab OAuth credential resolution failed safely."))
        }
    }
}

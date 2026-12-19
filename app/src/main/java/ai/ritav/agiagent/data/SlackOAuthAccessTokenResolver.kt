package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.security.KeystoreSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

/**
 * Demand-driven Slack token refresh. Slack refresh tokens rotate, so one
 * per-connector lock protects each single-use refresh token from parallel reuse.
 */
object SlackOAuthAccessTokenResolver {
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

    suspend fun resolveAccessToken(
        connector: SavedIntegrationConnector,
        vault: KeystoreSecretVault,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        if (!connector.usesOAuthTokens || connector.preset != BuiltInConnectorPreset.SLACK_WEB_API) {
            return Result.failure(IllegalArgumentException("This connector does not support Slack OAuth token resolution."))
        }
        if (connector.oauthClientId.isBlank()) {
            return Result.failure(IllegalStateException("Slack OAuth client ID is missing. Reconnect Slack."))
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
                    tokenType = "user",
                    expiresAtEpochMs = connector.oauthExpiresAtEpochMs,
                    refreshExpiresAtEpochMs = connector.oauthRefreshExpiresAtEpochMs,
                    grantedScopes = connector.oauthGrantedScopes,
                    hasRefreshToken = connector.oauthHasRefreshToken
                )
                val metadata = OAuthTokenVault.readMetadata(vault, connector.id, fallback)
                val accessToken = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                val refreshRequired = accessToken.isNullOrBlank() ||
                    shouldRefreshAccessToken(metadata.expiresAtEpochMs, resolutionNowEpochMs)

                if (!refreshRequired) return Result.success(accessToken!!)
                val accessTokenStillUsable = OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(
                    metadata.expiresAtEpochMs,
                    resolutionNowEpochMs
                )
                if (isRefreshTokenExpired(metadata.refreshExpiresAtEpochMs, resolutionNowEpochMs)) {
                    return if (!accessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(accessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("Slack refresh token expired after 30 days. Reconnect Slack."))
                    }
                }
                val refreshToken = OAuthTokenVault.readRefreshToken(vault, connector.id)?.trim()
                if (refreshToken.isNullOrBlank()) {
                    return if (!accessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(accessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("Slack refresh token is unavailable. Reconnect Slack."))
                    }
                }

                val refreshed = SlackOAuthClient.refreshAccessToken(connector.oauthClientId, refreshToken)
                    .getOrElse { error ->
                        return Result.failure(
                            if (error is OAuthReauthorizationRequiredException) error
                            else IllegalStateException("Slack token rotation failed temporarily. Retry the request; reconnect only if Slack revoked the authorization.")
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
                    return Result.failure(IllegalStateException("Rotated Slack credentials could not be verified in Android Keystore."))
                }
                val resolved = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                if (resolved.isNullOrBlank()) {
                    Result.failure(IllegalStateException("Slack access token is unavailable after refresh. Reconnect Slack."))
                } else Result.success(resolved)
            } finally {
                lock.unlock()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Slack OAuth credential resolution failed safely."))
        }
    }
}

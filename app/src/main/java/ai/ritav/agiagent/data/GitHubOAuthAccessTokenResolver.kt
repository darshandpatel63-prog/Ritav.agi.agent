package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.security.KeystoreSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves GitHub OAuth access tokens immediately before a connector request.
 *
 * Refresh is demand-driven rather than a background job: Ritav does not wake up or
 * contact GitHub just to refresh a credential when no API request is being made.
 * Per-connector mutexes prevent concurrent requests from racing a rotating refresh token.
 */
object GitHubOAuthAccessTokenResolver {
    const val REFRESH_EARLY_WINDOW_MS = 60_000L

    private val refreshLocks = ConcurrentHashMap<String, Mutex>()

    fun shouldRefreshAccessToken(expiresAtEpochMs: Long?, nowEpochMs: Long): Boolean {
        if (expiresAtEpochMs == null) return true
        val refreshThreshold = if (nowEpochMs > Long.MAX_VALUE - REFRESH_EARLY_WINDOW_MS) {
            Long.MAX_VALUE
        } else {
            nowEpochMs + REFRESH_EARLY_WINDOW_MS
        }
        return expiresAtEpochMs <= refreshThreshold
    }

    fun isRefreshTokenExpired(refreshExpiresAtEpochMs: Long?, nowEpochMs: Long): Boolean =
        refreshExpiresAtEpochMs != null && refreshExpiresAtEpochMs <= nowEpochMs

    suspend fun resolveAccessToken(
        connector: SavedIntegrationConnector,
        vault: KeystoreSecretVault,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        if (!connector.usesOAuthTokens || connector.preset != BuiltInConnectorPreset.GITHUB) {
            return Result.failure(IllegalArgumentException("This connector does not support GitHub OAuth token resolution."))
        }
        if (connector.oauthClientId.isBlank()) {
            return Result.failure(IllegalStateException("GitHub OAuth client configuration is missing. Reconnect the account."))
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
                val fallbackMetadata = OAuthTokenMetadata(
                    tokenType = "Bearer",
                    expiresAtEpochMs = connector.oauthExpiresAtEpochMs,
                    refreshExpiresAtEpochMs = connector.oauthRefreshExpiresAtEpochMs,
                    grantedScopes = connector.oauthGrantedScopes,
                    hasRefreshToken = connector.oauthHasRefreshToken
                )
                val metadata = OAuthTokenVault.readMetadata(vault, connector.id, fallbackMetadata)
                val currentAccessToken = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                val tokenNeedsRefresh = currentAccessToken.isNullOrBlank() ||
                    shouldRefreshAccessToken(metadata.expiresAtEpochMs, resolutionNowEpochMs)

                if (!tokenNeedsRefresh) return Result.success(currentAccessToken!!)
                val accessTokenStillUsable = OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(
                    metadata.expiresAtEpochMs,
                    resolutionNowEpochMs
                )
                if (isRefreshTokenExpired(metadata.refreshExpiresAtEpochMs, resolutionNowEpochMs)) {
                    return if (!currentAccessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(currentAccessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("GitHub refresh authorization has expired. Reconnect the account."))
                    }
                }

                val refreshToken = OAuthTokenVault.readRefreshToken(vault, connector.id)?.trim()
                if (refreshToken.isNullOrBlank()) {
                    return if (!currentAccessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(currentAccessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("GitHub access token is expired and no refresh token is available. Reconnect the account."))
                    }
                }

                val refreshedTokens = GitHubDeviceOAuth.refreshAccessToken(
                    connector.oauthClientId,
                    refreshToken
                ).getOrElse { error ->
                    return Result.failure(
                        if (error is OAuthReauthorizationRequiredException) error
                        else IllegalStateException("GitHub token refresh failed temporarily. Retry the request; reconnect only if GitHub revoked the authorization.")
                    )
                }

                OAuthTokenVault.store(
                    vault = vault,
                    connectorId = connector.id,
                    tokens = refreshedTokens,
                    previousRefreshToken = refreshToken,
                    nowEpochMs = System.currentTimeMillis(),
                    previousRefreshExpiresAtEpochMs = metadata.refreshExpiresAtEpochMs
                ).getOrElse {
                    return Result.failure(IllegalStateException("Refreshed GitHub credentials could not be verified in Android Keystore."))
                }

                val resolved = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                if (resolved.isNullOrBlank()) {
                    Result.failure(IllegalStateException("GitHub access token is unavailable after refresh. Reconnect the account."))
                } else {
                    Result.success(resolved)
                }
            } finally {
                lock.unlock()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(IllegalStateException("GitHub OAuth credential resolution failed safely."))
        }
    }
}

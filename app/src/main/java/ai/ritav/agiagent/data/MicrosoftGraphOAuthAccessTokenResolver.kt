package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.BuiltInConnectorPreset
import ai.ritav.agiagent.domain.SavedIntegrationConnector
import ai.ritav.agiagent.security.KeystoreSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

/** Demand-driven Microsoft Graph refresh; the lock protects rotating refresh tokens. */
object MicrosoftGraphOAuthAccessTokenResolver {
    const val REFRESH_EARLY_WINDOW_MS = 60_000L
    private val refreshLocks = ConcurrentHashMap<String, Mutex>()

    fun shouldRefreshAccessToken(expiresAtEpochMs: Long?, nowEpochMs: Long): Boolean {
        if (expiresAtEpochMs == null) return true
        val threshold = if (nowEpochMs > Long.MAX_VALUE - REFRESH_EARLY_WINDOW_MS) {
            Long.MAX_VALUE
        } else nowEpochMs + REFRESH_EARLY_WINDOW_MS
        return expiresAtEpochMs <= threshold
    }

    suspend fun resolveAccessToken(
        connector: SavedIntegrationConnector,
        vault: KeystoreSecretVault,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        if (!connector.usesOAuthTokens || connector.preset != BuiltInConnectorPreset.MICROSOFT_GRAPH) {
            return Result.failure(IllegalArgumentException("This connector does not support Microsoft Graph OAuth token resolution."))
        }
        if (connector.oauthClientId.isBlank()) {
            return Result.failure(IllegalStateException("Microsoft Application (client) ID is missing. Reconnect Microsoft Graph."))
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
                val hasUserReadGrant = metadata.grantedScopes.any {
                    it.equals(MicrosoftGraphDeviceOAuth.USER_READ_SCOPE, ignoreCase = true) ||
                        it.endsWith("/${MicrosoftGraphDeviceOAuth.USER_READ_SCOPE}", ignoreCase = true)
                }
                if (!hasUserReadGrant) {
                    return Result.failure(OAuthReauthorizationRequiredException("Microsoft Graph connector is missing the delegated User.Read grant. Reauthorize Microsoft Graph."))
                }
                val accessToken = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                if (!shouldRefreshAccessToken(metadata.expiresAtEpochMs, resolutionNowEpochMs) && !accessToken.isNullOrBlank()) {
                    return Result.success(accessToken)
                }
                val accessTokenStillUsable = OAuthAccessTokenResolverSupport.isAccessTokenStillUsable(
                    metadata.expiresAtEpochMs,
                    resolutionNowEpochMs
                )
                val refreshTokenExpired = metadata.refreshExpiresAtEpochMs?.let { it <= resolutionNowEpochMs } == true
                if (refreshTokenExpired) {
                    return if (!accessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(accessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("Microsoft refresh token has expired. Reconnect Microsoft Graph."))
                    }
                }
                val refreshToken = OAuthTokenVault.readRefreshToken(vault, connector.id)?.trim()
                if (refreshToken.isNullOrBlank()) {
                    return if (!accessToken.isNullOrBlank() && accessTokenStillUsable) {
                        Result.success(accessToken)
                    } else {
                        Result.failure(OAuthReauthorizationRequiredException("Microsoft refresh token is unavailable. Reconnect Microsoft Graph."))
                    }
                }
                val refreshed = MicrosoftGraphDeviceOAuth.refreshAccessToken(connector.oauthClientId, refreshToken)
                    .getOrElse { error ->
                        return Result.failure(
                            if (error is OAuthReauthorizationRequiredException) error
                            else IllegalStateException("Microsoft Graph token refresh failed temporarily. Retry the request; reconnect only if Microsoft revoked the authorization.")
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
                    return Result.failure(IllegalStateException("Rotated Microsoft credentials could not be verified in Android Keystore."))
                }
                val resolved = OAuthTokenVault.readAccessToken(vault, connector.id)?.trim()
                if (resolved.isNullOrBlank()) {
                    Result.failure(IllegalStateException("Microsoft Graph access token is unavailable after refresh. Reconnect the account."))
                } else Result.success(resolved)
            } finally {
                lock.unlock()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Microsoft Graph OAuth credential resolution failed safely."))
        }
    }
}

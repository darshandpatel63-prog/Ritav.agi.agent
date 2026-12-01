package ai.ritav.agiagent.data

import ai.ritav.agiagent.accessibility.AndroidAccessibilityPolicy
import ai.ritav.agiagent.domain.DiscoveredAndroidApp
import java.util.Locale

/**
 * Pure normalization for OS-visible Android launcher results.
 *
 * It does not enumerate packages itself and cannot widen Android package visibility.
 * PackageManager remains the source of candidates; this policy only filters, deduplicates,
 * bounds and formats those candidates for the UI and user-controlled app scope.
 */
data class LauncherAppCandidate(
    val appName: String,
    val packageName: String
)

object AndroidAppDiscoveryPolicy {
    const val MAX_DISCOVERED_APPS = 60
    private const val CONTROL_MODE = "OS Intent / Scoped Bridge"

    fun normalize(
        candidates: List<LauncherAppCandidate>,
        ownPackageName: String,
        limit: Int = MAX_DISCOVERED_APPS
    ): List<DiscoveredAndroidApp> {
        val boundedLimit = limit.coerceIn(0, MAX_DISCOVERED_APPS)
        if (boundedLimit == 0) return emptyList()

        val ownPackage = ownPackageName.trim()
        return candidates.asSequence()
            .map { candidate ->
                LauncherAppCandidate(
                    appName = candidate.appName.trim(),
                    packageName = candidate.packageName.trim()
                )
            }
            .filter { candidate ->
                candidate.packageName.isNotBlank() &&
                    candidate.packageName != ownPackage &&
                    AndroidAccessibilityPolicy.isValidAllowedPackage(candidate.packageName)
            }
            // Stable choice when PackageManager reports multiple launcher activities for one app.
            .sortedWith(
                compareBy<LauncherAppCandidate>(
                    { it.packageName.lowercase(Locale.ROOT) },
                    { it.appName.lowercase(Locale.ROOT) }
                )
            )
            .distinctBy { it.packageName }
            .take(boundedLimit)
            .map { candidate ->
                DiscoveredAndroidApp(
                    appName = candidate.appName.ifBlank { candidate.packageName },
                    packageName = candidate.packageName,
                    controlMode = CONTROL_MODE
                )
            }
            .sortedWith(
                compareBy<DiscoveredAndroidApp>(
                    { it.appName.lowercase(Locale.ROOT) },
                    { it.packageName }
                )
            )
            .toList()
    }
}

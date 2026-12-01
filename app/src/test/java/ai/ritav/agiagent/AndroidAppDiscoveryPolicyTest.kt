package ai.ritav.agiagent

import ai.ritav.agiagent.data.AndroidAppDiscoveryPolicy
import ai.ritav.agiagent.data.LauncherAppCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAppDiscoveryPolicyTest {

    @Test
    fun excludesOwnSystemMalformedAndEmptyPackageEntries() {
        val apps = AndroidAppDiscoveryPolicy.normalize(
            candidates = listOf(
                LauncherAppCandidate("Ritav", "ai.ritav.agiagent"),
                LauncherAppCandidate("Settings", "com.android.settings"),
                LauncherAppCandidate("Permissions", "com.android.permissioncontroller"),
                LauncherAppCandidate("Installer", "com.google.android.packageinstaller"),
                LauncherAppCandidate("Bad package", "not a package"),
                LauncherAppCandidate("Empty package", ""),
                LauncherAppCandidate("Reader", "com.example.reader")
            ),
            ownPackageName = "ai.ritav.agiagent"
        )

        assertEquals(listOf("com.example.reader"), apps.map { it.packageName })
    }

    @Test
    fun deduplicatesLauncherActivitiesAndUsesPackageAsBlankLabelFallback() {
        val apps = AndroidAppDiscoveryPolicy.normalize(
            candidates = listOf(
                LauncherAppCandidate("  ", "com.example.reader"),
                LauncherAppCandidate("Reader", "com.example.reader"),
                LauncherAppCandidate("Browser", "com.example.browser")
            ),
            ownPackageName = "ai.ritav.agiagent"
        )

        assertEquals(2, apps.size)
        assertEquals("com.example.reader", apps.first { it.packageName == "com.example.reader" }.appName)
        assertEquals("OS Intent / Scoped Bridge", apps.first().controlMode)
    }

    @Test
    fun resultsAreDeterministicallySortedAndBounded() {
        val candidates = (1..80).map { index ->
            LauncherAppCandidate(
                appName = "App %02d".format(index),
                packageName = "com.example.app%02d".format(index)
            )
        }.reversed()

        val apps = AndroidAppDiscoveryPolicy.normalize(
            candidates = candidates,
            ownPackageName = "ai.ritav.agiagent",
            limit = 500
        )

        assertEquals(AndroidAppDiscoveryPolicy.MAX_DISCOVERED_APPS, apps.size)
        assertEquals(apps.sortedBy { it.appName.lowercase() }.map { it.packageName }, apps.map { it.packageName })
    }

    @Test
    fun zeroOrNegativeLimitsReturnAnEmptyList() {
        val candidates = listOf(LauncherAppCandidate("Reader", "com.example.reader"))
        assertTrue(AndroidAppDiscoveryPolicy.normalize(candidates, "ai.ritav.agiagent", 0).isEmpty())
        assertTrue(AndroidAppDiscoveryPolicy.normalize(candidates, "ai.ritav.agiagent", -5).isEmpty())
    }
}

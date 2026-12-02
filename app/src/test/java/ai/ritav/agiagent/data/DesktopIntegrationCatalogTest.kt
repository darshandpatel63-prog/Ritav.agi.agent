package ai.ritav.agiagent.data

import ai.ritav.agiagent.domain.RemoteOsPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopIntegrationCatalogTest {
    @Test
    fun desktopPlatformsHaveUniqueNamedQuickLaunchTargets() {
        listOf(RemoteOsPlatform.WINDOWS, RemoteOsPlatform.MACOS, RemoteOsPlatform.LINUX).forEach { platform ->
            val presets = DesktopIntegrationCatalog.forPlatform(platform)
            assertTrue("$platform should have desktop presets", presets.isNotEmpty())
            assertEquals("Preset ids must be unique", presets.size, presets.map { it.id }.distinct().size)
            presets.forEach { preset ->
                val target = preset.targetFor(platform)
                assertFalse(target.isNullOrBlank())
                assertTrue("Launch targets must not contain control characters", target!!.none { it.isISOControl() })
            }
        }
    }

    @Test
    fun iosDoesNotShowDesktopOnlyTools() {
        assertTrue(DesktopIntegrationCatalog.forPlatform(RemoteOsPlatform.IOS).isEmpty())
        assertNull(DesktopIntegrationCatalog.find("not-a-real-tool"))
    }

    @Test
    fun catalogCoversAllDesktopIntegrationCategories() {
        DesktopIntegrationCategory.entries.forEach { category ->
            assertTrue("Missing category $category", DesktopIntegrationCatalog.presets.any { it.category == category })
        }
        assertEquals("Code.exe", DesktopIntegrationCatalog.find("vscode")?.targetFor(RemoteOsPlatform.WINDOWS))
        assertEquals("Unity Hub.exe", DesktopIntegrationCatalog.find("unity")?.targetFor(RemoteOsPlatform.WINDOWS))
        assertEquals("pycharm64.exe", DesktopIntegrationCatalog.find("pycharm")?.targetFor(RemoteOsPlatform.WINDOWS))
        assertEquals("webstorm", DesktopIntegrationCatalog.find("webstorm")?.targetFor(RemoteOsPlatform.LINUX))
        assertEquals("rider64.exe", DesktopIntegrationCatalog.find("rider")?.targetFor(RemoteOsPlatform.WINDOWS))
        assertEquals("Postman.exe", DesktopIntegrationCatalog.find("postman")?.targetFor(RemoteOsPlatform.WINDOWS))
        assertEquals("insomnia", DesktopIntegrationCatalog.find("insomnia")?.targetFor(RemoteOsPlatform.LINUX))
        assertNotNull(DesktopIntegrationCatalog.find("vscode"))
        assertNotNull(DesktopIntegrationCatalog.find("blender"))
        assertNotNull(DesktopIntegrationCatalog.find("inkscape"))
        assertNotNull(DesktopIntegrationCatalog.find("audacity"))
        assertNotNull(DesktopIntegrationCatalog.find("obs-studio"))
        assertNotNull(DesktopIntegrationCatalog.find("postman"))
        assertNotNull(DesktopIntegrationCatalog.find("insomnia"))
        assertNotNull(DesktopIntegrationCatalog.find("unity"))
        assertNotNull(DesktopIntegrationCatalog.find("steam"))
        assertEquals("IDE", DesktopIntegrationCategory.IDE.name)
    }
}

package ai.ritav.agiagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopHostAdapterPolicyTest {

    @Test
    fun absentAndEmptyManifestRemainDifferent() {
        assertNull(DesktopHostAdapterPolicy.parseManifest(null))
        assertEquals(emptyList<ai.ritav.agiagent.domain.RemoteHostAdapterInfo>(), DesktopHostAdapterPolicy.parseManifest("[]"))
    }

    @Test
    fun onlyKnownWellFormedAdaptersAreAccepted() {
        val manifest = """
            [
              {"id":"blender","displayName":"Blender","version":"4.5.0"},
              {"id":"vscode","displayName":"Visual Studio Code","version":"1.100.0"},
              {"id":"steam","displayName":"Steam","version":"1.11.0"},
              {"id":"unknown","displayName":"Unknown App","version":"1.0"},
              {"id":"unity","displayName":"","version":"1"}
            ]
        """.trimIndent()
        val parsed = DesktopHostAdapterPolicy.parseManifest(manifest)
        assertEquals(listOf("blender", "vscode", "steam"), parsed?.map { it.id })
    }

    @Test
    fun duplicateIdsAreCollapsed() {
        val rows = listOf("vscode", "blender", "vscode", "blender").joinToString(",") { id ->
            """{"id":"$id","displayName":"$id","version":"1"}"""
        }
        val parsed = DesktopHostAdapterPolicy.parseManifest("[$rows]")
        assertEquals(listOf("vscode", "blender"), parsed?.map { it.id })
    }

    @Test
    fun malformedNonArrayManifestFailsClosed() {
        assertNull(DesktopHostAdapterPolicy.parseManifest("""{"id":"blender"}"""))
        assertNull(DesktopHostAdapterPolicy.parseManifest("not-json"))
    }
}

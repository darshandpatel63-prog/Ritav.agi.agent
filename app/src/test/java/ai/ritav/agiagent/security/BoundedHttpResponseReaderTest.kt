package ai.ritav.agiagent.security

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedHttpResponseReaderTest {
    @Test
    fun readsSmallUtf8Response() {
        val body = "Ritav ✓".toResponseBody("text/plain; charset=utf-8".toMediaType())
        assertEquals("Ritav ✓", BoundedHttpResponseReader.readUtf8(body, 64))
    }

    @Test
    fun rejectsDeclaredOversizedBodyBeforeReading() {
        val body = "123456789".toResponseBody("text/plain".toMediaType())
        assertThrows(java.io.IOException::class.java) {
            BoundedHttpResponseReader.readUtf8(body, 8)
        }
    }

    @Test
    fun rejectsUnknownLengthOversizedBodyAfterOnlyLimitPlusOneProbe() {
        val body = UnknownLengthBody(ByteArray(64 * 1024) { 'x'.code.toByte() })
        assertThrows(java.io.IOException::class.java) {
            BoundedHttpResponseReader.readUtf8(body, 1024)
        }
    }

    @Test
    fun rejectsInvalidLimits() {
        assertThrows(IllegalArgumentException::class.java) {
            BoundedHttpResponseReader.readUtf8(null, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BoundedHttpResponseReader.readUtf8(null, 4 * 1024 * 1024 + 1)
        }
    }

    private class UnknownLengthBody(private val bytes: ByteArray) : ResponseBody() {
        override fun contentType() = "application/octet-stream".toMediaType()
        override fun contentLength(): Long = -1L
        override fun source(): BufferedSource = Buffer().write(bytes)
    }
}

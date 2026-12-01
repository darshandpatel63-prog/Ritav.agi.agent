package ai.ritav.agiagent.security

import okhttp3.ResponseBody
import java.io.IOException
import java.nio.charset.Charset

/**
 * Reads an HTTP body without trusting Content-Length.
 *
 * The reader asks Okio for at most limit + 1 bytes. Unknown-length and chunked
 * bodies therefore cannot be fully materialized before the size check.
 */
internal object BoundedHttpResponseReader {
    fun readUtf8(body: ResponseBody?, maxBytes: Int): String {
        require(maxBytes in 1..4_194_304) { "HTTP body limit must be between 1 byte and 4 MiB." }
        if (body == null) return ""

        val declaredLength = body.contentLength()
        if (declaredLength > maxBytes.toLong()) {
            throw IOException("HTTP response exceeds the $maxBytes-byte limit.")
        }

        val source = body.source()
        source.request(maxBytes.toLong() + 1L)
        if (source.buffer.size > maxBytes.toLong()) {
            throw IOException("HTTP response exceeds the $maxBytes-byte limit.")
        }

        val charset: Charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        return source.readString(charset)
    }
}

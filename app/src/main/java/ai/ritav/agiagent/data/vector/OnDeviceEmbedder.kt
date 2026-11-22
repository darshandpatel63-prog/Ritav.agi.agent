package ai.ritav.agiagent.data.vector

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 100% On-Device 128-Dimensional Semantic + Subword + Concept Embedder.
 * - Zero cloud calls, zero external model download required, executes in < 1ms on mobile CPU.
 * - Combines:
 *   [0..31]   Curated Semantic Concept Buckets (synonym/intent awareness across domains)
 *   [32..95]  Signed Feature-Hashed Word Tokens (topical precision)
 *   [96..127] Character 3-gram & 4-gram Subword Projections (multilingual, typo & morphology resilience)
 * - Outputs L2-normalized 128-dim FloatArray serialized as compact 512-byte little-endian SQLite BLOB.
 */
object OnDeviceEmbedder {
    const val DIMENSIONS = 128

    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
        "have", "has", "had", "not", "but", "you", "your", "our", "their", "into",
        "about", "can", "will", "just", "should", "would", "could", "what", "when",
        "where", "which", "how", "who", "all", "any", "each", "more", "most", "some"
    )

    // 24 Semantic Concept Clusters -> mapped into dims 0..31 for genuine cross-word semantic recall
    private val conceptClusters: List<Pair<Int, Set<String>>> = listOf(
        0 to setOf("code", "kotlin", "rust", "python", "gradle", "compile", "build", "bug", "debug", "refactor", "api", "sdk", "git", "github", "commit"),
        1 to setOf("ui", "ux", "design", "glass", "theme", "color", "font", "layout", "screen", "animation", "3d", "splash", "icon", "avatar", "card", "dock"),
        2 to setOf("security", "safe", "firewall", "otp", "password", "secret", "encrypt", "keystore", "privacy", "zero", "trust", "ssrf", "permission", "block"),
        3 to setOf("local", "offline", "device", "room", "sqlite", "storage", "cpu", "gpu", "npu", "tpu", "free", "cost", "budget", "zero-cost"),
        4 to setOf("agent", "ceo", "team", "squad", "factory", "delegate", "role", "coord", "orchestrate", "spawn", "worker", "specialist"),
        5 to setOf("graph", "node", "wire", "port", "connect", "disconnect", "cut", "scissors", "marquee", "frame", "minimap", "canvas", "blueprint"),
        6 to setOf("chat", "message", "group", "thread", "reply", "mention", "talk", "conversation", "prompt", "instruction"),
        7 to setOf("memory", "vector", "remember", "recall", "learn", "knowledge", "context", "embedding", "semantic", "history", "skill", "preference"),
        8 to setOf("prefer", "always", "never", "style", "favorite", "habit", "rule", "personal", "owner", "profile", "tone", "concise", "detail"),
        9 to setOf("language", "gujarati", "hindi", "english", "translate", "locale", "rtl", "arabic", "spanish", "french", "japanese", "world"),
        10 to setOf("schedule", "sleep", "timer", "resume", "checkpoint", "24x7", "night", "cron", "background", "queue", "task", "pipeline"),
        11 to setOf("battery", "thermal", "heat", "temp", "governor", "throttle", "ram", "performance", "smooth", "120hz", "fps"),
        12 to setOf("sensor", "gyro", "gyroscope", "accelerometer", "tilt", "shake", "gesture", "swipe", "parallax", "haptic"),
        13 to setOf("browser", "website", "url", "web", "app", "android", "connector", "click", "navigate", "upload", "download", "publish"),
        14 to setOf("approval", "consent", "allow", "deny", "confirm", "verify", "audit", "governance", "policy", "override"),
        15 to setOf("byok", "openai", "anthropic", "claude", "groq", "ollama", "llama", "openrouter", "model", "provider", "key", "token"),
        16 to setOf("video", "audio", "image", "photo", "camera", "voice", "music", "media", "render", "creative", "art"),
        17 to setOf("game", "play", "coplay", "arcade", "score", "level", "strategy", "fun"),
        18 to setOf("finance", "bank", "card", "upi", "payment", "money", "rupee", "dollar", "invoice", "billing"),
        19 to setOf("research", "analyze", "plan", "roadmap", "phase", "blueprint", "architecture", "spec", "doc", "summary"),
        20 to setOf("test", "qa", "review", "check", "validate", "lint", "release", "apk", "aab", "workflow", "action"),
        21 to setOf("export", "import", "clone", "copy", "backup", "restore", "bridge", "project", "isolate"),
        22 to setOf("windows", "macos", "linux", "desktop", "tablet", "foldable", "pixel", "phone", "responsive", "adaptive"),
        23 to setOf("cute", "spirit", "ritavino", "kawaii", "smile", "cheer", "blush", "pet", "expression", "happy")
    )

    fun embed(text: String): FloatArray {
        val vec = FloatArray(DIMENSIONS)
        val normalized = text.lowercase()
        val tokens = tokenize(normalized)
        if (tokens.isEmpty()) {
            vec[0] = 1f
            return vec
        }

        // 1. Semantic Concept Clusters (dims 0..31, weighted strongly for intent recall)
        val tokenSet = tokens.toSet()
        for ((clusterIdx, keywords) in conceptClusters) {
            var hits = 0
            for (tok in tokenSet) {
                if (tok in keywords || keywords.any { kw -> kw.length >= 4 && (tok.startsWith(kw) || kw.startsWith(tok)) }) {
                    hits++
                }
            }
            if (hits > 0) {
                val boost = 1.65f * sqrt(hits.toFloat())
                vec[clusterIdx] += boost
                // Cross-link pair in upper semantic band 24..31 for smoother cluster interpolation
                vec[24 + (clusterIdx % 8)] += boost * 0.45f
            }
        }

        // 2. Signed Word Token Feature Hashing (dims 32..95)
        for (tok in tokens) {
            if (tok.length <= 2 || tok in stopWords) continue
            val stem = lightStem(tok)
            val h1 = fnv1a(stem)
            val dim1 = 32 + (h1.and(0x7FFFFFFF) % 64)
            val sign1 = if ((h1 and 1) == 0) 1f else -1f
            vec[dim1] += sign1 * 1.15f

            val h2 = fnv1a("$stem#2")
            val dim2 = 32 + (h2.and(0x7FFFFFFF) % 64)
            val sign2 = if ((h2 and 1) == 0) 1f else -1f
            vec[dim2] += sign2 * 0.65f
        }

        // 3. Character 3-gram & 4-gram Subword Projections (dims 96..127)
        val compact = tokens.joinToString("_")
        if (compact.length >= 3) {
            for (i in 0..(compact.length - 3)) {
                val tri = compact.substring(i, i + 3)
                val h = fnv1a(tri)
                val dim = 96 + (h.and(0x7FFFFFFF) % 32)
                val sign = if ((h and 1) == 0) 1f else -1f
                vec[dim] += sign * 0.32f
            }
        }
        if (compact.length >= 4) {
            for (i in 0..(compact.length - 4) step 2) {
                val quad = compact.substring(i, i + 4)
                val h = fnv1a(quad)
                val dim = 96 + (h.and(0x7FFFFFFF) % 32)
                val sign = if ((h and 1) == 0) 1f else -1f
                vec[dim] += sign * 0.28f
            }
        }

        return l2Normalize(vec)
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        val len = minOf(a.size, b.size)
        var dot = 0f
        for (i in 0 until len) {
            dot += a[i] * b[i]
        }
        return dot.coerceIn(-1f, 1f)
    }

    fun lexicalOverlapScore(queryText: String, docText: String): Float {
        val qTokens = tokenize(queryText.lowercase()).filter { it.length > 2 && it !in stopWords }.map(::lightStem).toSet()
        if (qTokens.isEmpty()) return 0f
        val dTokens = tokenize(docText.lowercase()).filter { it.length > 2 }.map(::lightStem).toSet()
        if (dTokens.isEmpty()) return 0f
        var matches = 0f
        for (qt in qTokens) {
            if (qt in dTokens) {
                matches += 1f
            } else if (dTokens.any { dt -> dt.contains(qt) || qt.contains(dt) }) {
                matches += 0.6f
            }
        }
        return (matches / qTokens.size.toFloat()).coerceIn(0f, 1f)
    }

    fun hybridRelevanceScore(
        queryText: String,
        queryVec: FloatArray,
        docText: String,
        docVec: FloatArray,
        trustZone: String,
        isPinned: Boolean,
        confidence: Float,
        lastAccessedAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Triple<Float, Float, Float> {
        val cos = cosineSimilarity(queryVec, docVec).coerceAtLeast(0f)
        val lex = lexicalOverlapScore(queryText, docText)
        val trustWeight = when (trustZone) {
            "ACTIVE", "VERIFIED" -> 1.0f
            "VALIDATED" -> 0.96f
            "CANDIDATE" -> 0.88f
            else -> 0.78f
        }
        val ageDays = ((nowMs - lastAccessedAtMs).coerceAtLeast(0L) / 86_400_000.0).toFloat()
        val recencyBonus = (0.04f * exp(-ageDays / 30f))
        val pinBonus = if (isPinned) 0.08f else 0f
        val raw = (0.68f * cos + 0.24f * lex) * trustWeight * (0.75f + 0.25f * confidence.coerceIn(0f, 1f)) + pinBonus + recencyBonus
        return Triple(raw.coerceIn(0f, 1f), cos, lex)
    }

    fun packFloatArray(vec: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in vec) buf.putFloat(v)
        return buf.array()
    }

    fun unpackFloatArray(blob: ByteArray): FloatArray {
        val count = blob.size / 4
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(count) { buf.float }
    }

    private fun tokenize(text: String): List<String> {
        return text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    }

    private fun lightStem(word: String): String {
        return when {
            word.length > 5 && word.endsWith("ing") -> word.dropLast(3)
            word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
            word.length > 4 && word.endsWith("ed") -> word.dropLast(2)
            word.length > 4 && word.endsWith("es") -> word.dropLast(2)
            word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
            else -> word
        }
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0f
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm < 1e-6f) return vec
        for (i in vec.indices) vec[i] /= norm
        return vec
    }

    private fun fnv1a(str: String): Int {
        var hash = 0x811C9DC5.toInt()
        for (ch in str) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return hash
    }
}

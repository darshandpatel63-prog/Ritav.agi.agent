package ai.ritav.agiagent.data.vector

import ai.ritav.agiagent.security.SecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

data class VectorSearchResponse(
    val hits: List<VectorSearchHit>,
    val matchingPreferences: List<UserPreferenceContextEntity>,
    val latencyMs: Float
)

data class VectorStoreOutcome(
    val stored: Boolean,
    val message: String,
    val deduplicated: Boolean = false,
    val memoryId: String? = null
)

/**
 * 100% On-Device Local Vector Memory Repository backed by Room SQLite.
 * Enforces Zero-Trust Sensitive-Info Firewall BEFORE writing any vector so OTPs, cards,
 * passwords, and private API keys never enter long-term vector embeddings.
 */
class LocalVectorMemoryRepository(
    private val dao: VectorMemoryDao
) {
    fun observeAllMemories(): Flow<List<VectorMemoryEntity>> = dao.observeAllMemories()

    fun observePreferences(): Flow<List<UserPreferenceContextEntity>> = dao.observePreferences()

    suspend fun seedInitialVectorsIfEmpty(defaultProjectId: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (dao.countMemories() == 0) {
            val seeds = listOf(
                Triple(
                    "Zero-Cost Local-First Architecture",
                    "All AI agent reasoning, vector memory, SQLite persistence, and compute must run on the user's local device CPU/GPU/NPU with zero developer cloud database cost.",
                    "PREFERENCE|VERIFIED|local,zero-cost,room,offline,architecture"
                ),
                Triple(
                    "Blueprint Visual Wiring Rules",
                    "Agents connect via typed directional ports (Task, Message, Data, File, Approval, Output). Mismatched ports are rejected; dragging nodes preserves logical wires.",
                    "PROCEDURAL|VERIFIED|blueprint,graph,wire,ports,drag"
                ),
                Triple(
                    "Sensitive-Info & Finance Zero-Trust Firewall",
                    "Never store, forward, or transmit OTP codes, credit/debit card numbers, CVV, bank credentials, or raw API keys across chat, connectors, or memory.",
                    "SEMANTIC|ACTIVE|security,firewall,privacy,otp,cards,keys"
                ),
                Triple(
                    "Pro-Max Spatial Glass UI Craft",
                    "Maintain Obsidian Spatial Atelier visuals with translucent specular glass cards, floating pill dock, 48dp touch targets, adaptive tablet rail, and Reduced Motion support.",
                    "PROCEDURAL|VERIFIED|ui,ux,glass,spatial,design,theme,accessibility"
                ),
                Triple(
                    "Multi-Platform GitHub Actions Release Pipeline",
                    "Build Android APK/AAB (debug/release) and Windows/macOS/Linux/Web targets selectively via interactive workflow_dispatch checkboxes.",
                    "PROCEDURAL|VALIDATED|github,actions,ci,release,apk,aab,desktop"
                ),
                Triple(
                    "Project Isolation & Explicit Bridges",
                    "Projects remain strictly isolated by default. Cross-project sharing requires an explicit, scoped Bridge with purpose and expiry.",
                    "SEMANTIC|VERIFIED|project,isolation,bridge,governance,security"
                )
            )

            val entities = seeds.mapIndexed { idx, (title, content, meta) ->
                val parts = meta.split("|")
                val embedVec = OnDeviceEmbedder.embed("$title $content ${parts[2]}")
                VectorMemoryEntity(
                    id = "vec_seed_$idx",
                    projectId = defaultProjectId,
                    agentId = null,
                    memoryClass = parts[0],
                    trustZone = parts[1],
                    title = title,
                    content = content,
                    tags = parts[2],
                    embeddingBlob = OnDeviceEmbedder.packFloatArray(embedVec),
                    confidence = 0.96f,
                    evidenceCount = 3 + idx,
                    isPinned = idx < 2,
                    isQuarantined = false,
                    expiresAtMs = null,
                    createdAtMs = now - (idx * 3_600_000L),
                    lastAccessedAtMs = now - (idx * 600_000L)
                )
            }
            dao.upsertMemories(entities)
        }

        if (dao.countPreferences() == 0) {
            val prefSeeds = listOf(
                Triple("PRIVACY", "Compute & Storage Policy", "100% On-Device CPU/GPU/NPU & local Room storage (₹0/$0 cloud database usage)."),
                Triple("STYLE", "UI / UX Aesthetic", "Premium Pro-Max Spatial Glass with smooth 3D live animations and cute interactive Ritavino avatars."),
                Triple("LANGUAGE", "Default & World Languages", "English default with instant switching across 138 Google-supported world languages."),
                Triple("WORKFLOW", "Iterative Craft Discipline", "Plan phase-by-phase in depth, preserve Blueprint v2.1 contracts, and verify every build cleanly.")
            )
            val prefEntities = prefSeeds.mapIndexed { idx, (cat, key, value) ->
                val vec = OnDeviceEmbedder.embed("$cat $key $value")
                UserPreferenceContextEntity(
                    id = "pref_seed_$idx",
                    category = cat,
                    keyName = key,
                    valueText = value,
                    embeddingBlob = OnDeviceEmbedder.packFloatArray(vec),
                    isPinned = true,
                    updatedAtMs = now - (idx * 1_800_000L)
                )
            }
            dao.upsertPreferences(prefEntities)
        }
    }

    suspend fun storeMemory(
        projectId: String,
        agentId: String?,
        memoryClass: String,
        trustZone: String,
        title: String,
        content: String,
        tags: String = "",
        isPinned: Boolean = false,
        confidence: Float = 0.90f,
        expiresAtMs: Long? = null
    ): VectorStoreOutcome = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isBlank() || cleanContent.isBlank()) {
            return@withContext VectorStoreOutcome(false, "Title and content are required.")
        }

        // Zero-Trust Firewall before embedding into local SQLite vector store
        val firewall = SecurityEngine.inspectOutboundText("$cleanTitle $cleanContent")
        if (!firewall.allowed) {
            return@withContext VectorStoreOutcome(
                stored = false,
                message = "Firewall blocked sensitive data from Vector Memory (${firewall.matchedRule})."
            )
        }

        val now = System.currentTimeMillis()
        val fullText = "$cleanTitle $cleanContent $tags"
        val newVec = OnDeviceEmbedder.embed(fullText)

        // Check near-duplicate within same project/agent scope to consolidate & strengthen evidence!
        val existing = dao.getScopedCandidates(projectId, agentId, includeQuarantined = false)
        val duplicate = existing.firstOrNull { candidate ->
            val sim = OnDeviceEmbedder.cosineSimilarity(newVec, OnDeviceEmbedder.unpackFloatArray(candidate.embeddingBlob))
            sim >= 0.89f && candidate.memoryClass == memoryClass
        }

        if (duplicate != null) {
            val promotedZone = when (duplicate.trustZone) {
                "RAW_SOURCE", "OBSERVED" -> "CANDIDATE"
                "CANDIDATE" -> "VALIDATED"
                "VALIDATED" -> "VERIFIED"
                else -> duplicate.trustZone
            }
            dao.upsertMemory(
                duplicate.copy(
                    content = if (cleanContent.length > duplicate.content.length) cleanContent else duplicate.content,
                    evidenceCount = duplicate.evidenceCount + 1,
                    confidence = (duplicate.confidence + 0.03f).coerceAtMost(0.99f),
                    trustZone = promotedZone,
                    lastAccessedAtMs = now
                )
            )
            return@withContext VectorStoreOutcome(
                stored = true,
                deduplicated = true,
                message = "Reinforced existing vector '${duplicate.title}' (evidence #${duplicate.evidenceCount + 1}, $promotedZone).",
                memoryId = duplicate.id
            )
        }

        val entity = VectorMemoryEntity(
            id = "vec_${UUID.randomUUID().toString().take(8)}",
            projectId = projectId,
            agentId = agentId,
            memoryClass = memoryClass,
            trustZone = trustZone,
            title = cleanTitle,
            content = cleanContent,
            tags = tags.trim().ifBlank { deriveAutoTags(fullText) },
            embeddingBlob = OnDeviceEmbedder.packFloatArray(newVec),
            confidence = confidence.coerceIn(0.4f, 0.99f),
            evidenceCount = 1,
            isPinned = isPinned,
            isQuarantined = false,
            expiresAtMs = expiresAtMs,
            createdAtMs = now,
            lastAccessedAtMs = now
        )
        dao.upsertMemory(entity)
        VectorStoreOutcome(
            stored = true,
            message = "Indexed 128-dim vector '${entity.title}' locally in Room SQLite.",
            memoryId = entity.id
        )
    }

    suspend fun semanticSearch(
        query: String,
        projectId: String? = null,
        agentId: String? = null,
        includeQuarantined: Boolean = false,
        topK: Int = 6,
        minScore: Float = 0.14f
    ): VectorSearchResponse = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val now = System.currentTimeMillis()
        dao.purgeExpired(now)

        val candidates = if (projectId != null) {
            dao.getScopedCandidates(projectId, agentId, includeQuarantined)
        } else {
            dao.getAllCandidates(includeQuarantined)
        }

        val allPrefs = dao.getAllPreferences()
        val cleanQuery = query.trim()

        if (cleanQuery.isBlank()) {
            val defaultHits = candidates
                .sortedWith(compareByDescending<VectorMemoryEntity> { it.isPinned }.thenByDescending { it.lastAccessedAtMs })
                .take(topK)
                .map { VectorSearchHit(it, 1.0f, 1.0f, 1.0f, if (it.isPinned) "Pinned Memory" else "Recent Local Vector") }
            val elapsed = (System.nanoTime() - startNs) / 1_000_000f
            return@withContext VectorSearchResponse(defaultHits, allPrefs.take(4), elapsed)
        }

        val qVec = OnDeviceEmbedder.embed(cleanQuery)
        val scored = candidates.mapNotNull { entity ->
            val docVec = OnDeviceEmbedder.unpackFloatArray(entity.embeddingBlob)
            val docText = "${entity.title} ${entity.content} ${entity.tags}"
            val (hybrid, cos, lex) = OnDeviceEmbedder.hybridRelevanceScore(
                queryText = cleanQuery,
                queryVec = qVec,
                docText = docText,
                docVec = docVec,
                trustZone = entity.trustZone,
                isPinned = entity.isPinned,
                confidence = entity.confidence,
                lastAccessedAtMs = entity.lastAccessedAtMs,
                nowMs = now
            )
            if (hybrid < minScore) return@mapNotNull null
            val reason = when {
                lex >= 0.45f && cos >= 0.45f -> "Strong Semantic + Keyword Match"
                cos >= 0.40f -> "Semantic Concept Match"
                entity.isPinned -> "Pinned Context Match"
                else -> "Contextual Similarity"
            }
            VectorSearchHit(entity, hybrid, cos, lex, reason)
        }
            .sortedByDescending { it.hybridScore }
            .take(topK)

        if (scored.isNotEmpty()) {
            dao.markAccessed(scored.map { it.entity.id }, now)
        }

        val matchingPrefs = allPrefs
            .map { pref ->
                val pVec = OnDeviceEmbedder.unpackFloatArray(pref.embeddingBlob)
                val score = OnDeviceEmbedder.cosineSimilarity(qVec, pVec) + if (pref.isPinned) 0.20f else 0f
                pref to score
            }
            .filter { it.second >= 0.24f || it.first.isPinned }
            .sortedByDescending { it.second }
            .take(3)
            .map { it.first }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
        VectorSearchResponse(scored, matchingPrefs, elapsedMs)
    }

    /**
     * Automatic Continuous Learning Pipeline (Blueprint §40):
     * Detects explicit user preferences or reusable technical takeaways from chat
     * and indexes them into local Room Vector DB after Firewall verification.
     */
    suspend fun autoLearnFromInteraction(
        projectId: String,
        agentId: String,
        userMessage: String
    ): String? = withContext(Dispatchers.IO) {
        val text = userMessage.trim()
        if (text.length < 14) return@withContext null
        val lower = text.lowercase()
        val isPreferenceSignal = listOf(
            "i prefer", "always use", "remember that", "remember my", "my preference",
            "please always", "never use", "i like ", "keep it ", "default to"
        ).any { it in lower }

        if (isPreferenceSignal) {
            val firewall = SecurityEngine.inspectOutboundText(text)
            if (!firewall.allowed) return@withContext null

            val title = "User Preference: ${text.take(38)}"
            upsertUserPreference(
                category = "PERSONAL_FACT",
                keyName = text.take(34),
                valueText = text,
                isPinned = true
            )
            storeMemory(
                projectId = projectId,
                agentId = null,
                memoryClass = "PREFERENCE",
                trustZone = "VALIDATED",
                title = title,
                content = text,
                tags = "preference,auto-learned,personal",
                isPinned = true,
                confidence = 0.92f
            )
            return@withContext title
        }

        // Capture substantive procedural/task context as private agent episodic memory
        if (text.length >= 42) {
            val outcome = storeMemory(
                projectId = projectId,
                agentId = agentId,
                memoryClass = "EPISODIC",
                trustZone = "CANDIDATE",
                title = "Context: ${text.take(40)}",
                content = text,
                tags = deriveAutoTags(text),
                isPinned = false,
                confidence = 0.80f
            )
            if (outcome.stored) return@withContext "Context: ${text.take(32)}"
        }
        null
    }

    suspend fun upsertUserPreference(
        category: String,
        keyName: String,
        valueText: String,
        isPinned: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        if (keyName.isBlank() || valueText.isBlank()) return@withContext false
        if (!SecurityEngine.inspectOutboundText("$keyName $valueText").allowed) return@withContext false
        val vec = OnDeviceEmbedder.embed("$category $keyName $valueText")
        dao.upsertPreference(
            UserPreferenceContextEntity(
                id = "pref_${UUID.randomUUID().toString().take(8)}",
                category = category,
                keyName = keyName.trim(),
                valueText = valueText.trim(),
                embeddingBlob = OnDeviceEmbedder.packFloatArray(vec),
                isPinned = isPinned,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        true
    }

    suspend fun deleteUserPreference(id: String) = withContext(Dispatchers.IO) {
        dao.deletePreferenceById(id)
    }

    suspend fun togglePin(id: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setPinned(id, pinned)
    }

    suspend fun toggleQuarantine(id: String, quarantined: Boolean) = withContext(Dispatchers.IO) {
        dao.setQuarantined(id, quarantined)
    }

    suspend fun promoteTrustZone(entity: VectorMemoryEntity) = withContext(Dispatchers.IO) {
        val next = when (entity.trustZone) {
            "RAW_SOURCE" -> "OBSERVED"
            "OBSERVED" -> "CANDIDATE"
            "CANDIDATE" -> "VALIDATED"
            "VALIDATED" -> "VERIFIED"
            "VERIFIED" -> "ACTIVE"
            else -> "ACTIVE"
        }
        dao.updateTrustZone(entity.id, next, (entity.confidence + 0.04f).coerceAtMost(0.99f))
    }

    suspend fun deleteMemory(id: String) = withContext(Dispatchers.IO) {
        dao.deleteMemoryById(id)
    }

    suspend fun deleteMemoriesByIds(ids: List<String>) = withContext(Dispatchers.IO) {
        ids.forEach { dao.deleteMemoryById(it) }
    }

    private fun deriveAutoTags(text: String): String {
        val words = text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 4 }
            .distinct()
            .take(5)
        return words.joinToString(",")
    }
}

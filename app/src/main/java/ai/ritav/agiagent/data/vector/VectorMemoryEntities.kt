package ai.ritav.agiagent.data.vector

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room SQLite Entity storing 128-dim L2-normalized Float32 embeddings as BLOBs
 * for 100% on-device long-term agent memory & semantic retrieval (zero cloud cost).
 *
 * Isolation invariant (Blueprint §67):
 * - When agentId != null: strictly private to that agent's independent mind inside projectId.
 * - When agentId == null: shared verified project knowledge / user preference context inside projectId.
 */
@Entity(
    tableName = "vector_memories",
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["agentId"]),
        Index(value = ["memoryClass"]),
        Index(value = ["isQuarantined"])
    ]
)
data class VectorMemoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val agentId: String?,
    val memoryClass: String, // EPISODIC, SEMANTIC, PROCEDURAL, PREFERENCE
    val trustZone: String,   // RAW_SOURCE, OBSERVED, CANDIDATE, VALIDATED, VERIFIED, ACTIVE
    val title: String,
    val content: String,
    val tags: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val embeddingBlob: ByteArray,
    val confidence: Float,
    val evidenceCount: Int,
    val isPinned: Boolean,
    val isQuarantined: Boolean,
    val expiresAtMs: Long?,
    val createdAtMs: Long,
    val lastAccessedAtMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VectorMemoryEntity) return false
        return id == other.id &&
            projectId == other.projectId &&
            agentId == other.agentId &&
            memoryClass == other.memoryClass &&
            trustZone == other.trustZone &&
            title == other.title &&
            content == other.content &&
            tags == other.tags &&
            embeddingBlob.contentEquals(other.embeddingBlob) &&
            confidence == other.confidence &&
            evidenceCount == other.evidenceCount &&
            isPinned == other.isPinned &&
            isQuarantined == other.isQuarantined &&
            expiresAtMs == other.expiresAtMs &&
            createdAtMs == other.createdAtMs &&
            lastAccessedAtMs == other.lastAccessedAtMs
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + projectId.hashCode()
        result = 31 * result + (agentId?.hashCode() ?: 0)
        result = 31 * result + title.hashCode()
        result = 31 * result + embeddingBlob.contentHashCode()
        result = 31 * result + isPinned.hashCode()
        result = 31 * result + isQuarantined.hashCode()
        return result
    }
}

/**
 * Room SQLite Entity storing persistent user preferences, personal style, workflow rules,
 * and pinned facts retrieved automatically into local agent context.
 */
@Entity(
    tableName = "user_preferences_context",
    indices = [Index(value = ["category"])]
)
data class UserPreferenceContextEntity(
    @PrimaryKey val id: String,
    val category: String, // STYLE, WORKFLOW, LANGUAGE, PRIVACY, PERSONAL_FACT
    val keyName: String,
    val valueText: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val embeddingBlob: ByteArray,
    val isPinned: Boolean,
    val updatedAtMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is UserPreferenceContextEntity) return false
        return id == other.id &&
            category == other.category &&
            keyName == other.keyName &&
            valueText == other.valueText &&
            embeddingBlob.contentEquals(other.embeddingBlob) &&
            isPinned == other.isPinned &&
            updatedAtMs == other.updatedAtMs
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + keyName.hashCode()
        result = 31 * result + embeddingBlob.contentHashCode()
        return result
    }
}

data class VectorSearchHit(
    val entity: VectorMemoryEntity,
    val hybridScore: Float,
    val cosineScore: Float,
    val lexicalScore: Float,
    val matchReason: String
)

data class VectorDbStats(
    val totalVectors: Int = 0,
    val pinnedCount: Int = 0,
    val quarantinedCount: Int = 0,
    val preferenceCount: Int = 0,
    val dimensions: Int = OnDeviceEmbedder.DIMENSIONS,
    val approxSizeKb: Int = 0,
    val lastSearchLatencyMs: Float = 0f
)

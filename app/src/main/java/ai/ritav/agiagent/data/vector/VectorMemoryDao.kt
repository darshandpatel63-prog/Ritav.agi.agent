package ai.ritav.agiagent.data.vector

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VectorMemoryDao {
    @Query("SELECT * FROM vector_memories ORDER BY isPinned DESC, lastAccessedAtMs DESC")
    fun observeAllMemories(): Flow<List<VectorMemoryEntity>>

    @Query("SELECT * FROM vector_memories WHERE projectId = :projectId ORDER BY isPinned DESC, lastAccessedAtMs DESC")
    fun observeProjectMemories(projectId: String): Flow<List<VectorMemoryEntity>>

    @Query(
        """
        SELECT * FROM vector_memories
        WHERE projectId = :projectId
          AND (agentId IS NULL OR agentId = :agentId)
          AND (:includeQuarantined = 1 OR isQuarantined = 0)
        """
    )
    suspend fun getScopedCandidates(
        projectId: String,
        agentId: String?,
        includeQuarantined: Boolean
    ): List<VectorMemoryEntity>

    @Query("SELECT * FROM vector_memories WHERE (:includeQuarantined = 1 OR isQuarantined = 0)")
    suspend fun getAllCandidates(includeQuarantined: Boolean): List<VectorMemoryEntity>

    @Query("SELECT COUNT(*) FROM vector_memories")
    suspend fun countMemories(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(entity: VectorMemoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemories(entities: List<VectorMemoryEntity>)

    @Query("UPDATE vector_memories SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE vector_memories SET isQuarantined = :quarantined WHERE id = :id")
    suspend fun setQuarantined(id: String, quarantined: Boolean)

    @Query("UPDATE vector_memories SET trustZone = :trustZone, confidence = :confidence, evidenceCount = evidenceCount + 1 WHERE id = :id AND isQuarantined = 0")
    suspend fun updateTrustZone(id: String, trustZone: String, confidence: Float)

    @Query("UPDATE vector_memories SET lastAccessedAtMs = :nowMs WHERE id IN (:ids)")
    suspend fun markAccessed(ids: List<String>, nowMs: Long)

    @Query("DELETE FROM vector_memories WHERE id = :id")
    suspend fun deleteMemoryById(id: String)

    @Query("DELETE FROM vector_memories WHERE expiresAtMs IS NOT NULL AND expiresAtMs < :nowMs")
    suspend fun purgeExpired(nowMs: Long): Int

    // --- User Preferences & Personal Context ---

    @Query("SELECT * FROM user_preferences_context ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observePreferences(): Flow<List<UserPreferenceContextEntity>>

    @Query("SELECT * FROM user_preferences_context ORDER BY isPinned DESC, updatedAtMs DESC")
    suspend fun getAllPreferences(): List<UserPreferenceContextEntity>

    @Query("SELECT COUNT(*) FROM user_preferences_context")
    suspend fun countPreferences(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreference(entity: UserPreferenceContextEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(entities: List<UserPreferenceContextEntity>)

    @Query("DELETE FROM user_preferences_context WHERE id = :id")
    suspend fun deletePreferenceById(id: String)
}

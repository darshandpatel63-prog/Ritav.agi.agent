package ai.ritav.agiagent.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ai.ritav.agiagent.data.vector.UserPreferenceContextEntity
import ai.ritav.agiagent.data.vector.VectorMemoryDao
import ai.ritav.agiagent.data.vector.VectorMemoryEntity
import ai.ritav.agiagent.domain.WorkspaceSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "workspace_state")
data class WorkspaceStateEntity(
    @PrimaryKey val id: Int = 1,
    val snapshotJson: String,
    val updatedAtMs: Long
)

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspace_state WHERE id = 1")
    fun observeState(): Flow<WorkspaceStateEntity?>

    @Query("SELECT * FROM workspace_state WHERE id = 1")
    suspend fun getStateOnce(): WorkspaceStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(entity: WorkspaceStateEntity)
}

@Database(
    entities = [
        WorkspaceStateEntity::class,
        VectorMemoryEntity::class,
        UserPreferenceContextEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class RitavLocalDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun vectorMemoryDao(): VectorMemoryDao

    companion object {
        @Volatile
        private var INSTANCE: RitavLocalDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vector_memories` (
                        `id` TEXT NOT NULL,
                        `projectId` TEXT NOT NULL,
                        `agentId` TEXT,
                        `memoryClass` TEXT NOT NULL,
                        `trustZone` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `tags` TEXT NOT NULL,
                        `embeddingBlob` BLOB NOT NULL,
                        `confidence` REAL NOT NULL,
                        `evidenceCount` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isQuarantined` INTEGER NOT NULL,
                        `expiresAtMs` INTEGER,
                        `createdAtMs` INTEGER NOT NULL,
                        `lastAccessedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vector_memories_projectId` ON `vector_memories` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vector_memories_agentId` ON `vector_memories` (`agentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vector_memories_memoryClass` ON `vector_memories` (`memoryClass`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vector_memories_isQuarantined` ON `vector_memories` (`isQuarantined`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_preferences_context` (
                        `id` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `keyName` TEXT NOT NULL,
                        `valueText` TEXT NOT NULL,
                        `embeddingBlob` BLOB NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_preferences_context_category` ON `user_preferences_context` (`category`)")
            }
        }

        fun getInstance(context: Context): RitavLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RitavLocalDatabase::class.java,
                    "ritav_local_workspace.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class LocalWorkspaceRepository(
    private val dao: WorkspaceDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun observeWorkspace(): Flow<WorkspaceSnapshot?> {
        return dao.observeState().map { entity ->
            entity?.let {
                runCatching { json.decodeFromString<WorkspaceSnapshot>(it.snapshotJson) }.getOrNull()
            }
        }
    }

    suspend fun loadOrSeed(seedProvider: () -> WorkspaceSnapshot): WorkspaceSnapshot {
        val existing = dao.getStateOnce()?.let {
            runCatching { json.decodeFromString<WorkspaceSnapshot>(it.snapshotJson) }.getOrNull()
        }
        if (existing != null && existing.projects.isNotEmpty()) {
            return existing
        }
        val seeded = seedProvider()
        saveWorkspace(seeded)
        return seeded
    }

    suspend fun saveWorkspace(snapshot: WorkspaceSnapshot) {
        val encoded = json.encodeToString(snapshot)
        dao.upsertState(
            WorkspaceStateEntity(
                id = 1,
                snapshotJson = encoded,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun exportSafeJson(snapshot: WorkspaceSnapshot): String {
        // Never export raw secrets; apiKeys only contain maskedTail + opaque IDs, and remote host tokens are stripped
        val sanitized = snapshot.copy(
            remoteDevices = snapshot.remoteDevices.map { d ->
                d.copy(pairingToken = if (d.pairingToken.isNotBlank() || d.hasVaultSecret) "[VAULT_REDACTED]" else "")
            },
            savedIntegrations = snapshot.savedIntegrations.map { IntegrationConnectorEngine.sanitizeConnectorForBackup(it) }
        )
        val exportJson = Json { prettyPrint = true; encodeDefaults = true }
        return exportJson.encodeToString(sanitized)
    }

    fun parseImportedJson(rawJson: String): Result<WorkspaceSnapshot> = runCatching {
        val parsed = json.decodeFromString<WorkspaceSnapshot>(rawJson)
        require(parsed.projects.isNotEmpty()) { "Backup contains no projects." }
        parsed.copy(
            savedIntegrations = parsed.savedIntegrations.map { IntegrationConnectorEngine.sanitizeConnectorForBackup(it) }
        )
    }
}

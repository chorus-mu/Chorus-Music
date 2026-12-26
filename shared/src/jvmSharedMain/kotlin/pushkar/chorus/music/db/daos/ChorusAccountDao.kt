package pushkar.chorus.music.db.daos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import pushkar.chorus.music.db.entities.ChorusAccountEntity
import pushkar.chorus.music.db.entities.ChorusProfileCacheEntity
import pushkar.chorus.music.db.entities.SyncOutboxEntity

@Dao
interface ChorusAccountDao {
    @Query("SELECT * FROM chorus_account WHERE isActive = 1 LIMIT 1")
    fun observeActiveAccount(): Flow<ChorusAccountEntity?>

    @Query("SELECT * FROM chorus_account WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveAccount(): ChorusAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: ChorusAccountEntity)

    @Query("DELETE FROM chorus_account")
    suspend fun clearAllAccounts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfiles(profiles: List<ChorusProfileCacheEntity>)

    @Query("SELECT * FROM chorus_identity_profile WHERE userId IN (:ids)")
    fun observeProfilesByIds(ids: List<String>): Flow<List<ChorusProfileCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOutbox(item: SyncOutboxEntity): Long

    @Query("SELECT * FROM chorus_sync_outbox ORDER BY createdAt ASC")
    suspend fun getPendingOutbox(): List<SyncOutboxEntity>

    @Query("DELETE FROM chorus_sync_outbox WHERE id = :id")
    suspend fun deleteOutbox(id: Long)

    @Query("DELETE FROM chorus_sync_outbox WHERE kind = :kind")
    suspend fun deleteOutboxByKind(kind: String)

    @Query("DELETE FROM chorus_sync_outbox")
    suspend fun clearOutbox()

    @Query("UPDATE chorus_sync_outbox SET attemptCount = attemptCount + 1, lastError = :error WHERE id = :id")
    suspend fun markOutboxFailed(id: Long, error: String)
}

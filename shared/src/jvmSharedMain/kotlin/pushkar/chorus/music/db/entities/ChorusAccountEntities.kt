package pushkar.chorus.music.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chorus_account")
data class ChorusAccountEntity(
    @PrimaryKey
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val isActive: Boolean = true,
    val lastSyncedAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Entity(tableName = "chorus_identity_profile")
data class ChorusProfileCacheEntity(
    @PrimaryKey
    val userId: String,
    val username: String = "",
    val displayName: String,
    val avatarUrl: String? = null,
    val updatedAt: Long = 0L,
)

@Entity(tableName = "chorus_sync_outbox")
data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val kind: String,
    val payloadJson: String,
    val createdAt: Long,
    val attemptCount: Int = 0,
    val lastError: String? = null,
)

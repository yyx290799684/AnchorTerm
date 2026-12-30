package com.yangyx.AnchorTerm.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY sortOrder ASC, isFavorite DESC, lastConnectedAt DESC, name ASC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SessionEntity)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE sessions SET lastConnectedAt = :timestamp WHERE id = :id")
    suspend fun markConnected(id: String, timestamp: Long)

    @Query("UPDATE sessions SET plaintextRiskAckAt = :timestamp WHERE id = :id")
    suspend fun ackPlaintextRisk(id: String, timestamp: Long)

    @Query("UPDATE sessions SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE sessions SET name = :name WHERE id = :id")
    suspend fun updateName(id: String, name: String)

    @Query("UPDATE sessions SET groupName = :newName WHERE groupName = :oldName")
    suspend fun renameGroup(oldName: String, newName: String)

    @Query("UPDATE sessions SET username = :username, authType = :authType, keyId = :keyId WHERE credentialId = :credentialId")
    suspend fun syncCredentialMetadata(
        credentialId: String,
        username: String,
        authType: String,
        keyId: String?
    )

    @Query("UPDATE sessions SET credentialId = NULL, username = :username, authType = :authType, keyId = :keyId WHERE credentialId = :credentialId")
    suspend fun detachCredential(
        credentialId: String,
        username: String,
        authType: String,
        keyId: String?
    )

    @Query("SELECT DISTINCT groupName FROM sessions")
    suspend fun getDistinctGroupNames(): List<String>

    @Query("SELECT COUNT(*) FROM sessions WHERE credentialId = :credentialId")
    suspend fun countByCredential(credentialId: String): Int

    @Query("SELECT COUNT(*) FROM sessions WHERE groupName = :groupName")
    suspend fun countByGroup(groupName: String): Int

    @Query("UPDATE sessions SET shortcutProfileId = NULL WHERE shortcutProfileId = :profileId")
    suspend fun clearShortcutProfile(profileId: String)

    @Query("DELETE FROM sessions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("UPDATE sessions SET groupName = :groupName WHERE id IN (:ids)")
    suspend fun moveGroupByIds(ids: List<String>, groupName: String)

    @Query("UPDATE sessions SET credentialId = :credentialId, username = :username, authType = :authType, keyId = :keyId WHERE id IN (:ids)")
    suspend fun applyCredentialByIds(
        ids: List<String>,
        credentialId: String,
        username: String,
        authType: String,
        keyId: String?
    )

    @Query("UPDATE sessions SET credentialId = NULL WHERE id IN (:ids)")
    suspend fun clearCredentialByIds(ids: List<String>)

    @Query("UPDATE sessions SET shortcutProfileId = :shortcutProfileId WHERE id IN (:ids)")
    suspend fun setShortcutProfileByIds(ids: List<String>, shortcutProfileId: String?)

    @Query("UPDATE sessions SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    @Query("SELECT MAX(sortOrder) FROM sessions WHERE groupName = :groupName")
    suspend fun getMaxSortOrderInGroup(groupName: String): Int?
}

@Dao
interface CredentialDao {
    @Query("SELECT * FROM credentials ORDER BY label COLLATE NOCASE ASC, username ASC")
    fun observeAll(): Flow<List<CredentialEntity>>

    @Query("SELECT * FROM credentials WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CredentialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CredentialEntity)

    @Query("DELETE FROM credentials WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM session_groups ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM session_groups WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): GroupEntity?

    @Query("SELECT * FROM session_groups WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GroupEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: GroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GroupEntity)

    @Query("DELETE FROM session_groups WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM session_groups")
    suspend fun count(): Int

    @Query("UPDATE session_groups SET shortcutProfileId = NULL WHERE shortcutProfileId = :profileId")
    suspend fun clearShortcutProfile(profileId: String)

    @Query("UPDATE session_groups SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)
}

@Dao
interface ShortcutProfileDao {
    @Query("SELECT * FROM shortcut_profiles ORDER BY isBuiltIn DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ShortcutProfileEntity>>

    @Query("SELECT * FROM shortcut_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ShortcutProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ShortcutProfileEntity)

    @Query("DELETE FROM shortcut_profiles WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface KnownHostDao {
    @Query("SELECT * FROM known_hosts ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<KnownHostEntity>>

    @Query("SELECT * FROM known_hosts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): KnownHostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: KnownHostEntity)

    @Query("DELETE FROM known_hosts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM known_hosts")
    suspend fun clearAll()
}

@Dao
interface SshKeyDao {
    @Query("SELECT * FROM ssh_keys ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SshKeyEntity>>

    @Query("SELECT * FROM ssh_keys WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SshKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SshKeyEntity)

    @Query("DELETE FROM ssh_keys WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface TransferRecordDao {
    @Query("SELECT * FROM transfer_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TransferRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransferRecordEntity)

    @Query("DELETE FROM transfer_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transfer_records WHERE status IN ('COMPLETED', 'CANCELLED', 'SKIPPED')")
    suspend fun clearFinished()
}

@Dao
interface MacroDao {
    @Query("SELECT * FROM macros ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<MacroEntity>>

    @Query("SELECT * FROM macros WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MacroEntity?

    @Query("SELECT * FROM macros WHERE UPPER(name) = UPPER(:name) LIMIT 1")
    suspend fun getByName(name: String): MacroEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MacroEntity)

    @Query("DELETE FROM macros WHERE id = :id")
    suspend fun deleteById(id: String)
}

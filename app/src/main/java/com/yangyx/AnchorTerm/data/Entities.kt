package com.yangyx.AnchorTerm.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "credentials")
data class CredentialEntity(
    @PrimaryKey val id: String,
    val label: String,
    val username: String,
    val authType: String,
    val keyId: String?,
    val notes: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "shortcut_profiles")
data class ShortcutProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val itemsJson: String,
    val isBuiltIn: Boolean = false,
    val kind: String = "COMBO",
    val keyProfileId: String? = null,
    val phraseProfileId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "session_groups",
    indices = [Index(value = ["name"], unique = true)]
)
data class GroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val notes: String = "",
    val sortOrder: Int = 0,
    val shortcutProfileId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val groupName: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val username: String,
    val authType: String,
    val keyId: String?,
    val credentialId: String? = null,
    val shortcutProfileId: String? = null,
    val useKeepalive: Boolean,
    val keepaliveIntervalSec: Int,
    val timeoutSec: Int,
    val encoding: String,
    val terminalTheme: String,
    val isFavorite: Boolean,
    val sortOrder: Int = 0,
    val lastConnectedAt: Long,
    val plaintextRiskAckAt: Long,
    val notes: String,
    val createdAt: Long = System.currentTimeMillis(),
    val portForwardsJson: String = "[]",
    val logonActionsJson: String = "[]"
)

@Entity(
    tableName = "macros",
    indices = [Index(value = ["name"], unique = true)]
)
data class MacroEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val isSecret: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "known_hosts")
data class KnownHostEntity(
    @PrimaryKey val id: String, // "$host:$port"
    val host: String,
    val port: Int,
    val algorithm: String,
    val publicKeyBase64: String,
    val fingerprintSha256: String,
    val fingerprintMd5: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long
)

@Entity(tableName = "ssh_keys")
data class SshKeyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val algorithm: String,
    val bitSize: Int,
    val fingerprintSha256: String,
    val publicKeyOpenSsh: String,
    val hasPassphrase: Boolean,
    val createdAt: Long
)

@Entity(tableName = "transfer_records")
data class TransferRecordEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val sessionName: String,
    val protocol: String,
    val direction: String,
    val localUri: String,
    val localName: String,
    val remotePath: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val status: String,
    val errorCode: String?,
    val errorMessage: String?,
    val actionHint: String?,
    val conflictPolicy: String,
    val speedBytesPerSec: Long,
    val createdAt: Long,
    val updatedAt: Long
)

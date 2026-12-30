package com.yangyx.AnchorTerm.data

import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.LogonActionCodec
import com.yangyx.AnchorTerm.model.MacroEngine
import com.yangyx.AnchorTerm.model.MacroEntry
import com.yangyx.AnchorTerm.model.PortForwardCodec
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.ShortcutItem
import com.yangyx.AnchorTerm.model.ShortcutItemType
import com.yangyx.AnchorTerm.model.ShortcutKind
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class SessionRepository(
    private val dao: SessionDao,
    private val vault: SecretVault
) {
    val sessionsFlow: Flow<List<SessionConfig>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveSession(config: SessionConfig, password: String?) {
        if (config.isEphemeral) return
        val effectiveConfig = if (dao.getById(config.id) == null && config.sortOrder == 0) {
            val nextOrder = (dao.getMaxSortOrderInGroup(config.groupName) ?: -1) + 1
            config.copy(sortOrder = nextOrder)
        } else {
            config
        }
        dao.upsert(effectiveConfig.toEntity())
        if (effectiveConfig.credentialId != null) {
            // Linked account owns the secret; remove stale per-session password.
            vault.removeSessionPassword(effectiveConfig.id)
        } else if (password != null) {
            vault.saveSessionPassword(effectiveConfig.id, password)
        }
    }

    suspend fun duplicateSession(source: SessionConfig): SessionConfig {
        val nextOrder = (dao.getMaxSortOrderInGroup(source.groupName) ?: -1) + 1
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} (Copy)",
            sortOrder = nextOrder,
            lastConnectedAt = 0L,
            isFavorite = false
        )
        dao.upsert(copy.toEntity())
        if (source.credentialId == null) {
            vault.getSessionPassword(source.id)?.let { vault.saveSessionPassword(copy.id, it) }
        }
        return copy
    }

    suspend fun deleteSession(id: String) {
        dao.deleteById(id)
        vault.removeSessionPassword(id)
    }

    suspend fun deleteSessions(ids: List<String>) {
        if (ids.isEmpty()) return
        dao.deleteByIds(ids)
        ids.forEach { vault.removeSessionPassword(it) }
    }

    suspend fun moveSessionsToGroup(ids: List<String>, groupName: String) {
        if (ids.isEmpty()) return
        dao.moveGroupByIds(ids, groupName.trim().ifBlank { GroupRepository.DEFAULT_GROUP_NAME })
    }

    suspend fun bindCredentialToSessions(ids: List<String>, credential: CredentialProfile) {
        if (ids.isEmpty()) return
        dao.applyCredentialByIds(
            ids = ids,
            credentialId = credential.id,
            username = credential.username,
            authType = credential.authType.name,
            keyId = credential.keyId
        )
        ids.forEach { vault.removeSessionPassword(it) }
    }

    suspend fun unbindCredentialFromSessions(ids: List<String>) {
        if (ids.isEmpty()) return
        dao.clearCredentialByIds(ids)
    }

    suspend fun setShortcutProfileForSessions(ids: List<String>, shortcutProfileId: String?) {
        if (ids.isEmpty()) return
        dao.setShortcutProfileByIds(ids, shortcutProfileId?.trim()?.ifEmpty { null })
    }

    suspend fun markConnected(id: String) {
        dao.markConnected(id, System.currentTimeMillis())
    }

    suspend fun acknowledgePlaintextRisk(id: String) {
        dao.ackPlaintextRisk(id, System.currentTimeMillis())
    }

    suspend fun toggleFavorite(id: String, current: Boolean) {
        dao.setFavorite(id, !current)
    }

    suspend fun updateSessionName(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) {
            dao.updateName(id, trimmed)
        }
    }

    suspend fun reorderSessions(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id ->
            dao.updateSortOrder(id, index)
        }
    }

    fun getPassword(sessionId: String): String? = vault.getSessionPassword(sessionId)

    private fun SessionEntity.toDomain(): SessionConfig = SessionConfig(
        id = id,
        name = name,
        groupName = groupName,
        protocol = runCatching { ProtocolType.valueOf(protocol) }.getOrDefault(ProtocolType.SSH),
        host = host,
        port = port,
        username = username,
        authType = runCatching { AuthType.valueOf(authType) }.getOrDefault(AuthType.PASSWORD),
        keyId = keyId,
        credentialId = credentialId,
        shortcutProfileId = shortcutProfileId,
        useKeepalive = useKeepalive,
        keepaliveIntervalSec = keepaliveIntervalSec,
        timeoutSec = timeoutSec,
        encoding = encoding,
        terminalTheme = terminalTheme,
        isFavorite = isFavorite,
        sortOrder = sortOrder,
        lastConnectedAt = lastConnectedAt,
        plaintextRiskAckAt = plaintextRiskAckAt,
        notes = notes,
        portForwards = PortForwardCodec.decode(portForwardsJson),
        logonActions = LogonActionCodec.decode(logonActionsJson)
    )

    private fun SessionConfig.toEntity(): SessionEntity = SessionEntity(
        id = id,
        name = name,
        groupName = groupName,
        protocol = protocol.name,
        host = host,
        port = port,
        username = username,
        authType = authType.name,
        keyId = keyId,
        credentialId = credentialId,
        shortcutProfileId = shortcutProfileId,
        useKeepalive = useKeepalive,
        keepaliveIntervalSec = keepaliveIntervalSec,
        timeoutSec = timeoutSec,
        encoding = encoding,
        terminalTheme = terminalTheme,
        isFavorite = isFavorite,
        sortOrder = sortOrder,
        lastConnectedAt = lastConnectedAt,
        plaintextRiskAckAt = plaintextRiskAckAt,
        notes = notes,
        portForwardsJson = PortForwardCodec.encode(portForwards),
        logonActionsJson = LogonActionCodec.encode(logonActions)
    )
}

class CredentialRepository(
    private val credentialDao: CredentialDao,
    private val sessionDao: SessionDao,
    private val vault: SecretVault
) {
    val credentialsFlow: Flow<List<CredentialProfile>> = credentialDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveCredential(
        profile: CredentialProfile,
        newPassword: String?,
        clearPassword: Boolean = false
    ): CredentialProfile {
        val now = System.currentTimeMillis()
        val finalProfile = profile.copy(
            label = profile.label.trim().ifBlank { profile.username.trim() },
            username = profile.username.trim(),
            keyId = if (profile.authType == AuthType.PRIVATE_KEY) profile.keyId else null,
            notes = profile.notes.trim(),
            createdAt = if (profile.createdAt > 0L) profile.createdAt else now,
            updatedAt = now
        )
        credentialDao.upsert(finalProfile.toEntity())
        when {
            finalProfile.authType != AuthType.PASSWORD -> vault.removeCredentialPassword(finalProfile.id)
            clearPassword -> vault.removeCredentialPassword(finalProfile.id)
            !newPassword.isNullOrEmpty() -> vault.saveCredentialPassword(finalProfile.id, newPassword)
        }
        // Keep denormalized metadata in sync for all linked devices.
        sessionDao.syncCredentialMetadata(
            credentialId = finalProfile.id,
            username = finalProfile.username,
            authType = finalProfile.authType.name,
            keyId = finalProfile.keyId
        )
        return finalProfile
    }

    suspend fun deleteCredential(id: String) {
        val existing = credentialDao.getById(id)
        if (existing != null) {
            // Preserve linked devices' username/auth metadata when detaching the shared account.
            sessionDao.detachCredential(
                credentialId = id,
                username = existing.username,
                authType = existing.authType,
                keyId = existing.keyId
            )
        }
        credentialDao.deleteById(id)
        vault.removeCredentialPassword(id)
    }

    suspend fun getById(id: String): CredentialProfile? = credentialDao.getById(id)?.toDomain()

    fun getPassword(credentialId: String): String? = vault.getCredentialPassword(credentialId)

    fun hasPassword(credentialId: String): Boolean = vault.hasCredentialPassword(credentialId)

    private fun CredentialEntity.toDomain(): CredentialProfile = CredentialProfile(
        id = id,
        label = label,
        username = username,
        authType = runCatching { AuthType.valueOf(authType) }.getOrDefault(AuthType.PASSWORD),
        keyId = keyId,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun CredentialProfile.toEntity(): CredentialEntity = CredentialEntity(
        id = id,
        label = label,
        username = username,
        authType = authType.name,
        keyId = keyId,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

class GroupRepository(
    private val groupDao: GroupDao,
    private val sessionDao: SessionDao
) {
    val groupsFlow: Flow<List<SessionGroup>> = groupDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun ensureSeeded() {
        val existingNames = sessionDao.getDistinctGroupNames()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val toEnsure = (listOf(DEFAULT_GROUP_NAME) + existingNames).distinct()
        toEnsure.forEach { name ->
            ensureGroupExists(name)
        }
    }

    suspend fun ensureGroupExists(rawName: String, notes: String = ""): SessionGroup {
        val name = rawName.trim().ifBlank { DEFAULT_GROUP_NAME }
        val existing = groupDao.getByName(name)
        if (existing != null) return existing.toDomain()
        val order = groupDao.count()
        val entity = GroupEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            notes = notes.trim(),
            sortOrder = order,
            createdAt = System.currentTimeMillis()
        )
        groupDao.insertIgnore(entity)
        return (groupDao.getByName(name) ?: entity).toDomain()
    }

    suspend fun createGroup(rawName: String, notes: String = "", shortcutProfileId: String? = null): Result<SessionGroup> {
        val name = rawName.trim()
        if (name.isEmpty()) return Result.failure(IllegalArgumentException("Group name cannot be empty"))
        if (groupDao.getByName(name) != null) {
            return Result.failure(IllegalArgumentException("Group already exists"))
        }
        val entity = GroupEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            notes = notes.trim(),
            sortOrder = groupDao.count(),
            shortcutProfileId = shortcutProfileId,
            createdAt = System.currentTimeMillis()
        )
        groupDao.upsert(entity)
        return Result.success(entity.toDomain())
    }

    suspend fun updateGroup(
        group: SessionGroup,
        rawNewName: String,
        newNotes: String,
        shortcutProfileId: String? = group.shortcutProfileId
    ): Result<SessionGroup> {
        val newName = rawNewName.trim()
        if (newName.isEmpty()) return Result.failure(IllegalArgumentException("Group name cannot be empty"))
        val conflict = groupDao.getByName(newName)
        if (conflict != null && conflict.id != group.id) {
            return Result.failure(IllegalArgumentException("Group name already exists"))
        }
        val updated = GroupEntity(
            id = group.id,
            name = newName,
            notes = newNotes.trim(),
            sortOrder = group.sortOrder,
            shortcutProfileId = shortcutProfileId,
            createdAt = if (group.createdAt > 0L) group.createdAt else System.currentTimeMillis()
        )
        groupDao.upsert(updated)
        if (group.name != newName) {
            sessionDao.renameGroup(group.name, newName)
        }
        return Result.success(updated.toDomain())
    }

    suspend fun deleteGroup(group: SessionGroup, fallbackGroupName: String? = null) {
        val targetName = fallbackGroupName?.trim()?.takeIf { it.isNotEmpty() && it != group.name }
            ?: if (group.name == DEFAULT_GROUP_NAME) DEFAULT_GROUP_NAME else DEFAULT_GROUP_NAME
        if (group.name != targetName) {
            ensureGroupExists(targetName)
            sessionDao.renameGroup(group.name, targetName)
        }
        groupDao.deleteById(group.id)
        if (groupDao.count() == 0) {
            ensureGroupExists(DEFAULT_GROUP_NAME)
        }
    }

    suspend fun reorderGroups(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id ->
            groupDao.updateSortOrder(id, index)
        }
    }

    private fun GroupEntity.toDomain(): SessionGroup = SessionGroup(
        id = id,
        name = name,
        notes = notes,
        sortOrder = sortOrder,
        shortcutProfileId = shortcutProfileId,
        createdAt = createdAt
    )

    companion object {
        const val DEFAULT_GROUP_NAME = "Default"
    }
}

class ShortcutProfileRepository(
    private val dao: ShortcutProfileDao,
    private val sessionDao: SessionDao,
    private val groupDao: GroupDao
) {
    val profilesFlow: Flow<List<ShortcutProfile>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveProfile(profile: ShortcutProfile): ShortcutProfile {
        val now = System.currentTimeMillis()
        val finalProfile = profile.copy(
            id = profile.id.ifBlank { UUID.randomUUID().toString() },
            name = profile.name.trim().ifBlank { "Custom" },
            isBuiltIn = false,
            createdAt = if (profile.createdAt > 0L) profile.createdAt else now,
            updatedAt = now
        )
        dao.upsert(
            ShortcutProfileEntity(
                id = finalProfile.id,
                name = finalProfile.name,
                itemsJson = encodeItems(finalProfile.items),
                isBuiltIn = false,
                kind = finalProfile.kind.name,
                keyProfileId = finalProfile.keyProfileId?.trim()?.ifEmpty { null },
                phraseProfileId = finalProfile.phraseProfileId?.trim()?.ifEmpty { null },
                createdAt = finalProfile.createdAt,
                updatedAt = finalProfile.updatedAt
            )
        )
        return finalProfile
    }

    suspend fun deleteProfile(id: String) {
        if (!com.yangyx.AnchorTerm.model.ShortcutPresets.isBuiltInId(id)) {
            sessionDao.clearShortcutProfile(id)
            groupDao.clearShortcutProfile(id)
        }
        dao.deleteById(id)
    }

    private fun ShortcutProfileEntity.toDomain(): ShortcutProfile = ShortcutProfile(
        id = id,
        name = name,
        items = decodeItems(itemsJson),
        isBuiltIn = isBuiltIn,
        kind = runCatching { ShortcutKind.valueOf(kind) }.getOrDefault(ShortcutKind.COMBO),
        keyProfileId = keyProfileId,
        phraseProfileId = phraseProfileId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun encodeItems(items: List<ShortcutItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("label", item.label)
                        put("type", item.type.name)
                        put("value", item.value)
                        put("appendEnter", item.appendEnter)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeItems(json: String): List<ShortcutItem> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val type = runCatching {
                            ShortcutItemType.valueOf(obj.optString("type", ShortcutItemType.KEY.name))
                        }.getOrDefault(ShortcutItemType.KEY)
                        add(
                            ShortcutItem(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                label = obj.optString("label", ""),
                                type = type,
                                value = obj.optString("value", ""),
                                appendEnter = obj.optBoolean("appendEnter", false)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

class SecurityRepository(
    private val knownHostDao: KnownHostDao,
    private val sshKeyDao: SshKeyDao,
    private val vault: SecretVault
) {
    val knownHostsFlow: Flow<List<KnownHostEntity>> = knownHostDao.observeAll()
    val sshKeysFlow: Flow<List<SshKeyEntity>> = sshKeyDao.observeAll()

    suspend fun findKnownHost(host: String, port: Int): KnownHostEntity? =
        knownHostDao.getById(hostKeyId(host, port))

    suspend fun trustHost(
        host: String,
        port: Int,
        algorithm: String,
        publicKeyBase64: String,
        fingerprintSha256: String,
        fingerprintMd5: String
    ) {
        val now = System.currentTimeMillis()
        knownHostDao.upsert(
            KnownHostEntity(
                id = hostKeyId(host, port),
                host = host,
                port = port,
                algorithm = algorithm,
                publicKeyBase64 = publicKeyBase64,
                fingerprintSha256 = fingerprintSha256,
                fingerprintMd5 = fingerprintMd5,
                firstSeenAt = now,
                lastSeenAt = now
            )
        )
    }

    suspend fun deleteKnownHost(id: String) = knownHostDao.deleteById(id)

    suspend fun saveKey(entity: SshKeyEntity, privateKeyPem: String, passphrase: String?) {
        vault.savePrivateKey(entity.id, privateKeyPem)
        if (!passphrase.isNullOrEmpty()) {
            vault.saveKeyPassphrase(entity.id, passphrase)
        }
        sshKeyDao.upsert(entity)
    }

    suspend fun deleteKey(id: String) {
        sshKeyDao.deleteById(id)
        vault.removeKeySecrets(id)
    }

    fun getPrivateKey(keyId: String): String? = vault.getPrivateKey(keyId)
    fun getKeyPassphrase(keyId: String): String? = vault.getKeyPassphrase(keyId)

    suspend fun getKeyEntity(keyId: String): SshKeyEntity? = sshKeyDao.getById(keyId)

    private fun hostKeyId(host: String, port: Int): String = "${host.lowercase()}:$port"
}

class TransferRepository(
    private val dao: TransferRecordDao
) {
    val recordsFlow: Flow<List<TransferRecordEntity>> = dao.observeAll()

    suspend fun upsert(record: TransferRecordEntity) = dao.upsert(record)
    suspend fun delete(id: String) = dao.deleteById(id)
    suspend fun clearFinished() = dao.clearFinished()
}

class MacroRepository(
    private val dao: MacroDao,
    private val vault: SecretVault
) {
    @Volatile
    private var secretValuesCache: List<String> = emptyList()

    val macrosFlow: Flow<List<MacroEntry>> = dao.observeAll().map { list ->
        val secrets = mutableListOf<String>()
        val entries = list.map { entity ->
            if (entity.isSecret) {
                vault.getMacroValue(entity.id)?.takeIf { it.length >= 2 }?.let(secrets::add)
            }
            entity.toDomain()
        }
        secretValuesCache = secrets.distinct().sortedByDescending { it.length }
        entries
    }

    fun cachedSecretValues(): List<String> = secretValuesCache

    suspend fun saveMacro(
        entry: MacroEntry,
        newValue: String?,
        clearValue: Boolean = false
    ): Result<MacroEntry> {
        val normalizedName = MacroEngine.normalizeName(entry.name)
        if (!MacroEngine.isValidName(normalizedName)) {
            return Result.failure(
                IllegalArgumentException("Macro name must be 1-40 chars (A-Z, 0-9, _, ., -)")
            )
        }
        val conflict = dao.getByName(normalizedName)
        if (conflict != null && conflict.id != entry.id) {
            return Result.failure(IllegalArgumentException("Macro {$normalizedName} already exists"))
        }
        val id = entry.id.ifBlank { UUID.randomUUID().toString() }
        val now = System.currentTimeMillis()
        when {
            clearValue -> vault.removeMacroValue(id)
            !newValue.isNullOrEmpty() -> vault.saveMacroValue(id, newValue)
        }
        val entity = MacroEntity(
            id = id,
            name = normalizedName,
            description = entry.description.trim(),
            isSecret = entry.isSecret,
            updatedAt = now
        )
        dao.upsert(entity)
        refreshSecretCache()
        return Result.success(entity.toDomain())
    }

    suspend fun deleteMacro(id: String) {
        dao.deleteById(id)
        vault.removeMacroValue(id)
        refreshSecretCache()
    }

    suspend fun getById(id: String): MacroEntry? = dao.getById(id)?.toDomain()

    fun getValue(id: String): String? = vault.getMacroValue(id)

    suspend fun getValueMap(): Map<String, String> {
        val list = dao.observeAll().first()
        return buildMap {
            list.forEach { entity ->
                val value = vault.getMacroValue(entity.id)
                if (value != null) {
                    put(entity.name.uppercase(), value)
                }
            }
        }
    }

    suspend fun getMacroSnapshot(): com.yangyx.AnchorTerm.protocol.MacroSnapshot {
        val list = dao.observeAll().first()
        val values = linkedMapOf<String, String>()
        val secretNames = linkedSetOf<String>()
        val secretVals = mutableListOf<String>()
        list.forEach { entity ->
            val key = entity.name.uppercase()
            if (entity.isSecret) secretNames.add(key)
            val v = vault.getMacroValue(entity.id)
            if (v != null) {
                values[key] = v
                if (entity.isSecret && v.length >= 2) secretVals.add(v)
            }
        }
        secretValuesCache = secretVals.distinct().sortedByDescending { it.length }
        return com.yangyx.AnchorTerm.protocol.MacroSnapshot(
            values = values,
            secretNames = secretNames
        )
    }

    private suspend fun refreshSecretCache() {
        val list = dao.observeAll().first()
        val secrets = mutableListOf<String>()
        list.forEach { entity ->
            if (entity.isSecret) {
                vault.getMacroValue(entity.id)?.takeIf { it.length >= 2 }?.let(secrets::add)
            }
        }
        secretValuesCache = secrets.distinct().sortedByDescending { it.length }
    }

    private fun MacroEntity.toDomain(): MacroEntry = MacroEntry(
        id = id,
        name = name,
        description = description,
        isSecret = isSecret,
        hasValue = vault.hasMacroValue(id),
        updatedAt = updatedAt
    )
}

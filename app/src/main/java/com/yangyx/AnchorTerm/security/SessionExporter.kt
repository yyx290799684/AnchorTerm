package com.yangyx.AnchorTerm.security

import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Exports/imports session configurations as JSON. Passwords are excluded by default unless the
 * user explicitly opts into passphrase-protected AES-256-GCM encrypted export (FR-007).
 */
object SessionExporter {

    private const val FORMAT_VERSION = 1

    fun exportToJson(
        sessions: List<SessionConfig>,
        passwordsById: Map<String, String> = emptyMap(),
        includeEncryptedSecrets: Boolean = false,
        exportPassphrase: String = ""
    ): String {
        val root = JSONObject()
        root.put("format", "mobileterm-sessions")
        root.put("version", FORMAT_VERSION)
        root.put("encryptedSecrets", includeEncryptedSecrets && exportPassphrase.isNotEmpty())
        val array = JSONArray()
        sessions.forEach { s ->
            val obj = JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("groupName", s.groupName)
                put("protocol", s.protocol.name)
                put("host", s.host)
                put("port", s.port)
                put("username", s.username)
                put("authType", s.authType.name)
                if (s.credentialId != null) {
                    put("credentialId", s.credentialId)
                }
                put("useKeepalive", s.useKeepalive)
                put("keepaliveIntervalSec", s.keepaliveIntervalSec)
                put("timeoutSec", s.timeoutSec)
                put("encoding", s.encoding)
                put("terminalTheme", s.terminalTheme)
                put("isFavorite", s.isFavorite)
                put("notes", s.notes)
            }
            if (includeEncryptedSecrets && exportPassphrase.isNotEmpty()) {
                val pwd = passwordsById[s.id]
                if (!pwd.isNullOrEmpty()) {
                    obj.put("secretEnc", SecretVault.encryptWithPassphrase(pwd, exportPassphrase))
                }
            }
            array.put(obj)
        }
        root.put("sessions", array)
        return root.toString(2)
    }

    data class ImportedSession(
        val config: SessionConfig,
        val decryptedPassword: String?
    )

    fun importFromJson(json: String, exportPassphrase: String = ""): Result<List<ImportedSession>> {
        return runCatching {
            val root = JSONObject(json)
            require(root.optString("format") == "mobileterm-sessions") {
                "Unsupported session export format"
            }
            val arr = root.getJSONArray("sessions")
            val result = mutableListOf<ImportedSession>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val protocol = runCatching {
                    ProtocolType.valueOf(obj.optString("protocol", "SSH"))
                }.getOrDefault(ProtocolType.SSH)
                val authType = runCatching {
                    AuthType.valueOf(obj.optString("authType", "PASSWORD"))
                }.getOrDefault(AuthType.PASSWORD)
                val config = SessionConfig(
                    id = UUID.randomUUID().toString(),
                    name = obj.optString("name").ifBlank { obj.optString("host") },
                    groupName = obj.optString("groupName", "Default").ifBlank { "Default" },
                    protocol = protocol,
                    host = obj.optString("host"),
                    port = obj.optInt("port", protocol.defaultPort).coerceIn(1, 65535),
                    username = obj.optString("username"),
                    authType = authType,
                    useKeepalive = obj.optBoolean("useKeepalive", true),
                    keepaliveIntervalSec = obj.optInt("keepaliveIntervalSec", 30).coerceIn(5, 300),
                    timeoutSec = obj.optInt("timeoutSec", 15).coerceIn(5, 120),
                    encoding = obj.optString("encoding", "UTF-8"),
                    terminalTheme = obj.optString("terminalTheme", "obsidian"),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    notes = obj.optString("notes", "")
                )
                val secretEnc = obj.optString("secretEnc", "")
                val pwd = if (secretEnc.isNotEmpty() && exportPassphrase.isNotEmpty()) {
                    SecretVault.decryptWithPassphrase(secretEnc, exportPassphrase)
                } else {
                    null
                }
                if (config.host.isNotBlank()) {
                    result.add(ImportedSession(config, pwd))
                }
            }
            result
        }
    }
}

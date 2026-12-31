package com.yangyx.AnchorTerm.model

enum class ProtocolType(
    val displayName: String,
    val defaultPort: Int,
    val isPlaintext: Boolean,
    val supportsTerminal: Boolean,
    val supportsFiles: Boolean
) {
    SSH("SSH", 22, isPlaintext = false, supportsTerminal = true, supportsFiles = true),
    SFTP("SFTP", 22, isPlaintext = false, supportsTerminal = false, supportsFiles = true),
    TELNET("Telnet", 23, isPlaintext = true, supportsTerminal = true, supportsFiles = false),
    FTPS("FTPS", 21, isPlaintext = false, supportsTerminal = false, supportsFiles = true),
    FTP("FTP", 21, isPlaintext = true, supportsTerminal = false, supportsFiles = true)
}

enum class AuthType {
    PASSWORD,
    PRIVATE_KEY,
    KEYBOARD_INTERACTIVE,
    ANONYMOUS
}

enum class ConflictPolicy {
    ASK,
    OVERWRITE,
    SKIP,
    RENAME
}

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    CHINESE("zh")
}

enum class SessionViewMode {
    LIST,
    GRID
}

enum class TerminalColorScheme(
    val id: String,
    val displayName: String,
    val background: Long,
    val foreground: Long,
    val cursor: Long,
    val selection: Long,
    val ansi16: LongArray
) {
    OBSIDIAN(
        id = "obsidian",
        displayName = "Obsidian Cyan",
        background = 0xFF070C15,
        foreground = 0xFFE2E8F0,
        cursor = 0xFF22D3EE,
        selection = 0x5522D3EE,
        ansi16 = longArrayOf(
            0xFF1E293B, 0xFFF87171, 0xFF34D399, 0xFFFBBF24,
            0xFF60A5FA, 0xFFC084FC, 0xFF22D3EE, 0xFFCBD5E1,
            0xFF475569, 0xFFFCA5A5, 0xFF6EE7B7, 0xFFFDE68A,
            0xFF93C5FD, 0xFFD8B4FE, 0xFF67E8F9, 0xFFF8FAFC
        )
    ),
    DRACULA(
        id = "dracula",
        displayName = "Dracula",
        background = 0xFF1E1F29,
        foreground = 0xFFF8F8F2,
        cursor = 0xFFBD93F9,
        selection = 0x5544475A,
        ansi16 = longArrayOf(
            0xFF21222C, 0xFFFF5555, 0xFF50FA7B, 0xFFF1FA8C,
            0xFFBD93F9, 0xFFFF79C6, 0xFF8BE9FD, 0xFFF8F8F2,
            0xFF6272A4, 0xFFFF6E6E, 0xFF69FF94, 0xFFFFFFA5,
            0xFFD6ACFF, 0xFFFF92DF, 0xFFA4FFFF, 0xFFFFFFFF
        )
    ),
    SOLARIZED_DARK(
        id = "solarized_dark",
        displayName = "Solarized Dark",
        background = 0xFF002B36,
        foreground = 0xFF93A1A1,
        cursor = 0xFF2AA198,
        selection = 0x552AA198,
        ansi16 = longArrayOf(
            0xFF073642, 0xFFDC322F, 0xFF859900, 0xFFB58900,
            0xFF268BD2, 0xFFD33682, 0xFF2AA198, 0xFFEEE8D5,
            0xFF586E75, 0xFFCB4B16, 0xFF586E75, 0xFF657B83,
            0xFF839496, 0xFF6C71C4, 0xFF93A1A1, 0xFFFDF6E3
        )
    ),
    MATRIX(
        id = "matrix",
        displayName = "Phosphor Green",
        background = 0xFF050D08,
        foreground = 0xFF86EFAC,
        cursor = 0xFF22C55E,
        selection = 0x5522C55E,
        ansi16 = longArrayOf(
            0xFF0A1F12, 0xFFEF4444, 0xFF22C55E, 0xFFEAB308,
            0xFF10B981, 0xFF34D399, 0xFF2DD4BF, 0xFFBBF7D0,
            0xFF166534, 0xFFF87171, 0xFF4ADE80, 0xFFFACC15,
            0xFF34D399, 0xFF6EE7B7, 0xFF5EEAD4, 0xFFF0FDF4
        )
    ),
    PAPER_LIGHT(
        id = "paper_light",
        displayName = "Paper Light",
        background = 0xFFF8FAFC,
        foreground = 0xFF0F172A,
        cursor = 0xFF0284C7,
        selection = 0x440284C7,
        ansi16 = longArrayOf(
            0xFF0F172A, 0xFFDC2626, 0xFF059669, 0xFFD97706,
            0xFF2563EB, 0xFF9333EA, 0xFF0891B2, 0xFF475569,
            0xFF64748B, 0xFFEF4444, 0xFF10B981, 0xFFF59E0B,
            0xFF3B82F6, 0xFFA855F7, 0xFF06B6D4, 0xFF020617
        )
    ),
    SUBLIME(
        id = "sublime",
        displayName = "Sublime",
        background = 0xFF272822,
        foreground = 0xFFFFFFFF,
        cursor = 0xFFF8F8F0,
        selection = 0x5549483E,
        ansi16 = longArrayOf(
            0xFF272822, 0xFFF92672, 0xFFA6E22E, 0xFFE6DB74,
            0xFF66D9EF, 0xFFAE81FF, 0xFFA1EFE4, 0xFFF8F8F2,
            0xFF75715E, 0xFFF92672, 0xFFA6E22E, 0xFFE6DB74,
            0xFF66D9EF, 0xFFAE81FF, 0xFFA1EFE4, 0xFFFFFFFF
        )
    );

    companion object {
        fun fromId(id: String): TerminalColorScheme =
            entries.firstOrNull { it.id == id } ?: OBSIDIAN
    }
}

enum class ErrorCode(val code: String) {
    AUTH_FAILED("E101"),
    KEY_PASSPHRASE_INVALID("E102"),
    HOST_KEY_CHANGED("E201"),
    HOST_KEY_REJECTED("E202"),
    TLS_CERT_INVALID("E203"),
    TIMEOUT("E301"),
    NETWORK_UNREACHABLE("E302"),
    CONNECTION_REFUSED("E303"),
    CONNECTION_DROPPED("E304"),
    PERMISSION_DENIED("E401"),
    FILE_NOT_FOUND("E402"),
    RESUME_UNSUPPORTED("E403"),
    TRANSFER_FAILED("E404"),
    INVALID_INPUT("E501"),
    UNKNOWN("E999")
}

data class ProtocolError(
    val code: ErrorCode,
    val message: String,
    val retryable: Boolean,
    val actionHint: String
)

enum class ConnectionState {
    IDLE,
    CONNECTING,
    AWAITING_HOST_KEY,
    AWAITING_AUTH_INPUT,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
    ERROR
}

enum class PeerType {
    UNKNOWN,
    SERVER,
    ROUTER
}

enum class PeerVendor(val label: String) {
    UNKNOWN(""),
    LINUX_UNIX("Linux"),
    HUAWEI_H3C("Huawei/H3C"),
    ZTE("ZTE"),
    CISCO("Cisco"),
    JUNIPER("Juniper"),
    OTHER_ROUTER("Router")
}

data class PeerInfo(
    val type: PeerType = PeerType.UNKNOWN,
    val vendor: PeerVendor = PeerVendor.UNKNOWN,
    val serverBanner: String = "",
    val sysname: String? = null
)

data class CredentialProfile(
    val id: String,
    val label: String,
    val username: String,
    val authType: AuthType = AuthType.PASSWORD,
    val keyId: String? = null,
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

enum class ShortcutItemType {
    KEY,
    PHRASE
}

enum class ShortcutKeyCode(val defaultLabel: String, val category: String) {
    ESC("ESC", "basic"),
    TAB("TAB", "basic"),
    CTRL("CTRL", "basic"),
    ALT("ALT", "basic"),
    ENTER("↵", "basic"),
    BACKSPACE("⌫", "basic"),
    SPACE("SPACE", "basic"),

    UP("↑", "nav"),
    DOWN("↓", "nav"),
    LEFT("←", "nav"),
    RIGHT("→", "nav"),
    HOME("HOME", "nav"),
    END("END", "nav"),
    PGUP("PGUP", "nav"),
    PGDN("PGDN", "nav"),
    DELETE("DEL", "nav"),

    CTRL_C("^C", "ctrl"),
    CTRL_D("^D", "ctrl"),
    CTRL_Z("^Z", "ctrl"),
    CTRL_L("^L", "ctrl"),
    CTRL_A("^A", "ctrl"),
    CTRL_E("^E", "ctrl"),
    CTRL_K("^K", "ctrl"),
    CTRL_U("^U", "ctrl"),
    CTRL_W("^W", "ctrl"),
    CTRL_R("^R", "ctrl"),
    CTRL_X("^X", "ctrl"),

    QUESTION("?", "sym"),
    PIPE("|", "sym"),
    SLASH("/", "sym"),
    BACKSLASH("\\", "sym"),
    TILDE("~", "sym"),
    DASH("-", "sym"),
    UNDERSCORE("_", "sym"),
    COLON(":", "sym"),
    SEMICOLON(";", "sym"),
    DOLLAR("$", "sym"),
    AMPERSAND("&", "sym"),
    EQUALS("=", "sym"),
    LESS("<", "sym"),
    GREATER(">", "sym"),
    QUOTE("'", "sym"),
    DOUBLE_QUOTE("\"", "sym"),

    F1("F1", "fn"),
    F2("F2", "fn"),
    F3("F3", "fn"),
    F4("F4", "fn"),
    F5("F5", "fn"),
    F6("F6", "fn"),
    F7("F7", "fn"),
    F8("F8", "fn"),
    F9("F9", "fn"),
    F10("F10", "fn"),
    F11("F11", "fn"),
    F12("F12", "fn");

    companion object {
        fun fromName(name: String): ShortcutKeyCode? =
            entries.firstOrNull { it.name == name }
    }
}

data class ShortcutItem(
    val id: String,
    val label: String,
    val type: ShortcutItemType,
    val value: String,
    val appendEnter: Boolean = false
)

enum class ShortcutKind {
    KEY_SET,
    PHRASE_SET,
    COMBO
}

data class ShortcutProfile(
    val id: String,
    val name: String,
    val items: List<ShortcutItem> = emptyList(),
    val isBuiltIn: Boolean = false,
    val kind: ShortcutKind = ShortcutKind.COMBO,
    val keyProfileId: String? = null,
    val phraseProfileId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class ResolvedShortcutBar(
    val scheme: ShortcutProfile,
    val keyProfile: ShortcutProfile,
    val phraseProfile: ShortcutProfile,
    val keys: List<ShortcutItem>,
    val phrases: List<ShortcutItem>
)

object ShortcutPresets {
    const val BUILTIN_SERVER_ID = "builtin_server"
    const val BUILTIN_ROUTER_ID = "builtin_router"
    const val BUILTIN_KEYS_SERVER_ID = "builtin_keys_server"
    const val BUILTIN_KEYS_ROUTER_ID = "builtin_keys_router"
    const val BUILTIN_PHRASES_SERVER_ID = "builtin_phrases_server"
    const val BUILTIN_PHRASES_ROUTER_ID = "builtin_phrases_router"

    private fun key(id: String, code: ShortcutKeyCode): ShortcutItem =
        ShortcutItem(id = id, label = code.defaultLabel, type = ShortcutItemType.KEY, value = code.name)

    private fun phrase(id: String, label: String, value: String, appendEnter: Boolean = true): ShortcutItem =
        ShortcutItem(id = id, label = label, type = ShortcutItemType.PHRASE, value = value, appendEnter = appendEnter)

    val serverKeySet: ShortcutProfile = ShortcutProfile(
        id = BUILTIN_KEYS_SERVER_ID,
        name = "Server Keys",
        isBuiltIn = true,
        kind = ShortcutKind.KEY_SET,
        items = listOf(
            key("s_esc", ShortcutKeyCode.ESC),
            key("s_tab", ShortcutKeyCode.TAB),
            key("s_ctrl", ShortcutKeyCode.CTRL),
            key("s_alt", ShortcutKeyCode.ALT),
            key("s_up", ShortcutKeyCode.UP),
            key("s_down", ShortcutKeyCode.DOWN),
            key("s_left", ShortcutKeyCode.LEFT),
            key("s_right", ShortcutKeyCode.RIGHT),
            key("s_home", ShortcutKeyCode.HOME),
            key("s_end", ShortcutKeyCode.END),
            key("s_pgup", ShortcutKeyCode.PGUP),
            key("s_pgdn", ShortcutKeyCode.PGDN),
            key("s_ctrlc", ShortcutKeyCode.CTRL_C),
            key("s_ctrld", ShortcutKeyCode.CTRL_D),
            key("s_ctrlz", ShortcutKeyCode.CTRL_Z),
            key("s_ctrll", ShortcutKeyCode.CTRL_L),
            key("s_pipe", ShortcutKeyCode.PIPE),
            key("s_slash", ShortcutKeyCode.SLASH),
            key("s_tilde", ShortcutKeyCode.TILDE),
            key("s_dash", ShortcutKeyCode.DASH)
        )
    )

    val routerKeySet: ShortcutProfile = ShortcutProfile(
        id = BUILTIN_KEYS_ROUTER_ID,
        name = "Router Keys",
        isBuiltIn = true,
        kind = ShortcutKind.KEY_SET,
        items = listOf(
            key("r_esc", ShortcutKeyCode.ESC),
            key("r_tab", ShortcutKeyCode.TAB),
            key("r_ctrl", ShortcutKeyCode.CTRL),
            key("r_alt", ShortcutKeyCode.ALT),
            key("r_up", ShortcutKeyCode.UP),
            key("r_down", ShortcutKeyCode.DOWN),
            key("r_left", ShortcutKeyCode.LEFT),
            key("r_right", ShortcutKeyCode.RIGHT),
            key("r_q", ShortcutKeyCode.QUESTION),
            key("r_sp", ShortcutKeyCode.SPACE),
            key("r_ctrlc", ShortcutKeyCode.CTRL_C),
            key("r_ctrlz", ShortcutKeyCode.CTRL_Z),
            key("r_pipe", ShortcutKeyCode.PIPE),
            key("r_home", ShortcutKeyCode.HOME),
            key("r_end", ShortcutKeyCode.END),
            key("r_ctrll", ShortcutKeyCode.CTRL_L),
            key("r_slash", ShortcutKeyCode.SLASH)
        )
    )

    val serverPhraseSet: ShortcutProfile = ShortcutProfile(
        id = BUILTIN_PHRASES_SERVER_ID,
        name = "Server Phrases",
        isBuiltIn = true,
        kind = ShortcutKind.PHRASE_SET,
        items = listOf(
            phrase("sp_ll", "ls -la", "ls -la"),
            phrase("sp_ps", "ps aux", "ps aux"),
            phrase("sp_df", "df -h", "df -h"),
            phrase("sp_ip", "ip a", "ip a"),
            phrase("sp_top", "top", "top")
        )
    )

    val routerPhraseSet: ShortcutProfile = ShortcutProfile(
        id = BUILTIN_PHRASES_ROUTER_ID,
        name = "Router Phrases",
        isBuiltIn = true,
        kind = ShortcutKind.PHRASE_SET,
        items = listOf(
            phrase("rp_quit", "QUIT", "quit"),
            phrase("rp_disp_int", "Int Brief", "display interface brief"),
            phrase("rp_disp_ip", "IP Brief", "display ip interface brief"),
            phrase("rp_disp_rt", "Routes", "display ip routing-table"),
            phrase("rp_disp_cur", "Cur Conf", "display current-configuration")
        )
    )

    val serverProfile: ShortcutProfile = ShortcutProfile(
        id = BUILTIN_SERVER_ID,
        name = "Server Default",
        isBuiltIn = true,
        kind = ShortcutKind.COMBO,
        keyProfileId = BUILTIN_KEYS_SERVER_ID,
        phraseProfileId = BUILTIN_PHRASES_SERVER_ID,
        items = serverKeySet.items
    )

    val routerProfile: ShortcutProfile = ShortcutProfile(
        id = BUILTIN_ROUTER_ID,
        name = "Router Default",
        isBuiltIn = true,
        kind = ShortcutKind.COMBO,
        keyProfileId = BUILTIN_KEYS_ROUTER_ID,
        phraseProfileId = BUILTIN_PHRASES_ROUTER_ID,
        items = routerKeySet.items + routerPhraseSet.items.take(1)
    )

    val builtInKeySets: List<ShortcutProfile> = listOf(serverKeySet, routerKeySet)
    val builtInPhraseSets: List<ShortcutProfile> = listOf(serverPhraseSet, routerPhraseSet)
    val builtIns: List<ShortcutProfile> = listOf(serverProfile, routerProfile)

    fun isBuiltInId(id: String): Boolean =
        id == BUILTIN_SERVER_ID ||
            id == BUILTIN_ROUTER_ID ||
            id == BUILTIN_KEYS_SERVER_ID ||
            id == BUILTIN_KEYS_ROUTER_ID ||
            id == BUILTIN_PHRASES_SERVER_ID ||
            id == BUILTIN_PHRASES_ROUTER_ID

    private fun mergeByKind(
        customProfiles: List<ShortcutProfile>,
        builtInList: List<ShortcutProfile>,
        targetKind: ShortcutKind
    ): List<ShortcutProfile> {
        val pureCustom = customProfiles.filter { it.kind == targetKind && !isBuiltInId(it.id) }
        val resolvedBuiltIns = builtInList.map { base ->
            customProfiles.firstOrNull { it.id == base.id }?.let { override ->
                override.copy(
                    kind = targetKind,
                    keyProfileId = override.keyProfileId ?: base.keyProfileId,
                    phraseProfileId = override.phraseProfileId ?: base.phraseProfileId
                )
            } ?: base
        }
        return pureCustom + resolvedBuiltIns
    }

    /** Combo shortcut schemes (selectable on sessions/groups). */
    fun mergedSchemes(customProfiles: List<ShortcutProfile>): List<ShortcutProfile> =
        mergeByKind(customProfiles, builtIns, ShortcutKind.COMBO)

    /** User-created combo schemes only (excludes built-in presets, KEY_SET, and PHRASE_SET). */
    fun customComboSchemes(customProfiles: List<ShortcutProfile>): List<ShortcutProfile> =
        customProfiles.filter { it.kind == ShortcutKind.COMBO && !isBuiltInId(it.id) }

    /** Special-key sets for Row 1. */
    fun mergedKeySets(customProfiles: List<ShortcutProfile>): List<ShortcutProfile> =
        mergeByKind(customProfiles, builtInKeySets, ShortcutKind.KEY_SET)

    /** Custom phrase groups for Row 2. */
    fun mergedPhraseSets(customProfiles: List<ShortcutProfile>): List<ShortcutProfile> =
        mergeByKind(customProfiles, builtInPhraseSets, ShortcutKind.PHRASE_SET)

    /**
     * Resolves the effective combo scheme for a terminal tab.
     * Priority: Session binding > Group binding > Built-in Auto (Router vs Server).
     */
    fun resolve(
        sessionProfileId: String?,
        groupProfileId: String?,
        customProfiles: List<ShortcutProfile>,
        effectivePeerType: PeerType
    ): ShortcutProfile {
        val combos = mergedSchemes(customProfiles)
        val sessionMatch = sessionProfileId?.let { id -> combos.firstOrNull { it.id == id } }
        if (sessionMatch != null) return sessionMatch
        val groupMatch = groupProfileId?.let { id -> combos.firstOrNull { it.id == id } }
        if (groupMatch != null) return groupMatch
        val autoId = if (effectivePeerType == PeerType.ROUTER) BUILTIN_ROUTER_ID else BUILTIN_SERVER_ID
        return combos.firstOrNull { it.id == autoId }
            ?: if (effectivePeerType == PeerType.ROUTER) routerProfile else serverProfile
    }

    /**
     * Resolves both Row 1 (special keys) and Row 2 (custom phrases) for a terminal tab,
     * supporting independent KeySet/PhraseSet composition as well as legacy mixed profiles.
     */
    fun resolveCombo(
        sessionProfileId: String?,
        groupProfileId: String?,
        customProfiles: List<ShortcutProfile>,
        effectivePeerType: PeerType
    ): ResolvedShortcutBar {
        val scheme = resolve(sessionProfileId, groupProfileId, customProfiles, effectivePeerType)
        val keySets = mergedKeySets(customProfiles)
        val phraseSets = mergedPhraseSets(customProfiles)
        val defaultKeySet = if (effectivePeerType == PeerType.ROUTER) routerKeySet else serverKeySet
        val defaultPhraseSet = if (effectivePeerType == PeerType.ROUTER) routerPhraseSet else serverPhraseSet

        val hasLegacyItems = scheme.keyProfileId == null && scheme.phraseProfileId == null && scheme.items.isNotEmpty()
        val resolvedKeyProfile = scheme.keyProfileId?.let { id -> keySets.firstOrNull { it.id == id } }
            ?: if (hasLegacyItems) {
                ShortcutProfile(
                    id = scheme.id,
                    name = scheme.name,
                    items = scheme.items.filter { it.type == ShortcutItemType.KEY },
                    kind = ShortcutKind.KEY_SET
                )
            } else {
                keySets.firstOrNull { it.id == defaultKeySet.id } ?: defaultKeySet
            }

        val resolvedPhraseProfile = scheme.phraseProfileId?.let { id -> phraseSets.firstOrNull { it.id == id } }
            ?: if (hasLegacyItems) {
                ShortcutProfile(
                    id = scheme.id,
                    name = scheme.name,
                    items = scheme.items.filter { it.type == ShortcutItemType.PHRASE },
                    kind = ShortcutKind.PHRASE_SET
                )
            } else {
                phraseSets.firstOrNull { it.id == defaultPhraseSet.id } ?: defaultPhraseSet
            }

        val row1Keys = resolvedKeyProfile.items.filter { it.type == ShortcutItemType.KEY }
            .ifEmpty { resolvedKeyProfile.items }
        val row2Phrases = resolvedPhraseProfile.items.filter { it.type == ShortcutItemType.PHRASE }
            .ifEmpty { if (resolvedPhraseProfile.kind == ShortcutKind.PHRASE_SET) resolvedPhraseProfile.items else emptyList() }

        return ResolvedShortcutBar(
            scheme = scheme,
            keyProfile = resolvedKeyProfile,
            phraseProfile = resolvedPhraseProfile,
            keys = row1Keys,
            phrases = row2Phrases
        )
    }
}

data class SessionGroup(
    val id: String,
    val name: String,
    val notes: String = "",
    val sortOrder: Int = 0,
    val shortcutProfileId: String? = null,
    val createdAt: Long = 0L
)

enum class AppLockMode {
    FIRST_LAUNCH,
    ON_BACKGROUND
}

enum class PortForwardType(val flag: String, val label: String) {
    LOCAL("-L", "Local (-L)"),
    REMOTE("-R", "Remote (-R)"),
    DYNAMIC("-D", "Dynamic (-D)")
}

data class PortForwardRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "",
    val type: PortForwardType = PortForwardType.LOCAL,
    val bindHost: String = "127.0.0.1",
    val localPort: Int = 8080,
    val targetHost: String = "127.0.0.1",
    val targetPort: Int = 80,
    val enabled: Boolean = true
) {
    fun summary(): String = when (type) {
        PortForwardType.LOCAL -> "-L $bindHost:$localPort → $targetHost:$targetPort"
        PortForwardType.REMOTE -> "-R $localPort → $targetHost:$targetPort"
        PortForwardType.DYNAMIC -> "-D $bindHost:$localPort (SOCKS5)"
    }
}

enum class PortForwardState {
    ACTIVE,
    STOPPED,
    ERROR
}

data class PortForwardStatus(
    val ruleId: String,
    val state: PortForwardState,
    val message: String = ""
)

object PortForwardCodec {
    fun encode(rules: List<PortForwardRule>): String {
        val arr = org.json.JSONArray()
        rules.forEach { r ->
            arr.put(
                org.json.JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("type", r.type.name)
                    put("bindHost", r.bindHost)
                    put("localPort", r.localPort)
                    put("targetHost", r.targetHost)
                    put("targetPort", r.targetPort)
                    put("enabled", r.enabled)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<PortForwardRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = runCatching {
                        PortForwardType.valueOf(obj.optString("type", PortForwardType.LOCAL.name))
                    }.getOrDefault(PortForwardType.LOCAL)
                    val localPort = obj.optInt("localPort", 0)
                    if (localPort !in 1..65535) continue
                    val targetPort = obj.optInt("targetPort", 80).coerceIn(1, 65535)
                    add(
                        PortForwardRule(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            name = obj.optString("name"),
                            type = type,
                            bindHost = obj.optString("bindHost").ifBlank { "127.0.0.1" },
                            localPort = localPort,
                            targetHost = obj.optString("targetHost").ifBlank { "127.0.0.1" },
                            targetPort = targetPort,
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

data class SessionConfig(
    val id: String,
    val name: String,
    val groupName: String = "Default",
    val protocol: ProtocolType = ProtocolType.SSH,
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    val authType: AuthType = AuthType.PASSWORD,
    val keyId: String? = null,
    val credentialId: String? = null,
    val shortcutProfileId: String? = null,
    val useKeepalive: Boolean = true,
    val keepaliveIntervalSec: Int = 30,
    val timeoutSec: Int = 15,
    val encoding: String = "UTF-8",
    val terminalTheme: String = TerminalColorScheme.OBSIDIAN.id,
    val isFavorite: Boolean = false,
    val sortOrder: Int = 0,
    val lastConnectedAt: Long = 0L,
    val plaintextRiskAckAt: Long = 0L,
    val notes: String = "",
    val isEphemeral: Boolean = false,
    val portForwards: List<PortForwardRule> = emptyList(),
    val logonActions: List<LogonActionRule> = emptyList()
) {
    companion object {
        /** Canonical duplicate key requiring session name, host/IP, port, and username to all match. */
        fun duplicateKey(name: String, host: String, port: Int, username: String): String =
            "${name.trim().lowercase()}\u0000${host.trim().lowercase()}\u0000$port\u0000${username.trim().lowercase()}"

        fun effectiveUsername(config: SessionConfig, credentials: List<CredentialProfile>): String {
            val linked = config.credentialId?.let { id -> credentials.firstOrNull { it.id == id } }
            return (linked?.username ?: config.username).trim()
        }

        fun findDuplicate(
            candidate: SessionConfig,
            existingSessions: List<SessionConfig>,
            credentials: List<CredentialProfile>
        ): SessionConfig? {
            val key = duplicateKey(
                candidate.name,
                candidate.host,
                candidate.port,
                effectiveUsername(candidate, credentials)
            )
            return existingSessions.firstOrNull { existing ->
                existing.id != candidate.id &&
                    duplicateKey(
                        existing.name,
                        existing.host,
                        existing.port,
                        effectiveUsername(existing, credentials)
                    ) == key
            }
        }
    }
}

/**
 * SecureCRT-style Expect/Send logon action rule executed sequentially after connecting.
 * `send` supports macro placeholders like `{PWD}` resolved from Macro Manager at connect time.
 */
data class LogonActionRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val expect: String = "",
    val send: String = "",
    val appendEnter: Boolean = true,
    val isRegex: Boolean = false,
    val hideInLog: Boolean = false,
    val enabled: Boolean = true
)

object LogonActionCodec {
    fun encode(rules: List<LogonActionRule>): String {
        val arr = org.json.JSONArray()
        rules.forEach { r ->
            arr.put(
                org.json.JSONObject().apply {
                    put("id", r.id)
                    put("expect", r.expect)
                    put("send", r.send)
                    put("appendEnter", r.appendEnter)
                    put("isRegex", r.isRegex)
                    put("hideInLog", r.hideInLog)
                    put("enabled", r.enabled)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<LogonActionRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expect = obj.optString("expect", "")
                    if (expect.isEmpty()) continue
                    add(
                        LogonActionRule(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            expect = expect,
                            send = obj.optString("send", ""),
                            appendEnter = obj.optBoolean("appendEnter", true),
                            isRegex = obj.optBoolean("isRegex", false),
                            hideInLog = obj.optBoolean("hideInLog", false),
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Reusable macro metadata stored in Room. The macro's value is always stored separately
 * inside the Keystore-encrypted SecretVault.
 */
data class MacroEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
    val isSecret: Boolean = true,
    val hasValue: Boolean = false,
    val updatedAt: Long = 0L
)

object MacroEngine {
    private val NAME_REGEX = Regex("^[A-Z0-9_.-]{1,40}$")
    private val PLACEHOLDER_REGEX = Regex("""\{([A-Za-z0-9_.-]{1,40})\}""")

    fun normalizeName(raw: String): String =
        raw.trim().removePrefix("{").removeSuffix("}").trim().uppercase()

    fun isValidName(raw: String): Boolean = NAME_REGEX.matches(normalizeName(raw))

    fun placeholder(name: String): String = "{${normalizeName(name)}}"

    fun extractPlaceholders(template: String): List<String> =
        PLACEHOLDER_REGEX.findAll(template).map { it.groupValues[1].uppercase() }.distinct().toList()

    data class Resolution(
        val text: String,
        val missingNames: List<String>,
        val usedNames: List<String>
    )

    fun resolve(template: String, values: Map<String, String>): Resolution {
        val normalizedMap = values.entries.associate { it.key.uppercase() to it.value }
        val missing = linkedSetOf<String>()
        val used = linkedSetOf<String>()
        val out = PLACEHOLDER_REGEX.replace(template) { match ->
            val key = match.groupValues[1].uppercase()
            val replacement = normalizedMap[key]
            if (replacement != null) {
                used.add(key)
                replacement
            } else {
                missing.add(key)
                match.value
            }
        }
        return Resolution(
            text = out,
            missingNames = missing.toList(),
            usedNames = used.toList()
        )
    }
}

enum class PasswordPromptReason {
    MISSING,
    WRONG_PASSWORD
}

data class PasswordRetryRequest(
    val tabId: String,
    val config: SessionConfig,
    val reason: PasswordPromptReason,
    val detailMessage: String = ""
)

data class HostKeyChallenge(
    val sessionTabId: String,
    val host: String,
    val port: Int,
    val algorithm: String,
    val publicKeyBase64: String,
    val fingerprintSha256: String,
    val fingerprintMd5: String,
    val isChanged: Boolean,
    val previousFingerprintSha256: String? = null
)

data class AuthPromptChallenge(
    val sessionTabId: String,
    val title: String,
    val instruction: String,
    val prompts: List<String>,
    val echoFlags: List<Boolean>
)

data class RemoteFile(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val permissions: String,
    val modifiedAt: Long,
    val owner: String = "",
    val isSymlink: Boolean = false
)

enum class TransferDirection { UPLOAD, DOWNLOAD }

enum class TransferStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
    SKIPPED
}

enum class KeyAlgorithm(val label: String, val defaultBits: Int) {
    ED25519("ED25519", 256),
    ECDSA("ECDSA (P-256)", 256),
    RSA_2048("RSA-2048", 2048),
    RSA_4096("RSA-4096", 4096)
}

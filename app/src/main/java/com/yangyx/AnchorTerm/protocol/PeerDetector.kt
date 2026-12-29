package com.yangyx.AnchorTerm.protocol

import com.yangyx.AnchorTerm.model.PeerInfo
import com.yangyx.AnchorTerm.model.PeerType
import com.yangyx.AnchorTerm.model.PeerVendor
import com.yangyx.AnchorTerm.model.SessionConfig

/**
 * Detects whether an SSH/Telnet peer is a Server (Linux/Unix) or a network Router
 * (Huawei/H3C/ZTE/Cisco/Juniper/etc.), and extracts device sysname/hostname from CLI prompts
 * when the user leaves the session name empty.
 */
object PeerDetector {

    private val ANSI_CSI_OSC = Regex("\u001B(?:\\[[0-?]*[ -/]*[@-~]|\\][^\\u0007\\u001B]*(?:\\u0007|\\u001B\\\\)|[@-Z\\\\-_])")

    // Huawei / H3C user view prompt: <HZ-GUYI-NE40E-S1>
    private val HUAWEI_USER_PROMPT = Regex("^\\s*<([A-Za-z0-9][A-Za-z0-9._-]{1,62})>\\s*$")

    // Huawei / H3C system/sub-view prompt: [HZ-GUYI-NE40E-S1], [~HZ-GUYI-NE40E-S1-GigabitEthernet0/1/0]
    private val HUAWEI_SYS_PROMPT = Regex("^\\s*\\[~?([A-Za-z0-9][A-Za-z0-9._-]{1,62})(?:-[A-Za-z0-9/._]+)?\\]\\s*$")

    // ZTE / Cisco / Juniper-style router prompt: JH-XDL-T8000-CR1#, CoreSW(config)#, Router>
    private val ROUTER_HASH_PROMPT = Regex("^\\s*([A-Za-z0-9][A-Za-z0-9._-]{1,62})(?:\\([A-Za-z0-9/_-]+\\))?\\s*[#>]\\s*$")

    // Linux / Unix shell prompt: root@web-01:~#, [ops@prod-app-01 ~]$, [root@OpenWrt-ESXi-2:01:48 PM ~] #
    private val LINUX_PROMPT = Regex("^\\s*\\[?([A-Za-z0-9._-]+)@([A-Za-z0-9._-]+)(?:[:\\s][^\\r\\n$#]*)?\\]?\\s*[$#%]>?\\s*$")

    // Bare Linux user@host prompt without trailing sigil (e.g. yyx@kali or [root@host])
    private val LINUX_BARE_USER_HOST = Regex("^\\s*\\[?([A-Za-z0-9._-]+)@([A-Za-z0-9._-]+)\\]?\\s*$")

    // Trailing timestamp embedded in custom OpenWrt/BusyBox PS1 like OpenWrt-ESXi-2:01:48 PM
    private val LINUX_HOST_TIME_SUFFIX = Regex("-[0-2]?\\d(?=:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?\\b)")
    private val LINUX_PROMPT_FULL_HOST_TIME = Regex("^\\s*\\[?([A-Za-z0-9._-]+)@([A-Za-z0-9._-]+)-[0-2]?\\d:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?(?:[:\\s][^\\r\\n$#]*)?\\]?\\s*[$#%]>?\\s*$")

    private val EMAIL_TLDS = setOf(".com", ".cn", ".net", ".org", ".edu", ".gov", ".io", ".me", ".co", ".info", ".biz")

    // Non-sysname angle-bracket tokens commonly printed by network CLIs / help output.
    private val IGNORED_BRACKET_TOKENS = setOf(
        "cr", "string", "integer", "text", "more", "eof", "none", "null", "html", "head",
        "body", "div", "span", "xml", "ok", "error", "warning", "info", "yes", "no"
    )

    // Words that appear standalone before '#' or '>' in banners/notes and shouldn't be treated as sysname.
    private val IGNORED_HASH_TOKENS = setOf(
        "username", "password", "login", "more", "info", "warning", "error", "note",
        "root", "admin", "huawei", "h3c", "zte", "cisco", "switch", "router", "host",
        "end", "eof", "exit", "quit", "help", "copyright", "version"
    )

    fun isAutoNameCandidate(config: SessionConfig): Boolean {
        val trimmed = config.name.trim()
        return trimmed.isEmpty() ||
            trimmed == "${config.host}:${config.port}" ||
            trimmed == config.host
    }

    fun stripAnsi(input: String): String {
        if (input.isEmpty()) return input
        return input
            .replace(ANSI_CSI_OSC, "")
            .replace("\u0007", "")
            .replace("\r", "")
    }

    fun detectFromBanner(serverVersion: String): PeerInfo {
        val banner = serverVersion.trim()
        val lower = banner.lowercase()
        return when {
            lower.isEmpty() -> PeerInfo(PeerType.UNKNOWN, PeerVendor.UNKNOWN, banner)
            containsAny(lower, "huawei", "vrp", "netengine", "ne40", "ne20", "ne8000", "s5700", "s6700", "s7700", "s9300", "ce6800", "ce12800", "h3c", "comware") ->
                PeerInfo(PeerType.ROUTER, PeerVendor.HUAWEI_H3C, banner)
            containsAny(lower, "zte", "zxros", "zxr10", "t8000", "m6000", "c300", "c600") ->
                PeerInfo(PeerType.ROUTER, PeerVendor.ZTE, banner)
            containsAny(lower, "cisco", "ios", "nx-os", "nxos", "catalyst", "asr", "crs", "asa") ->
                PeerInfo(PeerType.ROUTER, PeerVendor.CISCO, banner)
            containsAny(lower, "junos", "juniper") ->
                PeerInfo(PeerType.ROUTER, PeerVendor.JUNIPER, banner)
            containsAny(lower, "ruijie", "rgos", "mikrotik", "routeros", "arista", "eos", "maipu", "fiberhome", "fortios", "nokia", "sros", "alcatel") ->
                PeerInfo(PeerType.ROUTER, PeerVendor.OTHER_ROUTER, banner)
            containsAny(lower, "openssh", "dropbear", "ubuntu", "debian", "centos", "redhat", "rhel", "fedora", "alpine", "freebsd", "sun_ssh", "paramiko", "golang", "ssh-2.0-go") ->
                PeerInfo(PeerType.SERVER, PeerVendor.LINUX_UNIX, banner)
            else -> PeerInfo(PeerType.UNKNOWN, PeerVendor.UNKNOWN, banner)
        }
    }

    fun detectFromOutput(rawLines: List<String>, current: PeerInfo = PeerInfo()): PeerInfo {
        var type = current.type
        var vendor = current.vendor
        var sysname = current.sysname

        val cleanLines = rawLines
            .map { stripAnsi(it).trimEnd() }
            .filter { it.isNotBlank() }

        // First scan welcome banners / output text for vendor clues if vendor unknown.
        if (vendor == PeerVendor.UNKNOWN) {
            for (line in cleanLines) {
                val lower = line.lowercase()
                when {
                    containsAny(lower, "huawei versatile routing platform", "vrp (r)", "huawei technologies", "h3c comware", "comware software") -> {
                        type = PeerType.ROUTER
                        vendor = PeerVendor.HUAWEI_H3C
                    }
                    containsAny(lower, "zte corporation", "zxros", "zxr10", "t8000", "m6000") -> {
                        type = PeerType.ROUTER
                        vendor = PeerVendor.ZTE
                    }
                    containsAny(lower, "cisco ios", "cisco nexus", "catalyst", "cisco systems") -> {
                        type = PeerType.ROUTER
                        vendor = PeerVendor.CISCO
                    }
                    containsAny(lower, "junos", "juniper networks") -> {
                        type = PeerType.ROUTER
                        vendor = PeerVendor.JUNIPER
                    }
                }
            }
        }

        // Scan prompts from the bottom (most recent line first) so live prompt wins.
        for (line in cleanLines.asReversed()) {
            // Skip AnchorTerm's own status messages and common separators/paging lines.
            if (line.startsWith("[AnchorTerm]") || line.startsWith("[MobileTerm]") || line.startsWith("----") || line.contains("More")) {
                continue
            }

            // 1. Check Linux/Unix prompt first whenever '@' is present.
            if (line.contains('@')) {
                val hostToken = extractLinuxHostToken(line, vendor)
                if (hostToken != null) {
                    if (type == PeerType.UNKNOWN || vendor == PeerVendor.LINUX_UNIX) {
                        type = PeerType.SERVER
                        vendor = PeerVendor.LINUX_UNIX
                    }
                    if (sysname == null && isValidSysname(hostToken, strict = false)) {
                        sysname = hostToken
                    }
                    break
                }
            }

            // 2. Huawei / H3C user view prompt: <HZ-GUYI-NE40E-S1>
            val huaweiUser = HUAWEI_USER_PROMPT.matchEntire(line)
            if (huaweiUser != null) {
                val candidate = huaweiUser.groupValues[1]
                if (isValidBracketSysname(candidate)) {
                    type = PeerType.ROUTER
                    if (vendor == PeerVendor.UNKNOWN || vendor == PeerVendor.LINUX_UNIX) {
                        vendor = PeerVendor.HUAWEI_H3C
                    }
                    if (sysname == null) sysname = candidate
                    break
                }
            }

            // 3. Huawei / H3C system view prompt: [HZ-GUYI-NE40E-S1] or [~HZ-GUYI-NE40E-S1-vlan10]
            val huaweiSys = HUAWEI_SYS_PROMPT.matchEntire(line)
            if (huaweiSys != null && (vendor == PeerVendor.HUAWEI_H3C || line.startsWith("[~"))) {
                val candidate = huaweiSys.groupValues[1]
                if (isValidBracketSysname(candidate)) {
                    type = PeerType.ROUTER
                    vendor = PeerVendor.HUAWEI_H3C
                    if (sysname == null) sysname = candidate
                    break
                }
            }

            // 4. ZTE / Cisco / Juniper-style prompt: JH-XDL-T8000-CR1# or Core(config)#
            val hashMatch = ROUTER_HASH_PROMPT.matchEntire(line)
            if (hashMatch != null && !line.contains('@') && !line.contains("://")) {
                val candidate = hashMatch.groupValues[1]
                if (isValidHashSysname(candidate, vendor)) {
                    // Only treat bare `#`/`>` prompt as Router if not already confirmed Linux server
                    // (or if it clearly looks like a network device name with digits/hyphens/uppercase).
                    val looksLikeRouterName = candidate.contains('-') || candidate.contains('_') ||
                        line.contains("(config") || vendor != PeerVendor.LINUX_UNIX
                    if (looksLikeRouterName) {
                        type = PeerType.ROUTER
                        if (vendor == PeerVendor.UNKNOWN && (candidate.contains("T8000", ignoreCase = true) || candidate.contains("ZXR", ignoreCase = true) || candidate.contains("CR", ignoreCase = false))) {
                            vendor = PeerVendor.ZTE
                        }
                        if (sysname == null) sysname = candidate
                        break
                    }
                }
            }
        }

        return PeerInfo(
            type = type,
            vendor = vendor,
            serverBanner = current.serverBanner,
            sysname = sysname
        )
    }

    private fun isValidBracketSysname(token: String): Boolean {
        if (!isValidSysname(token, strict = true)) return false
        val lower = token.lowercase()
        if (lower in IGNORED_BRACKET_TOKENS) return false
        // Skip pure numeric range hints like <0-65535>
        if (token.all { it.isDigit() || it == '-' || it == '.' }) return false
        return true
    }

    private fun isValidHashSysname(token: String, vendor: PeerVendor): Boolean {
        if (!isValidSysname(token, strict = true)) return false
        val lower = token.lowercase()
        if (lower in IGNORED_HASH_TOKENS && vendor == PeerVendor.UNKNOWN) return false
        if (token.all { it.isDigit() || it == '-' || it == '.' }) return false
        return true
    }

    private fun extractLinuxHostToken(line: String, vendor: PeerVendor): String? {
        // First handle custom PS1 with embedded clock right after hostname, e.g. [root@OpenWrt-ESXi-2:01:48 PM ~] #
        LINUX_PROMPT_FULL_HOST_TIME.matchEntire(line)?.let { m ->
            val host = m.groupValues[2].trim().trimEnd('-')
            if (host.isNotEmpty()) return host
        }
        LINUX_PROMPT.matchEntire(line)?.let { m ->
            val rawHost = m.groupValues[2].trim()
            val cleaned = rawHost.replace(LINUX_HOST_TIME_SUFFIX, "").trimEnd('-')
            if (cleaned.isNotEmpty()) return cleaned
        }
        // Only accept bare `user@host` when it doesn't look like an email address and peer isn't a router.
        if (vendor == PeerVendor.UNKNOWN || vendor == PeerVendor.LINUX_UNIX) {
            LINUX_BARE_USER_HOST.matchEntire(line)?.let { m ->
                val rawHost = m.groupValues[2].trim()
                val lowerHost = rawHost.lowercase()
                if (EMAIL_TLDS.none { lowerHost.endsWith(it) }) {
                    return rawHost
                }
            }
        }
        return null
    }

    private fun isValidSysname(token: String, strict: Boolean): Boolean {
        val minLen = if (strict) 2 else 1
        if (token.length !in minLen..63) return false
        if (token.startsWith('-') || token.endsWith('-')) return false
        return token.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}

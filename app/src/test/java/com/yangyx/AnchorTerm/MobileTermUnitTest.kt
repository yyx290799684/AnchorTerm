package com.yangyx.AnchorTerm

import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.ErrorCode
import com.yangyx.AnchorTerm.model.PeerType
import com.yangyx.AnchorTerm.model.PeerVendor
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.ShortcutItem
import com.yangyx.AnchorTerm.model.ShortcutItemType
import com.yangyx.AnchorTerm.model.ShortcutKeyCode
import com.yangyx.AnchorTerm.model.ShortcutKind
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import com.yangyx.AnchorTerm.protocol.HostKeyChangedException
import com.yangyx.AnchorTerm.protocol.PeerDetector
import com.yangyx.AnchorTerm.protocol.ProtocolErrorMapper
import com.yangyx.AnchorTerm.security.LogRedactor
import com.yangyx.AnchorTerm.security.SessionExporter
import com.yangyx.AnchorTerm.server.LanWebConsoleServer
import com.yangyx.AnchorTerm.terminal.SecureCrtKeywordHighlighter
import com.yangyx.AnchorTerm.terminal.TermCell
import com.yangyx.AnchorTerm.terminal.TermPos
import com.yangyx.AnchorTerm.terminal.TerminalEmulator
import com.yangyx.AnchorTerm.terminal.TerminalKeyEncoder
import com.yangyx.AnchorTerm.terminal.TerminalSelection
import com.yangyx.AnchorTerm.ui.components.computeSiblingDisplacementY
import com.yangyx.AnchorTerm.ui.components.computeVerticalSwap
import com.yangyx.AnchorTerm.ui.components.computeVerticalTargetIndex
import com.yangyx.AnchorTerm.ui.components.moveItem
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

class MobileTermUnitTest {

    @Test
    fun terminalEmulatorHandlesAnsiColorsAndChineseWideChars() {
        val emu = TerminalEmulator(initialCols = 40, initialRows = 10)
        emu.writeText("\u001b[32mHello 中文终端!\u001b[0m\r\nLine 2")
        val text = emu.getAllText()
        assertTrue(text.contains("Hello 中文终端!"))
        assertTrue(text.contains("Line 2"))

        // Verify CJK wide character width = 2
        assertEquals(2, TerminalEmulator.charWidth('中'.code))
        assertEquals(2, TerminalEmulator.charWidth('终'.code))
        assertEquals(1, TerminalEmulator.charWidth('A'.code))
    }

    @Test
    fun terminalEmulatorHandlesSplitUtf8Packets() {
        val emu = TerminalEmulator(initialCols = 40, initialRows = 10)
        val full = "测试分包UTF8".toByteArray(Charsets.UTF_8)
        // Split every single byte across separate writes
        for (b in full) {
            emu.write(byteArrayOf(b), 1)
        }
        assertEquals("测试分包UTF8", emu.getAllText())
    }

    @Test
    fun terminalEmulatorPreservesScrollbackAndSupportsSearch() {
        val emu = TerminalEmulator(initialCols = 40, initialRows = 8, maxScrollback = 1000)
        for (i in 1..50) {
            emu.writeText("log entry #$i needle_${if (i % 10 == 0) "HIT" else "ok"}\r\n")
        }
        val matches = emu.search("needle_HIT")
        assertEquals(5, matches.size)
        val snap = emu.snapshot()
        assertTrue(snap.scrollbackCount > 30)
    }

    @Test
    fun terminalEmulatorResizePreservesContent() {
        val emu = TerminalEmulator(initialCols = 80, initialRows = 24)
        emu.writeText("KEEP_THIS_TEXT\r\nSECOND_LINE")
        emu.resize(40, 12)
        val text = emu.getAllText()
        assertTrue(text.contains("KEEP_THIS_TEXT"))
        assertTrue(text.contains("SECOND_LINE"))
    }

    @Test
    fun terminalKeyEncoderEncodesCtrlAndAlt() {
        assertArrayEquals(byteArrayOf(0x03), TerminalKeyEncoder.encodeText("c", ctrlActive = true, altActive = false))
        assertArrayEquals(byteArrayOf(0x04), TerminalKeyEncoder.encodeText("d", ctrlActive = true, altActive = false))
        assertArrayEquals(byteArrayOf(0x1B, 'x'.code.toByte()), TerminalKeyEncoder.encodeText("x", ctrlActive = false, altActive = true))
    }

    @Test
    fun logRedactorMasksSecretsAndPrivateKeys() {
        val raw = "password=superSecret123 Authorization: Bearer abc.def.ghi\n" +
            "-----BEGIN OPENSSH PRIVATE KEY-----\nSECRETBYTES\n-----END OPENSSH PRIVATE KEY-----"
        val sanitized = LogRedactor.redact(raw)
        assertFalse(sanitized.contains("superSecret123"))
        assertFalse(sanitized.contains("abc.def.ghi"))
        assertFalse(sanitized.contains("SECRETBYTES"))
        assertTrue(sanitized.contains("[REDACTED]"))
        assertTrue(sanitized.contains("[REDACTED PRIVATE KEY]"))
        assertEquals("[REDACTED INPUT]", LogRedactor.redactTerminalLine("[sudo] password for root:", "myRealPass!"))
    }

    @Test
    fun protocolErrorMapperReturnsActionableHints() {
        assertEquals(ErrorCode.HOST_KEY_CHANGED, ProtocolErrorMapper.map(HostKeyChangedException("changed")).code)
        assertEquals(ErrorCode.TLS_CERT_INVALID, ProtocolErrorMapper.map(SSLException("PKIX path failed")).code)
        assertEquals(ErrorCode.TIMEOUT, ProtocolErrorMapper.map(SocketTimeoutException("timeout")).code)
        assertEquals(ErrorCode.CONNECTION_REFUSED, ProtocolErrorMapper.map(ConnectException("refused")).code)
        assertTrue(ProtocolErrorMapper.map(SocketTimeoutException("timeout")).actionHint.isNotBlank())
    }

    @Test
    fun peerDetectorRecognizesHuaweiH3cZteAndLinuxPrompts() {
        val huaweiBanner = PeerDetector.detectFromBanner("SSH-2.0-Huawei-1.25")
        assertEquals(PeerType.ROUTER, huaweiBanner.type)
        assertEquals(PeerVendor.HUAWEI_H3C, huaweiBanner.vendor)

        val huaweiPrompt = PeerDetector.detectFromOutput(
            listOf("Warning: Telnet is insecure.", "\u001b[32m<HZ-GUYI-NE40E-S1>\u001b[0m"),
            huaweiBanner
        )
        assertEquals(PeerType.ROUTER, huaweiPrompt.type)
        assertEquals(PeerVendor.HUAWEI_H3C, huaweiPrompt.vendor)
        assertEquals("HZ-GUYI-NE40E-S1", huaweiPrompt.sysname)

        val huaweiSys = PeerDetector.detectFromOutput(
            listOf("[~HZ-GUYI-NE40E-S1-GigabitEthernet0/1/0]"),
            huaweiBanner
        )
        assertEquals("HZ-GUYI-NE40E-S1", huaweiSys.sysname)

        val ztePrompt = PeerDetector.detectFromOutput(
            listOf("ZTE Corporation ZXROS", "JH-XDL-T8000-CR1#")
        )
        assertEquals(PeerType.ROUTER, ztePrompt.type)
        assertEquals(PeerVendor.ZTE, ztePrompt.vendor)
        assertEquals("JH-XDL-T8000-CR1", ztePrompt.sysname)

        val ciscoPrompt = PeerDetector.detectFromOutput(
            listOf("Cisco IOS Software", "CoreSW-01(config)#")
        )
        assertEquals(PeerType.ROUTER, ciscoPrompt.type)
        assertEquals(PeerVendor.CISCO, ciscoPrompt.vendor)
        assertEquals("CoreSW-01", ciscoPrompt.sysname)

        val linuxBanner = PeerDetector.detectFromBanner("SSH-2.0-OpenSSH_9.6p1 Ubuntu-3ubuntu13")
        assertEquals(PeerType.SERVER, linuxBanner.type)
        assertEquals(PeerVendor.LINUX_UNIX, linuxBanner.vendor)
        val linuxPrompt = PeerDetector.detectFromOutput(
            listOf("Welcome to Ubuntu 24.04", "root@prod-web-01:~#"),
            linuxBanner
        )
        assertEquals(PeerType.SERVER, linuxPrompt.type)
        assertEquals(PeerVendor.LINUX_UNIX, linuxPrompt.vendor)
        assertEquals("prod-web-01", linuxPrompt.sysname)
    }

    @Test
    fun peerDetectorIgnoresNoiseAndChecksAutoNameCandidates() {
        val ignored = PeerDetector.detectFromOutput(
            listOf("[AnchorTerm] Connecting...", "---- More ----", "<cr>", "<0-65535>")
        )
        assertEquals(PeerType.UNKNOWN, ignored.type)
        assertEquals(null, ignored.sysname)

        assertTrue(PeerDetector.isAutoNameCandidate(SessionConfig(id = "s1", name = "", host = "10.0.0.1", port = 22)))
        assertTrue(PeerDetector.isAutoNameCandidate(SessionConfig(id = "s2", name = "10.0.0.1:22", host = "10.0.0.1", port = 22)))
        assertTrue(PeerDetector.isAutoNameCandidate(SessionConfig(id = "s3", name = "10.0.0.1", host = "10.0.0.1", port = 22)))
        assertFalse(PeerDetector.isAutoNameCandidate(SessionConfig(id = "s4", name = "Core Router", host = "10.0.0.1", port = 22)))
    }

    @Test
    fun terminalEmulatorGetTailLinesIncludesPromptWithoutNewline() {
        val emu = TerminalEmulator(initialCols = 60, initialRows = 10)
        emu.writeText("Huawei Versatile Routing Platform Software\r\n<HZ-GUYI-NE40E-S1>")
        val tail = emu.getTailLines(8)
        assertTrue(tail.any { it.contains("<HZ-GUYI-NE40E-S1>") })
        val detected = PeerDetector.detectFromOutput(tail)
        assertEquals(PeerType.ROUTER, detected.type)
        assertEquals("HZ-GUYI-NE40E-S1", detected.sysname)
    }

    @Test
    fun terminalEmulatorWordWrapToggleMergesSoftWrappedLines() {
        val emu = TerminalEmulator(initialCols = 20, initialRows = 8)
        val longLine = "0123456789abcdefghijKLMNOPQRSTUVWXYZ0123456789end!"
        emu.writeText(longLine)

        val wrapped = emu.snapshot(wrapMode = true)
        assertTrue(wrapped.wrapMode)
        assertEquals(20, wrapped.maxCols)

        val unwrapped = emu.snapshot(wrapMode = false)
        assertFalse(unwrapped.wrapMode)
        assertTrue(unwrapped.maxCols >= longLine.length)
        val mergedLine = unwrapped.lines.first().joinToString("") { it.char }.trimEnd()
        assertEquals(longLine, mergedLine)
        assertEquals(0, unwrapped.cursorRow)
        assertEquals(longLine.length, unwrapped.cursorCol)
    }

    @Test
    fun terminalEmulatorNoWrapSurvivesKeyboardShowAndHideResize() {
        val emu = TerminalEmulator(initialCols = 24, initialRows = 14)
        val firstLong = "FIRST_LONG_LINE_0123456789abcdefghijklmnopqrstuvwxyz_END1"
        val secondLong = "SECOND_LONG_LINE_ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789_END2"
        emu.writeText("$firstLong\r\n")
        emu.writeText("$secondLong\r\n")
        emu.writeText("prompt> ")

        // Simulate soft keyboard opening (vertical shrink, pushing top wrapped rows into scrollback)
        emu.resize(24, 8)
        val whileKeyboardOpen = emu.snapshot(wrapMode = false)
        val openTexts = whileKeyboardOpen.lines.map { line -> line.joinToString("") { it.char }.trimEnd() }
        assertTrue("Expected firstLong to stay unwrapped while keyboard is open: $openTexts", openTexts.contains(firstLong))
        assertTrue("Expected secondLong to stay unwrapped while keyboard is open: $openTexts", openTexts.contains(secondLong))

        // Simulate soft keyboard hiding (vertical expand back to full height)
        emu.resize(24, 14)
        val afterKeyboardHide = emu.snapshot(wrapMode = false)
        val hideTexts = afterKeyboardHide.lines.map { line -> line.joinToString("") { it.char }.trimEnd() }
        assertTrue("Expected firstLong to stay unwrapped after keyboard hides: $hideTexts", hideTexts.contains(firstLong))
        assertTrue("Expected secondLong to stay unwrapped after keyboard hides: $hideTexts", hideTexts.contains(secondLong))
        assertTrue("Expected prompt to remain intact: $hideTexts", hideTexts.any { it.startsWith("prompt>") })
    }

    @Test
    fun shortcutPresetsResolvePrioritySessionOverGroupOverAuto() {
        val groupScheme = ShortcutProfile(
            id = "grp_scheme",
            name = "Group Ops",
            items = listOf(ShortcutItem("i1", "Show", ShortcutItemType.PHRASE, "show ver", true))
        )
        val sessionScheme = ShortcutProfile(
            id = "ses_scheme",
            name = "Session Custom",
            items = listOf(ShortcutItem("i2", "ESC", ShortcutItemType.KEY, ShortcutKeyCode.ESC.name))
        )
        val customs = listOf(groupScheme, sessionScheme)

        // Session binding overrides group binding
        val s1 = ShortcutPresets.resolve("ses_scheme", "grp_scheme", customs, PeerType.ROUTER)
        assertEquals("ses_scheme", s1.id)

        // Group binding overrides Auto Router/Server preset
        val s2 = ShortcutPresets.resolve(null, "grp_scheme", customs, PeerType.ROUTER)
        assertEquals("grp_scheme", s2.id)

        // Deleted/missing session ID falls back to group binding
        val s3 = ShortcutPresets.resolve("deleted_id", "grp_scheme", customs, PeerType.SERVER)
        assertEquals("grp_scheme", s3.id)

        // Both null falls back to Router or Server auto preset
        assertEquals(
            ShortcutPresets.BUILTIN_ROUTER_ID,
            ShortcutPresets.resolve(null, null, customs, PeerType.ROUTER).id
        )
        assertEquals(
            ShortcutPresets.BUILTIN_SERVER_ID,
            ShortcutPresets.resolve(null, null, customs, PeerType.SERVER).id
        )
    }

    @Test
    fun shortcutKeyEncoderEncodesSpecialKeysAndModifiers() {
        assertArrayEquals(TerminalKeyEncoder.ESC, TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.ESC))
        assertArrayEquals(TerminalKeyEncoder.UP, TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.UP))
        assertArrayEquals(TerminalKeyEncoder.CTRL_C, TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.CTRL_C))
        assertArrayEquals("\u001bOP".toByteArray(), TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.F1))
        assertArrayEquals(byteArrayOf(0x1B, '|'.code.toByte()), TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.PIPE, altActive = true))
        assertEquals(null, TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.CTRL))
        assertEquals(null, TerminalKeyEncoder.encodeShortcutKey(ShortcutKeyCode.ALT))
    }

    @Test
    fun builtInPresetOverrideAppliesToAutoAndMergedSchemes() {
        val customPhrase = ShortcutItem("p1", "Ver", ShortcutItemType.PHRASE, "display version", true)
        val overriddenRouter = ShortcutProfile(
            id = ShortcutPresets.BUILTIN_ROUTER_ID,
            name = "Router Default",
            items = listOf(customPhrase),
            isBuiltIn = false
        )
        val extraCustom = ShortcutProfile(
            id = "custom_ops",
            name = "Ops",
            items = listOf(ShortcutItem("k1", "ESC", ShortcutItemType.KEY, ShortcutKeyCode.ESC.name))
        )
        val list = listOf(overriddenRouter, extraCustom)

        // Auto mode picks up the overridden built-in router preset
        val autoResolved = ShortcutPresets.resolve(null, null, list, PeerType.ROUTER)
        assertEquals(listOf(customPhrase), autoResolved.items)

        // mergedSchemes deduplicates built-in IDs cleanly
        val merged = ShortcutPresets.mergedSchemes(list)
        assertEquals(3, merged.size)
        assertEquals("custom_ops", merged[0].id)
        assertEquals(ShortcutPresets.BUILTIN_SERVER_ID, merged[1].id)
        assertEquals(ShortcutPresets.BUILTIN_ROUTER_ID, merged[2].id)
        assertEquals(listOf(customPhrase), merged[2].items)
    }

    @Test
    fun lanServerParsesFlexibleCsvAndShorthandAndValidatesPin() {
        val pin = LanWebConsoleServer.generatePin()
        assertEquals(6, pin.length)
        assertTrue(pin.all { it.isDigit() })
        assertTrue(LanWebConsoleServer.constantTimeEquals("123456", "123456"))
        assertFalse(LanWebConsoleServer.constantTimeEquals("123456", "123457"))
        assertFalse(LanWebConsoleServer.constantTimeEquals("1234", "123456"))

        val input = """
            name,host,port,protocol,username,group,password
            # comment line
            核心路由,10.0.0.1,22,SSH,admin,Core,pass123
            
            ops@192.168.1.20:2222
            10.20.30.40
        """.trimIndent()
        val parsed = LanWebConsoleServer.parseFlexibleText(input, defaultGroup = "Lab")
        assertEquals(3, parsed.size)

        assertEquals("核心路由", parsed[0].config.name)
        assertEquals("10.0.0.1", parsed[0].config.host)
        assertEquals(22, parsed[0].config.port)
        assertEquals(ProtocolType.SSH, parsed[0].config.protocol)
        assertEquals("admin", parsed[0].config.username)
        assertEquals("Core", parsed[0].config.groupName)
        assertEquals("pass123", parsed[0].password)

        assertEquals("192.168.1.20", parsed[1].config.host)
        assertEquals(2222, parsed[1].config.port)
        assertEquals("ops", parsed[1].config.username)
        assertEquals("Lab", parsed[1].config.groupName)

        assertEquals("10.20.30.40", parsed[2].config.host)
        assertEquals(22, parsed[2].config.port)
        assertEquals("Lab", parsed[2].config.groupName)
    }

    @Test
    fun secureCrtColorfulNetworkIniParsesAllRulesAndHighlightsAccurately() {
        val iniFile = listOf(
            File("src/main/res/raw/colorful_network.ini"),
            File("app/src/main/res/raw/colorful_network.ini")
        ).firstOrNull { it.exists() } ?: error("colorful_network.ini not found")

        val bytes = iniFile.readBytes()
        val text = SecureCrtKeywordHighlighter.decodeIniBytes(bytes)
        val scheme = SecureCrtKeywordHighlighter.parseIni(
            rawText = text,
            id = "test_colorful",
            fallbackName = "colorful-network",
            isBuiltIn = true
        ).getOrThrow()

        assertEquals("colorful-network", scheme.name)
        assertEquals(false, scheme.matchCase)
        assertEquals(35, scheme.rules.size)
        assertTrue(scheme.rules[0].isBold) // (sx|xx|hc|in|sw): -> 0x11
        assertEquals(0xFFFFC000.toInt(), scheme.rules[0].argbColor) // BGR 0000c0ff -> amber
        assertEquals(0xFF00B050.toInt(), scheme.rules[1].argbColor) // BGR 0050b000 -> emerald
        assertEquals(0xFF67D8EF.toInt(), scheme.rules[2].argbColor) // BGR 00efd867 -> cyan

        fun colorOf(line: String, token: String): Pair<Int?, Boolean?> {
            val cells = Array(line.length) { i -> TermCell(line[i].toString(), 1) }
            val spans = SecureCrtKeywordHighlighter.highlightRow(cells, scheme, lightBackground = false)
            val start = line.indexOf(token)
            assertTrue("Token '$token' not found in '$line'", start >= 0)
            val match = spans.firstOrNull { start >= it.startCol && start < it.endCol }
            return match?.argbColor to match?.isBold
        }

        val line1 = "GigabitEthernet0/1/0 is up, line protocol is down"
        assertEquals(0xFF67D8EF.toInt() to false, colorOf(line1, "GigabitEthernet0/1/0"))
        assertEquals(0xFF00FF00.toInt() to false, colorOf(line1, "up"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line1, "down"))

        val line2 = "group startup shutdown notconnect disconnect inactive"
        assertEquals(null to null, colorOf(line2, "group"))
        assertEquals(null to null, colorOf(line2, "startup"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line2, "shutdown"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line2, "notconnect"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line2, "disconnect"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line2, "inactive"))

        val line3 = "bgp: 10.20.30.40/24 -12.34dBm -8.50dBm -3.20dBm"
        assertEquals(0xFF00B050.toInt() to true, colorOf(line3, "bgp:"))
        assertEquals(0xFFAC80FF.toInt() to false, colorOf(line3, "10.20.30.40/24"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line3, "-12.34dBm"))
        assertEquals(0xFFFF00FF.toInt() to false, colorOf(line3, "-8.50dBm"))
        assertEquals(0xFF00FF00.toInt() to false, colorOf(line3, "-3.20dBm"))

        val line4 = "inbound interface redistribute 95.2% 52.1% 12.5% 001a.2b3c.4d5e"
        assertEquals(0xFFFF00FF.toInt() to false, colorOf(line4, "inbound"))
        assertEquals(null to null, colorOf(line4, "interface"))
        assertEquals(0xFF67D8EF.toInt() to false, colorOf(line4, "redistribute"))
        assertEquals(0xFFFF0000.toInt() to false, colorOf(line4, "95.2%"))
        assertEquals(0xFFFF00FF.toInt() to false, colorOf(line4, "52.1%"))
        assertEquals(0xFF00FF00.toInt() to false, colorOf(line4, "12.5%"))
        assertEquals(0xFFFF8000.toInt() to false, colorOf(line4, "001a.2b3c.4d5e"))

        val commentLine = "# core uplink comment"
        assertEquals(0xFF67D8EF.toInt() to false, colorOf(commentLine, "# core uplink comment"))

        // Verify UTF-16LE BOM decoding (common on Windows SecureCRT exports)
        val utf16Bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            "D:\"Match Case\"=00000000\r\nS:\"List Name\"=win-test\r\nZ:\"Keyword List V2\"=00000001\r\n \"ERR\",000000ff,00000000\r\n"
                .toByteArray(Charsets.UTF_16LE)
        val winParsed = SecureCrtKeywordHighlighter.parseIni(
            SecureCrtKeywordHighlighter.decodeIniBytes(utf16Bytes),
            id = "win"
        ).getOrThrow()
        assertEquals("win-test", winParsed.name)
        assertEquals(1, winParsed.rules.size)
        assertEquals(0xFFFF0000.toInt(), winParsed.rules[0].argbColor)
    }

    @Test
    fun peerDetectorRecognizesLinuxBareUserHostAndTimestampedPrompt() {
        val kali = PeerDetector.detectFromOutput(listOf("yyx@kali"))
        assertEquals(PeerType.SERVER, kali.type)
        assertEquals(PeerVendor.LINUX_UNIX, kali.vendor)
        assertEquals("kali", kali.sysname)

        val openWrt = PeerDetector.detectFromOutput(listOf("[root@OpenWrt-ESXi-2:01:48 PM ~] #"))
        assertEquals(PeerType.SERVER, openWrt.type)
        assertEquals(PeerVendor.LINUX_UNIX, openWrt.vendor)
        assertEquals("OpenWrt-ESXi", openWrt.sysname)

        // Ensure emails are not misdetected as Linux host prompts
        val email = PeerDetector.detectFromOutput(listOf("admin@example.com"))
        assertEquals(null, email.sysname)
    }

    @Test
    fun sublimeThemeAndWebConsoleDefaultPortMatchSpec() {
        val sublime = TerminalColorScheme.SUBLIME
        assertEquals("sublime", sublime.id)
        assertEquals("Sublime", sublime.displayName)
        assertEquals(0xFF272822, sublime.background)
        assertEquals(0xFFFFFFFF, sublime.foreground)
        assertEquals(9898, LanWebConsoleServer.DEFAULT_PORT)
    }

    @Test
    fun keywordSchemeSerializeToIniRoundTripsRulesAndColors() {
        val rule1 = SecureCrtKeywordHighlighter.compileRule(
            patternText = "WARN",
            isRegex = false,
            matchCase = true,
            argbColor = 0xFFFFC000.toInt(),
            isBold = true,
            isReverse = false
        ).getOrThrow()
        val rule2 = SecureCrtKeywordHighlighter.compileRule(
            patternText = "\\b(down|err)\\b",
            isRegex = true,
            matchCase = true,
            argbColor = 0xFFFF0000.toInt(),
            isBold = false,
            isReverse = false
        ).getOrThrow()
        val original = com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme(
            id = "rt_test",
            name = "RoundTrip",
            matchCase = true,
            regexLineMode = false,
            rules = listOf(rule1, rule2),
            isBuiltIn = false,
            isCustomized = false
        )
        val ini = SecureCrtKeywordHighlighter.serializeToIni(original)
        val reparsed = SecureCrtKeywordHighlighter.parseIni(ini, id = "rt_test").getOrThrow()
        assertEquals("RoundTrip", reparsed.name)
        assertTrue(reparsed.matchCase)
        assertEquals(2, reparsed.rules.size)
        assertEquals("WARN", reparsed.rules[0].patternText)
        assertEquals(0xFFFFC000.toInt(), reparsed.rules[0].argbColor)
        assertTrue(reparsed.rules[0].isBold)
        assertEquals("\\b(down|err)\\b", reparsed.rules[1].patternText)
        assertTrue(reparsed.rules[1].isRegex)
        assertEquals(0xFFFF0000.toInt(), reparsed.rules[1].argbColor)
    }

    @Test
    fun shortcutComboComposesIndependentKeySetAndPhraseSet() {
        val keySet1 = ShortcutProfile(
            id = "ks_1",
            name = "Keys 1",
            kind = ShortcutKind.KEY_SET,
            items = listOf(
                ShortcutItem("k1", "ESC", ShortcutItemType.KEY, ShortcutKeyCode.ESC.name),
                ShortcutItem("k2", "TAB", ShortcutItemType.KEY, ShortcutKeyCode.TAB.name)
            )
        )
        val phraseSet1 = ShortcutProfile(
            id = "ps_1",
            name = "Router Phrases",
            kind = ShortcutKind.PHRASE_SET,
            items = listOf(ShortcutItem("p1", "Ver", ShortcutItemType.PHRASE, "display version", true))
        )
        val phraseSet2 = ShortcutProfile(
            id = "ps_2",
            name = "Server Phrases",
            kind = ShortcutKind.PHRASE_SET,
            items = listOf(ShortcutItem("p2", "PS", ShortcutItemType.PHRASE, "ps aux", true))
        )
        val routerCombo = ShortcutProfile(
            id = "combo_router",
            name = "Router Scheme 1",
            kind = ShortcutKind.COMBO,
            keyProfileId = "ks_1",
            phraseProfileId = "ps_1"
        )
        val serverCombo = ShortcutProfile(
            id = "combo_server",
            name = "Server Scheme 1",
            kind = ShortcutKind.COMBO,
            keyProfileId = "ks_1",
            phraseProfileId = "ps_2"
        )
        val all = listOf(keySet1, phraseSet1, phraseSet2, routerCombo, serverCombo)

        val resolvedRouter = ShortcutPresets.resolveCombo("combo_router", null, all, PeerType.ROUTER)
        assertEquals("ks_1", resolvedRouter.keyProfile.id)
        assertEquals("ps_1", resolvedRouter.phraseProfile.id)
        assertEquals(2, resolvedRouter.keys.size)
        assertEquals(listOf("Ver"), resolvedRouter.phrases.map { it.label })

        val resolvedServer = ShortcutPresets.resolveCombo("combo_server", null, all, PeerType.SERVER)
        assertEquals("ks_1", resolvedServer.keyProfile.id)
        assertEquals("ps_2", resolvedServer.phraseProfile.id)
        assertEquals(listOf("PS"), resolvedServer.phrases.map { it.label })
    }

    @Test
    fun terminalSelectionExtractsSingleMultiLineReverseAndCjkText() {
        val emu = TerminalEmulator(initialCols = 40, initialRows = 8)
        emu.writeText("Hello World\r\n中文测试 ABC\r\nLineThree")
        val snap = emu.snapshot(wrapMode = true)

        // Forward single-line selection ("World")
        val single = TerminalSelection(TermPos(0, 6), TermPos(0, 10))
        assertEquals("World", single.extractText(snap))

        // Reverse drag across multiple lines including CJK wide characters
        val reverseMulti = TerminalSelection(TermPos(1, 7), TermPos(0, 6))
        assertEquals("World\n中文测试", reverseMulti.extractText(snap))

        // Word selection picks contiguous token around position
        val word = TerminalSelection.aroundWord(snap, line = 0, col = 8)
        assertEquals("World", word.extractText(snap))

        // Active screen selection excludes trailing empty rows or grabs non-empty text
        val full = TerminalSelection.activeScreen(snap)
        assertTrue(full != null)
        val fullText = full!!.extractText(snap)
        assertTrue(fullText.contains("Hello World"))
        assertTrue(fullText.contains("中文测试 ABC"))
        assertTrue(fullText.contains("LineThree"))
    }

    @Test
    fun dragReorderMathMovesItemsAndComputesDisplacements() {
        val items = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), items.moveItem(0, 2))
        assertEquals(listOf("a", "d", "b", "c"), items.moveItem(3, 1))
        assertEquals(items, items.moveItem(1, 1))
        assertEquals(items, items.moveItem(-1, 2))

        val heights = listOf(100f, 100f, 100f, 100f)
        assertEquals(2, computeVerticalTargetIndex(fromIndex = 0, dragOffsetY = 220f, heightsPx = heights, spacingPx = 10f))
        assertEquals(0, computeVerticalTargetIndex(fromIndex = 2, dragOffsetY = -220f, heightsPx = heights, spacingPx = 10f))
        assertEquals(1, computeVerticalTargetIndex(fromIndex = 1, dragOffsetY = 30f, heightsPx = heights, spacingPx = 10f))

        // Sibling displacement shifts items up when dragging down, down when dragging up
        assertEquals(-110f, computeSiblingDisplacementY(index = 1, fromIndex = 0, targetIndex = 2, draggedHeightPx = 100f, spacingPx = 10f), 0.01f)
        assertEquals(-110f, computeSiblingDisplacementY(index = 2, fromIndex = 0, targetIndex = 2, draggedHeightPx = 100f, spacingPx = 10f), 0.01f)
        assertEquals(0f, computeSiblingDisplacementY(index = 3, fromIndex = 0, targetIndex = 2, draggedHeightPx = 100f, spacingPx = 10f), 0.01f)
        assertEquals(110f, computeSiblingDisplacementY(index = 1, fromIndex = 3, targetIndex = 1, draggedHeightPx = 100f, spacingPx = 10f), 0.01f)

        val swapDown = computeVerticalSwap(currentIndex = 0, lastIndex = 3, dragOffsetY = 80f, heightsPx = heights, spacingPx = 10f)
        assertEquals(1, swapDown?.first)
        val swapUp = computeVerticalSwap(currentIndex = 2, lastIndex = 3, dragOffsetY = -80f, heightsPx = heights, spacingPx = 10f)
        assertEquals(1, swapUp?.first)
    }

    @Test
    fun terminalEmulatorNoWrapSurvivesFontZoomInAndOutReflow() {
        val emu = TerminalEmulator(initialCols = 40, initialRows = 12)
        val longAscii = "SHOW_IP_INTERFACE_BRIEF_GIGABIT_ETHERNET_0_1_0_UP_192_168_100_254_END"
        val longCjk = "设备日志：接口GigabitEthernet0/1/0链路状态UP，丢包率0%"
        emu.writeText("$longAscii\r\n")
        emu.writeText("$longCjk\r\n")
        emu.writeText("<CORE-SW>")

        // Simulate pinch zoom IN (larger font -> fewer columns & rows)
        emu.resize(newCols = 22, newRows = 8)
        val zoomedIn = emu.snapshot(wrapMode = false)
        val inLines = zoomedIn.lines.map { row -> row.joinToString("") { it.char }.trimEnd() }
        assertTrue("Expected ASCII line unbroken after zoom in: $inLines", inLines.contains(longAscii))
        assertTrue("Expected CJK line unbroken after zoom in: $inLines", inLines.contains(longCjk))
        assertTrue("Expected prompt preserved after zoom in: $inLines", inLines.any { it.startsWith("<CORE-SW>") })

        // Simulate pinch zoom OUT (smaller font -> many columns & rows)
        emu.resize(newCols = 100, newRows = 20)
        val zoomedOut = emu.snapshot(wrapMode = false)
        val outLines = zoomedOut.lines.map { row -> row.joinToString("") { it.char }.trimEnd() }
        assertTrue("Expected ASCII line unbroken after zoom out: $outLines", outLines.contains(longAscii))
        assertTrue("Expected CJK line unbroken after zoom out: $outLines", outLines.contains(longCjk))
        assertTrue("Expected prompt preserved after zoom out: $outLines", outLines.any { it.startsWith("<CORE-SW>") })
    }

    @Test
    fun sshLegacyAlgorithmsIncludeSshRsaAfterModernDefaults() {
        val props = java.util.Properties()
        com.yangyx.AnchorTerm.protocol.SshSessionFactory.applyLegacyCompatibleAlgorithms(props)

        val hostKeys = props.getProperty("server_host_key").split(",")
        assertTrue("Modern ed25519 must stay preferred before ssh-rsa", hostKeys.indexOf("ssh-ed25519") in 0 until hostKeys.indexOf("ssh-rsa"))
        assertTrue(hostKeys.contains("ssh-rsa"))
        assertTrue(hostKeys.contains("ssh-dss"))

        val pubkeys = props.getProperty("PubkeyAcceptedAlgorithms").split(",")
        assertTrue(pubkeys.contains("ssh-rsa"))

        val kex = props.getProperty("kex").split(",")
        assertTrue(kex.contains("diffie-hellman-group14-sha1"))
        assertTrue(kex.contains("diffie-hellman-group1-sha1"))
        assertTrue(kex.indexOf("diffie-hellman-group1-sha1") > 0)

        val ciphers = props.getProperty("cipher.s2c").split(",")
        assertTrue(ciphers.contains("aes128-cbc"))
        assertTrue(ciphers.contains("3des-cbc"))

        val macs = props.getProperty("mac.s2c").split(",")
        assertTrue(macs.contains("hmac-sha1"))

        // Verify deduplication preserves original order
        assertEquals(
            "ssh-ed25519,ssh-rsa,ssh-dss",
            com.yangyx.AnchorTerm.protocol.SshSessionFactory.mergeAlgorithmList(
                "ssh-ed25519, ssh-rsa",
                listOf("ssh-rsa", "ssh-dss")
            )
        )
    }

    @Test
    fun sessionLoggerNamingAndValidationHelpers() {
        val logger = com.yangyx.AnchorTerm.security.SessionLogger
        assertEquals("核心交换机_1F", logger.sanitizeLogLabel("核心交换机/1F"))
        assertEquals("core-sw-01.lan", logger.sanitizeLogLabel("  core-sw-01.lan  "))
        assertEquals("session", logger.sanitizeLogLabel("///...***"))

        val fixedCal = java.util.Calendar.getInstance(java.util.Locale.US).apply {
            set(2026, java.util.Calendar.MARCH, 15, 9, 5, 7)
        }
        val built = logger.buildSessionLogFileName("核心SW-01", fixedCal.time)
        assertEquals("核心SW-01_20260315_090507.enc", built)
        assertEquals("核心SW-01_20260315_090507_2.enc", logger.buildSessionLogFileName("核心SW-01", fixedCal.time, suffix = 1))
        assertEquals("核心SW-01", logger.displayLabelForFileName(built))
        assertEquals("diagnostics", logger.displayLabelForFileName(logger.DIAGNOSTICS_FILE_NAME))
        assertEquals("核心SW-01_20260315_090507.log", logger.plainLogFileName(built))

        assertTrue(logger.isValidLogFileName(built))
        assertTrue(logger.isValidLogFileName("legacy_router.enc"))
        assertFalse(logger.isValidLogFileName("../secret.enc"))
        assertFalse(logger.isValidLogFileName("sub/file.enc"))
        assertFalse(logger.isValidLogFileName("sub\\file.enc"))
        assertFalse(logger.isValidLogFileName("file.txt"))
        assertFalse(logger.isValidLogFileName(""))

        assertEquals("512 B", logger.formatLogSize(512))
        assertEquals("2.0 KB", logger.formatLogSize(2048))
        assertEquals("1.50 MB", logger.formatLogSize((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun terminalSearchExactCoordinatesInWrapAndNoWrapWithCjk() {
        val emu = TerminalEmulator(initialCols = 24, initialRows = 10)
        // Line 0 wraps across 2 physical rows mid-token ("1" at col 23, "00" at row 1 col 0).
        emu.writeText("vlan100_alpha_设备状态_100Mbps_end\r\n")
        // Next logical line contains CJK before "100" and another "100" after more CJK.
        emu.writeText("端口100 状态UP 速率100G\r\n")
        // Next logical line wraps cleanly between "__" and "100Mbps" (col 24).
        emu.writeText("vlan100_alpha_设备状态__100Mbps_end\r\n")

        // Verify wrap mode matches exact cell slices in snapshot(wrapMode = true).
        val wrapSnap = emu.snapshot(wrapMode = true)
        val wrapMatches = emu.search("100", wrapMode = true)
        // Line 0 yields 1 unbroken match (2nd is split across soft wrap), line 2 yields 2, lines 3+4 yield 2 = 5.
        assertEquals("Expected 5 matches in wrap mode: $wrapMatches", 5, wrapMatches.size)
        wrapMatches.forEach { m ->
            val row = wrapSnap.lines[m.lineIndex]
            val extracted = (m.colStart until m.colStart + m.length)
                .mapNotNull { c -> row.getOrNull(c)?.takeIf { it.width > 0 }?.char }
                .joinToString("")
            assertEquals("Wrap match $m extracted wrong text", "100", extracted)
        }
        // Check exact CJK-shifted columns on "端口100 状态UP 速率100G".
        assertEquals(com.yangyx.AnchorTerm.terminal.SearchMatch(2, 4, 3), wrapMatches[1])
        assertEquals(com.yangyx.AnchorTerm.terminal.SearchMatch(2, 19, 3), wrapMatches[2])
        assertEquals(com.yangyx.AnchorTerm.terminal.SearchMatch(4, 0, 3), wrapMatches[4])

        // Verify no-wrap mode matches exact cell slices in snapshot(wrapMode = false).
        val noWrapSnap = emu.snapshot(wrapMode = false)
        val noWrapMatches = emu.search("100", wrapMode = false)
        // In no-wrap mode all 3 logical lines stay unbroken -> 6 matches total.
        assertEquals("Expected 6 matches in no-wrap mode: $noWrapMatches", 6, noWrapMatches.size)
        noWrapMatches.forEach { m ->
            val row = noWrapSnap.lines[m.lineIndex]
            val extracted = (m.colStart until m.colStart + m.length)
                .mapNotNull { c -> row.getOrNull(c)?.takeIf { it.width > 0 }?.char }
                .joinToString("")
            assertEquals("No-wrap match $m extracted wrong text", "100", extracted)
        }
        assertEquals(0, noWrapMatches[0].lineIndex)
        assertEquals(0, noWrapMatches[1].lineIndex)
        assertEquals(com.yangyx.AnchorTerm.terminal.SearchMatch(1, 4, 3), noWrapMatches[2])
        assertEquals(com.yangyx.AnchorTerm.terminal.SearchMatch(1, 19, 3), noWrapMatches[3])
        assertEquals(2, noWrapMatches[4].lineIndex)
        assertEquals(2, noWrapMatches[5].lineIndex)
        assertEquals(24, noWrapMatches[5].colStart)
    }

    @Test
    fun foregroundServiceHandshakePreventsInstantStopCrash() {
        val h = com.yangyx.AnchorTerm.service.ForegroundServiceHandshake()

        // 1. Rapid start -> stop (simulates instant ECONNREFUSED on 127.0.0.1:22):
        // stopService() must be deferred until onStartCommand() calls startForeground().
        h.onStartRequested()
        assertFalse(h.onStopRequested())
        assertTrue(h.isStartPending())
        assertTrue(h.onStartCommandPromoted())
        assertFalse(h.isStartPending())
        // Already stopped after self-stop; subsequent stop is a no-op.
        assertFalse(h.onStopRequested())

        // 2. Normal flow: start -> onStartCommand -> stop.
        h.onStartRequested()
        assertFalse(h.onStartCommandPromoted())
        assertTrue(h.onStopRequested())

        // 3. Rapid start -> stop -> start before onStartCommand runs:
        // second start supersedes the pending stop so the new connection stays alive.
        h.onStartRequested()
        assertFalse(h.onStopRequested())
        h.onStartRequested()
        assertFalse(h.onStartCommandPromoted())
        assertFalse(h.onStartCommandPromoted())
        assertTrue(h.onStopRequested())

        // 4. Failed startForegroundService() call resets state cleanly.
        h.onStartRequested()
        h.onStartFailed()
        assertFalse(h.isStartPending())
        assertFalse(h.onStopRequested())

        // 5. Promotion failure inside onStartCommand() resets state cleanly.
        h.onStartRequested()
        h.onStartCommandPromotionFailed()
        assertFalse(h.isStartPending())
        assertFalse(h.onStopRequested())

        // 6. Destroy resets all state.
        h.onStartRequested()
        h.onDestroyed()
        assertFalse(h.isStartPending())
        assertFalse(h.onStopRequested())
    }

    @Test
    fun terminalImageHeaderAndScaleHelpers() {
        val renderer = com.yangyx.AnchorTerm.terminal.TerminalImageRenderer

        // Very wide single/few-line unwrapped selection keeps full 1:1 sharpness (no 2400px cap).
        assertEquals(1f, renderer.computeBitmapScale(rawWidth = 8000L, rawHeight = 400L), 0.0001f)
        assertEquals(1f, renderer.computeBitmapScale(rawWidth = 12000L, rawHeight = 1000L), 0.0001f)
        // Extreme total pixel area scales down cleanly within budget.
        val scaled = renderer.computeBitmapScale(rawWidth = 10000L, rawHeight = 5000L)
        assertTrue("Expected scale < 1f for 50M pixels, got $scaled", scaled < 1f && scaled > 0.7f)

        val measureTitle: (String) -> Float = { it.length * 10f }
        val measureApp: (String) -> Float = { it.length * 9f }

        // Plenty of width: show full device name on left and app name on right.
        val wide = renderer.computeHeaderLayout(
            title = "CORE-SW-01",
            appName = "MobileTerm",
            availableWidth = 300f,
            minGap = 24f,
            measureTitle = measureTitle,
            measureAppName = measureApp
        )
        assertEquals("CORE-SW-01", wide.drawTitle)
        assertTrue(wide.showAppName)

        // Tight width: prioritize full device name and hide app name.
        val tight = renderer.computeHeaderLayout(
            title = "CORE-SW-01",
            appName = "MobileTerm",
            availableWidth = 150f,
            minGap = 24f,
            measureTitle = measureTitle,
            measureAppName = measureApp
        )
        assertEquals("CORE-SW-01", tight.drawTitle)
        assertFalse(tight.showAppName)

        // Extremely narrow width: hide app name and truncate device name with ellipsis.
        val narrow = renderer.computeHeaderLayout(
            title = "CORE-SWITCH-VERY-LONG",
            appName = "MobileTerm",
            availableWidth = 80f,
            minGap = 24f,
            measureTitle = measureTitle,
            measureAppName = measureApp
        )
        assertFalse(narrow.showAppName)
        assertTrue(narrow.drawTitle.endsWith("…"))
        assertTrue(measureTitle(narrow.drawTitle) <= 80f)

        // Blank device title falls back to app name without duplicating it on the right.
        val blankTitle = renderer.computeHeaderLayout(
            title = "",
            appName = "MobileTerm",
            availableWidth = 400f,
            minGap = 24f,
            measureTitle = measureTitle,
            measureAppName = measureApp
        )
        assertEquals("MobileTerm", blankTitle.drawTitle)
        assertFalse(blankTitle.showAppName)
    }

    @Test
    fun customComboSchemesExcludesKeysPhrasesAndBuiltIns() {
        val customCombo = com.yangyx.AnchorTerm.model.ShortcutProfile(
            id = "c1",
            name = "My Combo",
            items = emptyList(),
            kind = com.yangyx.AnchorTerm.model.ShortcutKind.COMBO
        )
        val customKeys = com.yangyx.AnchorTerm.model.ShortcutProfile(
            id = "k1",
            name = "My Keys",
            items = emptyList(),
            kind = com.yangyx.AnchorTerm.model.ShortcutKind.KEY_SET
        )
        val customPhrases = com.yangyx.AnchorTerm.model.ShortcutProfile(
            id = "p1",
            name = "My Phrases",
            items = emptyList(),
            kind = com.yangyx.AnchorTerm.model.ShortcutKind.PHRASE_SET
        )
        val builtInOverride = com.yangyx.AnchorTerm.model.ShortcutPresets.serverProfile.copy(name = "Edited Server")

        val filtered = com.yangyx.AnchorTerm.model.ShortcutPresets.customComboSchemes(
            listOf(customCombo, customKeys, customPhrases, builtInOverride)
        )
        assertEquals(listOf("c1"), filtered.map { it.id })
    }

    @Test
    fun sessionLogEntryOmitsTimestampAndRedactsSecrets() {
        val logger = com.yangyx.AnchorTerm.security.SessionLogger
        val raw = "100GE1/0/0                    up      up       SX:100GE1/0/0 to r1-a-zjhz-1#"
        assertEquals(raw, logger.formatSessionLogEntry("", raw))
        assertEquals("", logger.formatSessionLogEntry(raw, ""))
        assertEquals("[REDACTED INPUT]", logger.formatSessionLogEntry("Password:", "mySecret123"))
        assertEquals(
            "api_key=[REDACTED]",
            logger.formatSessionLogEntry("", "api_key=sk-1234567890")
        )
    }

    @Test
    fun portForwardRuleFormatsSummariesAndDefaultsEmpty() {
        val local = com.yangyx.AnchorTerm.model.PortForwardRule(
            id = "pf1",
            name = "Web UI",
            type = com.yangyx.AnchorTerm.model.PortForwardType.LOCAL,
            bindHost = "127.0.0.1",
            localPort = 8080,
            targetHost = "10.0.0.5",
            targetPort = 80,
            enabled = true
        )
        val remote = com.yangyx.AnchorTerm.model.PortForwardRule(
            id = "pf2",
            name = "Reverse",
            type = com.yangyx.AnchorTerm.model.PortForwardType.REMOTE,
            bindHost = "0.0.0.0",
            localPort = 9000,
            targetHost = "127.0.0.1",
            targetPort = 3000,
            enabled = false
        )
        val dynamic = com.yangyx.AnchorTerm.model.PortForwardRule(
            id = "pf3",
            name = "SOCKS5",
            type = com.yangyx.AnchorTerm.model.PortForwardType.DYNAMIC,
            bindHost = "127.0.0.1",
            localPort = 1080,
            enabled = true
        )

        assertTrue(local.summary().contains("-L") && local.summary().contains("8080") && local.summary().contains("10.0.0.5:80"))
        assertTrue(remote.summary().contains("-R") && remote.summary().contains("9000") && remote.summary().contains("127.0.0.1:3000"))
        assertTrue(dynamic.summary().contains("-D") && dynamic.summary().contains("1080"))
        assertTrue(SessionConfig(id = "s", name = "n", host = "h", port = 22).portForwards.isEmpty())
    }

    @Test
    fun macroEngineNormalizesValidatesAndResolvesCaseInsensitively() {
        val engine = com.yangyx.AnchorTerm.model.MacroEngine
        assertEquals("PWD", engine.normalizeName(" {pwd} "))
        assertEquals("ENABLE_PWD-1", engine.normalizeName("enable_pwd-1"))
        assertTrue(engine.isValidName("PWD"))
        assertTrue(engine.isValidName("{enable.pwd_2}"))
        assertFalse(engine.isValidName(""))
        assertFalse(engine.isValidName("has space"))
        assertFalse(engine.isValidName("bad\$char"))

        val extracted = engine.extractPlaceholders("login {pwd} then {ENABLE} and {PWD} {missing}")
        assertEquals(listOf("PWD", "ENABLE", "MISSING"), extracted)

        val res = engine.resolve(
            template = "enable\n{pwd}\n{ENABLE_PWD}\n{UNKNOWN}",
            values = mapOf("PWD" to "S3cr3t!", "enable_pwd" to "Root#99")
        )
        assertEquals("enable\nS3cr3t!\nRoot#99\n{UNKNOWN}", res.text)
        assertEquals(listOf("PWD", "ENABLE_PWD"), res.usedNames)
        assertEquals(listOf("UNKNOWN"), res.missingNames)
    }

    @Test
    fun logonActionRunnerStripsAnsiAndRunsExpectSendSequentially() {
        val rules = listOf(
            com.yangyx.AnchorTerm.model.LogonActionRule(
                id = "r1",
                expect = "Password:",
                send = "{PWD}",
                appendEnter = true,
                hideInLog = true
            ),
            com.yangyx.AnchorTerm.model.LogonActionRule(
                id = "r2",
                expect = """<[A-Za-z0-9-]+>""",
                send = "screen-length 0 temporary",
                appendEnter = true,
                isRegex = true
            )
        )
        val runner = com.yangyx.AnchorTerm.protocol.LogonActionRunner(
            rules = rules,
            macroValues = mapOf("PWD" to "UltraSecret42"),
            secretMacroNames = setOf("PWD")
        )
        assertFalse(runner.isDone)

        // ANSI-colored output before Password prompt
        val t1 = runner.onOutput("\u001b[32mAuth\u001b[0m Pass")
        assertTrue(t1.isEmpty())
        val t2 = runner.onOutput("word: ")
        assertEquals(1, t2.size)
        assertEquals("UltraSecret42", t2[0].resolvedText)
        assertTrue(t2[0].hideInLog)
        assertTrue(t2[0].resolvedSecrets.contains("UltraSecret42"))
        assertEquals("UltraSecret42\r", String(t2[0].payloadBytes(), Charsets.UTF_8))

        // Next rule matches router prompt via regex
        val t3 = runner.onOutput("\r\n\u001b[1m<CORE-SW1>\u001b[0m")
        assertEquals(1, t3.size)
        assertEquals("screen-length 0 temporary", t3[0].resolvedText)
        assertTrue(runner.isDone)

        // No further triggers after done
        assertTrue(runner.onOutput("Password: <CORE-SW1>").isEmpty())
    }

    @Test
    fun logRedactorMasksDynamicMacroSecretsLiterally() {
        val secret = "P@ss[word]*(123)+$"
        val line = "Sending auth token $secret done"
        val redacted = com.yangyx.AnchorTerm.security.LogRedactor.redact(line, listOf(secret, "x"))
        assertEquals("Sending auth token [REDACTED] done", redacted)
        assertFalse(redacted.contains(secret))
    }

    @Test
    fun terminalEmulatorMergesSoftWrappedLinesForLogCommit() {
        val committed = mutableListOf<String>()
        val emu = TerminalEmulator(
            initialCols = 40,
            initialRows = 8,
            onLineCommitted = { committed.add(it) }
        )

        val longLine = "A".repeat(39) + " " + "B".repeat(40) + "END"
        emu.writeText(longLine + "\r\n")
        emu.writeText("short-line-1\r\n")
        // Push enough lines to evict the entire long line and short-line-1 off the 8-row screen
        repeat(10) { i -> emu.writeText("pad-$i\r\n") }

        assertEquals(longLine, committed.first())
        assertEquals("short-line-1", committed[1])
    }

    @Test
    fun terminalEmulatorCommitsCompletedLinesWithoutDroppingTailOrDuplicating() {
        val committed = mutableListOf<String>()
        val emu = TerminalEmulator(
            initialCols = 40,
            initialRows = 12,
            onLineCommitted = { committed.add(it) }
        )

        val longLine = "X".repeat(55) + "END"
        emu.writeText("first\r\n")
        emu.writeText(longLine + "\r\n")
        emu.writeText("last-with-newline\r\n")
        emu.writeText("user@host:~$ ") // No trailing newline

        // Completed lines must already be logged even though nothing scrolled off yet
        assertEquals(listOf("first", longLine, "last-with-newline"), committed)

        // Flush on stop/close/disconnect should capture the final partial prompt line exactly once
        emu.flushPendingLogLine()
        assertEquals(listOf("first", longLine, "last-with-newline", "user@host:~$"), committed)

        // Subsequent flush must not duplicate
        emu.flushPendingLogLine()
        assertEquals(4, committed.size)

        // Scrolling those logged lines off the top must not duplicate them either
        emu.writeText("\r\n")
        repeat(20) { i -> emu.writeText("after-$i\r\n") }
        assertEquals("first", committed[0])
        assertEquals(longLine, committed[1])
        assertEquals("last-with-newline", committed[2])
        assertEquals("user@host:~$", committed[3])
        assertEquals(1, committed.count { it == "first" })
        assertEquals(1, committed.count { it == longLine })
        assertEquals(1, committed.count { it == "last-with-newline" })
        assertEquals("after-19", committed.last())
    }
}

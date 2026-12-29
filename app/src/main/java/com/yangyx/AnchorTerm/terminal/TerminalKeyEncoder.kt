package com.yangyx.AnchorTerm.terminal

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import com.yangyx.AnchorTerm.model.ShortcutKeyCode

object TerminalKeyEncoder {
    val ESC = byteArrayOf(0x1B)
    val TAB = byteArrayOf(0x09)
    val UP = "\u001b[A".toByteArray()
    val DOWN = "\u001b[B".toByteArray()
    val RIGHT = "\u001b[C".toByteArray()
    val LEFT = "\u001b[D".toByteArray()
    val HOME = "\u001b[H".toByteArray()
    val END = "\u001b[F".toByteArray()
    val PGUP = "\u001b[5~".toByteArray()
    val PGDN = "\u001b[6~".toByteArray()
    val ENTER = byteArrayOf(0x0D)
    val BACKSPACE = byteArrayOf(0x7F)
    val CTRL_C = byteArrayOf(0x03)
    val CTRL_D = byteArrayOf(0x04)
    val CTRL_Z = byteArrayOf(0x1A)
    val CTRL_L = byteArrayOf(0x0C)

    fun encodeText(
        text: String,
        ctrlActive: Boolean,
        altActive: Boolean
    ): ByteArray {
        if (!ctrlActive && !altActive) return text.toByteArray(Charsets.UTF_8)
        if (text.isEmpty()) return ByteArray(0)
        val ch = text[0]
        val base: ByteArray = if (ctrlActive && ch.code in 64..127) {
            byteArrayOf((ch.uppercaseChar().code and 0x1F).toByte())
        } else {
            text.toByteArray(Charsets.UTF_8)
        }
        return if (altActive) byteArrayOf(0x1B) + base else base
    }

    fun encodeHardwareKey(event: KeyEvent): ByteArray? {
        if (event.type != KeyEventType.KeyDown) return null
        val ctrl = event.isCtrlPressed
        val alt = event.isAltPressed
        return when (event.key) {
            Key.Escape -> ESC
            Key.Tab -> TAB
            Key.Enter, Key.NumPadEnter -> ENTER
            Key.Backspace -> BACKSPACE
            Key.DirectionUp -> UP
            Key.DirectionDown -> DOWN
            Key.DirectionLeft -> LEFT
            Key.DirectionRight -> RIGHT
            Key.MoveHome -> HOME
            Key.MoveEnd -> END
            Key.PageUp -> PGUP
            Key.PageDown -> PGDN
            else -> {
                val cp = event.utf16CodePoint
                if (cp > 0 && (ctrl || alt)) {
                    encodeText(String(Character.toChars(cp)), ctrl, alt)
                } else {
                    null
                }
            }
        }
    }

    fun encodeShortcutKey(
        code: ShortcutKeyCode,
        ctrlActive: Boolean = false,
        altActive: Boolean = false
    ): ByteArray? {
        val base: ByteArray = when (code) {
            ShortcutKeyCode.ESC -> ESC
            ShortcutKeyCode.TAB -> TAB
            ShortcutKeyCode.CTRL, ShortcutKeyCode.ALT -> return null
            ShortcutKeyCode.ENTER -> ENTER
            ShortcutKeyCode.BACKSPACE -> BACKSPACE
            ShortcutKeyCode.SPACE -> " ".toByteArray()
            ShortcutKeyCode.UP -> UP
            ShortcutKeyCode.DOWN -> DOWN
            ShortcutKeyCode.LEFT -> LEFT
            ShortcutKeyCode.RIGHT -> RIGHT
            ShortcutKeyCode.HOME -> HOME
            ShortcutKeyCode.END -> END
            ShortcutKeyCode.PGUP -> PGUP
            ShortcutKeyCode.PGDN -> PGDN
            ShortcutKeyCode.DELETE -> "\u001b[3~".toByteArray()
            ShortcutKeyCode.CTRL_C -> CTRL_C
            ShortcutKeyCode.CTRL_D -> CTRL_D
            ShortcutKeyCode.CTRL_Z -> CTRL_Z
            ShortcutKeyCode.CTRL_L -> CTRL_L
            ShortcutKeyCode.CTRL_A -> byteArrayOf(0x01)
            ShortcutKeyCode.CTRL_E -> byteArrayOf(0x05)
            ShortcutKeyCode.CTRL_K -> byteArrayOf(0x0B)
            ShortcutKeyCode.CTRL_U -> byteArrayOf(0x15)
            ShortcutKeyCode.CTRL_W -> byteArrayOf(0x17)
            ShortcutKeyCode.CTRL_R -> byteArrayOf(0x12)
            ShortcutKeyCode.CTRL_X -> byteArrayOf(0x18)
            ShortcutKeyCode.QUESTION -> encodeText("?", ctrlActive, false)
            ShortcutKeyCode.PIPE -> encodeText("|", ctrlActive, false)
            ShortcutKeyCode.SLASH -> encodeText("/", ctrlActive, false)
            ShortcutKeyCode.BACKSLASH -> encodeText("\\", ctrlActive, false)
            ShortcutKeyCode.TILDE -> encodeText("~", ctrlActive, false)
            ShortcutKeyCode.DASH -> encodeText("-", ctrlActive, false)
            ShortcutKeyCode.UNDERSCORE -> encodeText("_", ctrlActive, false)
            ShortcutKeyCode.COLON -> encodeText(":", ctrlActive, false)
            ShortcutKeyCode.SEMICOLON -> encodeText(";", ctrlActive, false)
            ShortcutKeyCode.DOLLAR -> encodeText("$", ctrlActive, false)
            ShortcutKeyCode.AMPERSAND -> encodeText("&", ctrlActive, false)
            ShortcutKeyCode.EQUALS -> encodeText("=", ctrlActive, false)
            ShortcutKeyCode.LESS -> encodeText("<", ctrlActive, false)
            ShortcutKeyCode.GREATER -> encodeText(">", ctrlActive, false)
            ShortcutKeyCode.QUOTE -> encodeText("'", ctrlActive, false)
            ShortcutKeyCode.DOUBLE_QUOTE -> encodeText("\"", ctrlActive, false)
            ShortcutKeyCode.F1 -> "\u001bOP".toByteArray()
            ShortcutKeyCode.F2 -> "\u001bOQ".toByteArray()
            ShortcutKeyCode.F3 -> "\u001bOR".toByteArray()
            ShortcutKeyCode.F4 -> "\u001bOS".toByteArray()
            ShortcutKeyCode.F5 -> "\u001b[15~".toByteArray()
            ShortcutKeyCode.F6 -> "\u001b[17~".toByteArray()
            ShortcutKeyCode.F7 -> "\u001b[18~".toByteArray()
            ShortcutKeyCode.F8 -> "\u001b[19~".toByteArray()
            ShortcutKeyCode.F9 -> "\u001b[20~".toByteArray()
            ShortcutKeyCode.F10 -> "\u001b[21~".toByteArray()
            ShortcutKeyCode.F11 -> "\u001b[23~".toByteArray()
            ShortcutKeyCode.F12 -> "\u001b[24~".toByteArray()
        }
        return if (altActive && base.isNotEmpty() && base[0] != 0x1B.toByte()) {
            byteArrayOf(0x1B) + base
        } else {
            base
        }
    }
}

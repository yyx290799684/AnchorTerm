package com.yangyx.AnchorTerm.data

import android.content.Context
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.terminal.SecureCrtKeywordHighlighter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

/**
 * Loads the bundled SecureCRT `colorful-network` preset and persists user-imported `.ini`
 * keyword highlighting files under app-private internal storage.
 */
class KeywordSchemeStore(private val context: Context) {

    private val dir = File(context.filesDir, "keyword_schemes").apply { mkdirs() }
    private val _schemes = MutableStateFlow<List<KeywordHighlightScheme>>(emptyList())
    val schemesFlow: StateFlow<List<KeywordHighlightScheme>> = _schemes.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        val result = mutableListOf<KeywordHighlightScheme>()
        loadBuiltInColorfulNetwork()?.let { result.add(it) }

        val customFiles = dir.listFiles { f ->
            f.isFile &&
                f.extension.equals("ini", ignoreCase = true) &&
                !f.name.endsWith(".override.ini", ignoreCase = true)
        }?.sortedBy { it.name.lowercase() }.orEmpty()
        for (file in customFiles) {
            runCatching {
                val raw = SecureCrtKeywordHighlighter.decodeIniBytes(file.readBytes())
                SecureCrtKeywordHighlighter.parseIni(
                    rawText = raw,
                    id = file.nameWithoutExtension,
                    fallbackName = file.nameWithoutExtension,
                    isBuiltIn = false,
                    isCustomized = false
                ).getOrNull()
            }.getOrNull()?.let { result.add(it) }
        }
        _schemes.value = result
    }

    private fun builtInOverrideFile(): File = File(dir, "$BUILTIN_COLORFUL_NETWORK_ID.override.ini")

    private fun loadBuiltInColorfulNetwork(): KeywordHighlightScheme? {
        val overrideFile = builtInOverrideFile()
        if (overrideFile.exists() && overrideFile.length() > 0L) {
            runCatching {
                val text = SecureCrtKeywordHighlighter.decodeIniBytes(overrideFile.readBytes())
                SecureCrtKeywordHighlighter.parseIni(
                    rawText = text,
                    id = BUILTIN_COLORFUL_NETWORK_ID,
                    fallbackName = "colorful-network",
                    isBuiltIn = true,
                    isCustomized = true
                ).getOrNull()
            }.getOrNull()?.let { return it }
        }
        return runCatching {
            val bytes = context.resources.openRawResource(R.raw.colorful_network).use { it.readBytes() }
            val text = SecureCrtKeywordHighlighter.decodeIniBytes(bytes)
            SecureCrtKeywordHighlighter.parseIni(
                rawText = text,
                id = BUILTIN_COLORFUL_NETWORK_ID,
                fallbackName = "colorful-network",
                isBuiltIn = true,
                isCustomized = false
            ).getOrNull()
        }.getOrNull()
    }

    fun importIniBytes(bytes: ByteArray, fileNameHint: String): Result<KeywordHighlightScheme> =
        importIniText(SecureCrtKeywordHighlighter.decodeIniBytes(bytes), fileNameHint)

    fun importIniText(rawText: String, fileNameHint: String): Result<KeywordHighlightScheme> {
        val fallbackName = fileNameHint.substringBeforeLast('.').ifBlank { "Custom" }
        val newId = "custom_${UUID.randomUUID().toString().take(8)}"
        val parsed = SecureCrtKeywordHighlighter.parseIni(
            rawText = rawText,
            id = newId,
            fallbackName = fallbackName,
            isBuiltIn = false,
            isCustomized = false
        )
        return parsed.onSuccess {
            val target = File(dir, "$newId.ini")
            target.writeText(rawText, Charsets.UTF_8)
            reload()
        }
    }

    /**
     * Saves edits to an existing scheme (including built-in `colorful-network` via override file)
     * or creates a new custom scheme when `scheme.id` is blank.
     */
    fun saveScheme(scheme: KeywordHighlightScheme): Result<KeywordHighlightScheme> = runCatching {
        val isBuiltIn = scheme.id == BUILTIN_COLORFUL_NETWORK_ID
        val finalId = when {
            isBuiltIn -> BUILTIN_COLORFUL_NETWORK_ID
            scheme.id.isBlank() -> "custom_${UUID.randomUUID().toString().take(8)}"
            else -> scheme.id.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        }
        val finalName = if (isBuiltIn) {
            scheme.name.ifBlank { "colorful-network" }
        } else {
            scheme.name.trim().ifBlank { "Custom" }
        }
        require(scheme.rules.isNotEmpty()) { "Scheme must contain at least one highlight rule" }

        val compiledRules = scheme.rules.map { rule ->
            SecureCrtKeywordHighlighter.compileRule(
                patternText = rule.patternText,
                isRegex = rule.isRegex,
                matchCase = scheme.matchCase,
                argbColor = rule.argbColor,
                isBold = rule.isBold,
                isReverse = rule.isReverse
            ).getOrThrow()
        }
        val toSave = scheme.copy(
            id = finalId,
            name = finalName,
            rules = compiledRules,
            isBuiltIn = isBuiltIn,
            isCustomized = isBuiltIn
        )
        val iniText = SecureCrtKeywordHighlighter.serializeToIni(toSave)
        val target = if (isBuiltIn) builtInOverrideFile() else File(dir, "$finalId.ini")
        target.writeText(iniText, Charsets.UTF_8)
        reload()
        resolveById(finalId) ?: toSave
    }

    fun resetBuiltIn(id: String): Boolean {
        if (id != BUILTIN_COLORFUL_NETWORK_ID) return false
        val overrideFile = builtInOverrideFile()
        val deleted = if (overrideFile.exists()) overrideFile.delete() else false
        reload()
        return deleted
    }

    fun exportIni(id: String): String? {
        if (id == BUILTIN_COLORFUL_NETWORK_ID) {
            val overrideFile = builtInOverrideFile()
            if (overrideFile.exists()) {
                return runCatching { SecureCrtKeywordHighlighter.decodeIniBytes(overrideFile.readBytes()) }.getOrNull()
            }
            return runCatching {
                val bytes = context.resources.openRawResource(R.raw.colorful_network).use { it.readBytes() }
                SecureCrtKeywordHighlighter.decodeIniBytes(bytes)
            }.getOrNull()
        }
        val target = File(dir, "$id.ini")
        if (!target.exists()) return null
        return runCatching { SecureCrtKeywordHighlighter.decodeIniBytes(target.readBytes()) }.getOrNull()
    }

    fun deleteScheme(id: String): Boolean {
        if (id == BUILTIN_COLORFUL_NETWORK_ID || id.isBlank()) return false
        val target = File(dir, "$id.ini")
        val deleted = if (target.exists()) target.delete() else false
        reload()
        return deleted
    }

    fun resolveById(id: String): KeywordHighlightScheme? {
        if (id.isBlank()) return null
        return _schemes.value.firstOrNull { it.id == id }
    }

    companion object {
        const val BUILTIN_COLORFUL_NETWORK_ID = "builtin_colorful_network"
    }
}

package com.yangyx.AnchorTerm.security

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SessionLogEntry(
    val fileName: String,
    val displayLabel: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isDiagnostic: Boolean
)

/**
 * Persists redacted session & diagnostic logs encrypted via Android Keystore inside app-private storage.
 * Each recording session writes to a timestamped `<device>_<yyyyMMdd_HHmmss>.enc` file.
 */
class SessionLogger(
    private val context: Context,
    private val cipher: KeystoreCipher = KeystoreCipher()
) {
    private val lock = Any()
    private val logDir: File
        get() = File(context.filesDir, "session_logs").apply { if (!exists()) mkdirs() }

    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val previousLineByTab = mutableMapOf<String, String>()
    private val activeLogFileByTab = mutableMapOf<String, File>()
    private val transientSecretsByTab = mutableMapOf<String, MutableSet<String>>()

    @Volatile
    var secretProvider: (() -> Collection<String>)? = null

    fun registerTransientSecret(tabId: String, value: String) = synchronized(lock) {
        val trimmed = value.trimEnd('\r', '\n')
        if (trimmed.length >= 2) {
            transientSecretsByTab.getOrPut(tabId) { linkedSetOf() }.add(trimmed)
        }
    }

    /**
     * Starts a fresh timestamped log file for [tabId] named `<device>_<yyyyMMdd_HHmmss>.enc`.
     * Returns the created file path if valid.
     */
    fun startNewSessionLog(tabId: String, sessionLabel: String): File? = synchronized(lock) {
        previousLineByTab.remove(tabId)
        val file = allocateNewSessionFile(sessionLabel)
        activeLogFileByTab[tabId] = file
        file
    }

    /**
     * Stops recording into the current log file for [tabId] so the next start creates a new file.
     */
    fun stopSessionLog(tabId: String) = synchronized(lock) {
        activeLogFileByTab.remove(tabId)
        previousLineByTab.remove(tabId)
        transientSecretsByTab.remove(tabId)
    }

    fun getActiveLogFileName(tabId: String): String? = synchronized(lock) {
        activeLogFileByTab[tabId]?.name
    }

    fun appendLine(tabId: String, sessionLabel: String, rawLine: String) = synchronized(lock) {
        val prev = previousLineByTab[tabId].orEmpty()
        val secrets = collectSecretsForTab(tabId)
        val entry = formatSessionLogEntry(prev, rawLine, secrets)
        previousLineByTab[tabId] = rawLine
        runCatching {
            val file = activeLogFileByTab[tabId] ?: allocateNewSessionFile(sessionLabel).also {
                activeLogFileByTab[tabId] = it
            }
            val encryptedLine = cipher.encrypt(entry)
            file.appendText(encryptedLine + "\n", Charsets.UTF_8)
            trimIfTooLarge(file)
        }
    }

    fun appendDiagnostic(event: String) = synchronized(lock) {
        val sanitized = LogRedactor.redact(event, secretProvider?.invoke().orEmpty())
        val timestamp = timeFormat.format(Date())
        val entry = "[$timestamp] $sanitized"
        runCatching {
            val file = File(logDir, DIAGNOSTICS_FILE_NAME)
            file.appendText(cipher.encrypt(entry) + "\n", Charsets.UTF_8)
            trimIfTooLarge(file)
        }
    }

    private fun collectSecretsForTab(tabId: String): Collection<String> {
        val provided = secretProvider?.invoke().orEmpty()
        val transient = transientSecretsByTab[tabId].orEmpty()
        if (provided.isEmpty()) return transient
        if (transient.isEmpty()) return provided
        return provided + transient
    }

    fun readDecryptedDiagnosticLog(maxLines: Int = 250): List<String> = synchronized(lock) {
        val file = File(logDir, DIAGNOSTICS_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8)
                .takeLast(maxLines)
                .mapNotNull { cipher.decrypt(it) }
        }.getOrDefault(emptyList())
    }

    fun listLogFiles(): List<File> = synchronized(lock) {
        logDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".enc", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    fun listLogEntries(): List<SessionLogEntry> = listLogFiles().map { file ->
        SessionLogEntry(
            fileName = file.name,
            displayLabel = displayLabelForFileName(file.name),
            sizeBytes = file.length(),
            lastModifiedMs = file.lastModified(),
            isDiagnostic = file.name == DIAGNOSTICS_FILE_NAME
        )
    }

    fun readDecryptedLog(file: File, maxLines: Int = MAX_PREVIEW_LINES): String = synchronized(lock) {
        if (!file.exists() || !file.isFile || !isInsideLogDir(file)) return ""
        return runCatching {
            file.readLines(Charsets.UTF_8)
                .takeLast(maxLines)
                .mapNotNull { cipher.decrypt(it) }
                .joinToString("\n")
        }.getOrDefault("")
    }

    fun readDecryptedLogByName(fileName: String, maxLines: Int = MAX_PREVIEW_LINES): String {
        val file = resolveSafeLogFile(fileName) ?: return ""
        return readDecryptedLog(file, maxLines)
    }

    fun deleteLog(fileName: String): Boolean = synchronized(lock) {
        val file = resolveSafeLogFile(fileName) ?: return false
        if (!file.exists() || !file.isFile) return false
        val targetPath = file.canonicalPath
        val activeKeysToClear = activeLogFileByTab.filterValues { it.canonicalPath == targetPath }.keys.toList()
        activeKeysToClear.forEach {
            activeLogFileByTab.remove(it)
            previousLineByTab.remove(it)
        }
        return file.delete()
    }

    fun clearAllLogs() = synchronized(lock) {
        logDir.listFiles()?.forEach { it.delete() }
        previousLineByTab.clear()
        activeLogFileByTab.clear()
        transientSecretsByTab.clear()
    }

    /**
     * Writes the decrypted plain-text `.log` into `cacheDir/shared_logs/` and launches the system share sheet.
     */
    fun sharePlainLog(fileName: String): Result<Unit> = runCatching {
        val file = resolveSafeLogFile(fileName) ?: error("Invalid log file name")
        require(file.exists() && file.isFile) { "Log file not found" }
        val text = readDecryptedLog(file, maxLines = MAX_KEPT_LINES_ON_TRIM)
        val shareDir = File(context.cacheDir, "shared_logs").apply { mkdirs() }
        pruneOldSharedLogs(shareDir)
        val outFile = File(shareDir, plainLogFileName(file.name))
        outFile.writeText(text, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, plainLogFileName(file.name))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, plainLogFileName(file.name)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun allocateNewSessionFile(sessionLabel: String): File {
        val now = Date()
        var suffix = 0
        var candidate = File(logDir, buildSessionLogFileName(sessionLabel, now, suffix))
        while (candidate.exists() && suffix < 999) {
            suffix++
            candidate = File(logDir, buildSessionLogFileName(sessionLabel, now, suffix))
        }
        check(isInsideLogDir(candidate)) { "Invalid log path" }
        return candidate
    }

    private fun resolveSafeLogFile(fileName: String): File? {
        if (!isValidLogFileName(fileName)) return null
        val file = File(logDir, fileName)
        return if (isInsideLogDir(file)) file else null
    }

    private fun isInsideLogDir(file: File): Boolean {
        val base = logDir.canonicalPath + File.separator
        return file.canonicalPath.startsWith(base)
    }

    private fun trimIfTooLarge(file: File) {
        if (file.length() > MAX_LOG_BYTES) {
            val kept = file.readLines(Charsets.UTF_8).takeLast(MAX_KEPT_LINES_ON_TRIM)
            file.writeText(kept.joinToString("\n") + "\n", Charsets.UTF_8)
        }
    }

    private fun pruneOldSharedLogs(dir: File) {
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
    }

    companion object {
        const val DIAGNOSTICS_FILE_NAME = "diagnostics.enc"
        const val MAX_LOG_BYTES = 4 * 1024 * 1024 // 4 MB encrypted (~2-3 MB plaintext)
        const val MAX_KEPT_LINES_ON_TRIM = 20_000
        const val MAX_PREVIEW_LINES = 5_000
        private val FILE_TIMESTAMP_REGEX = Regex("""_(\d{8}_\d{6})(?:_\d+)?$""")

        /**
         * Formats a single terminal output line for raw session logging (no per-line timestamp;
         * the recording start time is encoded in the log filename), preserving secret redaction.
         */
        fun formatSessionLogEntry(
            previousLine: String,
            rawLine: String,
            extraSecrets: Collection<String> = emptyList()
        ): String =
            LogRedactor.redactTerminalLine(previousLine, rawLine, extraSecrets)

        /**
         * Preserves readable Unicode letters/digits (including CJK device names) and ASCII `._-`,
         * stripping path separators, control characters, and shell/filesystem-unsafe punctuation.
         */
        fun sanitizeLogLabel(label: String): String {
            val cleaned = buildString {
                for (ch in label.trim()) {
                    when {
                        ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-' -> append(ch)
                        else -> append('_')
                    }
                }
            }
                .replace(Regex("_+"), "_")
                .replace(Regex("\\.{2,}"), ".")
                .trim('_', '.', '-')
                .take(40)
                .trim('_', '.', '-')
            return cleaned.ifEmpty { "session" }
        }

        fun buildSessionLogFileName(label: String, date: Date = Date(), suffix: Int = 0): String {
            val safeLabel = sanitizeLogLabel(label)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(date)
            val suffixPart = if (suffix > 0) "_${suffix + 1}" else ""
            return "${safeLabel}_${stamp}${suffixPart}.enc"
        }

        fun isValidLogFileName(fileName: String): Boolean {
            if (fileName.isBlank() || fileName.length > 160) return false
            if (!fileName.endsWith(".enc", ignoreCase = true)) return false
            if (fileName.contains('/') || fileName.contains('\\') || fileName.contains('\u0000')) return false
            if (fileName.contains("..")) return false
            return true
        }

        fun plainLogFileName(fileName: String): String {
            val base = fileName.removeSuffix(".enc").removeSuffix(".ENC")
            val safeBase = base.replace(Regex("[/\\\\:*?\"<>|\\r\\n]"), "_").ifBlank { "session" }
            return "$safeBase.log"
        }

        fun displayLabelForFileName(fileName: String): String {
            if (fileName == DIAGNOSTICS_FILE_NAME) return "diagnostics"
            val base = fileName.removeSuffix(".enc").removeSuffix(".ENC")
            val match = FILE_TIMESTAMP_REGEX.find(base)
            return if (match != null && match.range.first > 0) {
                base.substring(0, match.range.first)
            } else {
                base.ifBlank { fileName }
            }
        }

        fun formatLogSize(bytes: Long): String {
            return when {
                bytes < 1024L -> "${bytes.coerceAtLeast(0L)} B"
                bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
                else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            }
        }
    }
}

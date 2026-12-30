package com.yangyx.AnchorTerm.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.UserSettings
import com.yangyx.AnchorTerm.model.AppLanguage
import com.yangyx.AnchorTerm.model.AppLockMode
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import com.yangyx.AnchorTerm.model.ThemeMode
import com.yangyx.AnchorTerm.service.SessionForegroundService
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.ui.components.KeywordSchemeEditorSheet
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    hasPin: Boolean,
    deviceAuthAvailable: Boolean,
    notifPermissionGranted: Boolean,
    keywordSchemes: List<KeywordHighlightScheme> = emptyList(),
    onRequestNotifPermission: () -> Unit,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onImportKeywordScheme: (Uri) -> Unit = {},
    onSaveKeywordScheme: (KeywordHighlightScheme) -> Unit = {},
    onResetKeywordScheme: (String) -> Unit = {},
    onDeleteKeywordScheme: (String) -> Unit = {},
    onSetAppLockEnabled: (Boolean) -> Unit,
    onSetPin: (String) -> Unit,
    onDisableLock: () -> Unit,
    onExportDiagnostics: (Uri) -> Unit,
    onOpenSessionLogs: () -> Unit = {},
    onClearLogs: () -> Unit
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pendingDeleteScheme by remember { mutableStateOf<KeywordHighlightScheme?>(null) }
    var editingScheme by remember { mutableStateOf<KeywordHighlightScheme?>(null) }
    var creatingNewScheme by remember { mutableStateOf(false) }

    val diagLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) onExportDiagnostics(uri)
    }

    val keywordImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportKeywordScheme(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (!notifPermissionGranted) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            stringResource(R.string.settings_notif_perm_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Button(onClick = onRequestNotifPermission) {
                            Text(stringResource(R.string.settings_grant_notif))
                        }
                    }
                }
            }
        }

        // Appearance & Language
        item {
            SettingsCard(title = stringResource(R.string.settings_section_appearance)) {
                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AppLanguage.SYSTEM to "System",
                        AppLanguage.CHINESE to "简体中文",
                        AppLanguage.ENGLISH to "English"
                    ).forEach { (lang, label) ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onUpdateSettings { it.copy(language = lang) } },
                            label = { Text(label) },
                            modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.DARK to "Dark",
                        ThemeMode.LIGHT to "Light"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // Terminal
        item {
            SettingsCard(title = stringResource(R.string.settings_section_terminal)) {
                Text(stringResource(R.string.settings_terminal_theme), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TerminalColorScheme.entries.forEach { scheme ->
                        FilterChip(
                            selected = settings.terminalThemeId == scheme.id,
                            onClick = { onUpdateSettings { it.copy(terminalThemeId = scheme.id) } },
                            label = { Text(scheme.displayName) }
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(stringResource(R.string.keyword_highlight_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(R.string.keyword_highlight_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.activeKeywordSchemeId.isBlank(),
                        onClick = { onUpdateSettings { it.copy(activeKeywordSchemeId = "") } },
                        label = { Text(stringResource(R.string.keyword_highlight_off)) },
                        modifier = Modifier.testTag("keyword_scheme_off")
                    )
                    keywordSchemes.forEach { scheme ->
                        FilterChip(
                            selected = settings.activeKeywordSchemeId == scheme.id,
                            onClick = { onUpdateSettings { it.copy(activeKeywordSchemeId = scheme.id) } },
                            label = { Text(scheme.name) },
                            modifier = Modifier.testTag("keyword_scheme_${scheme.id}")
                        )
                    }
                }
                val activeScheme = keywordSchemes.firstOrNull { it.id == settings.activeKeywordSchemeId }
                if (activeScheme != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            activeScheme.previewColors.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = stringResource(R.string.keyword_highlight_rules_count, activeScheme.rules.size) +
                                    when {
                                        activeScheme.isBuiltIn && activeScheme.isCustomized ->
                                            " · ${stringResource(R.string.keyword_highlight_customized)}"
                                        activeScheme.isBuiltIn ->
                                            " · ${stringResource(R.string.keyword_highlight_builtin)}"
                                        else -> ""
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeScheme.isBuiltIn && activeScheme.isCustomized) {
                            IconButton(
                                onClick = { onResetKeywordScheme(activeScheme.id) },
                                modifier = Modifier.testTag("keyword_scheme_reset")
                            ) {
                                Icon(
                                    Icons.Filled.RestartAlt,
                                    contentDescription = stringResource(R.string.keyword_highlight_reset),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        if (!activeScheme.isBuiltIn) {
                            IconButton(
                                onClick = { pendingDeleteScheme = activeScheme },
                                modifier = Modifier.testTag("keyword_scheme_delete")
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { editingScheme = activeScheme },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_edit_keyword_rules")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keyword_highlight_edit_rules))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { keywordImportLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).testTag("settings_import_keyword_ini")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keyword_highlight_import), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { creatingNewScheme = true },
                        modifier = Modifier.testTag("settings_new_keyword_scheme")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.keyword_highlight_new), maxLines = 1)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    "${stringResource(R.string.settings_font_size)}: ${settings.defaultFontSizeSp.toInt()}sp",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.defaultFontSizeSp,
                    onValueChange = { v -> onUpdateSettings { it.copy(defaultFontSizeSp = v) } },
                    valueRange = 5f..24f
                )
                Text(
                    "${stringResource(R.string.settings_scrollback)}: ${settings.scrollbackLines} lines",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2_000, 10_000, 20_000).forEach { lines ->
                        FilterChip(
                            selected = settings.scrollbackLines == lines,
                            onClick = { onUpdateSettings { it.copy(scrollbackLines = lines) } },
                            label = { Text("${lines / 1000}K") }
                        )
                    }
                }
                ToggleRow(
                    title = stringResource(R.string.settings_extra_keys),
                    checked = settings.showExtraKeys,
                    onToggle = { v -> onUpdateSettings { it.copy(showExtraKeys = v) } }
                )
                ToggleRow(
                    title = stringResource(R.string.settings_confirm_paste),
                    checked = settings.confirmPaste,
                    onToggle = { v -> onUpdateSettings { it.copy(confirmPaste = v) } }
                )
            }
        }

        // Security & Vault
        item {
            SettingsCard(title = stringResource(R.string.settings_section_security)) {
                val canEnableLock = deviceAuthAvailable || hasPin
                val lockActive = settings.appLockEnabled && canEnableLock
                ToggleRow(
                    title = stringResource(R.string.settings_app_lock),
                    subtitle = stringResource(R.string.settings_app_lock_desc),
                    checked = lockActive,
                    onToggle = { enabled ->
                        if (enabled) {
                            if (canEnableLock) onSetAppLockEnabled(true)
                            else {
                                pinInput = ""
                                pinConfirm = ""
                                showPinDialog = true
                            }
                        } else {
                            onSetAppLockEnabled(false)
                        }
                    },
                    switchModifier = Modifier.testTag("settings_app_lock_switch")
                )
                if (lockActive) {
                    Text(
                        text = stringResource(R.string.settings_app_lock_timing),
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.appLockMode == AppLockMode.FIRST_LAUNCH,
                            onClick = { onUpdateSettings { it.copy(appLockMode = AppLockMode.FIRST_LAUNCH) } },
                            label = { Text(stringResource(R.string.settings_app_lock_first_launch)) },
                            modifier = Modifier.testTag("lock_mode_first_launch")
                        )
                        FilterChip(
                            selected = settings.appLockMode == AppLockMode.ON_BACKGROUND,
                            onClick = { onUpdateSettings { it.copy(appLockMode = AppLockMode.ON_BACKGROUND) } },
                            label = { Text(stringResource(R.string.settings_app_lock_background)) },
                            modifier = Modifier.testTag("lock_mode_background")
                        )
                    }
                }
                OutlinedButton(
                    onClick = { pinInput = ""; pinConfirm = ""; showPinDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.settings_setup_pin_optional))
                }
                ToggleRow(
                    title = stringResource(R.string.settings_flag_secure),
                    checked = settings.flagSecure,
                    onToggle = { v -> onUpdateSettings { it.copy(flagSecure = v) } }
                )
                Text(stringResource(R.string.settings_clipboard_clear), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 30 to "30s", 60 to "60s", 120 to "120s").forEach { (sec, label) ->
                        FilterChip(
                            selected = settings.clipboardClearSec == sec,
                            onClick = { onUpdateSettings { it.copy(clipboardClearSec = sec) } },
                            label = { Text(label) }
                        )
                    }
                }
                ToggleRow(
                    title = stringResource(R.string.settings_session_logging),
                    subtitle = stringResource(R.string.settings_session_logging_desc),
                    checked = settings.sessionLoggingEnabled,
                    onToggle = { v -> onUpdateSettings { it.copy(sessionLoggingEnabled = v) } },
                    switchModifier = Modifier.testTag("settings_auto_logging_switch")
                )
                OutlinedButton(
                    onClick = onOpenSessionLogs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_manage_logs_button")
                ) {
                    Icon(
                        Icons.Filled.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.logs_manage_button))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { diagLauncher.launch("anchorterm_diagnostics.txt") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.settings_export_diag), maxLines = 1)
                    }
                    OutlinedButton(onClick = onClearLogs) {
                        Text(stringResource(R.string.action_clear))
                    }
                }
            }
        }

        // Connections & Notifications
        item {
            SettingsCard(title = stringResource(R.string.settings_section_connection)) {
                Text("${stringResource(R.string.settings_timeout)}: ${settings.defaultTimeoutSec}s", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 15, 30, 60).forEach { sec ->
                        FilterChip(
                            selected = settings.defaultTimeoutSec == sec,
                            onClick = { onUpdateSettings { it.copy(defaultTimeoutSec = sec) } },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                Text("${stringResource(R.string.settings_keepalive)}: ${settings.defaultKeepaliveSec}s", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { sec ->
                        FilterChip(
                            selected = settings.defaultKeepaliveSec == sec,
                            onClick = { onUpdateSettings { it.copy(defaultKeepaliveSec = sec) } },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                ToggleRow(
                    title = stringResource(R.string.settings_fgs),
                    checked = settings.foregroundServiceEnabled,
                    onToggle = { v -> onUpdateSettings { it.copy(foregroundServiceEnabled = v) } }
                )
                if (Build.VERSION.SDK_INT >= 36) {
                    val context = LocalContext.current
                    val lifecycleOwner = LocalLifecycleOwner.current
                    var promotedEnabled by remember {
                        mutableStateOf(SessionForegroundService.canPostPromotedNotifications(context))
                    }
                    DisposableEffect(lifecycleOwner, context) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                promotedEnabled = SessionForegroundService.canPostPromotedNotifications(context)
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }
                    Surface(
                        color = if (promotedEnabled) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (promotedEnabled) R.string.settings_live_updates_enabled
                                    else R.string.settings_live_updates_hint
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (promotedEnabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                }
                            )
                            if (!promotedEnabled) {
                                OutlinedButton(
                                    onClick = { SessionForegroundService.openPromotedNotificationSettings(context) },
                                    modifier = Modifier.testTag("settings_enable_live_updates_button")
                                ) {
                                    Text(stringResource(R.string.settings_live_updates_open))
                                }
                            }
                        }
                    }
                }
                ToggleRow(
                    title = stringResource(R.string.settings_notify_transfer),
                    checked = settings.notifyTransferDone,
                    onToggle = { v -> onUpdateSettings { it.copy(notifyTransferDone = v) } }
                )
                ToggleRow(
                    title = stringResource(R.string.settings_notify_disconnect),
                    checked = settings.notifyDisconnect,
                    onToggle = { v -> onUpdateSettings { it.copy(notifyDisconnect = v) } }
                )
            }
        }

        // Error Codes Guide (FR-065)
        item {
            SettingsCard(title = stringResource(R.string.settings_section_help)) {
                val codes = listOf(
                    "E101" to "Auth failed — verify user/password or ~/.ssh/authorized_keys.",
                    "E102" to "Key passphrase invalid — re-check passphrase or OpenSSH key format.",
                    "E201" to "Host key changed — MITM block! Verify server before resetting in Keys.",
                    "E203" to "FTPS TLS cert invalid — expired, self-signed, or hostname mismatch.",
                    "E301" to "Timeout — check firewall, VPN, port, or raise timeout setting.",
                    "E303" to "Connection refused — verify sshd/telnetd/ftpd is listening.",
                    "E401" to "Permission denied — check remote POSIX permissions & owner."
                )
                codes.forEach { (code, hint) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(code, style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, color = MaterialTheme.colorScheme.primary)
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(stringResource(R.string.settings_setup_pin_optional)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it },
                        label = { Text("New PIN (4-8 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinConfirm,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinConfirm = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetPin(pinInput)
                        showPinDialog = false
                    },
                    enabled = pinInput.length >= 4 && pinInput == pinConfirm
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    pendingDeleteScheme?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteScheme = null },
            title = { Text(stringResource(R.string.keyword_highlight_delete_title)) },
            text = { Text(stringResource(R.string.keyword_highlight_delete_body, target.name)) },
            confirmButton = {
                Button(onClick = {
                    onDeleteKeywordScheme(target.id)
                    pendingDeleteScheme = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteScheme = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (creatingNewScheme) {
        KeywordSchemeEditorSheet(
            initial = null,
            onSave = { saved ->
                onSaveKeywordScheme(saved)
                creatingNewScheme = false
            },
            onDismiss = { creatingNewScheme = false }
        )
    }

    editingScheme?.let { target ->
        KeywordSchemeEditorSheet(
            initial = target,
            onSave = { saved ->
                onSaveKeywordScheme(saved)
                editingScheme = null
            },
            onResetBuiltIn = { id ->
                onResetKeywordScheme(id)
                editingScheme = null
            },
            onDismiss = { editingScheme = null }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    subtitle: String? = null,
    switchModifier: Modifier = Modifier
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            modifier = switchModifier
        )
    }
}

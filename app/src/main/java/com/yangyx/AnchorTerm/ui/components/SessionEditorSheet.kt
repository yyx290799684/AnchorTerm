package com.yangyx.AnchorTerm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.GroupRepository
import com.yangyx.AnchorTerm.data.SshKeyEntity
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.LogonActionRule
import com.yangyx.AnchorTerm.model.MacroEntry
import com.yangyx.AnchorTerm.model.PortForwardRule
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SessionEditorSheet(
    initial: SessionConfig?,
    initialPassword: String,
    isQuickConnect: Boolean,
    groups: List<SessionGroup>,
    credentials: List<CredentialProfile>,
    existingSessions: List<SessionConfig> = emptyList(),
    shortcutProfiles: List<ShortcutProfile> = emptyList(),
    macros: List<MacroEntry> = emptyList(),
    sshKeys: List<SshKeyEntity>,
    hasCredentialPassword: (String) -> Boolean,
    linkedDeviceCountByCredential: Map<String, Int>,
    defaultTimeoutSec: Int,
    defaultKeepaliveSec: Int,
    onCreateGroup: suspend (name: String, notes: String, shortcutProfileId: String?) -> Result<SessionGroup>,
    onSaveCredential: suspend (profile: CredentialProfile, newPassword: String?, clearPassword: Boolean) -> CredentialProfile,
    onOpenShortcutManager: () -> Unit = {},
    onOpenMacroManager: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (config: SessionConfig, password: String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val groupNames = remember(groups, initial?.groupName) {
        val base = groups.map { it.name }.toMutableList()
        if (base.isEmpty()) base.add(GroupRepository.DEFAULT_GROUP_NAME)
        val initGroup = initial?.groupName?.trim().orEmpty()
        if (initGroup.isNotEmpty() && initGroup !in base) base.add(initGroup)
        base.distinct()
    }

    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var groupName by remember {
        mutableStateOf(
            initial?.groupName?.takeIf { it.isNotBlank() }
                ?: groupNames.firstOrNull()
                ?: GroupRepository.DEFAULT_GROUP_NAME
        )
    }
    var groupMenuExpanded by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    var protocol by remember { mutableStateOf(initial?.protocol ?: ProtocolType.SSH) }
    var host by remember { mutableStateOf(initial?.host.orEmpty()) }
    var portStr by remember { mutableStateOf((initial?.port ?: protocol.defaultPort).toString()) }

    var selectedCredentialId by remember { mutableStateOf(initial?.credentialId) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccountInSheet by remember { mutableStateOf<CredentialProfile?>(null) }

    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var authType by remember { mutableStateOf(initial?.authType ?: AuthType.PASSWORD) }
    var password by remember { mutableStateOf(initialPassword) }
    var showPassword by remember { mutableStateOf(false) }
    var selectedKeyId by remember { mutableStateOf(initial?.keyId ?: sshKeys.firstOrNull()?.id) }
    var keyMenuExpanded by remember { mutableStateOf(false) }
    var keepaliveStr by remember { mutableStateOf((initial?.keepaliveIntervalSec ?: defaultKeepaliveSec).toString()) }
    var timeoutStr by remember { mutableStateOf((initial?.timeoutSec ?: defaultTimeoutSec).toString()) }
    var selectedShortcutProfileId by remember { mutableStateOf(initial?.shortcutProfileId) }
    var shortcutMenuExpanded by remember { mutableStateOf(false) }
    var portForwards by remember(initial) { mutableStateOf(initial?.portForwards ?: emptyList()) }
    var showPortForwardSheet by remember { mutableStateOf(false) }
    var logonActions by remember(initial) { mutableStateOf(initial?.logonActions ?: emptyList()) }
    var showLogonActionsSheet by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingDuplicateSave by remember { mutableStateOf<Pair<SessionConfig, String?>?>(null) }

    val selectedCredential = remember(selectedCredentialId, credentials) {
        selectedCredentialId?.let { id -> credentials.firstOrNull { it.id == id } }
    }

    val errHost = stringResource(R.string.editor_err_host)
    val errPort = stringResource(R.string.editor_err_port)
    val errUser = stringResource(R.string.editor_err_user)

    val authLabelPassword = stringResource(R.string.auth_password)
    val authLabelKey = stringResource(R.string.auth_ssh_key)
    val authLabelMfa = stringResource(R.string.auth_mfa)
    val authLabelAnon = stringResource(R.string.auth_anonymous)

    fun authTypeLabel(type: AuthType): String = when (type) {
        AuthType.PASSWORD -> authLabelPassword
        AuthType.PRIVATE_KEY -> authLabelKey
        AuthType.KEYBOARD_INTERACTIVE -> authLabelMfa
        AuthType.ANONYMOUS -> authLabelAnon
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when {
                    isQuickConnect -> stringResource(R.string.editor_quick_title)
                    initial == null -> stringResource(R.string.editor_new_title)
                    else -> stringResource(R.string.editor_edit_title)
                },
                style = MaterialTheme.typography.headlineSmall
            )

            if (isQuickConnect) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.editor_quick_banner),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.editor_protocol),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProtocolType.entries.forEach { p ->
                    FilterChip(
                        selected = protocol == p,
                        onClick = {
                            val oldDefault = protocol.defaultPort.toString()
                            protocol = p
                            if (portStr.isBlank() || portStr == oldDefault) {
                                portStr = p.defaultPort.toString()
                            }
                            if (p == ProtocolType.FTP || p == ProtocolType.FTPS) {
                                if (authType == AuthType.PRIVATE_KEY || authType == AuthType.KEYBOARD_INTERACTIVE) {
                                    authType = AuthType.PASSWORD
                                }
                            } else if (authType == AuthType.ANONYMOUS) {
                                authType = AuthType.PASSWORD
                            }
                        },
                        label = { Text(p.displayName) },
                        modifier = Modifier.testTag("proto_chip_${p.name.lowercase()}")
                    )
                }
            }

            if (protocol.isPlaintext) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.plaintext_risk_body, protocol.displayName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (!isQuickConnect) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.editor_name)) },
                        placeholder = { Text(stringResource(R.string.editor_name_auto_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("session_name_input")
                    )

                    ExposedDropdownMenuBox(
                        expanded = groupMenuExpanded,
                        onExpandedChange = { groupMenuExpanded = !groupMenuExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = groupName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.editor_group)) },
                            singleLine = true,
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = groupMenuExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .testTag("session_group_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = groupMenuExpanded,
                            onDismissRequest = { groupMenuExpanded = false }
                        ) {
                            groupNames.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        groupName = g
                                        groupMenuExpanded = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                text = { Text(stringResource(R.string.editor_group_add_new)) },
                                onClick = {
                                    groupMenuExpanded = false
                                    showCreateGroupDialog = true
                                }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim(); errorMsg = null },
                    label = { Text(stringResource(R.string.editor_host)) },
                    placeholder = { Text("192.168.1.10 / server.example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(2.2f)
                        .testTag("session_host_input")
                )
                OutlinedTextField(
                    value = portStr,
                    onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) portStr = it },
                    label = { Text(stringResource(R.string.editor_port)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("session_port_input")
                )
            }

            if (protocol != ProtocolType.TELNET) {
                // Saved account selector
                ExposedDropdownMenuBox(
                    expanded = accountMenuExpanded,
                    onExpandedChange = { accountMenuExpanded = !accountMenuExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val accountDisplayText = if (selectedCredential != null) {
                        "${selectedCredential.label} (${selectedCredential.username.ifBlank { authTypeLabel(selectedCredential.authType) }})"
                    } else {
                        stringResource(R.string.editor_account_manual)
                    }
                    OutlinedTextField(
                        value = accountDisplayText,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_account_source)) },
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .testTag("session_account_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = accountMenuExpanded,
                        onDismissRequest = { accountMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_account_manual)) },
                            onClick = {
                                selectedCredentialId = null
                                accountMenuExpanded = false
                            }
                        )
                        if (credentials.isNotEmpty()) {
                            HorizontalDivider()
                            credentials.forEach { acc ->
                                val detail = buildString {
                                    if (acc.username.isNotBlank()) append("${acc.username} · ")
                                    append(authTypeLabel(acc.authType))
                                }
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(acc.label, fontWeight = FontWeight.Medium)
                                            Text(
                                                detail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedCredentialId = acc.id
                                        username = acc.username
                                        authType = acc.authType
                                        selectedKeyId = acc.keyId
                                        errorMsg = null
                                        accountMenuExpanded = false
                                    }
                                )
                            }
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.editor_account_add_new)) },
                            onClick = {
                                accountMenuExpanded = false
                                editingAccountInSheet = null
                                showAccountDialog = true
                            }
                        )
                    }
                }

                if (selectedCredential != null) {
                    val keyName = selectedCredential.keyId?.let { kid -> sshKeys.firstOrNull { it.id == kid }?.name }
                    val authDetail = when (selectedCredential.authType) {
                        AuthType.PASSWORD -> {
                            val status = if (hasCredentialPassword(selectedCredential.id)) {
                                stringResource(R.string.account_password_saved)
                            } else {
                                stringResource(R.string.account_password_empty)
                            }
                            "${authTypeLabel(selectedCredential.authType)} · $status"
                        }
                        AuthType.PRIVATE_KEY -> {
                            if (keyName != null) "${authTypeLabel(selectedCredential.authType)} · $keyName"
                            else authTypeLabel(selectedCredential.authType)
                        }
                        else -> authTypeLabel(selectedCredential.authType)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedCredential.username.ifBlank { selectedCredential.label },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                    Text(
                                        text = authDetail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        editingAccountInSheet = selectedCredential
                                        showAccountDialog = true
                                    },
                                    modifier = Modifier.testTag("session_edit_linked_account")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.editor_account_edit))
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Sync,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.editor_account_linked_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.trim() },
                        label = { Text(stringResource(R.string.editor_username)) },
                        placeholder = { Text(if (protocol == ProtocolType.FTP) "anonymous / user" else "root / ubuntu") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("session_user_input")
                    )

                    Text(
                        text = stringResource(R.string.editor_auth_type),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val availableAuth = when (protocol) {
                        ProtocolType.SSH, ProtocolType.SFTP -> listOf(
                            AuthType.PASSWORD to authLabelPassword,
                            AuthType.PRIVATE_KEY to authLabelKey,
                            AuthType.KEYBOARD_INTERACTIVE to authLabelMfa
                        )
                        else -> listOf(
                            AuthType.PASSWORD to authLabelPassword,
                            AuthType.ANONYMOUS to authLabelAnon
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableAuth.forEach { (type, label) ->
                            FilterChip(
                                selected = authType == type,
                                onClick = { authType = type },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (authType == AuthType.PASSWORD) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(stringResource(R.string.editor_password)) },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_password)
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("session_password_input")
                        )
                    } else if (authType == AuthType.PRIVATE_KEY) {
                        if (sshKeys.isEmpty()) {
                            Text(
                                text = stringResource(R.string.editor_no_keys),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        } else {
                            val selectedKey = sshKeys.firstOrNull { it.id == selectedKeyId } ?: sshKeys.first()
                            ExposedDropdownMenuBox(
                                expanded = keyMenuExpanded,
                                onExpandedChange = { keyMenuExpanded = !keyMenuExpanded }
                            ) {
                                OutlinedTextField(
                                    value = "${selectedKey.name} (${selectedKey.algorithm})",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.editor_private_key)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = keyMenuExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                )
                                ExposedDropdownMenu(
                                    expanded = keyMenuExpanded,
                                    onDismissRequest = { keyMenuExpanded = false }
                                ) {
                                    sshKeys.forEach { key ->
                                        DropdownMenuItem(
                                            text = { Text("${key.name} · ${key.algorithm}") },
                                            onClick = {
                                                selectedKeyId = key.id
                                                keyMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (protocol == ProtocolType.SSH) {
                OutlinedButton(
                    onClick = { showPortForwardSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_port_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AltRoute,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.pf_title),
                        modifier = Modifier.weight(1f)
                    )
                    if (portForwards.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.pf_count_badge, portForwards.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (protocol.supportsTerminal) {
                OutlinedButton(
                    onClick = { showLogonActionsSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_logon_actions_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.logon_title),
                        modifier = Modifier.weight(1f)
                    )
                    if (logonActions.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.logon_count_badge, logonActions.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (!isQuickConnect) {
                if (protocol.supportsTerminal) {
                    val allSchemes = remember(shortcutProfiles) { ShortcutPresets.mergedSchemes(shortcutProfiles) }
                    val pureCustomSchemes = remember(shortcutProfiles) {
                        ShortcutPresets.customComboSchemes(shortcutProfiles)
                    }
                    val selectedScheme = selectedShortcutProfileId?.let { sid ->
                        allSchemes.firstOrNull { it.id == sid }
                    }
                    ExposedDropdownMenuBox(
                        expanded = shortcutMenuExpanded,
                        onExpandedChange = { shortcutMenuExpanded = !shortcutMenuExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val schemeDisplay = if (selectedScheme != null) {
                            profileDisplayName(selectedScheme)
                        } else {
                            stringResource(R.string.shortcuts_follow_group)
                        }
                        OutlinedTextField(
                            value = schemeDisplay,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text(stringResource(R.string.shortcuts_binding_label)) },
                            leadingIcon = { Icon(Icons.Filled.Keyboard, contentDescription = null) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = shortcutMenuExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .testTag("session_shortcut_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = shortcutMenuExpanded,
                            onDismissRequest = { shortcutMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.shortcuts_follow_group)) },
                                onClick = {
                                    selectedShortcutProfileId = null
                                    shortcutMenuExpanded = false
                                }
                            )
                            if (pureCustomSchemes.isNotEmpty()) {
                                HorizontalDivider()
                                pureCustomSchemes.forEach { profile ->
                                    DropdownMenuItem(
                                        text = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = {
                                            selectedShortcutProfileId = profile.id
                                            shortcutMenuExpanded = false
                                        }
                                    )
                                }
                            }
                            HorizontalDivider()
                            ShortcutPresets.builtIns.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(profileDisplayName(preset)) },
                                    onClick = {
                                        selectedShortcutProfileId = preset.id
                                        shortcutMenuExpanded = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                text = { Text(stringResource(R.string.shortcuts_manage_action)) },
                                onClick = {
                                    shortcutMenuExpanded = false
                                    onOpenShortcutManager()
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = timeoutStr,
                        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) timeoutStr = it },
                        label = { Text(stringResource(R.string.editor_timeout)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = keepaliveStr,
                        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) keepaliveStr = it },
                        label = { Text(stringResource(R.string.editor_keepalive)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.editor_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val port = portStr.toIntOrNull()
                        if (host.isBlank() || host.contains(" ")) {
                            errorMsg = errHost
                            return@Button
                        }
                        if (port == null || port !in 1..65535) {
                            errorMsg = errPort
                            return@Button
                        }
                        val effectiveAuth = if (protocol != ProtocolType.TELNET && selectedCredential != null) {
                            selectedCredential.authType
                        } else {
                            authType
                        }
                        val effectiveUser = if (protocol != ProtocolType.TELNET && selectedCredential != null) {
                            selectedCredential.username
                        } else {
                            username.trim()
                        }
                        val effectiveKeyId = if (protocol != ProtocolType.TELNET && selectedCredential != null) {
                            selectedCredential.keyId
                        } else {
                            if (effectiveAuth == AuthType.PRIVATE_KEY) selectedKeyId else null
                        }
                        if (protocol != ProtocolType.TELNET && effectiveAuth != AuthType.ANONYMOUS && effectiveUser.isBlank()) {
                            errorMsg = errUser
                            return@Button
                        }
                        val cfg = SessionConfig(
                            id = if (isQuickConnect) "quick_${UUID.randomUUID()}" else (initial?.id ?: UUID.randomUUID().toString()),
                            name = name.trim(),
                            groupName = groupName.trim().ifBlank { GroupRepository.DEFAULT_GROUP_NAME },
                            protocol = protocol,
                            host = host.trim(),
                            port = port,
                            username = effectiveUser,
                            authType = effectiveAuth,
                            keyId = effectiveKeyId,
                            credentialId = if (protocol != ProtocolType.TELNET) selectedCredential?.id else null,
                            shortcutProfileId = if (protocol.supportsTerminal && !isQuickConnect) selectedShortcutProfileId else null,
                            useKeepalive = true,
                            keepaliveIntervalSec = (keepaliveStr.toIntOrNull() ?: defaultKeepaliveSec).coerceIn(5, 300),
                            timeoutSec = (timeoutStr.toIntOrNull() ?: defaultTimeoutSec).coerceIn(5, 120),
                            isFavorite = initial?.isFavorite ?: false,
                            lastConnectedAt = initial?.lastConnectedAt ?: 0L,
                            plaintextRiskAckAt = initial?.plaintextRiskAckAt ?: 0L,
                            notes = notes.trim(),
                            isEphemeral = isQuickConnect,
                            portForwards = if (protocol == ProtocolType.SSH) portForwards else emptyList(),
                            logonActions = if (protocol.supportsTerminal) logonActions else emptyList()
                        )
                        val submitPwd = when {
                            protocol == ProtocolType.TELNET -> null
                            selectedCredential != null -> null
                            effectiveAuth == AuthType.PASSWORD -> password
                            else -> null
                        }
                        if (!isQuickConnect && SessionConfig.findDuplicate(cfg, existingSessions, credentials) != null) {
                            pendingDuplicateSave = cfg to submitPwd
                        } else {
                            onSubmit(cfg, submitPwd)
                        }
                    },
                    modifier = Modifier.testTag("session_submit_button")
                ) {
                    Text(
                        if (isQuickConnect) stringResource(R.string.action_connect)
                        else stringResource(R.string.action_save)
                    )
                }
            }
        }
    }

    if (showPortForwardSheet) {
        PortForwardSheet(
            title = stringResource(R.string.pf_title),
            rules = portForwards,
            isLiveSession = false,
            onUpsertRule = { rule ->
                val idx = portForwards.indexOfFirst { it.id == rule.id }
                portForwards = if (idx >= 0) {
                    portForwards.toMutableList().apply { set(idx, rule) }
                } else {
                    portForwards + rule
                }
            },
            onDeleteRule = { ruleId ->
                portForwards = portForwards.filterNot { it.id == ruleId }
            },
            onDismiss = { showPortForwardSheet = false }
        )
    }

    if (showLogonActionsSheet) {
        LogonActionsSheet(
            rules = logonActions,
            macros = macros,
            onRulesChanged = { logonActions = it },
            onOpenMacroManager = onOpenMacroManager,
            onDismiss = { showLogonActionsSheet = false }
        )
    }

    if (showCreateGroupDialog) {
        GroupEditorDialog(
            initial = null,
            existingNames = groupNames,
            shortcutProfiles = shortcutProfiles,
            onDismiss = { showCreateGroupDialog = false },
            onSave = { newName, newNotes, shortcutId ->
                showCreateGroupDialog = false
                scope.launch {
                    onCreateGroup(newName, newNotes, shortcutId).onSuccess { created ->
                        groupName = created.name
                    }
                }
            }
        )
    }

    if (showAccountDialog) {
        val currentAcc = editingAccountInSheet
        CredentialEditorDialog(
            initial = currentAcc,
            hasExistingPassword = currentAcc?.let { hasCredentialPassword(it.id) } ?: false,
            linkedDeviceCount = currentAcc?.let { linkedDeviceCountByCredential[it.id] ?: 0 } ?: 0,
            sshKeys = sshKeys,
            onDismiss = { showAccountDialog = false },
            onSave = { profile, newPwd, clearPwd ->
                showAccountDialog = false
                scope.launch {
                    val saved = onSaveCredential(profile, newPwd, clearPwd)
                    selectedCredentialId = saved.id
                    username = saved.username
                    authType = saved.authType
                    selectedKeyId = saved.keyId
                    errorMsg = null
                }
            }
        )
    }

    pendingDuplicateSave?.let { (dupCfg, dupPwd) ->
        val dupName = dupCfg.name.ifBlank { "-" }
        val dupUser = SessionConfig.effectiveUsername(dupCfg, credentials).ifBlank { "-" }
        AlertDialog(
            onDismissRequest = { pendingDuplicateSave = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            },
            title = { Text(stringResource(R.string.session_dup_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.session_dup_body,
                        dupName,
                        dupCfg.host,
                        dupCfg.port,
                        dupUser
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDuplicateSave = null
                        onSubmit(dupCfg, dupPwd)
                    },
                    modifier = Modifier.testTag("duplicate_session_confirm_button")
                ) {
                    Text(stringResource(R.string.session_dup_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDuplicateSave = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

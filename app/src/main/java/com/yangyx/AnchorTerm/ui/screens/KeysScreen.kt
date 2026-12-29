package com.yangyx.AnchorTerm.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.KnownHostEntity
import com.yangyx.AnchorTerm.data.SshKeyEntity
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.KeyAlgorithm
import com.yangyx.AnchorTerm.ui.components.CredentialEditorDialog
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeysScreen(
    credentials: List<CredentialProfile>,
    linkedDeviceCountByCredential: Map<String, Int>,
    hasCredentialPassword: (String) -> Boolean,
    sshKeys: List<SshKeyEntity>,
    knownHosts: List<KnownHostEntity>,
    keyGenInProgress: Boolean,
    onSaveCredential: (profile: CredentialProfile, newPassword: String?, clearPassword: Boolean) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onGenerateKey: (name: String, algo: KeyAlgorithm, passphrase: String) -> Unit,
    onImportKey: (name: String, pem: String, passphrase: String) -> Boolean,
    onDeleteKey: (String) -> Unit,
    onCopyPublicKey: (String) -> Unit,
    onDeleteKnownHost: (String) -> Unit,
    onReadSafText: (Uri) -> String?
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var hostSearch by remember { mutableStateOf("") }
    var showGenDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showAccountEditor by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<CredentialProfile?>(null) }
    var pendingDeleteAccount by remember { mutableStateOf<CredentialProfile?>(null) }
    var pendingDeleteKey by remember { mutableStateOf<SshKeyEntity?>(null) }
    var pendingDeleteHost by remember { mutableStateOf<KnownHostEntity?>(null) }

    var importName by remember { mutableStateOf("") }
    var importPem by remember { mutableStateOf("") }
    var importPass by remember { mutableStateOf("") }

    val safKeyPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onReadSafText(uri)?.let { text -> importPem = text }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.keys_title),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold
                )
                when (tabIndex) {
                    0 -> {
                        Button(
                            onClick = {
                                editingAccount = null
                                showAccountEditor = true
                            },
                            modifier = Modifier.testTag("accounts_add_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.accounts_new))
                        }
                    }
                    1 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { importName = ""; importPem = ""; importPass = ""; showImportDialog = true },
                                modifier = Modifier.testTag("keys_import_button")
                            ) {
                                Text(stringResource(R.string.keys_import))
                            }
                            Button(
                                onClick = { showGenDialog = true },
                                enabled = !keyGenInProgress,
                                modifier = Modifier.testTag("keys_generate_button")
                            ) {
                                if (keyGenInProgress) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.keys_generate))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        PrimaryTabRow(selectedTabIndex = tabIndex) {
            Tab(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                text = { Text("${stringResource(R.string.keys_tab_accounts)} (${credentials.size})") },
                modifier = Modifier.testTag("vault_tab_accounts")
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text("${stringResource(R.string.keys_tab_ssh)} (${sshKeys.size})") },
                modifier = Modifier.testTag("vault_tab_ssh")
            )
            Tab(
                selected = tabIndex == 2,
                onClick = { tabIndex = 2 },
                text = { Text("${stringResource(R.string.keys_tab_hosts)} (${knownHosts.size})") },
                modifier = Modifier.testTag("vault_tab_hosts")
            )
        }

        when (tabIndex) {
            0 -> {
                if (credentials.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                stringResource(R.string.accounts_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    editingAccount = null
                                    showAccountEditor = true
                                },
                                modifier = Modifier.testTag("accounts_empty_add_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.accounts_new))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(credentials, key = { it.id }) { account ->
                            val linkedCount = linkedDeviceCountByCredential[account.id] ?: 0
                            val keyName = account.keyId?.let { kid -> sshKeys.firstOrNull { it.id == kid }?.name }
                            val authSummary = when (account.authType) {
                                AuthType.PASSWORD -> {
                                    val status = if (hasCredentialPassword(account.id)) {
                                        stringResource(R.string.account_password_saved)
                                    } else {
                                        stringResource(R.string.account_password_empty)
                                    }
                                    "${stringResource(R.string.auth_password)} · $status"
                                }
                                AuthType.PRIVATE_KEY -> {
                                    if (keyName != null) "${stringResource(R.string.auth_ssh_key)} · $keyName"
                                    else stringResource(R.string.auth_ssh_key)
                                }
                                AuthType.KEYBOARD_INTERACTIVE -> stringResource(R.string.auth_mfa)
                                AuthType.ANONYMOUS -> stringResource(R.string.auth_anonymous)
                            }
                            Card(
                                onClick = {
                                    editingAccount = account
                                    showAccountEditor = true
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_card_${account.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = account.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (linkedCount > 0) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.account_device_count, linkedCount),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (account.username.isNotBlank()) account.username else "—",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = authSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingAccount = account
                                            showAccountEditor = true
                                        },
                                        modifier = Modifier.testTag("account_edit_${account.id}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.action_edit)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteAccount = account },
                                        modifier = Modifier.testTag("account_delete_${account.id}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (sshKeys.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.keys_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sshKeys, key = { it.id }) { key ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(key.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${key.algorithm} · ${key.bitSize}-bit${if (key.hasPassphrase) " · Protected" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            key.fingerprintSha256,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onCopyPublicKey(key.publicKeyOpenSsh) }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.keys_copy_pub))
                                    }
                                    IconButton(onClick = { pendingDeleteKey = key }) {
                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val filteredHosts = remember(knownHosts, hostSearch) {
                    val q = hostSearch.trim().lowercase()
                    if (q.isEmpty()) knownHosts else knownHosts.filter {
                        it.host.lowercase().contains(q) || it.fingerprintSha256.lowercase().contains(q)
                    }
                }
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hostSearch,
                        onValueChange = { hostSearch = it },
                        placeholder = { Text(stringResource(R.string.hosts_search_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (filteredHosts.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(R.string.hosts_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filteredHosts, key = { it.id }) { host ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("${host.host}:${host.port}", style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMonoFontFamily)
                                            Text(host.algorithm, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            Text(
                                                host.fingerprintSha256,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { pendingDeleteHost = host }) {
                                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountEditor) {
        val current = editingAccount
        CredentialEditorDialog(
            initial = current,
            hasExistingPassword = current?.let { hasCredentialPassword(it.id) } ?: false,
            linkedDeviceCount = current?.let { linkedDeviceCountByCredential[it.id] ?: 0 } ?: 0,
            sshKeys = sshKeys,
            onDismiss = { showAccountEditor = false },
            onSave = { profile, newPwd, clearPwd ->
                onSaveCredential(profile, newPwd, clearPwd)
                showAccountEditor = false
            }
        )
    }

    pendingDeleteAccount?.let { account ->
        val count = linkedDeviceCountByCredential[account.id] ?: 0
        AlertDialog(
            onDismissRequest = { pendingDeleteAccount = null },
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = {
                Text(
                    if (count > 0) stringResource(R.string.account_delete_body_with_devices, account.label, count)
                    else stringResource(R.string.account_delete_body, account.label)
                )
            },
            confirmButton = {
                Button(onClick = { onDeleteCredential(account.id); pendingDeleteAccount = null }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAccount = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showGenDialog) {
        var name by remember { mutableStateOf("") }
        var algo by remember { mutableStateOf(KeyAlgorithm.ED25519) }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGenDialog = false },
            title = { Text(stringResource(R.string.keys_gen_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.keys_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeyAlgorithm.entries.forEach { option ->
                            FilterChip(
                                selected = algo == option,
                                onClick = { algo = option },
                                label = { Text(option.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text(stringResource(R.string.keys_passphrase_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onGenerateKey(name, algo, pass)
                    showGenDialog = false
                }) {
                    Text(stringResource(R.string.keys_generate))
                }
            },
            dismissButton = {
                TextButton(onClick = { showGenDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(R.string.keys_import_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = importName,
                        onValueChange = { importName = it },
                        label = { Text(stringResource(R.string.keys_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { safKeyPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keys_pick_file))
                    }
                    OutlinedTextField(
                        value = importPem,
                        onValueChange = { importPem = it },
                        label = { Text(stringResource(R.string.keys_pem_hint)) },
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = importPass,
                        onValueChange = { importPass = it },
                        label = { Text(stringResource(R.string.keys_passphrase_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportKey(importName, importPem, importPass)) {
                            showImportDialog = false
                        }
                    },
                    enabled = importPem.isNotBlank()
                ) {
                    Text(stringResource(R.string.keys_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    pendingDeleteKey?.let { key ->
        AlertDialog(
            onDismissRequest = { pendingDeleteKey = null },
            title = { Text(stringResource(R.string.keys_delete_title)) },
            text = { Text(stringResource(R.string.keys_delete_body, key.name)) },
            confirmButton = {
                Button(onClick = { onDeleteKey(key.id); pendingDeleteKey = null }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteKey = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    pendingDeleteHost?.let { host ->
        AlertDialog(
            onDismissRequest = { pendingDeleteHost = null },
            title = { Text(stringResource(R.string.hosts_delete_title)) },
            text = { Text(stringResource(R.string.hosts_delete_body, host.host, host.port)) },
            confirmButton = {
                Button(onClick = { onDeleteKnownHost(host.id); pendingDeleteHost = null }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteHost = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

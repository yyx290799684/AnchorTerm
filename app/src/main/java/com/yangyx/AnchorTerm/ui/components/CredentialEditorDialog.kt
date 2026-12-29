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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.SshKeyEntity
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.CredentialProfile
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CredentialEditorDialog(
    initial: CredentialProfile?,
    hasExistingPassword: Boolean,
    linkedDeviceCount: Int,
    sshKeys: List<SshKeyEntity>,
    onDismiss: () -> Unit,
    onSave: (profile: CredentialProfile, newPassword: String?, clearPassword: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var authType by remember { mutableStateOf(initial?.authType ?: AuthType.PASSWORD) }
    var password by remember { mutableStateOf("") }
    var clearPassword by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var selectedKeyId by remember { mutableStateOf(initial?.keyId ?: sshKeys.firstOrNull()?.id) }
    var keyMenuExpanded by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val errLabel = stringResource(R.string.account_err_label)
    val errUsername = stringResource(R.string.account_err_username)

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
                text = if (initial == null) stringResource(R.string.account_new_title)
                else stringResource(R.string.account_edit_title),
                style = MaterialTheme.typography.headlineSmall
            )

            if (initial != null && linkedDeviceCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.account_sync_notice, linkedDeviceCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it; errorMsg = null },
                label = { Text(stringResource(R.string.account_label)) },
                placeholder = { Text(stringResource(R.string.account_label_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_label_input")
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it.trim(); errorMsg = null },
                label = { Text(stringResource(R.string.editor_username)) },
                placeholder = { Text("root / ubuntu / admin") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_username_input")
            )

            Text(
                text = stringResource(R.string.editor_auth_type),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val authOptions = listOf(
                AuthType.PASSWORD to stringResource(R.string.auth_password),
                AuthType.PRIVATE_KEY to stringResource(R.string.auth_ssh_key),
                AuthType.KEYBOARD_INTERACTIVE to stringResource(R.string.auth_mfa),
                AuthType.ANONYMOUS to stringResource(R.string.auth_anonymous)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                authOptions.forEach { (type, text) ->
                    FilterChip(
                        selected = authType == type,
                        onClick = { authType = type; errorMsg = null },
                        label = { Text(text) },
                        modifier = Modifier.testTag("account_auth_${type.name.lowercase()}")
                    )
                }
            }

            if (authType == AuthType.PASSWORD) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        if (it.isNotEmpty()) clearPassword = false
                    },
                    enabled = !clearPassword,
                    label = {
                        Text(
                            if (initial != null && hasExistingPassword) {
                                stringResource(R.string.account_new_password)
                            } else {
                                stringResource(R.string.editor_password)
                            }
                        )
                    },
                    supportingText = if (initial != null && hasExistingPassword && !clearPassword) {
                        { Text(stringResource(R.string.account_password_keep_hint)) }
                    } else null,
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
                        .testTag("account_password_input")
                )

                if (initial != null && hasExistingPassword) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = clearPassword,
                            onCheckedChange = {
                                clearPassword = it
                                if (it) password = ""
                            }
                        )
                        Text(
                            text = stringResource(R.string.account_clear_password),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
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

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.editor_notes)) },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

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
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("account_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val trimmedLabel = label.trim()
                        val trimmedUser = username.trim()
                        if (trimmedLabel.isEmpty() && trimmedUser.isEmpty()) {
                            errorMsg = errLabel
                            return@Button
                        }
                        if (authType != AuthType.ANONYMOUS && trimmedUser.isEmpty()) {
                            errorMsg = errUsername
                            return@Button
                        }
                        val profile = CredentialProfile(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            label = trimmedLabel.ifEmpty { trimmedUser },
                            username = trimmedUser,
                            authType = authType,
                            keyId = if (authType == AuthType.PRIVATE_KEY) selectedKeyId else null,
                            notes = notes.trim(),
                            createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        val newPwd = when {
                            authType != AuthType.PASSWORD -> null
                            clearPassword -> null
                            password.isNotEmpty() -> password
                            else -> null
                        }
                        onSave(profile, newPwd, clearPassword)
                    },
                    modifier = Modifier.testTag("account_save_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

package com.yangyx.AnchorTerm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.PortForwardRule
import com.yangyx.AnchorTerm.model.PortForwardState
import com.yangyx.AnchorTerm.model.PortForwardStatus
import com.yangyx.AnchorTerm.model.PortForwardType
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortForwardSheet(
    title: String,
    rules: List<PortForwardRule>,
    statuses: Map<String, PortForwardStatus> = emptyMap(),
    isLiveSession: Boolean = false,
    onUpsertRule: (PortForwardRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingRule by remember { mutableStateOf<PortForwardRule?>(null) }
    var showRuleEditor by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AltRoute,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = {
                        editingRule = null
                        showRuleEditor = true
                    },
                    modifier = Modifier.testTag("pf_add_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.pf_add))
                }
            }

            Text(
                text = stringResource(R.string.pf_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (rules.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.pf_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((rules.size * 92).coerceIn(92, 340).dp)
                ) {
                    items(rules, key = { it.id }) { rule ->
                        val status = statuses[rule.id]
                        val dotColor = when {
                            !rule.enabled -> MaterialTheme.colorScheme.outline
                            status?.state == PortForwardState.ACTIVE -> MaterialTheme.colorScheme.secondary
                            status?.state == PortForwardState.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isLiveSession) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                        }
                                        Text(
                                            text = rule.name.ifBlank { portForwardTypeLabel(rule.type) },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = rule.summary(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (status?.state == PortForwardState.ERROR && status.message.isNotBlank()) {
                                        Text(
                                            text = status.message,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { enabled ->
                                        onUpsertRule(rule.copy(enabled = enabled))
                                    }
                                )
                                IconButton(
                                    onClick = {
                                        editingRule = rule
                                        showRuleEditor = true
                                    }
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRuleEditor) {
        PortForwardRuleDialog(
            initial = editingRule,
            onSave = { saved ->
                showRuleEditor = false
                onUpsertRule(saved)
            },
            onDismiss = { showRuleEditor = false }
        )
    }
}

@Composable
fun PortForwardRuleDialog(
    initial: PortForwardRule?,
    onSave: (PortForwardRule) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember(initial) { mutableStateOf(initial?.type ?: PortForwardType.LOCAL) }
    var bindHost by remember(initial) { mutableStateOf(initial?.bindHost ?: "127.0.0.1") }
    var localPortStr by remember(initial) {
        mutableStateOf((initial?.localPort ?: if (type == PortForwardType.DYNAMIC) 1080 else 8080).toString())
    }
    var targetHost by remember(initial) { mutableStateOf(initial?.targetHost ?: "127.0.0.1") }
    var targetPortStr by remember(initial) { mutableStateOf((initial?.targetPort ?: 80).toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val errPort = stringResource(R.string.editor_err_port)
    val errHost = stringResource(R.string.editor_err_host)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) stringResource(R.string.pf_new_title)
                else stringResource(R.string.pf_edit_title)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PortForwardType.entries.forEach { mode ->
                        FilterChip(
                            selected = type == mode,
                            onClick = {
                                type = mode
                                if (initial == null && mode == PortForwardType.DYNAMIC && localPortStr == "8080") {
                                    localPortStr = "1080"
                                }
                                errorMsg = null
                            },
                            label = { Text(portForwardShortLabel(mode)) }
                        )
                    }
                }
                Text(
                    text = when (type) {
                        PortForwardType.LOCAL -> stringResource(R.string.pf_desc_local)
                        PortForwardType.REMOTE -> stringResource(R.string.pf_desc_remote)
                        PortForwardType.DYNAMIC -> stringResource(R.string.pf_desc_dynamic)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.pf_name_label)) },
                    placeholder = { Text(stringResource(R.string.pf_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bindHost,
                        onValueChange = { bindHost = it.trim() },
                        label = {
                            Text(
                                if (type == PortForwardType.REMOTE) stringResource(R.string.pf_remote_bind)
                                else stringResource(R.string.pf_local_bind)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1.6f)
                    )
                    OutlinedTextField(
                        value = localPortStr,
                        onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) localPortStr = it },
                        label = {
                            Text(
                                if (type == PortForwardType.REMOTE) stringResource(R.string.pf_remote_port)
                                else stringResource(R.string.pf_local_port)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (type != PortForwardType.DYNAMIC) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetHost,
                            onValueChange = { targetHost = it.trim() },
                            label = { Text(stringResource(R.string.pf_target_host)) },
                            singleLine = true,
                            modifier = Modifier.weight(1.6f)
                        )
                        OutlinedTextField(
                            value = targetPortStr,
                            onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) targetPortStr = it },
                            label = { Text(stringResource(R.string.pf_target_port)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lPort = localPortStr.toIntOrNull()
                    if (lPort == null || lPort !in 1..65535) {
                        errorMsg = errPort
                        return@Button
                    }
                    val tPort = if (type == PortForwardType.DYNAMIC) 0 else targetPortStr.toIntOrNull()
                    if (type != PortForwardType.DYNAMIC && (tPort == null || tPort !in 1..65535)) {
                        errorMsg = errPort
                        return@Button
                    }
                    if (type != PortForwardType.DYNAMIC && targetHost.isBlank()) {
                        errorMsg = errHost
                        return@Button
                    }
                    onSave(
                        PortForwardRule(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = name.trim(),
                            type = type,
                            bindHost = bindHost.ifBlank { "127.0.0.1" },
                            localPort = lPort,
                            targetHost = if (type == PortForwardType.DYNAMIC) "" else targetHost.trim(),
                            targetPort = tPort ?: 80,
                            enabled = initial?.enabled ?: true
                        )
                    )
                },
                modifier = Modifier.testTag("pf_save_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun portForwardTypeLabel(type: PortForwardType): String = when (type) {
    PortForwardType.LOCAL -> stringResource(R.string.pf_type_local)
    PortForwardType.REMOTE -> stringResource(R.string.pf_type_remote)
    PortForwardType.DYNAMIC -> stringResource(R.string.pf_type_dynamic)
}

@Composable
private fun portForwardShortLabel(type: PortForwardType): String = when (type) {
    PortForwardType.LOCAL -> "-L"
    PortForwardType.REMOTE -> "-R"
    PortForwardType.DYNAMIC -> "-D"
}

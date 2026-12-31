package com.yangyx.AnchorTerm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.PasswordPromptReason
import com.yangyx.AnchorTerm.model.PasswordRetryRequest
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.security.PinVerifyResult
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily

@Composable
fun HostKeyDialog(
    challenge: HostKeyChallenge,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onReject,
        icon = {
            Icon(
                imageVector = if (challenge.isChanged) Icons.Filled.Warning else Icons.Filled.Shield,
                contentDescription = null,
                tint = if (challenge.isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (challenge.isChanged) {
                    stringResource(R.string.hostkey_changed_title)
                } else {
                    stringResource(R.string.hostkey_new_title)
                },
                color = if (challenge.isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (challenge.isChanged) {
                        stringResource(R.string.hostkey_changed_body, challenge.host, challenge.port)
                    } else {
                        stringResource(R.string.hostkey_new_body, challenge.host, challenge.port)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${challenge.algorithm} · ${challenge.host}:${challenge.port}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (challenge.isChanged && !challenge.previousFingerprintSha256.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.hostkey_saved_fp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = challenge.previousFingerprintSha256,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = stringResource(R.string.hostkey_received_fp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = challenge.fingerprintSha256,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (challenge.isChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = challenge.fingerprintMd5,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!challenge.isChanged) {
                Button(
                    onClick = onAccept,
                    modifier = Modifier.testTag("hostkey_accept_button")
                ) {
                    Text(stringResource(R.string.action_trust_save))
                }
            } else {
                Button(
                    onClick = onReject,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("hostkey_block_button")
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        },
        dismissButton = {
            if (!challenge.isChanged) {
                TextButton(
                    onClick = onReject,
                    modifier = Modifier.testTag("hostkey_reject_button")
                ) {
                    Text(stringResource(R.string.action_reject))
                }
            }
        }
    )
}

@Composable
fun PlaintextRiskDialog(
    protocol: ProtocolType,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { Text(stringResource(R.string.plaintext_risk_title)) },
        text = {
            Text(
                text = stringResource(R.string.plaintext_risk_body, protocol.displayName),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                modifier = Modifier.testTag("plaintext_confirm_button")
            ) {
                Text(stringResource(R.string.plaintext_risk_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("plaintext_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun AuthPromptDialog(
    challenge: AuthPromptChallenge,
    onSubmit: (List<String>) -> Unit,
    onCancel: () -> Unit
) {
    val answers = remember(challenge) {
        mutableStateListOf<String>().apply {
            repeat(challenge.prompts.size) { add("") }
        }
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(challenge.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (challenge.instruction.isNotBlank()) {
                    Text(challenge.instruction, style = MaterialTheme.typography.bodyMedium)
                }
                challenge.prompts.forEachIndexed { idx, promptLabel ->
                    val showText = challenge.echoFlags.getOrElse(idx) { false }
                    OutlinedTextField(
                        value = answers.getOrElse(idx) { "" },
                        onValueChange = { if (idx < answers.size) answers[idx] = it },
                        label = { Text(promptLabel.ifBlank { "Response" }) },
                        singleLine = true,
                        visualTransformation = if (showText) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(answers.toList()) }) {
                Text(stringResource(R.string.action_submit))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun PasswordRetryDialog(
    request: PasswordRetryRequest,
    onSubmit: (password: String, savePassword: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember(request) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var savePassword by remember(request) { mutableStateOf(!request.config.isEphemeral) }

    val hostLabel = buildString {
        if (request.config.username.isNotBlank()) append("${request.config.username}@")
        append("${request.config.host}:${request.config.port}")
    }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = if (request.reason == PasswordPromptReason.WRONG_PASSWORD) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = if (request.reason == PasswordPromptReason.WRONG_PASSWORD) {
                    stringResource(R.string.pwd_retry_wrong_title)
                } else {
                    stringResource(R.string.pwd_retry_missing_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (request.reason == PasswordPromptReason.WRONG_PASSWORD) {
                        stringResource(R.string.pwd_retry_wrong_body, hostLabel)
                    } else {
                        stringResource(R.string.pwd_retry_missing_body, hostLabel)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.editor_password)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("pwd_retry_input")
                )
                if (!request.config.isEphemeral) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = savePassword,
                            onCheckedChange = { savePassword = it }
                        )
                        Text(
                            text = if (request.config.credentialId != null) {
                                stringResource(R.string.pwd_retry_save_account)
                            } else {
                                stringResource(R.string.pwd_retry_save_session)
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(password, savePassword) },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("pwd_retry_connect_button")
            ) {
                Text(stringResource(R.string.action_connect))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun AppLockOverlay(
    biometricAvailable: Boolean,
    hasPin: Boolean,
    onRequestBiometric: () -> Unit,
    onVerifyPin: (String) -> PinVerifyResult
) {
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showPinField by remember(biometricAvailable, hasPin) { mutableStateOf(!biometricAvailable && hasPin) }
    var autoPrompted by remember { mutableStateOf(false) }

    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable && !autoPrompted) {
            autoPrompted = true
            onRequestBiometric()
        }
    }

    val invalidTemplate = stringResource(R.string.lock_invalid_pin)
    val lockoutTemplate = stringResource(R.string.lock_locked_out)

    val submitPin: () -> Unit = {
        if (pinInput.length >= 4) {
            when (val res = onVerifyPin(pinInput)) {
                PinVerifyResult.Success -> errorText = null
                is PinVerifyResult.Invalid -> {
                    errorText = String.format(invalidTemplate, res.remainingAttempts)
                    pinInput = ""
                }
                is PinVerifyResult.LockedOut -> {
                    errorText = String.format(lockoutTemplate, res.remainingSeconds)
                    pinInput = ""
                }
            }
        }
    }

    val headerContent: @Composable (compact: Boolean) -> Unit = { compact ->
        Box(
            modifier = Modifier
                .size(if (compact) 56.dp else 64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (compact) 26.dp else 30.dp)
            )
        }
        Text(
            text = stringResource(R.string.lock_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.lock_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }

    val actionsContent: @Composable () -> Unit = {
        if (biometricAvailable) {
            Button(
                onClick = onRequestBiometric,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lock_biometric_button")
            ) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.lock_use_system_auth))
            }
        }
        if (hasPin && !showPinField) {
            TextButton(onClick = { showPinField = true }) {
                Text(stringResource(R.string.lock_use_pin))
            }
        }
        if (hasPin && showPinField) {
            OutlinedTextField(
                value = pinInput,
                onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it },
                label = { Text(stringResource(R.string.lock_use_pin)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitPin() }),
                modifier = Modifier.fillMaxWidth().testTag("lock_pin_input")
            )
            if (errorText != null) {
                Text(
                    text = errorText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = submitPin,
                enabled = pinInput.length >= 4,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lock_unlock_pin_button")
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 480.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 24.dp,
                    vertical = if (isLandscape) 12.dp else 24.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isLandscape) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(0.9f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            headerContent(true)
                        }
                        VerticalDivider(
                            modifier = Modifier.height(120.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Column(
                            modifier = Modifier.weight(1.1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            actionsContent()
                        }
                    }
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        headerContent(false)
                        actionsContent()
                    }
                }
            }
        }
    }
}

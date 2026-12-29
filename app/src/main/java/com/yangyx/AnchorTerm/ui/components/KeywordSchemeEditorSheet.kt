package com.yangyx.AnchorTerm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.terminal.KeywordRule
import com.yangyx.AnchorTerm.terminal.SecureCrtKeywordHighlighter
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID

private data class KeyedKeywordRule(
    val key: String = UUID.randomUUID().toString(),
    val rule: KeywordRule
)

private val PRESET_RULE_COLORS: List<Int> = listOf(
    0xFF34D399.toInt(), // Emerald / up
    0xFFF87171.toInt(), // Red / down / error
    0xFFFBBF24.toInt(), // Amber / warning
    0xFF60A5FA.toInt(), // Sky Blue / IP / iface
    0xFF22D3EE.toInt(), // Cyan
    0xFFC084FC.toInt(), // Violet
    0xFFFB923C.toInt(), // Orange
    0xFFA3E635.toInt(), // Lime
    0xFFF472B6.toInt(), // Pink
    0xFFE2E8F0.toInt(), // Light Slate
    0xFF94A3B8.toInt(), // Muted Slate
    0xFF2DD4BF.toInt()  // Teal
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeywordSchemeEditorSheet(
    initial: KeywordHighlightScheme?,
    onSave: (KeywordHighlightScheme) -> Unit,
    onResetBuiltIn: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isBuiltIn = initial?.isBuiltIn == true
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var matchCase by remember(initial) { mutableStateOf(initial?.matchCase ?: false) }
    val rules = remember(initial) {
        mutableStateListOf<KeyedKeywordRule>().apply {
            if (initial != null) addAll(initial.rules.map { KeyedKeywordRule(rule = it) })
        }
    }
    val dragController = rememberVerticalDragReorderController()
    var editingRuleIndex by remember { mutableStateOf<Int?>(null) }
    var showRuleDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val errName = stringResource(R.string.keyword_editor_err_name)
    val errNoRules = stringResource(R.string.keyword_editor_err_no_rules)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initial == null) {
                            stringResource(R.string.keyword_highlight_new)
                        } else {
                            initial.name
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isBuiltIn) {
                        Text(
                            text = stringResource(
                                if (initial?.isCustomized == true) R.string.keyword_highlight_customized
                                else R.string.keyword_highlight_builtin
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (initial?.isCustomized == true) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
                if (isBuiltIn && initial?.isCustomized == true && onResetBuiltIn != null) {
                    TextButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("keyword_editor_reset_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.keyword_highlight_reset))
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                readOnly = isBuiltIn,
                label = { Text(stringResource(R.string.keyword_editor_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("keyword_editor_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.keyword_editor_match_case),
                    style = MaterialTheme.typography.bodyLarge
                )
                Switch(
                    checked = matchCase,
                    onCheckedChange = { matchCase = it },
                    modifier = Modifier.testTag("keyword_editor_match_case")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.keyword_highlight_rules_count, rules.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = {
                        editingRuleIndex = null
                        showRuleDialog = true
                    },
                    modifier = Modifier.testTag("keyword_editor_add_rule_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.keyword_editor_add_rule))
                }
            }

            HorizontalDivider()

            val ruleKeys = rules.map { it.key }
            val canDragRules = rules.size > 1
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(rules, key = { _, entry -> entry.key }) { idx, entry ->
                    RuleRowItem(
                        rule = entry.rule,
                        showDragHandle = canDragRules,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < rules.lastIndex,
                        onMoveUp = {
                            val item = rules.removeAt(idx)
                            rules.add(idx - 1, item)
                        },
                        onMoveDown = {
                            val item = rules.removeAt(idx)
                            rules.add(idx + 1, item)
                        },
                        onEdit = {
                            editingRuleIndex = idx
                            showRuleDialog = true
                        },
                        onDelete = {
                            rules.removeAt(idx)
                        },
                        modifier = Modifier.longPressVerticalDraggable(
                            key = entry.key,
                            currentKeys = ruleKeys,
                            controller = dragController,
                            enabled = canDragRules,
                            scope = "keyword_rules",
                            itemSpacing = 8.dp,
                            onCommit = { orderedKeys ->
                                val byKey = rules.associateBy { it.key }
                                val reordered = orderedKeys.mapNotNull { byKey[it] }
                                if (reordered.size == rules.size) {
                                    rules.clear()
                                    rules.addAll(reordered)
                                }
                            }
                        )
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
                        val trimmedName = name.trim()
                        if (trimmedName.isEmpty()) {
                            errorMsg = errName
                            return@Button
                        }
                        if (rules.isEmpty()) {
                            errorMsg = errNoRules
                            return@Button
                        }
                        val recompiled = rules.map { entry ->
                            val r = entry.rule
                            SecureCrtKeywordHighlighter.compileRule(
                                patternText = r.patternText,
                                isRegex = r.isRegex,
                                matchCase = matchCase,
                                argbColor = r.argbColor,
                                isBold = r.isBold,
                                isReverse = r.isReverse
                            ).getOrElse {
                                errorMsg = it.message
                                return@Button
                            }
                        }
                        onSave(
                            KeywordHighlightScheme(
                                id = initial?.id.orEmpty(),
                                name = trimmedName,
                                matchCase = matchCase,
                                regexLineMode = initial?.regexLineMode ?: false,
                                rules = recompiled,
                                isBuiltIn = isBuiltIn,
                                isCustomized = isBuiltIn
                            )
                        )
                    },
                    modifier = Modifier.testTag("keyword_editor_save_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showRuleDialog) {
        val editing = editingRuleIndex?.let { rules.getOrNull(it)?.rule }
        KeywordRuleEditorDialog(
            initial = editing,
            matchCase = matchCase,
            onDismiss = { showRuleDialog = false },
            onConfirm = { compiled ->
                val idx = editingRuleIndex
                if (idx != null && idx in rules.indices) {
                    rules[idx] = rules[idx].copy(rule = compiled)
                } else {
                    rules.add(KeyedKeywordRule(rule = compiled))
                }
                errorMsg = null
                showRuleDialog = false
            }
        )
    }

    if (showResetConfirm && initial != null && onResetBuiltIn != null) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.keyword_highlight_reset_title)) },
            text = { Text(stringResource(R.string.keyword_highlight_reset_body, initial.name)) },
            confirmButton = {
                Button(onClick = {
                    showResetConfirm = false
                    onResetBuiltIn(initial.id)
                    onDismiss()
                }) {
                    Text(stringResource(R.string.keyword_highlight_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun RuleRowItem(
    rule: KeywordRule,
    showDragHandle: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onEdit() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (showDragHandle) 6.dp else 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showDragHandle) {
                Icon(
                    Icons.Filled.DragIndicator,
                    contentDescription = stringResource(R.string.reorder_drag_handle),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .padding(end = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(rule.argbColor))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = rule.patternText,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (rule.isBold) FontWeight.Bold else FontWeight.Normal,
                    color = Color(rule.argbColor),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (rule.isRegex) R.string.keyword_editor_badge_regex
                                else R.string.keyword_editor_badge_literal
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    if (rule.isBold) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.keyword_editor_badge_bold),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.reorder_move_up), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(Icons.Filled.ArrowDownward, contentDescription = stringResource(R.string.reorder_move_down), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordRuleEditorDialog(
    initial: KeywordRule?,
    matchCase: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (KeywordRule) -> Unit
) {
    var pattern by remember(initial) { mutableStateOf(initial?.patternText.orEmpty()) }
    var isRegex by remember(initial) { mutableStateOf(initial?.isRegex ?: false) }
    var isBold by remember(initial) { mutableStateOf(initial?.isBold ?: false) }
    var selectedArgb by remember(initial) { mutableIntStateOf(initial?.argbColor ?: PRESET_RULE_COLORS[0]) }
    var hexInput by remember(initial) {
        mutableStateOf(formatRgbHex(initial?.argbColor ?: PRESET_RULE_COLORS[0]))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val errEmpty = stringResource(R.string.keyword_editor_err_empty_pattern)
    val errColor = stringResource(R.string.keyword_editor_err_bad_color)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.keyword_editor_edit_rule)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it; errorMsg = null },
                    label = { Text(stringResource(R.string.keyword_editor_pattern)) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("keyword_rule_pattern_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.keyword_editor_regex), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isRegex, onCheckedChange = { isRegex = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.keyword_editor_bold), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isBold, onCheckedChange = { isBold = it })
                }
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw
                        errorMsg = null
                        parseRgbHex(raw)?.let { selectedArgb = it }
                    },
                    label = { Text(stringResource(R.string.keyword_editor_color_hex)) },
                    singleLine = true,
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(selectedArgb))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("keyword_rule_color_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PRESET_RULE_COLORS.forEach { argb ->
                        val isSelected = (argb and 0x00FFFFFF) == (selectedArgb and 0x00FFFFFF)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedArgb = argb
                                    hexInput = formatRgbHex(argb)
                                    errorMsg = null
                                }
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
                    val trimmed = pattern.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = errEmpty
                        return@Button
                    }
                    val parsedColor = parseRgbHex(hexInput)
                    if (parsedColor == null) {
                        errorMsg = errColor
                        return@Button
                    }
                    val compiled = SecureCrtKeywordHighlighter.compileRule(
                        patternText = pattern,
                        isRegex = isRegex,
                        matchCase = matchCase,
                        argbColor = parsedColor,
                        isBold = isBold
                    )
                    compiled.fold(
                        onSuccess = { onConfirm(it) },
                        onFailure = { errorMsg = it.message ?: errEmpty }
                    )
                },
                modifier = Modifier.testTag("keyword_rule_confirm_button")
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

private fun formatRgbHex(argb: Int): String = "#%06X".format(argb and 0x00FFFFFF)

private fun parseRgbHex(raw: String): Int? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toIntOrNull(16) ?: return null
    return (0xFF shl 24) or rgb
}

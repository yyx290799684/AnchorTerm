package com.yangyx.AnchorTerm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.ShortcutItem
import com.yangyx.AnchorTerm.model.ShortcutItemType
import com.yangyx.AnchorTerm.model.ShortcutKeyCode
import com.yangyx.AnchorTerm.model.ShortcutKind
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutProfileManagerSheet(
    customProfiles: List<ShortcutProfile>,
    activeProfileId: String? = null,
    initialTab: Int = 0,
    onSelectForActiveSession: ((String?) -> Unit)? = null,
    onSaveProfile: (ShortcutProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var editingProfile by remember { mutableStateOf<ShortcutProfile?>(null) }
    var creatingKind by remember { mutableStateOf<ShortcutKind?>(null) }
    var pendingDelete by remember { mutableStateOf<ShortcutProfile?>(null) }

    val mergedCombos = remember(customProfiles) { ShortcutPresets.mergedSchemes(customProfiles) }
    val mergedKeySets = remember(customProfiles) { ShortcutPresets.mergedKeySets(customProfiles) }
    val mergedPhraseSets = remember(customProfiles) { ShortcutPresets.mergedPhraseSets(customProfiles) }

    val customIdSet = remember(customProfiles) { customProfiles.map { it.id }.toSet() }

    val activeKind = when (selectedTab) {
        1 -> ShortcutKind.KEY_SET
        2 -> ShortcutKind.PHRASE_SET
        else -> ShortcutKind.COMBO
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.shortcuts_manage_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Button(
                    onClick = { creatingKind = activeKind },
                    modifier = Modifier.testTag("shortcuts_add_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            when (activeKind) {
                                ShortcutKind.KEY_SET -> R.string.shortcuts_new_key_set
                                ShortcutKind.PHRASE_SET -> R.string.shortcuts_new_phrase_set
                                ShortcutKind.COMBO -> R.string.shortcuts_new_combo
                            }
                        ),
                        maxLines = 1
                    )
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.shortcuts_tab_combos), maxLines = 1) },
                    modifier = Modifier.testTag("shortcuts_tab_combos")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.shortcuts_tab_keys), maxLines = 1) },
                    modifier = Modifier.testTag("shortcuts_tab_keys")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.shortcuts_tab_phrases), maxLines = 1) },
                    modifier = Modifier.testTag("shortcuts_tab_phrases")
                )
            }

            Text(
                text = stringResource(R.string.shortcuts_priority_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (selectedTab == 0 && onSelectForActiveSession != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeProfileId == null,
                        onClick = { onSelectForActiveSession(null) },
                        label = { Text(stringResource(R.string.shortcuts_follow_group)) },
                        modifier = Modifier.testTag("shortcut_apply_follow_group")
                    )
                    mergedCombos.forEach { profile ->
                        FilterChip(
                            selected = activeProfileId == profile.id,
                            onClick = { onSelectForActiveSession(profile.id) },
                            label = {
                                Text(
                                    profileDisplayName(profile),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
                HorizontalDivider()
            }

            val visibleList = when (selectedTab) {
                1 -> mergedKeySets
                2 -> mergedPhraseSets
                else -> mergedCombos
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(visibleList, key = { it.id }) { profile ->
                    val isBuiltInId = ShortcutPresets.isBuiltInId(profile.id)
                    val isCustomized = isBuiltInId && profile.id in customIdSet
                    val displayName = profileDisplayName(profile)
                    val badgeLabel = when {
                        isCustomized -> stringResource(R.string.shortcuts_customized_badge)
                        isBuiltInId -> stringResource(R.string.shortcuts_builtin_badge)
                        else -> null
                    }
                    val subtitle = when (profile.kind) {
                        ShortcutKind.COMBO -> {
                            val kName = profile.keyProfileId?.let { id ->
                                mergedKeySets.firstOrNull { it.id == id }?.let { profileDisplayName(it) }
                            }
                            val pName = profile.phraseProfileId?.let { id ->
                                mergedPhraseSets.firstOrNull { it.id == id }?.let { profileDisplayName(it) }
                            }
                            if (kName != null && pName != null) {
                                stringResource(R.string.shortcuts_combo_summary, kName, pName)
                            } else {
                                profile.items.take(8).joinToString(" · ") { it.label }
                            }
                        }
                        ShortcutKind.KEY_SET -> {
                            val preview = profile.items.take(10).joinToString(" ") { it.label }
                            "${stringResource(R.string.shortcuts_keys_count, profile.items.size)} · $preview"
                        }
                        ShortcutKind.PHRASE_SET -> {
                            val preview = profile.items.take(6).joinToString(" · ") { it.label }
                            "${stringResource(R.string.shortcuts_phrases_count, profile.items.size)} · $preview"
                        }
                    }

                    ProfileRowCard(
                        profile = profile,
                        displayName = displayName,
                        subtitle = subtitle,
                        badgeLabel = badgeLabel,
                        isResetAction = isBuiltInId,
                        onEdit = {
                            editingProfile = profile.copy(
                                name = displayName,
                                isBuiltIn = isBuiltInId
                            )
                        },
                        onClone = {
                            editingProfile = profile.copy(
                                id = UUID.randomUUID().toString(),
                                name = "$displayName (Copy)",
                                items = profile.items.map { it.copy(id = UUID.randomUUID().toString()) },
                                isBuiltIn = false,
                                createdAt = 0L
                            )
                        },
                        onDelete = when {
                            !isBuiltInId -> { { pendingDelete = profile } }
                            isCustomized -> { { pendingDelete = profile.copy(name = displayName, isBuiltIn = true) } }
                            else -> null
                        }
                    )
                }
            }
        }
    }

    creatingKind?.let { kind ->
        when (kind) {
            ShortcutKind.COMBO -> ComboSchemeEditorSheet(
                initial = null,
                keySets = mergedKeySets,
                phraseSets = mergedPhraseSets,
                onDismiss = { creatingKind = null },
                onSave = { saved ->
                    onSaveProfile(saved)
                    creatingKind = null
                }
            )
            ShortcutKind.KEY_SET, ShortcutKind.PHRASE_SET -> ShortcutProfileEditorSheet(
                initial = null,
                targetKind = kind,
                onDismiss = { creatingKind = null },
                onSave = { saved ->
                    onSaveProfile(saved)
                    creatingKind = null
                }
            )
        }
    }

    editingProfile?.let { target ->
        when (target.kind) {
            ShortcutKind.COMBO -> ComboSchemeEditorSheet(
                initial = target,
                keySets = mergedKeySets,
                phraseSets = mergedPhraseSets,
                onDismiss = { editingProfile = null },
                onSave = { saved ->
                    onSaveProfile(saved)
                    editingProfile = null
                }
            )
            ShortcutKind.KEY_SET, ShortcutKind.PHRASE_SET -> ShortcutProfileEditorSheet(
                initial = target,
                targetKind = target.kind,
                onDismiss = { editingProfile = null },
                onSave = { saved ->
                    onSaveProfile(saved)
                    editingProfile = null
                }
            )
        }
    }

    pendingDelete?.let { target ->
        val isBuiltInReset = ShortcutPresets.isBuiltInId(target.id)
        val displayTitle = profileDisplayName(target)
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(
                    stringResource(
                        if (isBuiltInReset) R.string.shortcuts_reset_title
                        else R.string.shortcuts_delete_title
                    )
                )
            },
            text = {
                Text(
                    stringResource(
                        if (isBuiltInReset) R.string.shortcuts_reset_body
                        else R.string.shortcuts_delete_body,
                        displayTitle
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteProfile(target.id)
                    pendingDelete = null
                }) {
                    Text(
                        stringResource(
                            if (isBuiltInReset) R.string.shortcuts_reset_default
                            else R.string.action_delete
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun profileDisplayName(profile: ShortcutProfile): String = when (profile.id) {
    ShortcutPresets.BUILTIN_SERVER_ID -> stringResource(R.string.shortcuts_preset_server)
    ShortcutPresets.BUILTIN_ROUTER_ID -> stringResource(R.string.shortcuts_preset_router)
    ShortcutPresets.BUILTIN_KEYS_SERVER_ID -> stringResource(R.string.shortcuts_preset_keys_server)
    ShortcutPresets.BUILTIN_KEYS_ROUTER_ID -> stringResource(R.string.shortcuts_preset_keys_router)
    ShortcutPresets.BUILTIN_PHRASES_SERVER_ID -> stringResource(R.string.shortcuts_preset_phrases_server)
    ShortcutPresets.BUILTIN_PHRASES_ROUTER_ID -> stringResource(R.string.shortcuts_preset_phrases_router)
    else -> profile.name
}

@Composable
private fun ProfileRowCard(
    profile: ShortcutProfile,
    displayName: String,
    subtitle: String,
    badgeLabel: String?,
    isResetAction: Boolean,
    onEdit: () -> Unit,
    onClone: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val isBuiltInId = ShortcutPresets.isBuiltInId(profile.id)
    val leadingIcon = when (profile.kind) {
        ShortcutKind.COMBO -> Icons.Filled.Layers
        ShortcutKind.KEY_SET -> Icons.Filled.Keyboard
        ShortcutKind.PHRASE_SET -> Icons.Filled.TextFields
    }
    Card(
        onClick = onEdit,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shortcut_scheme_card_${profile.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isBuiltInId) MaterialTheme.colorScheme.surfaceContainerHigh
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        leadingIcon,
                        contentDescription = null,
                        tint = if (isBuiltInId) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (badgeLabel != null) {
                            val isCustomBadge = badgeLabel == stringResource(R.string.shortcuts_customized_badge)
                            Surface(
                                color = if (isCustomBadge) MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCustomBadge) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("shortcut_edit_${profile.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_edit))
                }
                TextButton(
                    onClick = onClone,
                    modifier = Modifier.testTag("shortcut_clone_${profile.id}")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_duplicate))
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("shortcut_delete_${profile.id}")
                    ) {
                        Icon(
                            imageVector = if (isResetAction) Icons.Filled.RestartAlt else Icons.Filled.Delete,
                            contentDescription = null,
                            tint = if (isResetAction) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                if (isResetAction) R.string.shortcuts_reset_default
                                else R.string.action_delete
                            ),
                            color = if (isResetAction) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComboSchemeEditorSheet(
    initial: ShortcutProfile?,
    keySets: List<ShortcutProfile>,
    phraseSets: List<ShortcutProfile>,
    onDismiss: () -> Unit,
    onSave: (ShortcutProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditingBuiltIn = initial != null && ShortcutPresets.isBuiltInId(initial.id)
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var selectedKeyId by remember(initial, keySets) {
        mutableStateOf(
            initial?.keyProfileId?.takeIf { id -> keySets.any { it.id == id } }
                ?: keySets.firstOrNull()?.id.orEmpty()
        )
    }
    var selectedPhraseId by remember(initial, phraseSets) {
        mutableStateOf(
            initial?.phraseProfileId?.takeIf { id -> phraseSets.any { it.id == id } }
                ?: phraseSets.firstOrNull()?.id.orEmpty()
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val errName = stringResource(R.string.shortcuts_err_name)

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(
                    if (initial == null || (initial.createdAt == 0L && !isEditingBuiltIn)) {
                        R.string.shortcuts_new_title
                    } else {
                        R.string.shortcuts_edit_title
                    }
                ),
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                readOnly = isEditingBuiltIn,
                label = { Text(stringResource(R.string.shortcuts_name_label)) },
                placeholder = { Text(stringResource(R.string.shortcuts_name_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("combo_scheme_name_input")
            )

            Text(
                text = stringResource(R.string.shortcuts_combo_keys_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                keySets.forEach { ks ->
                    FilterChip(
                        selected = selectedKeyId == ks.id,
                        onClick = { selectedKeyId = ks.id },
                        label = { Text(profileDisplayName(ks), maxLines = 1) },
                        modifier = Modifier.testTag("combo_pick_key_${ks.id}")
                    )
                }
            }

            Text(
                text = stringResource(R.string.shortcuts_combo_phrases_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                phraseSets.forEach { ps ->
                    FilterChip(
                        selected = selectedPhraseId == ps.id,
                        onClick = { selectedPhraseId = ps.id },
                        label = { Text(profileDisplayName(ps), maxLines = 1) },
                        modifier = Modifier.testTag("combo_pick_phrase_${ps.id}")
                    )
                }
            }

            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = errName
                            return@Button
                        }
                        onSave(
                            ShortcutProfile(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                name = trimmed,
                                items = initial?.items.orEmpty(),
                                isBuiltIn = false,
                                kind = ShortcutKind.COMBO,
                                keyProfileId = selectedKeyId.ifEmpty { null },
                                phraseProfileId = selectedPhraseId.ifEmpty { null },
                                createdAt = initial?.createdAt ?: 0L
                            )
                        )
                    },
                    modifier = Modifier.testTag("combo_scheme_save_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShortcutProfileEditorSheet(
    initial: ShortcutProfile?,
    targetKind: ShortcutKind = initial?.kind ?: ShortcutKind.KEY_SET,
    onDismiss: () -> Unit,
    onSave: (ShortcutProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    val items = remember {
        mutableStateListOf<ShortcutItem>().apply {
            if (initial != null) addAll(initial.items)
        }
    }
    var selectedCategory by remember { mutableStateOf("basic") }
    var editingPhraseIndex by remember { mutableStateOf<Int?>(null) }
    var showPhraseDialog by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val errName = stringResource(R.string.shortcuts_err_name)
    val errEmptyItems = stringResource(
        when (targetKind) {
            ShortcutKind.KEY_SET -> R.string.shortcuts_err_keys
            ShortcutKind.PHRASE_SET -> R.string.shortcuts_err_phrases
            ShortcutKind.COMBO -> R.string.shortcuts_err_items
        }
    )

    val categories = listOf(
        "basic" to stringResource(R.string.shortcuts_cat_basic),
        "nav" to stringResource(R.string.shortcuts_cat_nav),
        "ctrl" to stringResource(R.string.shortcuts_cat_ctrl),
        "sym" to stringResource(R.string.shortcuts_cat_sym),
        "fn" to stringResource(R.string.shortcuts_cat_fn)
    )

    val showKeyPicker = targetKind == ShortcutKind.KEY_SET || targetKind == ShortcutKind.COMBO
    val showPhrasePicker = targetKind == ShortcutKind.PHRASE_SET || targetKind == ShortcutKind.COMBO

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
            val isEditingBuiltIn = initial != null && ShortcutPresets.isBuiltInId(initial.id)
            Text(
                text = when {
                    targetKind == ShortcutKind.KEY_SET -> stringResource(R.string.shortcuts_edit_key_set_title)
                    targetKind == ShortcutKind.PHRASE_SET -> stringResource(R.string.shortcuts_edit_phrase_set_title)
                    initial == null || (initial.createdAt == 0L && !isEditingBuiltIn) -> stringResource(R.string.shortcuts_new_title)
                    else -> stringResource(R.string.shortcuts_edit_title)
                },
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                readOnly = isEditingBuiltIn,
                label = { Text(stringResource(R.string.shortcuts_name_label)) },
                placeholder = { Text(stringResource(R.string.shortcuts_name_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shortcut_profile_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.shortcuts_current_keys, items.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (showPhrasePicker) {
                    OutlinedButton(
                        onClick = {
                            editingPhraseIndex = null
                            showPhraseDialog = true
                        },
                        modifier = Modifier.testTag("shortcut_add_phrase_button")
                    ) {
                        Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.shortcuts_add_phrase))
                    }
                }
            }

            if (items.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.shortcuts_empty_items),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                val dragController = rememberVerticalDragReorderController()
                val itemIds = items.map { it.id }
                val canDragItems = items.size > 1
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.forEachIndexed { index, item ->
                        androidx.compose.runtime.key(item.id) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .longPressVerticalDraggable(
                                        key = item.id,
                                        currentKeys = itemIds,
                                        controller = dragController,
                                        enabled = canDragItems,
                                        scope = "shortcut_items",
                                        itemSpacing = 6.dp,
                                        onCommit = { orderedIds ->
                                            val byId = items.associateBy { it.id }
                                            val reordered = orderedIds.mapNotNull { byId[it] }
                                            if (reordered.size == items.size) {
                                                items.clear()
                                                items.addAll(reordered)
                                            }
                                        }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = if (canDragItems) 6.dp else 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (canDragItems) {
                                        Icon(
                                            Icons.Filled.DragIndicator,
                                            contentDescription = stringResource(R.string.reorder_drag_handle),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .padding(end = 2.dp)
                                        )
                                    }
                                Surface(
                                    color = if (item.type == ShortcutItemType.PHRASE) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = item.label.ifBlank { item.value },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (item.type == ShortcutItemType.PHRASE) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (item.type == ShortcutItemType.PHRASE) {
                                        item.value + if (item.appendEnter) " ↵" else ""
                                    } else {
                                        stringResource(R.string.shortcuts_type_key)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = if (item.type == ShortcutItemType.PHRASE) JetBrainsMonoFontFamily else null,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val cur = items.removeAt(index)
                                            items.add(index - 1, cur)
                                        }
                                    },
                                    enabled = index > 0
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.reorder_move_prev),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < items.lastIndex) {
                                            val cur = items.removeAt(index)
                                            items.add(index + 1, cur)
                                        }
                                    },
                                    enabled = index < items.lastIndex
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.reorder_move_next),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (item.type == ShortcutItemType.PHRASE) {
                                    IconButton(onClick = {
                                        editingPhraseIndex = index
                                        showPhraseDialog = true
                                    }) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.action_edit),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                    IconButton(onClick = { items.removeAt(index) }) {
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

            if (showKeyPicker) {
                HorizontalDivider()

                Text(
                    text = stringResource(R.string.shortcuts_add_key_candidates),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { (catId, catLabel) ->
                        FilterChip(
                            selected = selectedCategory == catId,
                            onClick = { selectedCategory = catId },
                            label = { Text(catLabel) }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShortcutKeyCode.entries
                        .filter { it.category == selectedCategory }
                        .forEach { code ->
                            AssistChip(
                                onClick = {
                                    items.add(
                                        ShortcutItem(
                                            id = UUID.randomUUID().toString(),
                                            label = code.defaultLabel,
                                            type = ShortcutItemType.KEY,
                                            value = code.name
                                        )
                                    )
                                    errorMsg = null
                                },
                                label = {
                                    Text(
                                        text = "+ ${code.defaultLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            )
                        }
                }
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
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = errName
                            return@Button
                        }
                        if (items.isEmpty()) {
                            errorMsg = errEmptyItems
                            return@Button
                        }
                        onSave(
                            ShortcutProfile(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                name = trimmed,
                                items = items.toList(),
                                isBuiltIn = false,
                                kind = targetKind,
                                createdAt = initial?.createdAt ?: 0L
                            )
                        )
                    },
                    modifier = Modifier.testTag("shortcut_profile_save_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showPhraseDialog) {
        val editing = editingPhraseIndex?.let { items.getOrNull(it) }
        PhraseEditorDialog(
            initial = editing,
            onDismiss = { showPhraseDialog = false },
            onSave = { phraseItem ->
                val idx = editingPhraseIndex
                if (idx != null && idx in items.indices) {
                    items[idx] = phraseItem
                } else {
                    items.add(phraseItem)
                }
                errorMsg = null
                showPhraseDialog = false
            }
        )
    }
}

@Composable
private fun PhraseEditorDialog(
    initial: ShortcutItem?,
    onDismiss: () -> Unit,
    onSave: (ShortcutItem) -> Unit
) {
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var phrase by remember { mutableStateOf(initial?.value.orEmpty()) }
    var appendEnter by remember { mutableStateOf(initial?.appendEnter ?: true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val errLabel = stringResource(R.string.shortcuts_err_phrase_label)
    val errValue = stringResource(R.string.shortcuts_err_phrase_value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shortcuts_phrase_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; errorMsg = null },
                    label = { Text(stringResource(R.string.shortcuts_phrase_label)) },
                    placeholder = { Text(stringResource(R.string.shortcuts_phrase_label_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phrase_label_input")
                )
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it; errorMsg = null },
                    label = { Text(stringResource(R.string.shortcuts_phrase_value)) },
                    placeholder = { Text(stringResource(R.string.shortcuts_phrase_value_hint)) },
                    maxLines = 3,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phrase_value_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.shortcuts_phrase_append_enter),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = appendEnter, onCheckedChange = { appendEnter = it })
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
                    val cleanLabel = label.trim()
                    if (cleanLabel.isEmpty()) {
                        errorMsg = errLabel
                        return@Button
                    }
                    if (phrase.isEmpty()) {
                        errorMsg = errValue
                        return@Button
                    }
                    onSave(
                        ShortcutItem(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            label = cleanLabel,
                            type = ShortcutItemType.PHRASE,
                            value = phrase,
                            appendEnter = appendEnter
                        )
                    )
                },
                modifier = Modifier.testTag("phrase_save_button")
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

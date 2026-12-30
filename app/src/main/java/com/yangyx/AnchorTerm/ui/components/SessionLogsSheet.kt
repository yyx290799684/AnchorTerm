package com.yangyx.AnchorTerm.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.security.SessionLogEntry
import com.yangyx.AnchorTerm.security.SessionLogger
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.terminal.SecureCrtKeywordHighlighter
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionLogsSheet(
    onListLogs: () -> List<SessionLogEntry>,
    onReadLog: (String) -> String,
    onExportLogToUri: (String, Uri) -> Unit,
    onShareLog: (String) -> Unit,
    onDeleteLog: (String) -> Boolean,
    onClearAllLogs: () -> Unit,
    onCopyText: (String) -> Unit,
    keywordSchemes: List<KeywordHighlightScheme> = emptyList(),
    defaultKeywordSchemeId: String = "",
    defaultFontSizeSp: Float = 11.5f,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var entries by remember { mutableStateOf<List<SessionLogEntry>>(emptyList()) }
    var isLoadingList by remember { mutableStateOf(true) }
    var listQuery by remember { mutableStateOf("") }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    var selectedEntry by remember { mutableStateOf<SessionLogEntry?>(null) }
    var previewText by remember { mutableStateOf("") }
    var isLoadingPreview by remember { mutableStateOf(false) }
    var contentQuery by remember { mutableStateOf("") }
    var filterMatchesOnly by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(false) }
    var logFontSizeSp by remember(defaultFontSizeSp) {
        mutableFloatStateOf(defaultFontSizeSp.coerceIn(6f, 24f))
    }
    var isPinching by remember { mutableStateOf(false) }
    var selectedSchemeId by remember(defaultKeywordSchemeId) {
        mutableStateOf(defaultKeywordSchemeId)
    }
    var highlightMenuExpanded by remember { mutableStateOf(false) }
    val activeScheme = remember(keywordSchemes, selectedSchemeId) {
        if (selectedSchemeId.isBlank()) null
        else keywordSchemes.firstOrNull { it.id == selectedSchemeId }
    }

    var pendingDelete by remember { mutableStateOf<SessionLogEntry?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var pendingExportFileName by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val fileName = pendingExportFileName
        pendingExportFileName = null
        if (uri != null && fileName != null) {
            onExportLogToUri(fileName, uri)
        }
    }

    LaunchedEffect(refreshTrigger) {
        isLoadingList = true
        entries = withContext(Dispatchers.IO) { onListLogs() }
        isLoadingList = false
    }

    LaunchedEffect(selectedEntry) {
        val target = selectedEntry ?: return@LaunchedEffect
        isLoadingPreview = true
        contentQuery = ""
        filterMatchesOnly = false
        previewText = withContext(Dispatchers.IO) { onReadLog(target.fileName) }
        isLoadingPreview = false
    }

    val filteredEntries = remember(entries, listQuery) {
        val q = listQuery.trim().lowercase()
        if (q.isEmpty()) entries
        else entries.filter {
            it.displayLabel.lowercase().contains(q) || it.fileName.lowercase().contains(q)
        }
    }

    val timeFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp)
        ) {
            val active = selectedEntry
            if (active == null) {
                // List Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.logs_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.logs_subtitle, entries.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { refreshTrigger++ },
                        modifier = Modifier.testTag("logs_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                    IconButton(
                        onClick = { confirmClearAll = true },
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier.testTag("logs_clear_all_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = stringResource(R.string.logs_clear_all_title),
                            tint = if (entries.isNotEmpty()) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = listQuery,
                    onValueChange = { listQuery = it },
                    placeholder = { Text(stringResource(R.string.logs_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (listQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { listQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("logs_search_input")
                )

                Spacer(Modifier.height(12.dp))

                when {
                    isLoadingList -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    filteredEntries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                                Text(
                                    text = stringResource(
                                        if (entries.isEmpty()) R.string.logs_empty else R.string.logs_no_matches
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (entries.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.logs_empty_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredEntries, key = { it.fileName }) { entry ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedEntry = entry }
                                        .testTag("log_entry_card_${entry.fileName}")
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Description,
                                                contentDescription = null,
                                                tint = if (entry.isDiagnostic) {
                                                    MaterialTheme.colorScheme.tertiary
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = if (entry.isDiagnostic) {
                                                    stringResource(R.string.logs_diagnostic_badge)
                                                } else {
                                                    entry.displayLabel
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (entry.isDiagnostic) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "SYS",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = entry.fileName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "${SessionLogger.formatLogSize(entry.sizeBytes)} · ${timeFormatter.format(Date(entry.lastModifiedMs))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            IconButton(
                                                onClick = {
                                                    pendingExportFileName = entry.fileName
                                                    exportLauncher.launch(SessionLogger.plainLogFileName(entry.fileName))
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.Download,
                                                    contentDescription = stringResource(R.string.logs_export_plain),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(onClick = { onShareLog(entry.fileName) }) {
                                                Icon(
                                                    Icons.Filled.Share,
                                                    contentDescription = stringResource(R.string.logs_share_plain),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(onClick = { pendingDelete = entry }) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = stringResource(R.string.action_delete),
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Detail / Preview Mode
                BackHandler { selectedEntry = null }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedEntry = null },
                        modifier = Modifier.testTag("logs_preview_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_cancel)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (active.isDiagnostic) {
                                stringResource(R.string.logs_diagnostic_badge)
                            } else {
                                active.displayLabel
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${active.fileName} · ${SessionLogger.formatLogSize(active.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Word wrap toggle pill
                    val wrapBg = if (wordWrap) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val wrapFg = if (wordWrap) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = wrapBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { wordWrap = !wordWrap }
                            .testTag("logs_wrap_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.WrapText,
                                contentDescription = stringResource(
                                    if (wordWrap) R.string.terminal_wrap_on else R.string.terminal_wrap_off
                                ),
                                tint = wrapFg,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (wordWrap) R.string.terminal_wrap_on else R.string.terminal_wrap_off
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = wrapFg,
                                maxLines = 1
                            )
                        }
                    }

                    // Highlight scheme selector
                    Box {
                        IconButton(
                            onClick = { highlightMenuExpanded = true },
                            modifier = Modifier.testTag("logs_highlight_toggle")
                        ) {
                            Icon(
                                Icons.Filled.Palette,
                                contentDescription = stringResource(R.string.keyword_highlight_toolbar),
                                tint = if (activeScheme != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = highlightMenuExpanded,
                            onDismissRequest = { highlightMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.keyword_highlight_off)) },
                                trailingIcon = if (activeScheme == null) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    highlightMenuExpanded = false
                                    selectedSchemeId = ""
                                }
                            )
                            keywordSchemes.forEach { scheme ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = scheme.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = if (activeScheme?.id == scheme.id) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        highlightMenuExpanded = false
                                        selectedSchemeId = scheme.id
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        Text(
                            text = "${logFontSizeSp.toInt()}sp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    IconButton(
                        onClick = { onCopyText(previewText) },
                        enabled = previewText.isNotEmpty(),
                        modifier = Modifier.testTag("logs_preview_copy")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.action_copy))
                    }
                    IconButton(
                        onClick = {
                            pendingExportFileName = active.fileName
                            exportLauncher.launch(SessionLogger.plainLogFileName(active.fileName))
                        },
                        modifier = Modifier.testTag("logs_preview_export")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = stringResource(R.string.logs_export_plain))
                    }
                    IconButton(
                        onClick = { onShareLog(active.fileName) },
                        modifier = Modifier.testTag("logs_preview_share")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.logs_share_plain))
                    }
                    IconButton(
                        onClick = { pendingDelete = active },
                        modifier = Modifier.testTag("logs_preview_delete")
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                val matchInfo = remember(previewText, contentQuery, filterMatchesOnly) {
                    val q = contentQuery.trim()
                    if (q.isEmpty()) {
                        Pair(previewText, 0)
                    } else {
                        val lines = previewText.lines()
                        val lowerQ = q.lowercase()
                        var count = 0
                        val filtered = buildList {
                            for (line in lines) {
                                val lower = line.lowercase()
                                var start = 0
                                var lineHits = 0
                                while (true) {
                                    val idx = lower.indexOf(lowerQ, start)
                                    if (idx < 0) break
                                    lineHits++
                                    start = idx + lowerQ.length
                                }
                                count += lineHits
                                if (!filterMatchesOnly || lineHits > 0) add(line)
                            }
                        }
                        Pair(filtered.joinToString("\n"), count)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = contentQuery,
                        onValueChange = { contentQuery = it },
                        placeholder = { Text(stringResource(R.string.logs_search_content_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = if (contentQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { contentQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("logs_content_search_input")
                    )
                    FilterChip(
                        selected = filterMatchesOnly,
                        onClick = { filterMatchesOnly = !filterMatchesOnly },
                        label = { Text(stringResource(R.string.logs_filter_only)) }
                    )
                }

                if (contentQuery.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.logs_matches_count, matchInfo.second),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (matchInfo.second > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                if (isLoadingPreview) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    val highlightColor = MaterialTheme.colorScheme.primaryContainer
                    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
                    val logContainerBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                    val isLightBg = MaterialTheme.colorScheme.surfaceContainerHighest.luminance() > 0.5f

                    val annotated by produceState(
                        initialValue = AnnotatedString(matchInfo.first),
                        matchInfo.first,
                        contentQuery,
                        activeScheme,
                        isLightBg,
                        highlightColor,
                        highlightFg
                    ) {
                        val text = matchInfo.first
                        val q = contentQuery.trim()
                        val scheme = activeScheme
                        if (text.isEmpty() || (q.isEmpty() && scheme == null)) {
                            value = AnnotatedString(text)
                            return@produceState
                        }
                        value = withContext(Dispatchers.Default) {
                            buildAnnotatedString {
                                append(text)
                                // Apply SecureCRT keyword highlight scheme first
                                if (scheme != null && scheme.rules.isNotEmpty()) {
                                    var lineStart = 0
                                    var lineCount = 0
                                    val maxChars = 120_000
                                    while (lineStart < text.length && lineStart < maxChars && lineCount < 5000) {
                                        val nl = text.indexOf('\n', lineStart)
                                        val lineEnd = if (nl < 0) text.length else nl
                                        if (lineEnd > lineStart) {
                                            val line = text.substring(lineStart, lineEnd)
                                            val spans = SecureCrtKeywordHighlighter.highlightText(
                                                lineText = line,
                                                scheme = scheme,
                                                lightBackground = isLightBg
                                            )
                                            for (s in spans) {
                                                addStyle(
                                                    SpanStyle(
                                                        color = Color(s.argbColor),
                                                        fontWeight = if (s.isBold) FontWeight.Bold else null
                                                    ),
                                                    lineStart + s.start,
                                                    lineStart + s.end
                                                )
                                            }
                                        }
                                        lineStart = if (nl < 0) text.length else nl + 1
                                        lineCount++
                                    }
                                }
                                // Layer search matches on top so query hits remain obvious
                                if (q.isNotEmpty()) {
                                    val lowerText = text.lowercase()
                                    val lowerQ = q.lowercase()
                                    var start = 0
                                    var highlighted = 0
                                    while (highlighted < 800) {
                                        val idx = lowerText.indexOf(lowerQ, start)
                                        if (idx < 0) break
                                        addStyle(
                                            SpanStyle(
                                                background = highlightColor,
                                                color = highlightFg,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            idx,
                                            idx + lowerQ.length
                                        )
                                        start = idx + lowerQ.length
                                        highlighted++
                                    }
                                }
                            }
                        }
                    }

                    val latestFontSizeSp by rememberUpdatedState(logFontSizeSp)
                    val vScroll = rememberScrollState()
                    val hScroll = rememberScrollState()
                    LaunchedEffect(wordWrap) {
                        if (wordWrap && hScroll.value > 0) {
                            hScroll.scrollTo(0)
                        }
                    }

                    // Two-finger pinch-to-zoom layered outside scrollables using Initial pass
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(bottom = 16.dp)
                            .background(logContainerBg, RoundedCornerShape(12.dp))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    var pinchActive = false
                                    var pinchJustEnded = false
                                    var pinchStartSpan = 0f
                                    var pinchStartFontSp = latestFontSizeSp
                                    try {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val pressed = event.changes.filter { it.pressed }
                                            if (pressed.size >= 2) {
                                                val span = hypot(
                                                    pressed[1].position.x - pressed[0].position.x,
                                                    pressed[1].position.y - pressed[0].position.y
                                                )
                                                if (!pinchActive) {
                                                    if (span > 12f) {
                                                        pinchActive = true
                                                        pinchStartSpan = span
                                                        pinchStartFontSp = latestFontSizeSp
                                                        isPinching = true
                                                    }
                                                } else if (pinchStartSpan > 12f && span > 12f) {
                                                    logFontSizeSp = (pinchStartFontSp * (span / pinchStartSpan)).coerceIn(6f, 24f)
                                                }
                                                event.changes.forEach { it.consume() }
                                            } else {
                                                if (pinchActive) {
                                                    pinchActive = false
                                                    pinchJustEnded = true
                                                    isPinching = false
                                                    event.changes.forEach { it.consume() }
                                                } else if (pinchJustEnded) {
                                                    event.changes.forEach { it.consume() }
                                                }
                                                if (pressed.isEmpty()) break
                                            }
                                        }
                                    } finally {
                                        if (pinchActive) {
                                            isPinching = false
                                        }
                                    }
                                }
                            }
                            .testTag("logs_preview_container")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(vScroll)
                        ) {
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (wordWrap) Modifier.fillMaxWidth()
                                        else Modifier.horizontalScroll(hScroll)
                                    )
                                    .padding(10.dp)
                            ) {
                                if (previewText.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.logs_empty_content),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    SelectionContainer {
                                        Text(
                                            text = annotated,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = logFontSizeSp.sp,
                                            lineHeight = (logFontSizeSp * 1.38f).sp,
                                            softWrap = wordWrap,
                                            overflow = if (wordWrap) TextOverflow.Clip else TextOverflow.Visible,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (isPinching) {
                            Surface(
                                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.terminal_font_size, logFontSizeSp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.logs_delete_title)) },
            text = { Text(stringResource(R.string.logs_delete_body, entry.fileName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = entry
                        pendingDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) { onDeleteLog(target.fileName) }
                            if (selectedEntry?.fileName == target.fileName) {
                                selectedEntry = null
                            }
                            refreshTrigger++
                        }
                    }
                ) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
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

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text(stringResource(R.string.logs_clear_all_title)) },
            text = { Text(stringResource(R.string.logs_clear_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearAllLogs()
                        selectedEntry = null
                        refreshTrigger++
                    }
                ) {
                    Text(
                        stringResource(R.string.action_clear),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

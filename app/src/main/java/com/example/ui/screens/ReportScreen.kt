package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CodeAnalysisReport
import com.example.model.ExplanationLanguage
import com.example.model.FaultySegment
import com.example.model.IssueSeverity
import com.example.model.NarrationSection
import com.example.model.ProgrammerImprovement
import com.example.model.SpeechUiState
import com.example.ui.components.CodeBlockView
import com.example.ui.components.DiffCodeView
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.LanguageBadge
import com.example.ui.components.ListenSectionButton
import com.example.ui.components.ReadAloudPanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeverityChip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.computeLineDiff
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReportScreen(
    report: CodeAnalysisReport?,
    speechState: SpeechUiState = SpeechUiState(),
    onBackToAnalyze: () -> Unit,
    onOpenInEditor: (CodeAnalysisReport) -> Unit,
    onSelectVoiceLanguage: (ExplanationLanguage) -> Unit = {},
    onSpeakSection: (NarrationSection) -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onCycleSpeechRate: () -> Unit = {},
    onToggleScriptPreview: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBackToAnalyze)

    if (report == null) {
        ReportEmptyState(
            onGoToAnalyze = onBackToAnalyze,
            modifier = modifier,
        )
        return
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showDiff by remember(report.id) { mutableStateOf(false) }
    var justCopied by remember(report.id) { mutableStateOf(false) }

    val diffLines = remember(report.originalCode, report.correctedCode) {
        computeLineDiff(report.originalCode, report.correctedCode)
    }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2000)
            justCopied = false
        }
    }

    // Compute exact LazyColumn indices for quick-jump chips:
    // 0: quick-jump strip
    // 1: report header card
    // 2: read_aloud_panel
    // 3: Section 1 header (Faulty Code)
    // 4..4+faultyCount-1 (or 1 empty card)
    val faultyItemCount = if (report.faultyParts.isEmpty()) 1 else report.faultyParts.size
    val section1HeaderIndex = 3
    val summaryIndex = section1HeaderIndex + 1 + faultyItemCount
    val improvementsHeaderIndex = summaryIndex + 2
    val correctedHeaderIndex = improvementsHeaderIndex + 1 + report.improvements.size

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick-Jump Anchor Bar
        item(key = "jump_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                JumpPill("1. Faulty", MaterialTheme.colorScheme.error) {
                    scope.launch { listState.animateScrollToItem(section1HeaderIndex) }
                }
                JumpPill("2. Summary", MaterialTheme.colorScheme.primary) {
                    scope.launch { listState.animateScrollToItem(summaryIndex) }
                }
                JumpPill("3. Improve", MaterialTheme.colorScheme.tertiary) {
                    scope.launch { listState.animateScrollToItem(improvementsHeaderIndex) }
                }
                JumpPill("4. Fixed", MaterialTheme.colorScheme.secondary) {
                    scope.launch { listState.animateScrollToItem(correctedHeaderIndex) }
                }
            }
        }

        // Report Title Meta Header
        item(key = "report_header") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LanguageBadge(label = report.detectedLanguage)
                            if (report.fromImage) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_source_photo),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (report.faultyParts.size == 1) {
                                stringResource(R.string.single_bug_count)
                            } else if (report.faultyParts.isEmpty()) {
                                stringResource(R.string.clean_badge)
                            } else {
                                stringResource(R.string.bugs_count, report.faultyParts.size)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (report.faultyParts.isEmpty()) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                    Text(
                        text = report.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Read Me / Voice Guide Panel with regional languages
        item(key = "read_aloud_panel") {
            ReadAloudPanel(
                speechState = speechState,
                onSelectLanguage = onSelectVoiceLanguage,
                onListenAll = { onSpeakSection(NarrationSection.ALL) },
                onStop = onStopSpeaking,
                onCycleSpeed = onCycleSpeechRate,
                onToggleScript = onToggleScriptPreview,
            )
        }

        // SECTION 1: FAULTY CODE DETECTED (FIRST!)
        item(key = "section_1_header") {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(
                stepNumber = "01",
                title = stringResource(R.string.section_faulty_title),
                subtitle = stringResource(R.string.section_faulty_subtitle),
                accentColor = if (report.faultyParts.isEmpty()) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.error
                },
                trailing = {
                    ListenSectionButton(
                        isActive = (speechState.isSpeaking || speechState.isTranslating) &&
                            speechState.activeSection == NarrationSection.FAULTY,
                        isTranslating = speechState.isTranslating,
                        onClick = { onSpeakSection(NarrationSection.FAULTY) },
                        testTag = "listen_section_faulty",
                    )
                }
            )
        }

        if (report.faultyParts.isEmpty()) {
            item(key = "no_faults_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(32.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.no_faults_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.no_faults_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                            )
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = report.faultyParts,
                key = { idx, item -> "fault_${idx}_${item.lineRange}_${item.errorType}" }
            ) { _, fault ->
                AnimatedVisibility(visible = true, enter = fadeIn()) {
                    FaultySegmentCard(fault = fault)
                }
            }
        }

        // SECTION 2: ERROR SUMMARY
        item(key = "section_2_header") {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                stepNumber = "02",
                title = stringResource(R.string.section_summary_title),
                subtitle = stringResource(R.string.section_summary_subtitle),
                accentColor = MaterialTheme.colorScheme.primary,
                trailing = {
                    ListenSectionButton(
                        isActive = (speechState.isSpeaking || speechState.isTranslating) &&
                            speechState.activeSection == NarrationSection.SUMMARY,
                        isTranslating = speechState.isTranslating,
                        onClick = { onSpeakSection(NarrationSection.SUMMARY) },
                        testTag = "listen_section_summary",
                    )
                }
            )
        }

        item(key = "summary_card") {
            SummaryDiagnosticCard(report = report)
        }

        // SECTION 3: PROGRAMMER IMPROVEMENTS
        item(key = "section_3_header") {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                stepNumber = "03",
                title = stringResource(R.string.section_improvements_title),
                subtitle = stringResource(R.string.section_improvements_subtitle),
                accentColor = MaterialTheme.colorScheme.tertiary,
                trailing = {
                    ListenSectionButton(
                        isActive = (speechState.isSpeaking || speechState.isTranslating) &&
                            speechState.activeSection == NarrationSection.IMPROVEMENTS,
                        isTranslating = speechState.isTranslating,
                        onClick = { onSpeakSection(NarrationSection.IMPROVEMENTS) },
                        testTag = "listen_section_improvements",
                    )
                }
            )
        }

        itemsIndexed(
            items = report.improvements,
            key = { idx, imp -> "imp_${idx}_${imp.title}" }
        ) { _, improvement ->
            ImprovementCard(improvement = improvement)
        }

        // SECTION 4: CORRECTED CODE
        item(key = "section_4_header") {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                stepNumber = "04",
                title = stringResource(R.string.section_corrected_title),
                subtitle = stringResource(R.string.section_corrected_subtitle),
                accentColor = MaterialTheme.colorScheme.secondary,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListenSectionButton(
                            isActive = (speechState.isSpeaking || speechState.isTranslating) &&
                                speechState.activeSection == NarrationSection.CHANGES,
                            isTranslating = speechState.isTranslating,
                            onClick = { onSpeakSection(NarrationSection.CHANGES) },
                            testTag = "listen_section_changes",
                        )
                        FixedDiffToggle(
                            showDiff = showDiff,
                            onSelect = { showDiff = it }
                        )
                    }
                }
            )
        }

        item(key = "corrected_code_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showDiff) {
                        DiffCodeView(diffLines = diffLines)
                    } else {
                        CodeBlockView(
                            code = report.correctedCode,
                            accentBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f),
                        )
                    }

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(report.correctedCode))
                                justCopied = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("copy_corrected_button"),
                        ) {
                            Icon(
                                imageVector = if (justCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_code),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(if (justCopied) R.string.btn_copied else R.string.btn_copy),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "BugLens Fix: ${report.title}")
                                    putExtra(Intent.EXTRA_TEXT, report.correctedCode)
                                }
                                context.startActivity(
                                    Intent.createChooser(sendIntent, context.getString(R.string.share_chooser_title))
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("share_corrected_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share_code),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.btn_share))
                        }
                    }

                    OutlinedButton(
                        onClick = { onOpenInEditor(report) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_in_editor_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_load_editor),
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    // Key Changes Checklist
                    if (report.keyChanges.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.label_key_changes),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            report.keyChanges.forEach { change ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(15.dp),
                                    )
                                    Text(
                                        text = change,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FaultySegmentCard(fault: FaultySegment) {
    val accentColor = when (fault.severity) {
        IssueSeverity.CRITICAL, IssueSeverity.HIGH -> MaterialTheme.colorScheme.error
        IssueSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
        IssueSeverity.STYLE -> MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.label_line_prefix, fault.lineRange),
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Text(
                            text = fault.errorType,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    SeverityChip(severity = fault.severity)
                }

                if (fault.codeSnippet.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.label_root_cause),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        CodeBlockView(
                            code = fault.codeSnippet,
                            showLineNumbers = false,
                            accentBorderColor = accentColor.copy(alpha = 0.45f),
                        )
                    }
                }

                Text(
                    text = fault.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (fault.suggestedFix.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = stringResource(R.string.label_fix_hint) + ":",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = fault.suggestedFix,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryDiagnosticCard(report: CodeAnalysisReport) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HealthScoreGauge(score = report.healthScore)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = when {
                            report.healthScore >= 80 -> MaterialTheme.colorScheme.secondaryContainer
                            report.healthScore >= 50 -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = report.verdict,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = when {
                                report.healthScore >= 80 -> MaterialTheme.colorScheme.secondary
                                report.healthScore >= 50 -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MetricMini(
                            value = "${report.faultyParts.size}",
                            label = stringResource(R.string.label_issues_found),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        MetricMini(
                            value = "${report.criticalOrHighCount}",
                            label = stringResource(R.string.label_critical_count),
                            color = MaterialTheme.colorScheme.error,
                        )
                        MetricMini(
                            value = "${report.warningOrStyleCount}",
                            label = stringResource(R.string.label_warning_count),
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Text(
                text = report.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun MetricMini(value: String, label: String, color: Color) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ImprovementCard(improvement: ProgrammerImprovement) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = improvement.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = improvement.priority,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = improvement.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = improvement.recommendation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (improvement.whyItMatters.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(R.string.label_why_it_matters),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = improvement.whyItMatters,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JumpPill(
    label: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(0.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
            )
        }
    }
}

@Composable
private fun FixedDiffToggle(
    showDiff: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            ToggleSegment(
                label = stringResource(R.string.tab_fixed),
                selected = !showDiff,
                onClick = { onSelect(false) },
                tag = "toggle_fixed_code",
            )
            ToggleSegment(
                label = stringResource(R.string.tab_diff),
                selected = showDiff,
                onClick = { onSelect(true) },
                tag = "toggle_diff_code",
            )
        }
    }
}

@Composable
private fun ToggleSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun ReportEmptyState(
    onGoToAnalyze: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_code_scanner_hero)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = R.drawable.img_code_scanner_hero,
            contentDescription = stringResource(R.string.cd_hero_banner),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(20.dp)),
        )
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.report_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.report_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onGoToAnalyze,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(50.dp)
                .testTag("empty_go_analyze_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoFixHigh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.report_empty_cta))
        }
    }
}

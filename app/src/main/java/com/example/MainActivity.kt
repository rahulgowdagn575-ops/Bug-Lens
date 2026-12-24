package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.model.AppTab
import com.example.ui.BugLensViewModel
import com.example.ui.components.BugLensTopBar
import com.example.ui.screens.AnalyzeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.theme.BugLensTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val viewModel: BugLensViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isDarkTheme) {
                if (uiState.isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    )
                }
            }

            BugLensTheme(darkTheme = uiState.isDarkTheme) {
                BugLensApp(
                    viewModel = viewModel,
                    uiState = uiState,
                )
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val Destinations = listOf(
    NavDestination(
        tab = AppTab.ANALYZE,
        labelRes = R.string.nav_analyze,
        selectedIcon = Icons.Rounded.AutoFixHigh,
        unselectedIcon = Icons.Outlined.AutoFixHigh,
        testTag = "nav_tab_analyze",
    ),
    NavDestination(
        tab = AppTab.REPORT,
        labelRes = R.string.nav_report,
        selectedIcon = Icons.Rounded.Assessment,
        unselectedIcon = Icons.Outlined.Assessment,
        testTag = "nav_tab_report",
    ),
    NavDestination(
        tab = AppTab.LIBRARY,
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Rounded.MenuBook,
        unselectedIcon = Icons.Outlined.MenuBook,
        testTag = "nav_tab_library",
    ),
)

@Composable
private fun BugLensApp(
    viewModel: BugLensViewModel,
    uiState: com.example.ui.BugLensUiState,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.transientNotice) {
        val message = uiState.transientNotice
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeNotice()
        }
    }

    val bugBadgeCount = uiState.currentReport?.faultyParts?.size ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                            ) {
                                Destinations.forEach { dest ->
                                    val selected = uiState.activeTab == dest.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.setTab(dest.tab) },
                                        icon = {
                                            NavTabIcon(
                                                dest = dest,
                                                selected = selected,
                                                bugBadgeCount = bugBadgeCount,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(dest.labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier.testTag(dest.testTag),
                                    )
                                }
                            }
                            PoweredByFooter()
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        Destinations.forEach { dest ->
                            val selected = uiState.activeTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.setTab(dest.tab) },
                                icon = {
                                    NavTabIcon(
                                        dest = dest,
                                        selected = selected,
                                        bugBadgeCount = bugBadgeCount,
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                    ) {
                        BugLensTopBar(
                            isDarkTheme = uiState.isDarkTheme,
                            onToggleTheme = viewModel::toggleTheme,
                        )

                        AnimatedContent(
                            targetState = uiState.activeTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "buglens_tab_content",
                            modifier = Modifier.weight(1f),
                        ) { tab ->
                            when (tab) {
                                AppTab.ANALYZE -> AnalyzeScreen(
                                    uiState = uiState,
                                    onCodeChange = viewModel::updateCode,
                                    onLanguageSelected = viewModel::selectLanguage,
                                    onAttachImage = { uri -> viewModel.attachImage(context, uri) },
                                    onRemoveImage = viewModel::removeAttachedImage,
                                    onClearEditor = viewModel::clearEditor,
                                    onAnalyzeClick = viewModel::analyzeCode,
                                    onDismissError = viewModel::dismissError,
                                    onSampleClick = { viewModel.loadSample(it, switchToAnalyze = false) },
                                )
                                AppTab.REPORT -> ReportScreen(
                                    report = uiState.currentReport,
                                    speechState = uiState.speechState,
                                    onBackToAnalyze = { viewModel.setTab(AppTab.ANALYZE) },
                                    onOpenInEditor = viewModel::applyCorrectedToEditor,
                                    onSelectVoiceLanguage = viewModel::selectExplanationLanguage,
                                    onSpeakSection = { section -> viewModel.speakSection(context, section) },
                                    onStopSpeaking = viewModel::stopSpeaking,
                                    onCycleSpeechRate = viewModel::cycleSpeechRate,
                                    onToggleScriptPreview = viewModel::toggleShowTranslatedScript,
                                )
                                AppTab.LIBRARY -> LibraryScreen(
                                    history = uiState.sessionHistory,
                                    onBackToAnalyze = { viewModel.setTab(AppTab.ANALYZE) },
                                    onOpenReport = viewModel::openHistoryReport,
                                    onDeleteHistory = viewModel::deleteHistoryItem,
                                    onLoadSample = { viewModel.loadSample(it, switchToAnalyze = true) },
                                )
                            }
                        }

                        if (useRail) {
                            PoweredByFooter()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    dest: NavDestination,
    selected: Boolean,
    bugBadgeCount: Int,
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest.tab == AppTab.REPORT && bugBadgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ) {
                    Text(text = if (bugBadgeCount > 9) "9+" else "$bugBadgeCount")
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(dest.labelRes),
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(dest.labelRes),
        )
    }
}

@Composable
private fun PoweredByFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("powered_by_footer"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Text(
            text = stringResource(R.string.powered_by_footer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

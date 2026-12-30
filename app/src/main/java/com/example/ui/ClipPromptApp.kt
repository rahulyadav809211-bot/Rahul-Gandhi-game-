package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.EditCategory
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.ToolsGuideScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.StudioViewModel

enum class ClipTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    EDITOR("editor", R.string.nav_editor, Icons.Filled.Tune, Icons.Outlined.Tune),
    STUDIO("studio", R.string.nav_studio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    HISTORY("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    GUIDE("guide", R.string.nav_guide, Icons.Filled.MenuBook, Icons.Outlined.MenuBook)
}

@Composable
fun ClipPromptApp(
    editorViewModel: EditorViewModel = viewModel(),
    studioViewModel: StudioViewModel = viewModel()
) {
    var activeTab by rememberSaveable { mutableStateOf(ClipTab.EDITOR) }

    // Editor state
    val editorVideo by editorViewModel.selectedVideo.collectAsStateWithLifecycle()
    val editorInspecting by editorViewModel.isInspecting.collectAsStateWithLifecycle()
    val editorVideoError by editorViewModel.videoError.collectAsStateWithLifecycle()
    val editParams by editorViewModel.editParams.collectAsStateWithLifecycle()
    val editorAiPrompt by editorViewModel.aiPromptInput.collectAsStateWithLifecycle()
    val editorAiState by editorViewModel.aiState.collectAsStateWithLifecycle()
    val exportState by editorViewModel.exportState.collectAsStateWithLifecycle()

    // AI Prompt Studio & History state
    val studioVideo by studioViewModel.selectedVideo.collectAsStateWithLifecycle()
    val studioInspecting by studioViewModel.isInspectingVideo.collectAsStateWithLifecycle()
    val studioVideoError by studioViewModel.videoError.collectAsStateWithLifecycle()
    val selectedCategories by studioViewModel.selectedCategories.collectAsStateWithLifecycle()
    val promptText by studioViewModel.promptText.collectAsStateWithLifecycle()
    val uiState by studioViewModel.uiState.collectAsStateWithLifecycle()
    val savedHistory by studioViewModel.savedHistory.collectAsStateWithLifecycle()
    val selectedHistoryItem by studioViewModel.selectedHistoryItem.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        val renderContent: @Composable () -> Unit = {
            when (activeTab) {
                ClipTab.EDITOR -> VideoEditorScreen(
                    selectedVideo = editorVideo,
                    isInspecting = editorInspecting,
                    videoError = editorVideoError,
                    editParams = editParams,
                    aiPromptInput = editorAiPrompt,
                    aiState = editorAiState,
                    exportState = exportState,
                    onVideoPicked = editorViewModel::onVideoPicked,
                    onClearVideo = editorViewModel::clearVideo,
                    onApplyPreset = editorViewModel::applyPreset,
                    onBrightnessChange = editorViewModel::updateBrightness,
                    onContrastChange = editorViewModel::updateContrast,
                    onSaturationChange = editorViewModel::updateSaturation,
                    onWarmthChange = editorViewModel::updateWarmth,
                    onSharpnessChange = editorViewModel::updateSharpness,
                    onRotate90 = editorViewModel::rotate90,
                    onSpeedChange = editorViewModel::updateSpeed,
                    onTrimRangeChange = editorViewModel::updateTrimRange,
                    onToggleMute = editorViewModel::toggleMuteAudio,
                    onQualityChange = editorViewModel::updateExportQuality,
                    onResetEdits = editorViewModel::resetEdits,
                    onAiPromptChange = editorViewModel::updateAiPromptInput,
                    onRunAiAutoEdit = editorViewModel::runAiAutoEdit,
                    onStartExport = editorViewModel::startExport,
                    onCancelExport = editorViewModel::cancelExport,
                    onOpenAiPromptTab = { prompt ->
                        studioViewModel.applyTemplateToStudio(
                            prompt = prompt,
                            categories = setOf(EditCategory.OBJECT_SWAP, EditCategory.BG_CHANGE)
                        )
                        activeTab = ClipTab.STUDIO
                    }
                )
                ClipTab.STUDIO -> StudioScreen(
                    selectedVideo = studioVideo,
                    isInspectingVideo = studioInspecting,
                    videoError = studioVideoError,
                    selectedCategories = selectedCategories,
                    promptText = promptText,
                    uiState = uiState,
                    onVideoPicked = studioViewModel::onVideoPicked,
                    onRemoveVideo = studioViewModel::clearVideo,
                    onToggleCategory = studioViewModel::toggleCategory,
                    onPromptChange = studioViewModel::updatePromptText,
                    onApplyExample = studioViewModel::applyExample,
                    onGenerateClick = studioViewModel::generatePlan
                )
                ClipTab.HISTORY -> HistoryScreen(
                    items = savedHistory,
                    selectedItem = selectedHistoryItem,
                    onOpenItem = studioViewModel::openHistoryItem,
                    onCloseDetail = studioViewModel::closeHistoryDetail,
                    onDeleteItem = studioViewModel::deleteHistoryItem
                )
                ClipTab.GUIDE -> ToolsGuideScreen(
                    onTryInStudio = { prompt, cats ->
                        studioViewModel.applyTemplateToStudio(prompt, cats)
                        activeTab = ClipTab.STUDIO
                    }
                )
            }
        }

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    ClipTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                activeTab = tab
                                if (tab != ClipTab.HISTORY) studioViewModel.closeHistoryDetail()
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(tab.labelRes),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_${tab.route}")
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) { renderContent() }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 0.dp
                    ) {
                        ClipTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    activeTab = tab
                                    if (tab != ClipTab.HISTORY) studioViewModel.closeHistoryDetail()
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) { renderContent() }
            }
        }
    }
}

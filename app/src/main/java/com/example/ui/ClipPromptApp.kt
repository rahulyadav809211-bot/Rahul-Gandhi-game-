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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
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
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.ToolsGuideScreen
import com.example.ui.viewmodel.StudioViewModel

enum class ClipTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO("studio", R.string.nav_studio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    HISTORY("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    GUIDE("guide", R.string.nav_guide, Icons.Filled.MenuBook, Icons.Outlined.MenuBook)
}

@Composable
fun ClipPromptApp(
    viewModel: StudioViewModel = viewModel()
) {
    var activeTab by rememberSaveable { mutableStateOf(ClipTab.STUDIO) }

    val selectedVideo by viewModel.selectedVideo.collectAsStateWithLifecycle()
    val isInspectingVideo by viewModel.isInspectingVideo.collectAsStateWithLifecycle()
    val videoError by viewModel.videoError.collectAsStateWithLifecycle()
    val selectedCategories by viewModel.selectedCategories.collectAsStateWithLifecycle()
    val promptText by viewModel.promptText.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedHistory by viewModel.savedHistory.collectAsStateWithLifecycle()
    val selectedHistoryItem by viewModel.selectedHistoryItem.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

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
                                if (tab != ClipTab.HISTORY) {
                                    viewModel.closeHistoryDetail()
                                }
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
                Box(modifier = Modifier.weight(1f)) {
                    ActiveTabContent(
                        activeTab = activeTab,
                        selectedVideo = selectedVideo,
                        isInspectingVideo = isInspectingVideo,
                        videoError = videoError,
                        selectedCategories = selectedCategories,
                        promptText = promptText,
                        uiState = uiState,
                        savedHistory = savedHistory,
                        selectedHistoryItem = selectedHistoryItem,
                        viewModel = viewModel,
                        onNavigateStudio = { activeTab = ClipTab.STUDIO }
                    )
                }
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
                                    if (tab != ClipTab.HISTORY) {
                                        viewModel.closeHistoryDetail()
                                    }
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
                ) {
                    ActiveTabContent(
                        activeTab = activeTab,
                        selectedVideo = selectedVideo,
                        isInspectingVideo = isInspectingVideo,
                        videoError = videoError,
                        selectedCategories = selectedCategories,
                        promptText = promptText,
                        uiState = uiState,
                        savedHistory = savedHistory,
                        selectedHistoryItem = selectedHistoryItem,
                        viewModel = viewModel,
                        onNavigateStudio = { activeTab = ClipTab.STUDIO }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveTabContent(
    activeTab: ClipTab,
    selectedVideo: com.example.data.VideoInfo?,
    isInspectingVideo: Boolean,
    videoError: String?,
    selectedCategories: Set<com.example.data.EditCategory>,
    promptText: String,
    uiState: com.example.data.StudioUiState,
    savedHistory: List<com.example.data.SavedPromptItem>,
    selectedHistoryItem: com.example.data.SavedPromptItem?,
    viewModel: StudioViewModel,
    onNavigateStudio: () -> Unit
) {
    when (activeTab) {
        ClipTab.STUDIO -> StudioScreen(
            selectedVideo = selectedVideo,
            isInspectingVideo = isInspectingVideo,
            videoError = videoError,
            selectedCategories = selectedCategories,
            promptText = promptText,
            uiState = uiState,
            onVideoPicked = viewModel::onVideoPicked,
            onRemoveVideo = viewModel::clearVideo,
            onToggleCategory = viewModel::toggleCategory,
            onPromptChange = viewModel::updatePromptText,
            onApplyExample = viewModel::applyExample,
            onGenerateClick = viewModel::generatePlan
        )
        ClipTab.HISTORY -> HistoryScreen(
            items = savedHistory,
            selectedItem = selectedHistoryItem,
            onOpenItem = viewModel::openHistoryItem,
            onCloseDetail = viewModel::closeHistoryDetail,
            onDeleteItem = viewModel::deleteHistoryItem
        )
        ClipTab.GUIDE -> ToolsGuideScreen(
            onTryInStudio = { prompt, cats ->
                viewModel.applyTemplateToStudio(prompt, cats)
                onNavigateStudio()
            }
        )
    }
}

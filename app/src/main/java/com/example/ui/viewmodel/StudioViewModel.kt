package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.VideoPromptEngine
import com.example.data.EditCategory
import com.example.data.PromptExample
import com.example.data.SavedPromptItem
import com.example.data.StudioUiState
import com.example.data.VideoInfo
import com.example.data.VideoMediaExtractor
import com.example.data.local.ClipPromptDatabase
import com.example.data.local.PromptHistoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = VideoPromptEngine()
    private val dao = ClipPromptDatabase.getInstance(application).promptHistoryDao()

    private val _selectedVideo = MutableStateFlow<VideoInfo?>(null)
    val selectedVideo: StateFlow<VideoInfo?> = _selectedVideo.asStateFlow()

    private val _isInspectingVideo = MutableStateFlow(false)
    val isInspectingVideo: StateFlow<Boolean> = _isInspectingVideo.asStateFlow()

    private val _selectedCategories = MutableStateFlow<Set<EditCategory>>(
        setOf(EditCategory.OBJECT_SWAP, EditCategory.QUALITY_4K)
    )
    val selectedCategories: StateFlow<Set<EditCategory>> = _selectedCategories.asStateFlow()

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _uiState = MutableStateFlow<StudioUiState>(StudioUiState.Idle)
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _selectedHistoryItem = MutableStateFlow<SavedPromptItem?>(null)
    val selectedHistoryItem: StateFlow<SavedPromptItem?> = _selectedHistoryItem.asStateFlow()

    private val _videoError = MutableStateFlow<String?>(null)
    val videoError: StateFlow<String?> = _videoError.asStateFlow()

    val savedHistory: StateFlow<List<SavedPromptItem>> = dao.observeAll()
        .map { entities ->
            entities.mapNotNull { entity -> entity.toSavedPromptItemOrNull() }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun onVideoPicked(uri: Uri) {
        viewModelScope.launch {
            _isInspectingVideo.value = true
            _videoError.value = null
            try {
                val info = VideoMediaExtractor.inspectVideo(
                    context = getApplication(),
                    uri = uri,
                    frameCount = 5
                )
                _selectedVideo.value = info
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect picked video", e)
                _videoError.value = "Video read nahi ho paya. Dusra MP4/MOV video try karein."
            } finally {
                _isInspectingVideo.value = false
            }
        }
    }

    fun clearVideo() {
        _selectedVideo.value = null
        _videoError.value = null
    }

    fun toggleCategory(category: EditCategory) {
        val current = _selectedCategories.value
        _selectedCategories.value = if (category in current) {
            current - category
        } else {
            current + category
        }
    }

    fun updatePromptText(newText: String) {
        _promptText.value = newText
        if (_uiState.value is StudioUiState.Error) {
            _uiState.value = StudioUiState.Idle
        }
    }

    fun applyExample(example: PromptExample) {
        _promptText.value = example.text
        _selectedCategories.value = example.categories
        if (_uiState.value is StudioUiState.Error) {
            _uiState.value = StudioUiState.Idle
        }
    }

    fun applyTemplateToStudio(prompt: String, categories: Set<EditCategory>) {
        _promptText.value = prompt
        _selectedCategories.value = categories
        _uiState.value = StudioUiState.Idle
    }

    fun generatePlan() {
        val currentPrompt = _promptText.value.trim()
        val video = _selectedVideo.value
        val categories = _selectedCategories.value

        if (currentPrompt.isBlank() && categories.isEmpty()) {
            _uiState.value = StudioUiState.Error(
                "Pehle Hinglish mein likho kya change karna hai, ya upar se koi edit mode chip chuno."
            )
            return
        }

        val effectivePrompt = if (currentPrompt.isBlank()) {
            categories.joinToString(", ") { it.promptHint }
        } else {
            currentPrompt
        }

        viewModelScope.launch {
            _uiState.value = StudioUiState.Loading("AI taiyaar ho raha hai...")
            try {
                val (result, rawJson) = engine.generateEditPlan(
                    context = getApplication(),
                    videoInfo = video,
                    selectedCategories = categories,
                    userPromptHi = effectivePrompt,
                    onProgress = { status, chars ->
                        _uiState.value = if (chars > 0) {
                            StudioUiState.Streaming(statusMessage = status, receivedChars = chars)
                        } else {
                            StudioUiState.Loading(statusMessage = status)
                        }
                    }
                )

                val savedId = saveResultLocally(
                    userPromptHi = effectivePrompt,
                    videoInfo = video,
                    categories = categories,
                    rawJson = rawJson,
                    hadVideoInput = result.hadVideoInput,
                    analysisSourceLabel = result.analysisSourceLabel
                )
                _uiState.value = StudioUiState.Success(result = result, savedId = savedId)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _uiState.value = StudioUiState.Error(
                    "Request timeout ho gaya. Internet check karke dubara try karein."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _uiState.value = StudioUiState.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "AI prompt banane mein dikkat aayi. Dubara try karein."
                )
            }
        }
    }

    fun openHistoryItem(item: SavedPromptItem) {
        _selectedHistoryItem.value = item
    }

    fun closeHistoryDetail() {
        _selectedHistoryItem.value = null
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            try {
                dao.deleteById(id)
                if (_selectedHistoryItem.value?.id == id) {
                    _selectedHistoryItem.value = null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete history item $id", e)
            }
        }
    }

    private suspend fun saveResultLocally(
        userPromptHi: String,
        videoInfo: VideoInfo?,
        categories: Set<EditCategory>,
        rawJson: String,
        hadVideoInput: Boolean,
        analysisSourceLabel: String
    ): Long? {
        return try {
            val entity = PromptHistoryEntity(
                createdAtMs = System.currentTimeMillis(),
                userPromptHi = userPromptHi,
                videoName = videoInfo?.displayName,
                videoResolution = videoInfo?.resolutionLabel,
                categoryTagsCsv = categories.joinToString(",") { it.shortTag },
                resultJson = rawJson,
                hadVideoInput = hadVideoInput,
                analysisSourceLabel = analysisSourceLabel
            )
            dao.insert(entity)
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving prompt history locally", e)
            null
        }
    }

    private fun PromptHistoryEntity.toSavedPromptItemOrNull(): SavedPromptItem? {
        return try {
            val parsed = VideoPromptEngine.parseEditPlanJson(
                rawJson = resultJson,
                hadVideoInput = hadVideoInput,
                analysisSourceLabel = analysisSourceLabel
            )
            SavedPromptItem(
                id = id,
                createdAtMs = createdAtMs,
                userPromptHi = userPromptHi,
                videoName = videoName,
                videoResolution = videoResolution,
                categoryTags = categoryTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                result = parsed
            )
        } catch (e: Exception) {
            Log.w(TAG, "Skipping unreadable history entry id=$id", e)
            null
        }
    }
}

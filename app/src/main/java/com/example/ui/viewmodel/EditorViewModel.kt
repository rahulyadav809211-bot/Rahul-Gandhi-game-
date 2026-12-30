package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAutoEditEngine
import com.example.data.AiAutoEditUiState
import com.example.data.ExportQuality
import com.example.data.ExportUiState
import com.example.data.LookPreset
import com.example.data.VideoEditParams
import com.example.data.VideoInfo
import com.example.data.VideoMediaExtractor
import com.example.media.VideoExportManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "EditorViewModel"

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val aiEngine = AiAutoEditEngine()
    private val exportManager = VideoExportManager(application)

    private val _selectedVideo = MutableStateFlow<VideoInfo?>(null)
    val selectedVideo: StateFlow<VideoInfo?> = _selectedVideo.asStateFlow()

    private val _isInspecting = MutableStateFlow(false)
    val isInspecting: StateFlow<Boolean> = _isInspecting.asStateFlow()

    private val _videoError = MutableStateFlow<String?>(null)
    val videoError: StateFlow<String?> = _videoError.asStateFlow()

    private val _editParams = MutableStateFlow(VideoEditParams())
    val editParams: StateFlow<VideoEditParams> = _editParams.asStateFlow()

    private val _aiPromptInput = MutableStateFlow("")
    val aiPromptInput: StateFlow<String> = _aiPromptInput.asStateFlow()

    private val _aiState = MutableStateFlow<AiAutoEditUiState>(AiAutoEditUiState.Idle)
    val aiState: StateFlow<AiAutoEditUiState> = _aiState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    fun onVideoPicked(uri: Uri) {
        exportManager.cancel()
        viewModelScope.launch {
            _isInspecting.value = true
            _videoError.value = null
            _exportState.value = ExportUiState.Idle
            _aiState.value = AiAutoEditUiState.Idle
            try {
                val info = VideoMediaExtractor.inspectVideo(
                    context = getApplication(),
                    uri = uri,
                    frameCount = 6
                )
                _selectedVideo.value = info
                _editParams.value = VideoEditParams().withPreset(LookPreset.HD_CRISP).copy(
                    trimStartMs = 0L,
                    trimEndMs = info.durationMs.coerceAtLeast(0L)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed inspecting video for editor", e)
                _videoError.value = "Video read nahi ho paya. Dusra MP4/MOV video chuno."
            } finally {
                _isInspecting.value = false
            }
        }
    }

    fun clearVideo() {
        exportManager.cancel()
        _selectedVideo.value = null
        _videoError.value = null
        _exportState.value = ExportUiState.Idle
        _aiState.value = AiAutoEditUiState.Idle
        _editParams.value = VideoEditParams()
    }

    fun applyPreset(preset: LookPreset) {
        _editParams.value = _editParams.value.withPreset(preset)
        if (_exportState.value is ExportUiState.Completed) {
            _exportState.value = ExportUiState.Idle
        }
    }

    fun updateBrightness(value: Float) {
        _editParams.value = _editParams.value.copy(presetId = "custom", brightness = value)
    }

    fun updateContrast(value: Float) {
        _editParams.value = _editParams.value.copy(presetId = "custom", contrast = value)
    }

    fun updateSaturation(value: Float) {
        _editParams.value = _editParams.value.copy(
            presetId = "custom",
            saturation = value,
            isGrayscale = value <= -98f
        )
    }

    fun updateWarmth(value: Float) {
        _editParams.value = _editParams.value.copy(presetId = "custom", warmth = value)
    }

    fun updateSharpness(value: Float) {
        _editParams.value = _editParams.value.copy(sharpnessBoost = value)
    }

    fun rotate90() {
        val next = (_editParams.value.rotationDegrees + 90) % 360
        _editParams.value = _editParams.value.copy(rotationDegrees = next)
    }

    fun updateSpeed(speed: Float) {
        _editParams.value = _editParams.value.copy(speed = speed)
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        val dur = _selectedVideo.value?.durationMs ?: 0L
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = if (dur > 0L) endMs.coerceIn(safeStart + 300L, dur) else endMs
        _editParams.value = _editParams.value.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
    }

    fun toggleMuteAudio() {
        _editParams.value = _editParams.value.copy(muteAudio = !_editParams.value.muteAudio)
    }

    fun updateExportQuality(quality: ExportQuality) {
        _editParams.value = _editParams.value.copy(exportQuality = quality)
    }

    fun resetEdits() {
        val dur = _selectedVideo.value?.durationMs ?: 0L
        _editParams.value = VideoEditParams().withPreset(LookPreset.ORIGINAL).copy(
            trimStartMs = 0L,
            trimEndMs = dur.coerceAtLeast(0L),
            exportQuality = ExportQuality.FULL_HD_1080
        )
        _aiState.value = AiAutoEditUiState.Idle
    }

    fun updateAiPromptInput(text: String) {
        _aiPromptInput.value = text
        if (_aiState.value is AiAutoEditUiState.Error) {
            _aiState.value = AiAutoEditUiState.Idle
        }
    }

    fun runAiAutoEdit() {
        val video = _selectedVideo.value ?: return
        val prompt = _aiPromptInput.value.trim().ifBlank {
            "Is video ko naturally bright, crisp, clean high-quality cinematic HD look de do"
        }

        viewModelScope.launch {
            _aiState.value = AiAutoEditUiState.Loading("AI video frames dekh kar edits tune kar raha hai...")
            try {
                val suggestion = aiEngine.suggestEdits(
                    context = getApplication(),
                    videoInfo = video,
                    userHinglishRequest = prompt
                )
                _editParams.value = _editParams.value.copy(
                    presetId = suggestion.presetId,
                    brightness = suggestion.brightness,
                    contrast = suggestion.contrast,
                    saturation = suggestion.saturation,
                    warmth = suggestion.warmth,
                    sharpnessBoost = suggestion.sharpnessBoost,
                    isGrayscale = suggestion.isGrayscale,
                    speed = suggestion.speed,
                    exportQuality = suggestion.exportQuality
                )
                _aiState.value = AiAutoEditUiState.Applied(suggestion)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI auto-edit timed out", e)
                _aiState.value = AiAutoEditUiState.Error("Timeout hua. Dubara try karein.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI auto-edit failed", e)
                _aiState.value = AiAutoEditUiState.Error(
                    e.localizedMessage ?: "AI auto-edit mein dikkat aayi."
                )
            }
        }
    }

    fun startExport() {
        val video = _selectedVideo.value ?: return
        exportManager.startExport(
            videoInfo = video,
            params = _editParams.value,
            onStateChange = { state ->
                _exportState.value = state
            }
        )
    }

    fun cancelExport() {
        exportManager.cancel()
        _exportState.value = ExportUiState.Idle
    }

    fun dismissExportBanner() {
        _exportState.value = ExportUiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        exportManager.cancel()
    }
}

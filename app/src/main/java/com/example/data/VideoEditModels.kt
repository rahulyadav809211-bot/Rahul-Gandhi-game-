package com.example.data

import androidx.compose.runtime.Immutable

enum class ExportQuality(
    val id: String,
    val label: String,
    val targetShortEdgePx: Int?,
    val bitrateMbps: Int
) {
    ORIGINAL("original", "Original", null, 14),
    HD_720("720p", "720p HD", 720, 10),
    FULL_HD_1080("1080p", "1080p Full HD", 1080, 20),
    ULTRA_4K("4k", "4K Ultra", 2160, 40)
}

enum class LookPreset(
    val id: String,
    val label: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float,
    val sharpnessBoost: Float,
    val isGrayscale: Boolean = false
) {
    ORIGINAL("original", "Original", 0f, 0f, 0f, 0f, 0f),
    HD_CRISP("hd_crisp", "HD Crisp", 0.06f, 0.16f, 18f, 0.02f, 0.7f),
    CINEMA_GOLD("cinema_gold", "Cinema Gold", 0.03f, 0.22f, 12f, 0.16f, 0.45f),
    VIVID_POP("vivid_pop", "Vivid Pop", 0.08f, 0.18f, 42f, 0.04f, 0.6f),
    COOL_MOODY("cool_moody", "Cool Moody", -0.05f, 0.26f, -12f, -0.15f, 0.5f),
    SOFT_GLOW("soft_glow", "Soft Glow", 0.11f, -0.04f, 10f, 0.10f, 0.2f),
    BW_FILM("bw_film", "B&W Film", 0.02f, 0.30f, -100f, 0f, 0.55f, isGrayscale = true);

    companion object {
        fun fromId(id: String): LookPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HD_CRISP
    }
}

@Immutable
data class VideoEditParams(
    val presetId: String = LookPreset.HD_CRISP.id,
    val brightness: Float = LookPreset.HD_CRISP.brightness,
    val contrast: Float = LookPreset.HD_CRISP.contrast,
    val saturation: Float = LookPreset.HD_CRISP.saturation,
    val warmth: Float = LookPreset.HD_CRISP.warmth,
    val sharpnessBoost: Float = LookPreset.HD_CRISP.sharpnessBoost,
    val isGrayscale: Boolean = false,
    val rotationDegrees: Int = 0,
    val speed: Float = 1.0f,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val muteAudio: Boolean = false,
    val exportQuality: ExportQuality = ExportQuality.FULL_HD_1080
) {
    fun withPreset(preset: LookPreset): VideoEditParams = copy(
        presetId = preset.id,
        brightness = preset.brightness,
        contrast = preset.contrast,
        saturation = preset.saturation,
        warmth = preset.warmth,
        sharpnessBoost = preset.sharpnessBoost,
        isGrayscale = preset.isGrayscale
    )

    val hasAnyVisualEdit: Boolean
        get() = brightness != 0f ||
            contrast != 0f ||
            saturation != 0f ||
            warmth != 0f ||
            sharpnessBoost != 0f ||
            isGrayscale ||
            rotationDegrees != 0
}

@Immutable
data class AiAutoEditSuggestion(
    val presetId: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float,
    val sharpnessBoost: Float,
    val speed: Float,
    val exportQuality: ExportQuality,
    val isGrayscale: Boolean,
    val explanationHi: String,
    val needsExternalAiPrompt: Boolean,
    val honestLimitNoteHi: String
)

sealed interface AiAutoEditUiState {
    data object Idle : AiAutoEditUiState
    data class Loading(val message: String) : AiAutoEditUiState
    data class Applied(val suggestion: AiAutoEditSuggestion) : AiAutoEditUiState
    data class Error(val message: String) : AiAutoEditUiState
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progressPercent: Int, val statusLabel: String) : ExportUiState
    data class Completed(
        val outputUriString: String,
        val displayLocation: String,
        val fileSizeBytes: Long,
        val durationMs: Long,
        val resolutionLabel: String,
        val usedQualityLabel: String
    ) : ExportUiState {
        val sizeFormatted: String
            get() = when {
                fileSizeBytes <= 0L -> "Saved"
                fileSizeBytes < 1024L * 1024L -> "${fileSizeBytes / 1024L} KB"
                else -> "%.1f MB".format(fileSizeBytes / (1024f * 1024f))
            }

        val durationFormatted: String
            get() {
                val secs = (durationMs / 1000L).coerceAtLeast(0L)
                return "%02d:%02d".format(secs / 60L, secs % 60L)
            }
    }
    data class Error(val message: String) : ExportUiState
}

val EditorSpeedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

val EditorAiQuickPrompts = listOf(
    "Video ko bright, crisp aur cinematic golden 4K quality bana do",
    "Natural daylight boost karo aur colors thode vivid pop kar do",
    "Moody cool cinema look aur 0.75x smooth slow-motion bana do"
)

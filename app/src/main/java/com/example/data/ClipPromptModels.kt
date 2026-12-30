package com.example.data

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

enum class EditCategory(
    val id: String,
    val labelHi: String,
    val shortTag: String,
    val promptHint: String
) {
    BG_CHANGE(
        id = "bg_change",
        labelHi = "Background Badlo",
        shortTag = "BG Swap",
        promptHint = "background ko lush greenery aur golden sunset sky se badal do"
    ),
    OBJECT_SWAP(
        id = "object_swap",
        labelHi = "Aadmi/Object Swap",
        shortTag = "Swap",
        promptHint = "jo aadmi khada hai usko hata kar wahan ek safed gay rakh do natural shadow ke saath"
    ),
    QUALITY_4K(
        id = "quality_4k",
        labelHi = "4K High Quality",
        shortTag = "4K HD",
        promptHint = "video ko crisp 4K ultra HD sharp detail, noise remove aur vibrant color grade mein enhance karo"
    ),
    REMOVE_OBJECT(
        id = "remove_object",
        labelHi = "Object Hatao",
        shortTag = "Remove",
        promptHint = "background ke unwanted log aur kachra smoothly remove karke clean fill kar do"
    ),
    LIGHTING_COLOR(
        id = "lighting_color",
        labelHi = "Cinematic Look",
        shortTag = "Color",
        promptHint = "warm golden hour cinematic lighting aur film-like color grading lagao"
    ),
    SLOW_MOTION(
        id = "slow_motion",
        labelHi = "Smooth Slow-Mo",
        shortTag = "60fps",
        promptHint = "movement ko butter smooth 60fps optical flow slow motion bana do"
    )
}

@Immutable
data class PromptExample(
    val title: String,
    val text: String,
    val categories: Set<EditCategory>
)

val HinglishPromptExamples = listOf(
    PromptExample(
        title = "Aadmi → Gay Swap",
        text = "Is video mein jo aadmi dikh raha hai usko hata kar wahan ek shant safed gay rakh do, natural shadow aur same camera angle rakhna.",
        categories = setOf(EditCategory.OBJECT_SWAP, EditCategory.QUALITY_4K)
    ),
    PromptExample(
        title = "Background Greenery",
        text = "Background badal kar hara-bhara mountain meadow aur sunset sky kar do, foreground bilkul real aur 4K high quality lagna chahiye.",
        categories = setOf(EditCategory.BG_CHANGE, EditCategory.QUALITY_4K, EditCategory.LIGHTING_COLOR)
    ),
    PromptExample(
        title = "4K Clean & Remove",
        text = "Video se unwanted log hata do, shake stabilize karo aur ultra sharp 4K cinematic lighting mein upgrade kar do.",
        categories = setOf(EditCategory.REMOVE_OBJECT, EditCategory.QUALITY_4K, EditCategory.LIGHTING_COLOR)
    )
)

@Immutable
data class VideoInfo(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val mimeType: String,
    val bitrateBps: Long,
    val frameThumbnails: List<Bitmap> = emptyList()
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "Unknown"

    val aspectLabel: String
        get() = when {
            width <= 0 || height <= 0 -> "Auto"
            width > height * 1.15f -> "16:9"
            height > width * 1.15f -> "9:16"
            else -> "1:1"
        }

    val durationFormatted: String
        get() {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            return "%02d:%02d".format(mins, secs)
        }

    val sizeFormatted: String
        get() = when {
            fileSizeBytes <= 0L -> "Unknown"
            fileSizeBytes < 1024L * 1024L -> "${fileSizeBytes / 1024L} KB"
            else -> "%.1f MB".format(fileSizeBytes / (1024f * 1024f))
        }
}

@Immutable
data class RecommendedTool(
    val name: String,
    val bestFor: String,
    val mode: String,
    val tipHi: String
)

@Immutable
data class QualitySettings(
    val targetResolution: String,
    val fps: String,
    val colorGrade: String,
    val sharpenDenoise: String,
    val exportBitrate: String
)

@Immutable
data class TimestampHint(
    val timeRange: String,
    val changeNoteHi: String
)

@Immutable
data class EditPlanResult(
    val videoSummaryHi: String,
    val detectedElements: List<String>,
    val masterPromptEn: String,
    val negativePromptEn: String,
    val hinglishBrief: String,
    val stepsHi: List<String>,
    val recommendedTools: List<RecommendedTool>,
    val qualitySettings: QualitySettings,
    val timestampHints: List<TimestampHint>,
    val hadVideoInput: Boolean,
    val analysisSourceLabel: String
)

@Immutable
data class SavedPromptItem(
    val id: Long,
    val createdAtMs: Long,
    val userPromptHi: String,
    val videoName: String?,
    val videoResolution: String?,
    val categoryTags: List<String>,
    val result: EditPlanResult
)

sealed interface StudioUiState {
    data object Idle : StudioUiState
    data class Loading(val statusMessage: String) : StudioUiState
    data class Streaming(val statusMessage: String, val receivedChars: Int) : StudioUiState
    data class Success(val result: EditPlanResult, val savedId: Long? = null) : StudioUiState
    data class Error(val message: String) : StudioUiState
}
